import { provideZonelessChangeDetection, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../../core/auth.service';
import { Landing, pathLength } from './landing';

const STEP = 2600;

/** Records each observer so a test can report elements as visible. */
class FakeObserver {
  static instances: FakeObserver[] = [];
  readonly targets: Element[] = [];
  disconnected = false;
  constructor(readonly callback: (entries: Partial<IntersectionObserverEntry>[]) => void) {
    FakeObserver.instances.push(this);
  }
  observe(target: Element) { this.targets.push(target); }
  unobserve() {}
  disconnect() { this.disconnected = true; }
  /** The observer watching elements that match the selector. */
  static watching(selector: string): FakeObserver {
    return FakeObserver.instances.find(o => o.targets.some(t => t.matches(selector)))!;
  }
}

async function render(options: { reducedMotion?: boolean; signedIn?: boolean } = {}) {
  vi.stubGlobal('matchMedia', (query: string) => ({ matches: !!options.reducedMotion, media: query }));
  vi.stubGlobal('ResizeObserver', class { observe() {} disconnect() {} });
  vi.stubGlobal('IntersectionObserver', FakeObserver);
  // jsdom does not run animation frames; run each one on the next task instead.
  vi.stubGlobal('requestAnimationFrame', (callback: FrameRequestCallback) =>
    setTimeout(() => callback(performance.now()), 0) as unknown as number);
  vi.stubGlobal('cancelAnimationFrame', (id: number) => clearTimeout(id));
  FakeObserver.instances = [];
  TestBed.resetTestingModule();
  TestBed.configureTestingModule({
    imports: [Landing],
    providers: [
      provideZonelessChangeDetection(),
      provideRouter([]),
      { provide: AuthService, useValue: { isSignedIn: signal(!!options.signedIn) } },
    ],
  });
  const fixture = TestBed.createComponent(Landing);
  await fixture.whenStable();
  return fixture;
}

/** The word the slot shows. */
function activeWord(el: HTMLElement): string | undefined {
  const track = el.querySelector<HTMLElement>('.slot-track')!;
  // Words are stacked in reverse (the track rolls down), so step i shows the child n - i from the top.
  const step = Number(track.style.getPropertyValue('--i') || 0);
  const last = Number(track.style.getPropertyValue('--n') || 0);
  return track.children[last - step]?.textContent?.trim();
}

describe('Landing', () => {
  beforeEach(() => vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] }));
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('rotates the headline word', async () => {
    const fixture = await render();
    expect(activeWord(fixture.nativeElement)).toBe('liability.');
    vi.advanceTimersByTime(STEP);
    await fixture.whenStable();
    expect(activeWord(fixture.nativeElement)).toBe('payment terms.');
  });

  it('keeps rolling past the last word back into the second', async () => {
    const fixture = await render();
    vi.advanceTimersByTime(STEP * 5);
    await fixture.whenStable();
    expect(activeWord(fixture.nativeElement)).toBe('liability.');

    vi.advanceTimersByTime(STEP);
    await new Promise(resolve => setTimeout(resolve, 100)); // the two frames of the unseen jump back
    await fixture.whenStable();
    expect(activeWord(fixture.nativeElement)).toBe('payment terms.');
    expect(vi.getTimerCount()).toBeGreaterThan(0);
  });

  it('keeps the word still under reduced motion', async () => {
    const fixture = await render({ reducedMotion: true });
    expect(vi.getTimerCount()).toBe(0);
    vi.advanceTimersByTime(STEP * 3);
    await fixture.whenStable();
    expect(activeWord(fixture.nativeElement)).toBe('liability.');
  });

  it('clears the timer when the page is left mid-pass', async () => {
    const fixture = await render();
    vi.advanceTimersByTime(STEP);
    const running = vi.getTimerCount();
    fixture.destroy();
    // Only the rotation interval belongs to the page; the test environment may hold others.
    expect(vi.getTimerCount()).toBe(running - 1);
  });

  it('offers log in and sign up to visitors', async () => {
    const nav = (await render()).nativeElement.querySelector('header') as HTMLElement;
    expect(nav.textContent).toContain('Log in');
    expect(nav.textContent).toContain('Create an account');
    expect(nav.textContent).not.toContain('My contracts');
  });

  it('links signed-in users to their contracts', async () => {
    const nav = (await render({ signedIn: true })).nativeElement.querySelector('header') as HTMLElement;
    expect(nav.querySelector('a[href="/app"]')?.textContent).toContain('My contracts');
    expect(nav.textContent).not.toContain('Log in');
  });
});

describe('Landing scroll effects', () => {
  beforeEach(() => vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] }));
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('plays a sample card each time it scrolls into view', async () => {
    const fixture = await render();
    const cards = FakeObserver.watching('.mock');
    const card = cards.targets.find(t => t.matches('.mock'))!;
    expect(card.classList.contains('play')).toBe(false);

    cards.callback([{ isIntersecting: true, intersectionRatio: 0.05, target: card }]);
    expect(card.classList.contains('play')).toBe(false);
    cards.callback([{ isIntersecting: true, intersectionRatio: 0.2, target: card }]);
    expect(card.classList.contains('play')).toBe(true);
    cards.callback([{ isIntersecting: false, intersectionRatio: 0, target: card }]);
    expect(card.classList.contains('play')).toBe(false);
    cards.callback([{ isIntersecting: true, intersectionRatio: 0.2, target: card }]);
    expect(card.classList.contains('play')).toBe(true);
    fixture.destroy();
  });

  it('turns the nav light once the sheet slides under it', async () => {
    const fixture = await render();
    const tone = FakeObserver.watching('.sheet-sentinel');

    tone.callback([{ boundingClientRect: { top: 0 } as DOMRectReadOnly }]);
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('header').classList.contains('nav-light')).toBe(true);

    tone.callback([{ boundingClientRect: { top: 600 } as DOMRectReadOnly }]);
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('header').classList.contains('nav-light')).toBe(false);
  });

  it('disconnects every observer when the page is left', async () => {
    const fixture = await render();
    fixture.destroy();
    expect(FakeObserver.instances.length).toBeGreaterThan(0);
    expect(FakeObserver.instances.every(o => o.disconnected)).toBe(true);
  });
});

describe('pathLength', () => {
  it.each([
    ['M 0 0 H 3 V 4', 7],
    ['M 0 0 L 3 4', 5],
    ['M 1 1', 1],
  ])('measures %s as %d', (d, expected) => {
    expect(pathLength(d)).toBe(expected);
  });
});
