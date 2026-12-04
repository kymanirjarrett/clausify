import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { THEME_KEY, ThemeService } from './theme.service';

describe('ThemeService', () => {
  beforeEach(() => {
    localStorage.clear();
    document.documentElement.removeAttribute('data-theme');
  });

  afterEach(() => vi.unstubAllGlobals());

  /** Pretends the OS is set to dark or light. */
  const osDark = (dark: boolean) =>
    vi.stubGlobal('matchMedia', (query: string) => ({ matches: dark && query === '(prefers-color-scheme: dark)' }));

  it('follows the OS when nothing is saved', () => {
    osDark(false);
    expect(new ThemeService().dark()).toBe(false);
    osDark(true);
    expect(new ThemeService().dark()).toBe(true);
  });

  it('a saved choice wins over the OS', () => {
    osDark(true);
    localStorage.setItem(THEME_KEY, 'light');
    expect(new ThemeService().dark()).toBe(false);
  });

  it('starts dark when dark was saved', () => {
    localStorage.setItem(THEME_KEY, 'dark');
    expect(new ThemeService().dark()).toBe(true);
  });

  it('toggle applies the theme to the page and remembers it', () => {
    osDark(false);
    const themes = new ThemeService();

    themes.toggle();
    expect(themes.dark()).toBe(true);
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
    expect(localStorage.getItem(THEME_KEY)).toBe('dark');

    themes.toggle();
    expect(themes.dark()).toBe(false);
    expect(document.documentElement.getAttribute('data-theme')).toBe('light');
    expect(localStorage.getItem(THEME_KEY)).toBe('light');
  });
});
