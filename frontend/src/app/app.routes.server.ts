import { RenderMode, ServerRoute } from '@angular/ssr';

/**
 * Public pages are rendered to HTML at build time, so search engines and AI crawlers that never run JavaScript still
 * read their content. Everything else (the signed-in app, the reset link) renders in the browser as before.
 */
export const serverRoutes: ServerRoute[] = [
  { path: '', renderMode: RenderMode.Prerender },
  { path: 'login', renderMode: RenderMode.Prerender },
  { path: 'signup', renderMode: RenderMode.Prerender },
  { path: 'forgot-password', renderMode: RenderMode.Prerender },
  { path: '**', renderMode: RenderMode.Client },
];
