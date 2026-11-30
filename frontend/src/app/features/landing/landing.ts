import {
  ChangeDetectionStrategy, Component, DestroyRef, ElementRef, afterNextRender, inject, signal, viewChild,
} from '@angular/core';
import { ViewportScroller } from '@angular/common';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { Icon } from '../../shared/icon';
import { Wordmark } from '../../shared/wordmark';

interface Category {
  name: string;
  checks: string;
}

@Component({
  selector: 'cl-landing',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, Icon, Wordmark],
  templateUrl: './landing.html',
  // Layout and look, then the scroll choreography of the sample cards.
  styleUrls: ['./landing.css', './landing-motion.css'],
})
export class Landing {
  protected readonly auth = inject(AuthService);

  private readonly plate = viewChild.required<ElementRef<HTMLElement>>('plate');
  private readonly marker = viewChild.required<ElementRef<HTMLElement>>('marker');
  private readonly callout = viewChild.required<ElementRef<HTMLElement>>('callout');
  private readonly quote = viewChild.required<ElementRef<HTMLElement>>('quote');

  /** The leader line from the flagged phrase to its revision, measured from the live layout. */
  protected readonly leader = signal<{ d: string; length: number } | null>(null);
  /** Risk categories the hero headline rolls through ("Understand the fine print on ___."). */
  protected readonly words = ['liability', 'payment terms', 'IP rights', 'non-competes', 'termination'];
  /** The slot ends on a copy of the first word, so the last roll moves forward instead of rewinding. */
  protected readonly slotWords = [...this.words, this.words[0]];
  protected readonly facts = [
    { value: '8', label: 'risk categories' },
    { value: '104', label: 'standard clauses' },
    { value: '0', label: 'PDFs stored' },
    { value: 'Free', label: 'to use' },
    { value: '0–100', label: 'risk score' },
    { value: '1', label: 'suggested revision per finding' },
    { value: '10 MB', label: 'PDF limit' },
    { value: 'PDF', label: 'report download' },
  ];
  /** True once the content sheet slides under the nav, which then switches to its light tone. */
  protected readonly navLight = signal(false);
  protected readonly wordIndex = signal(0);
  protected readonly linked = signal(false);
  /** The facts marquee can be paused from the keyboard or by touch, not only by hovering (WCAG 2.2.2). */
  protected readonly marqueePaused = signal(false);

  protected readonly categories: Category[] = [
    { name: 'Payment terms', checks: 'When and how you are paid, late fees, and how invoices may be disputed.' },
    { name: 'Liability', checks: 'Whether there is a ceiling on what you could owe, and which damages count.' },
    { name: 'Indemnification', checks: 'Whose losses you agree to cover, and whether fault matters.' },
    { name: 'IP rights', checks: 'What you transfer to the client, and what you keep, including prior work.' },
    { name: 'Termination', checks: 'How either party can end the work, and what you are paid when it ends.' },
    { name: 'Non-compete', checks: 'Limits on future work: what they cover, where, and for how long.' },
    { name: 'Confidentiality', checks: 'What you must keep private, for how long, and the usual exceptions.' },
    { name: 'Jurisdiction', checks: 'Which law governs the contract and where disputes are heard.' },
  ];

  constructor() {
    const host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
    // Every listener, observer, timer, and frame below is released here, registered before anything can run.
    const cleanups: (() => void)[] = [];
    inject(DestroyRef).onDestroy(() => cleanups.forEach(release => release()));
    // Section links land below the fixed nav. The scroller is app-wide, so the offset is reset on leaving.
    const scroller = inject(ViewportScroller);
    scroller.setOffset([0, 96]);
    cleanups.push(() => scroller.setOffset([0, 0]));

    afterNextRender(() => {
      // People who ask for reduced motion get the finished page: no roll, no marquee, no card animations.
      if (!matchMedia('(prefers-reduced-motion: reduce)').matches) {
        host.classList.add('motion');
        // One pass through the words, ending on the first again: no endless motion beside the copy.
        const timer = setInterval(() => {
          this.wordIndex.update(i => i + 1);
          if (this.wordIndex() === this.words.length) clearInterval(timer);
        }, 2600);
        cleanups.push(() => clearInterval(timer));

        // Each sample card plays once, when part of it is on screen.
        const frames = new Set<number>();
        cleanups.push(() => frames.forEach(cancelAnimationFrame));
        const cards = new IntersectionObserver((entries) => {
          for (const entry of entries.filter(e => e.isIntersecting)) {
            const card = entry.target as HTMLElement;
            card.classList.add('play');
            card.querySelectorAll<HTMLElement>('[data-count]').forEach(el => countUp(el, frames));
            cards.unobserve(card);
          }
        }, { threshold: 0.15 });
        host.querySelectorAll('.mock').forEach(card => cards.observe(card));
        cleanups.push(() => cards.disconnect());
      }

      // The nav turns light once the sheet's top edge (marked by a 1px sentinel) passes under it.
      const sentinel = host.querySelector('.sheet-sentinel');
      if (sentinel) {
        const tone = new IntersectionObserver(([entry]) => this.navLight.set(entry.boundingClientRect.top <= 72),
            { threshold: [0, 1], rootMargin: '-72px 0px 0px 0px' });
        tone.observe(sentinel);
        cleanups.push(() => tone.disconnect());
      }

      const measure = () => this.measureLeader();
      measure();
      const observer = new ResizeObserver(measure);
      observer.observe(this.plate().nativeElement);
      observer.observe(this.quote().nativeElement);
      cleanups.push(() => observer.disconnect());
    });
  }

  private measureLeader(): void {
    const plate = this.plate().nativeElement.getBoundingClientRect();
    const from = this.marker().nativeElement.getBoundingClientRect();
    const to = this.callout().nativeElement.getBoundingClientRect();
    const text = this.quote().nativeElement.getBoundingClientRect();
    const x1 = from.left + from.width / 2 - plate.left;
    const y1 = from.top + from.height / 2 - plate.top;
    const y2 = to.top - plate.top;
    let d: string;
    if (from.bottom >= text.bottom - 4) {
      // The flag ends the clause: drop straight down, then a 45-degree jog onto the callout.
      const x2 = Math.max(to.left - plate.left + 28, 0);
      const jog = Math.min(Math.abs(x2 - x1), Math.max(y2 - y1 - 18, 0));
      d = `M ${x1} ${y1} V ${y2 - jog} L ${x1 + Math.sign(x2 - x1) * jog} ${y2}`;
    } else {
      // Text continues below the flag: run along the line gap to the margin, down the margin,
      // then onto the callout's corner, so the leader never crosses a word.
      const margin = text.right - plate.left + (plate.right - text.right) / 2;
      const corner = to.right - plate.left - 18;
      d = `M ${x1} ${y1} H ${margin} V ${y2 - (margin - corner)} L ${corner} ${y2}`;
    }
    this.leader.set({ d, length: pathLength(d) });
  }
}

/** Length of an M/H/V/L polyline. */
export function pathLength(d: string): number {
  const tokens = d.trim().split(/\s+/);
  let x = 0, y = 0, length = 0;
  for (let i = 0; i < tokens.length;) {
    const op = tokens[i++];
    let nx = x, ny = y;
    if (op === 'M' || op === 'L') { nx = +tokens[i++]; ny = +tokens[i++]; }
    else if (op === 'H') { nx = +tokens[i++]; }
    else if (op === 'V') { ny = +tokens[i++]; }
    if (op !== 'M') length += Math.hypot(nx - x, ny - y);
    x = nx; y = ny;
  }
  return Math.max(length, 1);
}

/** Counts an element's number from data-from (default 0) up or down to data-count, after data-delay ms. */
function countUp(el: HTMLElement, frames: Set<number>): void {
  const to = Number(el.dataset['count']);
  const from = Number(el.dataset['from'] ?? 0);
  const delay = Number(el.dataset['delay'] ?? 0);
  const duration = 1100;
  el.textContent = String(from);
  const start = performance.now() + delay;
  const step = (now: number) => {
    const t = Math.min(Math.max((now - start) / duration, 0), 1);
    const eased = 1 - Math.pow(2, -10 * t); // ease-out-expo
    el.textContent = String(Math.round(from + (to - from) * (t === 1 ? 1 : eased)));
    if (t < 1) schedule();
  };
  const schedule = () => {
    const id = requestAnimationFrame((now) => {
      frames.delete(id);
      step(now);
    });
    frames.add(id);
  };
  schedule();
}
