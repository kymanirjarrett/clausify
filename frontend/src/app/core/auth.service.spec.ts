import { describe, expect, it } from 'vitest';
import { tokenExpiry } from './auth.service';

const encode = (payload: object) =>
  `header.${btoa(JSON.stringify(payload)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')}.signature`;

describe('tokenExpiry', () => {
  it('reads the exp claim in milliseconds', () => {
    expect(tokenExpiry(encode({ sub: '7', exp: 1_790_000_000 }))).toBe(1_790_000_000_000);
  });

  it('returns null for malformed tokens or a missing exp', () => {
    expect(tokenExpiry('not-a-jwt')).toBeNull();
    expect(tokenExpiry(encode({ sub: '7' }))).toBeNull();
  });
});

describe('AuthService.resetPassword', () => {
  it('clears the stored session and opens login with the reset notice', async () => {
    const { provideZonelessChangeDetection } = await import('@angular/core');
    const { TestBed } = await import('@angular/core/testing');
    const { provideHttpClient } = await import('@angular/common/http');
    const { HttpTestingController, provideHttpClientTesting } = await import('@angular/common/http/testing');
    const { Router, provideRouter } = await import('@angular/router');
    const { vi } = await import('vitest');
    const { AuthService } = await import('./auth.service');

    localStorage.setItem('clausify.token', encode({ sub: '7', exp: Math.floor(Date.now() / 1000) + 3600 }));
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const auth = TestBed.inject(AuthService);
    expect(auth.isSignedIn()).toBe(true);

    auth.resetPassword('abc123', 'N3w-password').subscribe();
    const request = TestBed.inject(HttpTestingController).expectOne('/api/auth/reset-password');
    expect(request.request.body).toEqual({ token: 'abc123', password: 'N3w-password' });
    request.flush(null, { status: 204, statusText: 'No Content' });

    expect(auth.isSignedIn()).toBe(false);
    expect(localStorage.getItem('clausify.token')).toBeNull();
    expect(navigate).toHaveBeenCalledWith(['/login'], { queryParams: { reason: 'reset' } });
  });
});
