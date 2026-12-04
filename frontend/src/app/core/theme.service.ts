import { Injectable, signal } from '@angular/core';

/** Where the choice is saved. The script in index.html reads the same key to apply it before the first paint. */
export const THEME_KEY = 'clausify-theme';

/**
 * Dark mode (#167) for the signed-in pages. Until the user flips the switch, it starts from their OS setting;
 * after that, their choice is remembered in this browser and wins.
 * Only used by the Account page, which renders in the browser, so localStorage and document are always available.
 */
@Injectable({ providedIn: 'root' })
export class ThemeService {
  /** Whether dark mode is on: the saved choice, or the OS setting if there is none. */
  readonly dark = signal(startsDark());

  /** Flips the theme, applies it at once, and saves it for next time. */
  toggle(): void {
    const theme = this.dark() ? 'light' : 'dark';
    this.dark.set(theme === 'dark');
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem(THEME_KEY, theme);
  }
}

/** The saved choice if there is one, otherwise whether the OS is set to dark. */
function startsDark(): boolean {
  const saved = localStorage.getItem(THEME_KEY);
  if (saved) return saved === 'dark';
  return window.matchMedia?.('(prefers-color-scheme: dark)').matches ?? false;
}
