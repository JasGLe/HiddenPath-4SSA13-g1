import { InjectionToken, makeEnvironmentProviders } from '@angular/core';

/** One entry of a shell's side menu. Each microservice registers its own entries. */
export interface MenuItem {
  area: 'front' | 'admin';
  label: string;
  icon: string;            // Material icon name
  link: string;            // absolute router link
  roles?: string[];        // any of these realm roles; empty = everyone in the area
  hideForRoles?: string[]; // hidden when the user has any of these roles (e.g. "Become a guide" for guides)
  group?: string;          // section title in the menu, usually the microservice name
  order?: number;
}

export const MENU_ITEMS = new InjectionToken<MenuItem[][]>('MENU_ITEMS');

/** Used in app.config.ts: provideMenu(USER_REPUTATION_MENU) */
export function provideMenu(items: MenuItem[]) {
  return makeEnvironmentProviders([{ provide: MENU_ITEMS, useValue: items, multi: true }]);
}
