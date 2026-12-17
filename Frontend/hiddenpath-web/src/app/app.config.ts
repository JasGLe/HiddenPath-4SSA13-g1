import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { includeBearerTokenInterceptor } from 'keycloak-angular';
import { provideKeycloakAngular } from '@core/auth/keycloak.config';
import { errorInterceptor } from '@core/http/error.interceptor';
import { provideMenu } from '@core/layout/menu';
import { EXPERIENCE_MENU } from '@ms/experience';
import { USER_REPUTATION_MENU } from '@ms/user-reputation';
import { routes } from './app.routes';

export const appConfig: ApplicationConfig = {
  providers: [
    provideKeycloakAngular(),
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes, withComponentInputBinding()),
    provideHttpClient(withInterceptors([includeBearerTokenInterceptor, errorInterceptor])),
    // One line per microservice that has menu entries:
    provideMenu(USER_REPUTATION_MENU),
    provideMenu(EXPERIENCE_MENU),
  ],
};
