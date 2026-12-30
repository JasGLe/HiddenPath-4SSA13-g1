
import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { PreloadAllModules, provideRouter, withComponentInputBinding, withPreloading } from '@angular/router';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { includeBearerTokenInterceptor } from 'keycloak-angular';
import { provideKeycloakAngular } from '@core/auth/keycloak.config';
import { errorInterceptor } from '@core/http/error.interceptor';
import { pausedRetryInterceptor } from '@core/http/outage';
import { provideMenu } from '@core/layout/menu';
import { EXPERIENCE_MENU } from '@ms/experience';
import { USER_REPUTATION_MENU } from '@ms/user-reputation';
import { GUIDE_MENU } from '@ms/guide';
import { routes } from './app.routes';

export const appConfig: ApplicationConfig = {
  providers: [
    provideKeycloakAngular(),
    provideBrowserGlobalErrorListeners(),
    // pages are downloaded in the background after the first one, so opening them is instant
    provideRouter(routes, withComponentInputBinding(), withPreloading(PreloadAllModules)),
    provideHttpClient(withInterceptors([includeBearerTokenInterceptor, errorInterceptor, pausedRetryInterceptor])),
    // One line per microservice that has menu entries:
    provideMenu(USER_REPUTATION_MENU),
    provideMenu(EXPERIENCE_MENU),
    provideMenu(GUIDE_MENU),
  ],
};
