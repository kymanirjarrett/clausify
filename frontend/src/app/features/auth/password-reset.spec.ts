import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Location } from '@angular/common';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { HttpErrorResponse } from '@angular/common/http';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../../core/auth.service';
import { ForgotPassword } from './forgot-password';
import { ResetPassword } from './reset-password';

function setUp(auth: Partial<AuthService>, token: string | null = null) {
  TestBed.resetTestingModule();
  TestBed.configureTestingModule({
    providers: [
      provideZonelessChangeDetection(),
      provideRouter([]),
      { provide: AuthService, useValue: auth },
      { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap({}), fragment: token ? `token=${token}` : null } } },
    ],
  });
}

function type(el: HTMLElement, selector: string, value: string): void {
  const input = el.querySelector<HTMLInputElement>(selector)!;
  input.value = value;
  input.dispatchEvent(new Event('input'));
}

describe('ForgotPassword', () => {
  it('confirms without saying whether the account exists', async () => {
    const forgotPassword = vi.fn(() => of(undefined));
    setUp({ forgotPassword });
    const fixture = TestBed.createComponent(ForgotPassword);
    await fixture.whenStable();
    type(fixture.nativeElement, '#email', ' maria@example.com ');
    fixture.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
    await fixture.whenStable();

    expect(forgotPassword).toHaveBeenCalledWith('maria@example.com');
    expect(fixture.nativeElement.textContent).toContain('If an account uses maria@example.com, a reset link is on its way');
  });

  it('does not call the API for an invalid email', async () => {
    const forgotPassword = vi.fn(() => of(undefined));
    setUp({ forgotPassword });
    const fixture = TestBed.createComponent(ForgotPassword);
    await fixture.whenStable();
    type(fixture.nativeElement, '#email', 'not-an-email');
    fixture.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
    await fixture.whenStable();

    expect(forgotPassword).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Enter a valid email address.');
  });
});

describe('ResetPassword', () => {
  afterEach(() => vi.restoreAllMocks());

  it('explains an incomplete link instead of showing the form', async () => {
    setUp({});
    const replaceState = vi.spyOn(TestBed.inject(Location), 'replaceState');
    const fixture = TestBed.createComponent(ResetPassword);
    await fixture.whenStable();

    expect(replaceState).not.toHaveBeenCalled();

    expect(fixture.nativeElement.querySelector('form')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('This reset link is incomplete');
  });

  it('removes the token from the address bar', async () => {
    setUp({}, 'abc123');
    const replaceState = vi.spyOn(TestBed.inject(Location), 'replaceState');
    TestBed.createComponent(ResetPassword);

    expect(replaceState).toHaveBeenCalledWith('/reset-password');
  });

  it('sends the token with a valid new password and shows the API error for a used link', async () => {
    const resetPassword = vi.fn(() => throwError(() => new HttpErrorResponse({
      status: 400, error: { status: 400, title: 'Bad Request', detail: 'This reset link is invalid or has expired. Request a new one.' },
    })));
    setUp({ resetPassword }, 'abc123');
    vi.spyOn(TestBed.inject(Location), 'replaceState').mockImplementation(() => undefined);
    const fixture = TestBed.createComponent(ResetPassword);
    await fixture.whenStable();
    type(fixture.nativeElement, '#password', 'N3w-password');
    fixture.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
    await fixture.whenStable();

    expect(resetPassword).toHaveBeenCalledWith('abc123', 'N3w-password');
    expect(fixture.nativeElement.textContent).toContain('This reset link is invalid or has expired');
  });

  it('keeps the sign-up password rules', async () => {
    const resetPassword = vi.fn(() => of(undefined));
    setUp({ resetPassword }, 'abc123');
    vi.spyOn(TestBed.inject(Location), 'replaceState').mockImplementation(() => undefined);
    const fixture = TestBed.createComponent(ResetPassword);
    await fixture.whenStable();
    type(fixture.nativeElement, '#password', 'short');
    fixture.nativeElement.querySelector('form').dispatchEvent(new Event('submit'));
    await fixture.whenStable();

    expect(resetPassword).not.toHaveBeenCalled();
  });
});
