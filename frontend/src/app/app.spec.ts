import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { roleGuard } from './role.guard';
import { AuthService } from './auth.service';
import { App } from './app';
import { signal } from '@angular/core';

describe('roleGuard', () => {
  it('deniega un rol modificado solo en la navegación', () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { session: () => ({ roles: ['EMPLEADO'] }) } },
      ],
    });
    const result = TestBed.runInInjectionContext(() =>
      roleGuard('ADMIN')({} as never, {} as never),
    );
    expect(result).toEqual(TestBed.inject(Router).createUrlTree(['/']));
  });
});

describe('navegación por rol', () => {
  it('muestra únicamente el enlace del rol verificado', async () => {
    TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            session: signal({ userId: 'alice', roles: ['EMPLEADO'] }),
            expired: signal(false),
            forbidden: signal(false),
            logout: () => undefined,
          },
        },
      ],
    });
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const navigation = fixture.nativeElement.querySelector('nav') as HTMLElement;
    expect(navigation.textContent).toContain('Empleado');
    expect(navigation.textContent).not.toContain('Técnico');
    expect(navigation.textContent).not.toContain('Administración');
  });
});

describe('expiración de sesión', () => {
  it('descarta la identidad y exige un inicio nuevo', () => {
    const auth = new AuthService();
    auth.session.set({ userId: 'alice', roles: ['EMPLEADO'] });
    auth.expire();
    expect(auth.session()).toBeNull();
    expect(auth.expired()).toBe(true);
  });
});
