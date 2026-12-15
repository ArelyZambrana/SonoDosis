import { Component, computed, input } from '@angular/core';
import { Riesgo } from '../core/models';

export const ETIQUETAS_RIESGO: Record<Riesgo, string> = {
  alto: 'Alto',
  medio: 'Medio',
  bajo: 'Bajo',
  sin_datos: 'Sin datos suficientes',
};

/** El riesgo se dice con palabra y color: el color solo no alcanza (daltonismo, impresión en blanco y negro). */
@Component({
  selector: 'app-riesgo-badge',
  template: `<span class="badge" [class]="nivel()">{{ etiqueta() }}</span>`,
  styles: `
    .badge { display: inline-block; padding: .1rem .55rem; border-radius: 1rem; font-size: .85rem; font-weight: 600; border: 1px solid currentColor; white-space: nowrap; }
    .alto { color: var(--bad); background: color-mix(in srgb, var(--bad) 14%, transparent); }
    .medio { color: var(--warn); background: color-mix(in srgb, var(--warn) 18%, transparent); }
    .bajo { color: var(--ok); background: color-mix(in srgb, var(--ok) 14%, transparent); }
    .sin_datos { color: var(--muted); }
  `,
})
export class RiesgoBadge {
  readonly nivel = input.required<Riesgo>();
  protected readonly etiqueta = computed(() => ETIQUETAS_RIESGO[this.nivel()]);
}
