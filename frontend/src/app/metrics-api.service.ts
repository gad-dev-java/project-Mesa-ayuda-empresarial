import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';

export interface MetricsOverview {
  calculatedAt: string;
  total: number;
  byStatus: Record<string, number>;
  byPriority: Record<string, number>;
  responseBreached: number;
  resolutionBreached: number;
  averageResolutionMinutes: number | null;
}

@Injectable({ providedIn: 'root' })
export class MetricsApiService {
  private readonly http = inject(HttpClient);

  overview(from: string, to: string) {
    return this.http.get<MetricsOverview>('http://localhost:8080/api/v1/metrics/overview', {
      params: { from, to },
    });
  }
}
