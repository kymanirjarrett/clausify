import { DOCUMENT } from '@angular/common';
import { Component, provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Meta } from '@angular/platform-browser';
import { Router, provideRouter } from '@angular/router';
import { describe, expect, it } from 'vitest';
import { SITE_URL, Seo } from './seo';

@Component({ template: '' })
class Blank {}

async function navigate(url: string) {
  TestBed.resetTestingModule();
  TestBed.configureTestingModule({
    providers: [
      provideZonelessChangeDetection(),
      provideRouter([
        { path: '', component: Blank, title: 'Home', data: { description: 'Home page.' } },
        { path: 'login', component: Blank, title: 'Log in' },
      ]),
    ],
  });
  TestBed.inject(Seo).start();
  await TestBed.inject(Router).navigateByUrl(url);
  return { meta: TestBed.inject(Meta), document: TestBed.inject(DOCUMENT) };
}

describe('Seo', () => {
  it('sets the route description, canonical link, and Open Graph tags', async () => {
    const { meta, document } = await navigate('/');
    expect(meta.getTag('name="description"')?.content).toBe('Home page.');
    expect(meta.getTag('property="og:description"')?.content).toBe('Home page.');
    expect(meta.getTag('property="og:url"')?.content).toBe(`${SITE_URL}/`);
    expect(document.head.querySelector('link[rel="canonical"]')?.getAttribute('href')).toBe(`${SITE_URL}/`);
  });

  it('uses the page path without query or fragment, and a default description', async () => {
    const { meta, document } = await navigate('/login?returnUrl=%2Fapp#x');
    expect(document.head.querySelector('link[rel="canonical"]')?.getAttribute('href')).toBe(`${SITE_URL}/login`);
    expect(meta.getTag('name="description"')?.content).toContain('Upload a contract PDF');
  });
});
