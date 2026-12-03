import { HttpErrorResponse, type HttpInterceptorFn } from '@angular/common/http';
import { Injectable, effect, inject, signal } from '@angular/core';
import { Router, type CanActivateFn } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { Transport } from './api';
import type { Role, SessionAccount } from './models';
import { errorMessage } from './request';

@Injectable({ providedIn: 'root' })
export class SessionState {
  readonly user = signal<SessionAccount | null>(null);
  readonly expired = signal(false);

  has(role: Role): boolean {
    const roles = this.user()?.roles;
    return roles?.includes(role) === true || (role === 'HIKER' && roles?.includes('ORGANIZER') === true);
  }
}

export const expiredSessionInterceptor: HttpInterceptorFn = (request, next) => {
  const state = inject(SessionState);
  return next(request).pipe(catchError((error: unknown) => {
    if (error instanceof HttpErrorResponse && error.status === 401 && request.url.startsWith('/api/') &&
        request.url !== '/api/auth/login' && request.url !== '/api/auth/me' && state.user()) {
      state.user.set(null);
      state.expired.set(true);
    }
    return throwError(() => error);
  }));
};

@Injectable({ providedIn: 'root' })
export class Session {
  private readonly api = inject(Transport);
  private readonly router = inject(Router);
  readonly state = inject(SessionState);
  readonly ready = signal(false);
  readonly restoreError = signal('');
  private restoring?: Promise<void>;

  constructor() {
    effect(() => {
      if (!this.state.expired()) return;
      const returnTo = safeReturnUrl(this.router.url);
      void this.router.navigate(['/connexion'], { queryParams: { retour: returnTo, expiree: 'oui' } });
    });
  }

  restore(force = false): Promise<void> {
    if (this.restoring) return this.restoring;
    if (this.ready() && !force) return Promise.resolve();
    this.restoreError.set('');
    this.restoring = this.api.get<SessionAccount>('/auth/me').then(
      user => this.state.user.set(user),
      (error: unknown) => {
        if (!(error instanceof HttpErrorResponse && error.status === 401)) this.restoreError.set(errorMessage(error));
        this.state.user.set(null);
      },
    ).finally(() => {
      this.ready.set(true);
      this.restoring = undefined;
    });
    return this.restoring;
  }

  async login(email: string, password: string): Promise<void> {
    await this.restore();
    const user = await this.api.write<SessionAccount>('POST', '/auth/login', { email, password });
    this.state.expired.set(false);
    this.state.user.set(user);
    this.restoreError.set('');
    await this.api.csrf().catch(() => undefined);
  }

  async logout(): Promise<void> {
    try {
      await this.api.write<void>('POST', '/auth/logout');
    } catch (error) {
      if (!(error instanceof HttpErrorResponse && error.status === 401)) throw error;
    }
    this.state.expired.set(false);
    this.state.user.set(null);
    await this.api.csrf().catch(() => undefined);
  }
}

export function roleGuard(...roles: Role[]): CanActivateFn {
  return async (_route, navigation) => {
    const session = inject(Session);
    const router = inject(Router);
    await session.restore();
    if (!session.state.user()) {
      return router.createUrlTree(['/connexion'], { queryParams: { retour: safeReturnUrl(navigation.url) } });
    }
    return roles.some(role => session.state.has(role)) || router.createUrlTree(['/acces-refuse']);
  };
}

export function safeReturnUrl(url: string | null): string {
  if (!url || !url.startsWith('/') || /^\/[\\/]/.test(url) || /[\\\r\n]/.test(url) ||
      /^\/connexion(?:[/?#;]|$)/.test(url)) return '/';
  return url;
}
