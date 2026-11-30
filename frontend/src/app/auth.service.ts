import { Injectable, signal } from '@angular/core';
import Keycloak from 'keycloak-js';

export type Role = 'EMPLEADO' | 'TECNICO' | 'ADMIN';
export interface Session {
  userId: string;
  roles: Role[];
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly keycloak = new Keycloak({
    url: 'http://localhost:8081',
    realm: 'helpdesk',
    clientId: 'helpdesk-spa',
  });
  readonly session = signal<Session | null>(null);
  readonly expired = signal(false);
  readonly forbidden = signal(false);

  async initialize(): Promise<void> {
    this.keycloak.onTokenExpired = () => this.expire();
    const authenticated = await this.keycloak.init({
      onLoad: 'check-sso',
      pkceMethod: 'S256',
      checkLoginIframe: false,
    });
    if (authenticated) {
      await this.loadSession();
    }
  }

  async login(): Promise<void> {
    await this.keycloak.login({ redirectUri: window.location.origin });
  }
  async logout(): Promise<void> {
    this.session.set(null);
    await this.keycloak.logout({ redirectUri: window.location.origin });
  }
  get token(): string | undefined {
    return this.keycloak.token;
  }

  expire(): void {
    this.keycloak.clearToken();
    this.session.set(null);
    this.expired.set(true);
    this.forbidden.set(false);
  }

  private async loadSession(): Promise<void> {
    const response = await fetch('http://localhost:8080/api/v1/session', {
      headers: { Authorization: `Bearer ${this.token}` },
    });
    if (response.status === 401) {
      this.expire();
      return;
    }
    if (response.status === 403) {
      this.session.set(null);
      this.forbidden.set(true);
      return;
    }
    if (!response.ok) {
      throw new Error('No se pudo consultar la sesión');
    }
    this.session.set((await response.json()) as Session);
    this.expired.set(false);
    this.forbidden.set(false);
  }
}
