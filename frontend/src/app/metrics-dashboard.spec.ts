import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { MetricsApiService } from './metrics-api.service';
import { MetricsDashboard } from './metrics-dashboard';

describe('tablero de métricas', () => {
  it('muestra conteos, promedio y fecha de cálculo para el rango consultado', async () => {
    const calls: Array<{ from: string; to: string }> = [];
    TestBed.configureTestingModule({
      imports: [MetricsDashboard],
      providers: [{
        provide: MetricsApiService,
        useValue: { overview: (from: string, to: string) => {
          calls.push({ from, to });
          return of({
            calculatedAt: '2026-12-02T12:00:00Z', total: 2,
            byStatus: { NEW: 1, RESOLVED: 1 },
            byPriority: { LOW: 1, HIGH: 1 },
            responseBreached: 1, resolutionBreached: 0,
            averageResolutionMinutes: 45,
          });
        } },
      }],
    });
    const fixture = TestBed.createComponent(MetricsDashboard);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(calls).toHaveLength(1);
    expect(fixture.nativeElement.textContent).toContain('Total de tickets: 2');
    expect(fixture.nativeElement.textContent).toContain('Primera respuesta vencida: 1');
    expect(fixture.nativeElement.textContent).toContain('45 minutos');

    const from = fixture.nativeElement.querySelector('#metrics-from') as HTMLInputElement;
    from.value = '2026-01-01';
    from.dispatchEvent(new Event('input'));
    const to = fixture.nativeElement.querySelector('#metrics-to') as HTMLInputElement;
    to.value = '2026-01-31';
    to.dispatchEvent(new Event('input'));
    fixture.nativeElement.querySelector('form').dispatchEvent(
      new Event('submit', { bubbles: true, cancelable: true }),
    );
    await fixture.whenStable();
    expect(calls.at(-1)).toEqual({ from: '2026-01-01', to: '2026-01-31' });
  });
});
