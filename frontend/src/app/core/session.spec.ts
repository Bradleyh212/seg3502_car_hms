import { provideHttpClient, withInterceptors, withXsrfConfiguration } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { CairnApi } from './api';
import { expiredSessionInterceptor, safeReturnUrl, Session, SessionState } from './session';

describe('session HTTP Cairn', () => {
  let http: HttpTestingController;
  let session: Session;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [
      provideRouter([]),
      provideHttpClient(
        withXsrfConfiguration({ cookieName: 'XSRF-TOKEN', headerName: 'X-XSRF-TOKEN' }),
        withInterceptors([expiredSessionInterceptor]),
      ),
      provideHttpClientTesting(),
    ] });
    http = TestBed.inject(HttpTestingController);
    session = TestBed.inject(Session);
  });

  afterEach(() => {
    http.verify();
    document.cookie = 'XSRF-TOKEN=; Max-Age=0; Path=/';
  });

  it('restaure le compte une seule fois et donne les accès randonneur aux organisateurs', async () => {
    const first = session.restore();
    const second = session.restore();
    http.expectOne('/api/auth/me').flush({ email: 'organisateur@cairn.example', roles: ['ORGANIZER'] });
    await Promise.all([first, second]);
    expect(session.state.has('HIKER')).toBe(true);
    expect(session.state.has('ADMINISTRATOR')).toBe(false);
  });

  it('initialise, transmet et renouvelle le jeton avec la session HTTP', async () => {
    const login = session.login('membre@cairn.example', 'mot-de-passe');
    http.expectOne('/api/auth/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    const token = await vi.waitFor(() => http.expectOne('/api/auth/csrf'));
    document.cookie = 'XSRF-TOKEN=connexion; Path=/';
    token.flush(null, { status: 204, statusText: 'No Content' });
    const request = await vi.waitFor(() => http.expectOne({ url: '/api/auth/login', method: 'POST' }));
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('connexion');
    request.flush({ email: 'membre@cairn.example', roles: ['HIKER'] });
    const refreshed = await vi.waitFor(() => http.expectOne('/api/auth/csrf'));
    refreshed.flush(null, { status: 204, statusText: 'No Content' });
    await login;
    expect(session.state.has('HIKER')).toBe(true);
  });

  it('perd la session seulement après un 401 sur une action authentifiée', async () => {
    const api = TestBed.inject(CairnApi);
    const state = TestBed.inject(SessionState);
    state.user.set({ email: 'membre@cairn.example', roles: ['HIKER'] });
    const denied = api.profile();
    http.expectOne('/api/me/profile').flush(null, { status: 403, statusText: 'Forbidden' });
    await expect(denied).rejects.toMatchObject({ status: 403 });
    expect(state.has('HIKER')).toBe(true);
    const expired = api.profile();
    http.expectOne('/api/me/profile').flush(null, { status: 401, statusText: 'Unauthorized' });
    await expect(expired).rejects.toMatchObject({ status: 401 });
    expect(state.user()).toBeNull();
    expect(state.expired()).toBe(true);
  });

  it('limite le retour après connexion à une route locale', () => {
    expect(safeReturnUrl('/mes-inscriptions')).toBe('/mes-inscriptions');
    expect(safeReturnUrl('//exemple.org')).toBe('/');
    expect(safeReturnUrl('/\\exemple.org')).toBe('/');
    expect(safeReturnUrl('/connexion?retour=xyz')).toBe('/');
  });
});
