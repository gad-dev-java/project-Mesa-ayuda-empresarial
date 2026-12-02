export type SlaStatus = 'En plazo' | 'Vencido' | 'Cumplido a tiempo' | 'Cumplido fuera de plazo';

export function slaStatus(
  dueAt: string,
  completedAt: string | null | undefined,
  now: number,
): SlaStatus {
  const deadline = Date.parse(dueAt);
  if (completedAt) {
    return Date.parse(completedAt) <= deadline ? 'Cumplido a tiempo' : 'Cumplido fuera de plazo';
  }
  return now <= deadline ? 'En plazo' : 'Vencido';
}
