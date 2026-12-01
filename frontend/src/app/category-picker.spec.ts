import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { CategoryApiService } from './category-api.service';
import { CategoryPicker } from './category-picker';

describe('selector de categorías', () => {
  it('consulta las activas y emite la categoría elegida', async () => {
    const calls: boolean[] = [];
    TestBed.configureTestingModule({
      imports: [CategoryPicker],
      providers: [
        {
          provide: CategoryApiService,
          useValue: {
            list: (includeInactive = false) => {
              calls.push(includeInactive);
              return of([{ id: 'category-1', name: 'Hardware', active: true }]);
            },
          },
        },
      ],
    });

    const fixture = TestBed.createComponent(CategoryPicker);
    const selected: (string | null)[] = [];
    fixture.componentInstance.categorySelected.subscribe((id) => selected.push(id));
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const select = fixture.nativeElement.querySelector('select') as HTMLSelectElement;
    expect(calls).toEqual([false]);
    expect(select.options.length).toBe(2);
    select.value = 'category-1';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(selected).toEqual(['category-1']);
    expect(fixture.nativeElement.textContent).toContain('Seleccionaste: Hardware');
  });
});
