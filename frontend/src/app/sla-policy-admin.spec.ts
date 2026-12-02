import { WritableSignal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { SlaPolicyAdmin } from './sla-policy-admin';
import { SlaPolicy, SlaPolicyApiService } from './sla-policy-api.service';

describe('administración de SLA', () => {
  it('rechaza resolución menor que respuesta y guarda una política válida', async () => {
    const initial: SlaPolicy = {
      priority: 'HIGH',
      responseMinutes: 60,
      resolutionMinutes: 480,
      updatedAt: '2026-12-01T00:00:00Z',
    };
    const update = vi.fn((priority: string, responseMinutes: number, resolutionMinutes: number) =>
      of({ priority, responseMinutes, resolutionMinutes, updatedAt: '2026-12-02T00:00:00Z' }),
    );
    TestBed.configureTestingModule({
      imports: [SlaPolicyAdmin],
      providers: [
        { provide: SlaPolicyApiService, useValue: { list: () => of([initial]), update } },
      ],
    });
    const fixture = TestBed.createComponent(SlaPolicyAdmin);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const component = fixture.componentInstance as unknown as {
      policies: WritableSignal<Array<SlaPolicy & { missing: boolean }>>;
      save: (policy: SlaPolicy & { missing: boolean }) => Promise<void>;
    };
    expect(component.policies()).toHaveLength(4);
    expect(fixture.nativeElement.textContent).toContain('Falta esta política');
    const draft = component.policies().find((policy) => policy.priority === 'HIGH')!;
    draft.resolutionMinutes = 30;
    await component.save(draft);
    fixture.detectChanges();
    expect(update).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('no puede ser menor');

    draft.resolutionMinutes = 120;
    await component.save(draft);
    fixture.detectChanges();
    expect(update).toHaveBeenCalledWith('HIGH', 60, 120);
    expect(fixture.nativeElement.textContent).toContain('Política HIGH actualizada.');
  });
});
