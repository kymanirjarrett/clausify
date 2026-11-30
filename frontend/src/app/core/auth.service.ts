import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, firstValueFrom, tap } from 'rxjs';
import { AuthResponse, User } from './api.models';
import { retryWhileStarting } from './server-status';

const TOKEN_KEY = 'clausify.token';

export interface RegisterRequest {
  name: string;
  email: string;
  password: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}

/**
 * Signed-in state. The API is stateless: the JWT from register or login is the whole session.
 * It is kept in localStorage so a reload stays signed in, and cleared on sign-out or expiry.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly tokenSignal = signal<string | null>(readToken());
  private readonly userSignal = signal<User | null>(null);
  private expiryTimer: ReturnType<typeof setTimeout> | undefined;

  readonly token = this.tokenSignal.asReadonly();
  readonly user = this.userSignal.asReadonly();
  readonly isSignedIn = computed(() => this.tokenSignal() !== null);

  constructor() {
    this.scheduleExpiry(this.tokenSignal());
  }

  /** After the account page saves a new name, so the header shows it without a reload. */
  updateUser(user: User): void {
    this.userSignal.set(user);
  }

  register(request: RegisterRequest): Observable<AuthResponse> {
    return this.http.post<AuthResponse>('/api/auth/register', request).pipe(tap((r) => this.signIn(r)));
  }

  login(request: LoginRequest): Observable<AuthResponse> {
    return this.http.post<AuthResponse>('/api/auth/login', request).pipe(tap((r) => this.signIn(r)));
  }

  /** Emails a reset link if the address has an account. The API answers the same either way. */
  forgotPassword(email: string): Observable<void> {
    return this.http.post<void>('/api/auth/forgot-password', { email });
  }

  /** Sets a new password from an emailed link. Every existing session, including this one, ends. */
  resetPassword(token: string, password: string): Observable<void> {
    return this.http.post<void>('/api/auth/reset-password', { token, password }).pipe(tap(() => this.signOut('reset')));
  }

  /**
   * Called once at startup, without blocking it: confirms a stored token still works and loads the user.
   * A sleeping API (Render's cold start) is waited for, not treated as a bad token; only a 401 (handled by
   * the interceptor) or a deleted account (404) signs the user out.
   */
  async restore(): Promise<void> {
    const token = this.tokenSignal();
    if (!token) {
      return;
    }
    try {
      const user = await firstValueFrom(this.http.get<User>('/api/auth/me').pipe(retryWhileStarting()));
      // The user may have signed out or into another account while this waited out a cold start.
      if (this.tokenSignal() === token) {
        this.userSignal.set(user);
      }
    } catch (error) {
      if (error instanceof HttpErrorResponse && (error.status === 401 || error.status === 404) && this.tokenSignal() === token) {
        this.clear();
      }
    }
  }

  signOut(reason?: 'expired' | 'reset'): void {
    this.clear();
    void this.router.navigate(['/login'], reason ? { queryParams: { reason } } : {});
  }

  private signIn(response: AuthResponse): void {
    localStorage.setItem(TOKEN_KEY, response.token);
    this.tokenSignal.set(response.token);
    this.userSignal.set(response.user);
    this.scheduleExpiry(response.token);
  }

  private clear(): void {
    localStorage.removeItem(TOKEN_KEY);
    this.tokenSignal.set(null);
    this.userSignal.set(null);
    clearTimeout(this.expiryTimer);
  }

  /** Sign out the moment the token expires, rather than on the next failed request. */
  private scheduleExpiry(token: string | null): void {
    clearTimeout(this.expiryTimer);
    const expiresAt = token ? tokenExpiry(token) : null;
    if (expiresAt === null) {
      return;
    }
    const remaining = expiresAt - Date.now();
    if (remaining <= 0) {
      this.clear();
      return;
    }
    // setTimeout overflows above ~24.8 days; tokens last 24 hours.
    this.expiryTimer = setTimeout(() => this.signOut('expired'), Math.min(remaining, 2 ** 31 - 1));
  }
}

function readToken(): string | null {
  try {
    return localStorage.getItem(TOKEN_KEY);
  } catch {
    return null;
  }
}

/** Reads the `exp` claim (seconds) without verifying it; the API verifies every request. */
export function tokenExpiry(token: string): number | null {
  try {
    const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    const exp = JSON.parse(atob(payload)).exp;
    return typeof exp === 'number' ? exp * 1000 : null;
  } catch {
    return null;
  }
}
