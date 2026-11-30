import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { toApiError } from '../../core/problem';
import { STILL_STARTING, isStarting } from '../../core/server-status';
import { Icon } from '../../shared/icon';
import { AuthFrame } from './auth-frame';
import { FieldError } from './field-error';

/** Asks for a reset link (#147). The confirmation is the same whether or not the address has an account. */
@Component({
  selector: 'cl-forgot-password',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, RouterLink, AuthFrame, FieldError, Icon],
  template: `
    <cl-auth-frame heading="Reset your password">
      @if (sent()) {
        <p role="status" class="mt-5 rounded-[3px] border border-blue bg-blue-wash px-3.5 py-3 text-sm text-blue-ink">
          If an account uses {{ sent() }}, a reset link is on its way. It works once and expires in 30 minutes.
          Check your spam folder if it doesn't arrive.
        </p>
      } @else {
        <p class="mt-3 text-sm leading-relaxed text-ink-2">Enter your account's email and we'll send you a link to set a new password.</p>
        @if (formError()) {
          <p role="alert" class="mt-5 flex items-start gap-2 rounded-[3px] border border-fail bg-fail-wash px-3.5 py-3 text-sm text-fail">
            <cl-icon name="alert" [size]="18" />{{ formError() }}
          </p>
        }
        <form class="mt-6 space-y-5" [formGroup]="form" (ngSubmit)="submit()" novalidate>
          <div>
            <label for="email" class="text-sm font-medium">Email</label>
            <input id="email" type="email" class="field-input mt-1.5" formControlName="email" autocomplete="email"
                   [attr.aria-invalid]="!!emailError()" [attr.aria-describedby]="emailError() ? 'email-error' : null" />
            <cl-field-error id="email-error" [message]="emailError()" />
          </div>
          <button type="submit" class="btn btn-primary w-full" [disabled]="pending()">
            {{ pending() ? 'Sending…' : 'Send reset link' }}
          </button>
        </form>
      }
      <p class="mt-7 border-t border-rule pt-5 text-sm text-ink-2">
        Remembered it? <a routerLink="/login" class="font-medium text-blue-ink underline">Log in</a>
      </p>
    </cl-auth-frame>
  `,
})
export class ForgotPassword {
  private readonly auth = inject(AuthService);
  protected readonly form = inject(NonNullableFormBuilder).group({
    email: ['', [Validators.required, Validators.email]],
  });
  protected readonly submitted = signal(false);
  protected readonly pending = signal(false);
  protected readonly formError = signal<string | null>(null);
  /** The address the link was requested for, once the API has accepted the request. */
  protected readonly sent = signal<string | null>(null);

  protected emailError(): string | null {
    const control = this.form.controls.email;
    if (!this.submitted() || control.valid) return null;
    return control.hasError('required') ? 'Enter your email address.' : 'Enter a valid email address.';
  }

  protected submit(): void {
    this.submitted.set(true);
    this.formError.set(null);
    if (this.form.invalid) {
      document.getElementById('email')?.focus();
      return;
    }
    this.pending.set(true);
    const email = this.form.getRawValue().email.trim();
    this.auth.forgotPassword(email).subscribe({
      next: () => this.sent.set(email),
      error: (error) => {
        this.pending.set(false);
        this.formError.set(isStarting(error) ? STILL_STARTING : toApiError(error).message);
      },
    });
  }
}
