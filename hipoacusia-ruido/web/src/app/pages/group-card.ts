import { Component, computed, input } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { GroupResult } from '../core/models';

export const MOTIVOS: Record<string, string> = {
  grupo_demasiado_pequeno: 'Hay muy pocos trabajadores para publicar el grupo sin poder identificar a alguien.',
  sin_jornadas_con_datos_suficientes: 'Ninguna jornada tiene datos suficientes para una estimación confiable.',
};

/** Porcentaje de `parte` sobre `total`, 0 si no hay total. */
export function pct(parte: number, total: number): number {
  return total > 0 ? (parte / total) * 100 : 0;
}

@Component({
  selector: 'app-group-card',
  imports: [DecimalPipe],
  template: `
    <article class="card">
      <h3>{{ titulo() }}</h3>
      @if (grupo().publicado) {
        @let g = publicado()!;
        <dl class="stats">
          <div><dt>Trabajadores</dt><dd>{{ g.n_workers }}</dd></div>
          <div><dt>Jornadas con datos suficientes</dt><dd>{{ g.n_shifts_determined }}</dd></div>
          <div><dt>Dosis mediana</dt><dd>{{ g.median_dose_pct | number: '1.0-0' }} %</dd></div>
          <div><dt>Jornadas ≥ 50 % de la dosis</dt><dd>{{ g.shifts_over_half }}</dd></div>
        </dl>

        <div class="bar" role="img" [attr.aria-label]="resumen()">
          <span class="seg over" [style.width.%]="anchos().over"></span>
          <span class="seg maybe" [style.width.%]="anchos().maybe"></span>
          <span class="seg under" [style.width.%]="anchos().under"></span>
        </div>
        <ul class="legend">
          <li><i class="dot over"></i>Supera el límite: {{ g.shifts_over_limit }}</li>
          <li><i class="dot maybe"></i>Posible, el rango de error lo incluye: {{ g.shifts_possibly_over }}</li>
          <li><i class="dot under"></i>Dentro del límite: {{ g.shifts_under_limit }}</li>
        </ul>
        @if (g.n_shifts_insufficient > 0) {
          <p class="muted">{{ g.n_shifts_insufficient }} jornada(s) con datos insuficientes no se incluyen en estas cifras.</p>
        }
      } @else {
        <p class="suppressed">
          No se muestra este grupo. {{ motivo() }}
        </p>
      }
    </article>
  `,
  styles: `
    .stats { display: grid; grid-template-columns: repeat(auto-fit, minmax(10rem, 1fr)); gap: .75rem; margin: 0 0 1rem; }
    dt { color: var(--muted); font-size: .85rem; }
    dd { margin: 0; font-size: 1.6rem; font-weight: 600; }
    .bar { display: flex; height: .9rem; border-radius: .45rem; overflow: hidden; background: var(--line); }
    .seg.over, .dot.over { background: var(--bad); }
    .seg.maybe, .dot.maybe { background: var(--warn); }
    .seg.under, .dot.under { background: var(--ok); }
    .legend { list-style: none; padding: 0; margin: .75rem 0 0; display: grid; gap: .25rem; font-size: .9rem; }
    .dot { display: inline-block; width: .7rem; height: .7rem; border-radius: 50%; margin-right: .5rem; }
    .suppressed { color: var(--muted); margin: 0; }
  `,
})
export class GroupCard {
  readonly titulo = input.required<string>();
  readonly grupo = input.required<GroupResult>();

  protected readonly publicado = computed(() => {
    const g = this.grupo();
    return g.publicado ? g : null;
  });

  protected readonly anchos = computed(() => {
    const g = this.publicado();
    if (!g) return { over: 0, maybe: 0, under: 0 };
    const n = g.n_shifts_determined;
    return {
      over: pct(g.shifts_over_limit, n),
      maybe: pct(g.shifts_possibly_over, n),
      under: pct(g.shifts_under_limit, n),
    };
  });

  protected readonly resumen = computed(() => {
    const g = this.publicado();
    return g
      ? `${g.shifts_over_limit} jornadas superan el límite, ${g.shifts_possibly_over} posiblemente, ${g.shifts_under_limit} dentro del límite`
      : '';
  });

  protected readonly motivo = computed(() => {
    const g = this.grupo();
    return g.publicado ? '' : (MOTIVOS[g.motivo] ?? g.motivo);
  });
}
