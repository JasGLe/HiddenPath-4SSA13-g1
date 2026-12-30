import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { AuthService } from '@core/auth/auth.service';

export { WelcomePage } from './landing/landing';

const centered = `:host { display: flex; justify-content: center; padding: 64px 16px; }
  mat-card { max-width: 480px; width: 100%; padding: 16px; text-align: center; }
  .actions { display: flex; gap: 12px; justify-content: center; flex-wrap: wrap; }`;

@Component({
  selector: 'app-front-home',
  imports: [MatCardModule],
  template: `<div class="page"><h1>Welcome {{ auth.displayName() }}</h1>
    <p class="muted">Pick a section in the menu.</p></div>`,
})
export class FrontHomePage { protected readonly auth = inject(AuthService); }

@Component({
  selector: 'app-forbidden',
  imports: [MatButtonModule, MatCardModule, RouterLink],
  template: `<mat-card><h1>Access denied</h1><p>Your account does not have the role needed for this page.</p>
    <a mat-flat-button routerLink="/">Home</a></mat-card>`,
  styles: centered,
})
export class ForbiddenPage {}

@Component({
  selector: 'app-not-found',
  imports: [MatButtonModule, MatCardModule, RouterLink],
  template: `<mat-card><h1>Page not found</h1><a mat-flat-button routerLink="/">Home</a></mat-card>`,
  styles: centered,
})
export class NotFoundPage {}
