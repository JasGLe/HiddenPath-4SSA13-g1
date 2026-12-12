import { Component, ChangeDetectionStrategy } from '@angular/core';
import { LandingHeader } from './landing-header';
import { Hero } from './hero';
import { Features } from './features';
import { HowItWorks } from './how-it-works';
import { Actors } from './actors';
import { CtaBand } from './cta-band';
import { LandingFooter } from './landing-footer';

@Component({
  selector: 'app-welcome',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [LandingHeader, Hero, Features, HowItWorks, Actors, CtaBand, LandingFooter],
  template: `
    <app-landing-header />
    <main>
      <app-hero />
      <app-features />
      <app-how-it-works />
      <app-actors />
      <app-cta-band />
    </main>
    <app-landing-footer />
  `,
  styles: `
    :host { display: block; overflow-x: hidden; }
    main { scroll-behavior: smooth; }
  `,
})
export class WelcomePage {}
