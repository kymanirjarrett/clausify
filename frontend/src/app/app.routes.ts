import { Routes } from '@angular/router';
import { signedInGuard, signedOutGuard } from './core/auth.guards';

export const routes: Routes = [
  { path: '', title: 'Clausify · Contract review for freelancers', data: { description: 'Upload a contract PDF and Clausify scores its risk, flags the clauses that could cost you across eight categories, and suggests fairer wording to send back. Free, and your PDF is never stored.' }, loadComponent: () => import('./features/landing/landing').then((m) => m.Landing) },
  { path: 'login', title: 'Log in · Clausify', data: { description: 'Log in to Clausify to review your contracts, risk scores, and suggested revisions.' }, canActivate: [signedOutGuard], loadComponent: () => import('./features/auth/login').then((m) => m.Login) },
  { path: 'forgot-password', title: 'Reset your password · Clausify', data: { description: 'Get a link to reset your Clausify password.' }, canActivate: [signedOutGuard], loadComponent: () => import('./features/auth/forgot-password').then((m) => m.ForgotPassword) },
  // No guard: the emailed link must work even in a browser that is still signed in.
  { path: 'reset-password', title: 'Set a new password · Clausify', loadComponent: () => import('./features/auth/reset-password').then((m) => m.ResetPassword) },
  { path: 'signup', title: 'Create an account · Clausify', data: { description: 'Create a free Clausify account and get an AI risk review of your next contract in minutes.' }, canActivate: [signedOutGuard], loadComponent: () => import('./features/auth/signup').then((m) => m.Signup) },
  {
    path: 'app',
    canActivate: [signedInGuard],
    loadComponent: () => import('./features/shell/shell').then((m) => m.Shell),
    children: [
      { path: '', title: 'Contracts · Clausify', loadComponent: () => import('./features/dashboard/dashboard').then((m) => m.Dashboard) },
      { path: 'contracts/:id/compare/:otherId', title: 'Compare versions · Clausify', loadComponent: () => import('./features/compare/compare').then((m) => m.ComparePage) },
      { path: 'contracts/:id', title: 'Contract · Clausify', loadComponent: () => import('./features/contract/contract-detail').then((m) => m.ContractDetailPage) },
      { path: 'library', title: 'Clause library · Clausify', loadComponent: () => import('./features/library/library').then((m) => m.Library) },
      { path: 'account', title: 'Account · Clausify', loadComponent: () => import('./features/account/account').then((m) => m.Account) },
    ],
  },
  { path: '**', redirectTo: '' },
];
