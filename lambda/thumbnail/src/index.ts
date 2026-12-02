import type { S3Event } from 'aws-lambda';
import { GetObjectCommand, PutObjectCommand, S3Client } from '@aws-sdk/client-s3';
import { Jimp } from 'jimp';

const originalsBucket = process.env['ORIGINALS_BUCKET'] ?? 'helpdesk-originals';
const thumbnailsBucket = process.env['THUMBNAILS_BUCKET'] ?? 'helpdesk-thumbnails';
const endpoint = process.env['S3_ENDPOINT'];
const localAccessKey = process.env['S3_ACCESS_KEY'];
const localSecretKey = process.env['S3_SECRET_KEY'];
const s3 = new S3Client({
  region: process.env['AWS_REGION'] ?? 'us-east-1',
  ...(endpoint ? { endpoint, forcePathStyle: true } : {}),
  ...(endpoint && localAccessKey && localSecretKey
    ? { credentials: { accessKeyId: localAccessKey, secretAccessKey: localSecretKey } }
    : {}),
});
const maxBytes = 10 * 1024 * 1024;
const keyPattern = /^[0-9a-f-]{36}\/[0-9a-f-]{36}$/i;

export async function handler(event: S3Event): Promise<void> {
  for (const record of event.Records) {
    if (record.s3.bucket.name !== originalsBucket) continue;
    const key = decodeURIComponent(record.s3.object.key.replace(/\+/g, ' '));
    if (!keyPattern.test(key)) continue;

    const original = await s3.send(new GetObjectCommand({ Bucket: originalsBucket, Key: key }));
    if (original.ContentType !== 'image/png' && original.ContentType !== 'image/jpeg') continue;
    if (!original.Body || (original.ContentLength ?? maxBytes + 1) > maxBytes) {
      throw new Error(`Imagen sin cuerpo o demasiado grande: ${key}`);
    }
    const bytes = Buffer.from(await original.Body.transformToByteArray());
    if (bytes.length > maxBytes) throw new Error(`Imagen demasiado grande: ${key}`);

    const image = await Jimp.read(bytes);
    const scale = Math.min(1, 320 / Math.max(image.bitmap.width, image.bitmap.height));
    if (scale < 1) {
      image.resize({
        w: Math.max(1, Math.round(image.bitmap.width * scale)),
        h: Math.max(1, Math.round(image.bitmap.height * scale)),
      });
    }
    const thumbnail = await image.getBuffer('image/jpeg', { quality: 75 });
    await s3.send(new PutObjectCommand({
      Bucket: thumbnailsBucket,
      Key: key,
      Body: thumbnail,
      ContentType: 'image/jpeg',
    }));
    console.info('Miniatura creada', { key, bytes: thumbnail.length });
  }
}
