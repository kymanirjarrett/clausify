import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Location } from '@angular/common';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { toApiError } from '../../core/problem';
import { STILL_STARTING, isStarting } from '../../core/server-status';
import { Icon } from '../../shared/icon';
import { AuthFrame } from './auth-frame';
import { FieldError } from './field-error';
import { PASSWORD_PATTERN } from './signup';

/** Sets a new password from the emailed link (#147). On success the API ends every session and login opens. */
@Component({
  selector: 'cl-reset-password',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, RouterLink, AuthFrame, FieldError, Icon],
  template: `
    <cl-auth-frame heading="Set a new password">
      @if (!token) {
        <p role="alert" class="mt-5 rounded-[3px] border border-fail bg-fail-wash px-3.5 py-3 text-sm text-fail">
          This reset link is incomplete. Open the link from your email again, or request a new one.
        </p>
      } @else {
        @if (formError()) {
          <p role="alert" class="mt-5 flex items-start gap-2 rounded-[3px] border border-fail bg-fail-wash px-3.5 py-3 text-sm text-fail">
            <cl-icon name="alert" [size]="18" />{{ formError() }}
          </p>
        }
        <form class="mt-6 space-y-5" [formGroup]="form" (ngSubmit)="submit()" novalidate>
          <div>
            <label for="password" class="text-sm font-medium">New password</label>
            <div class="relative mt-1.5">
              <input id="password" [type]="showPassword() ? 'text' : 'password'" class="field-input pr-12" formControlName="password"
                     autocomplete="new-password" aria-describedby="password-rule" [attr.aria-invalid]="!!passwordError()" />
              <button type="button" class="btn btn-quiet absolute right-1 top-1/2 -translate-y-1/2 px-2"
                      (click)="showPassword.set(!showPassword())"
                      [attr.aria-label]="showPassword() ? 'Hide password' : 'Show password'" [attr.aria-pressed]="showPassword()">
                <cl-icon [name]="showPassword() ? 'eyeOff' : 'eye'" [size]="18" />
              </button>
            </div>
            @if (passwordError(); as message) {
              <cl-field-error id="password-rule" [message]="message" />
            } @else {
              <p id="password-rule" class="mt-1.5 text-sm text-ink-3">At least 8 characters, with a letter and a number.</p>
            }
          </div>
          <button type="submit" class="btn btn-primary w-full" [disabled]="pending()">
            {{ pending() ? 'Saving…' : 'Save new password' }}
          </button>
        </form>
        <p class="mt-4 text-sm leading-relaxed text-ink-3">Saving signs you out on every device.</p>
      }
      <p class="mt-7 border-t border-rule pt-5 text-sm text-ink-2">
        Link not working? <a routerLink="/forgot-password" class="font-medium text-blue-ink underline">Request a new one</a>
      </p>
    </cl-auth-frame>
  `,
})
export class ResetPassword {
  private readonly auth = inject(AuthService);
  /**
   * The emailed link carries the token in the fragment (#token=...), which browsers never send to a server, so it
   * stays out of request logs. It is read once, then removed from the address bar so it is not kept in history.
   */
  protected readonly token = new URLSearchParams(inject(ActivatedRoute).snapshot.fragment ?? '').get('token');
  protected readonly form = inject(NonNullableFormBuilder).group({
    password: ['', [Validators.required, Validators.pattern(PASSWORD_PATTERN)]],
  });
  protected readonly submitted = signal(false);
  protected readonly pending = signal(false);
  protected readonly showPassword = signal(false);
  protected readonly formError = signal<string | null>(null);

  constructor() {
    if (this.token) {
      inject(Location).replaceState('/reset-password');
    }
  }

  protected passwordError(): string | null {
    const control = this.form.controls.password;
    if (!this.submitted() || control.valid) return null;
    return control.hasError('required') ? 'Enter a new password.' : 'At least 8 characters, with a letter and a number.';
  }

  protected submit(): void {
    this.submitted.set(true);
    this.formError.set(null);
    if (this.form.invalid || !this.token) {
      document.getElementById('password')?.focus();
      return;
    }
    this.pending.set(true);
    this.auth.resetPassword(this.token, this.form.getRawValue().password).subscribe({
      error: (error) => {
        this.pending.set(false);
        this.formError.set(isStarting(error) ? STILL_STARTING : toApiError(error).message);
      },
    });
  }
}
