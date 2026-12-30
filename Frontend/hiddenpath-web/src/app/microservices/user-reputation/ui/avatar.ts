import { Component, computed, input, linkedSignal } from '@angular/core';

const GRADIENTS = [
  ['#2f6bff', '#7a4cf0'], ['#12a150', '#0ea5a4'], ['#e08a00', '#ea5a0c'],
  ['#e02d55', '#a43be8'], ['#0ea5e9', '#2f6bff'], ['#7a4cf0', '#e02d55'],
];

/** Round avatar: the picture when there is one, otherwise initials on a colour picked from the name. */
@Component({
  selector: 'app-avatar',
  template: `
    @if (src() && !broken()) { <img [src]="src()" alt="" (error)="broken.set(true)" [style.width.px]="size()" [style.height.px]="size()"> }
    @else {
      <span class="initials" [style.width.px]="size()" [style.height.px]="size()" [style.font-size.px]="size() * 0.38"
            [style.background]="bg()">{{ initials() }}</span>
    }
  `,
  host: { '[class.ring]': 'ring()' },
  styles: `
    :host { display: inline-flex; border-radius: 50%; flex-shrink: 0; }
    :host(.ring) { padding: 3px; background: linear-gradient(135deg, #2f6bff, #7a4cf0 55%, #ff9a3d); }
    :host(.ring) img, :host(.ring) .initials { border: 3px solid #fff; box-sizing: border-box; }
    img { border-radius: 50%; object-fit: cover; display: block; }
    .initials { border-radius: 50%; display: grid; place-items: center; color: #fff; font-weight: 600; letter-spacing: .02em; }
  `,
})
export class Avatar {
  readonly name = input('');
  readonly src = input<string | null | undefined>(null);
  readonly size = input(40);
  readonly ring = input(false);
  /** The picture did not load: the initials are shown instead. */
  readonly broken = linkedSignal({ source: this.src, computation: () => false });
  protected readonly initials = computed(() =>
    this.name().split(/\s+/).filter(Boolean).slice(0, 2).map((w) => w.charAt(0).toUpperCase()).join('') || '?');
  protected readonly bg = computed(() => {
    let h = 0;
    for (const c of this.name()) h = (h * 31 + c.charCodeAt(0)) >>> 0;
    const [a, b] = GRADIENTS[h % GRADIENTS.length];
    return `linear-gradient(135deg, ${a}, ${b})`;
  });
}
