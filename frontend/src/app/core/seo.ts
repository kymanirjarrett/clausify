import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';
import { Meta, Title } from '@angular/platform-browser';
import { ActivatedRoute, NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';

export const SITE_URL = 'https://clausifysolutions.vercel.app';
const DEFAULT_DESCRIPTION =
  'Upload a contract PDF and see which clauses put you at risk, with corrected wording to negotiate with. Your file is never stored.';

/**
 * Keeps each page's description, canonical link, and Open Graph and Twitter tags in step with the route. Public pages
 * are prerendered, so these tags are in the HTML that search engines and AI crawlers read without running JavaScript.
 */
@Injectable({ providedIn: 'root' })
export class Seo {
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly meta = inject(Meta);
  private readonly title = inject(Title);
  private readonly document = inject(DOCUMENT);

  start(): void {
    this.router.events.pipe(filter((e) => e instanceof NavigationEnd)).subscribe(() => this.apply());
  }

  private apply(): void {
    let leaf = this.route.snapshot;
    while (leaf.firstChild) leaf = leaf.firstChild;
    const description: string = leaf.data['description'] ?? DEFAULT_DESCRIPTION;
    const path = this.router.url.split(/[?#]/)[0];
    const url = SITE_URL + (path === '/' ? '/' : path.replace(/\/$/, ''));
    const title = this.title.getTitle();

    this.meta.updateTag({ name: 'description', content: description });
    this.meta.updateTag({ property: 'og:title', content: title });
    this.meta.updateTag({ property: 'og:description', content: description });
    this.meta.updateTag({ property: 'og:url', content: url });
    this.meta.updateTag({ name: 'twitter:title', content: title });
    this.meta.updateTag({ name: 'twitter:description', content: description });

    let canonical = this.document.head.querySelector<HTMLLinkElement>('link[rel="canonical"]');
    if (!canonical) {
      canonical = this.document.createElement('link');
      canonical.rel = 'canonical';
      this.document.head.appendChild(canonical);
    }
    canonical.href = url;
  }
}
