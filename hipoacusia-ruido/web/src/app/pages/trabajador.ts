import { HttpClient } from '@angular/common/http';
import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { DetalleTrabajador } from '../core/models';
import { RiesgoBadge } from './riesgo-badge';

/** Detalle de un trabajador que aceptó compartir sus datos: su riesgo y sus jornadas. */
@Component({
  selector: 'app-trabajador',
  imports: [RouterLink, DatePipe, DecimalPipe, RiesgoBadge],
  template: `
    <p class="sin-imprimir"><a routerLink="/trabajadores">← Volver a la lista</a></p>

    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }

    @if (data(); as d) {
      <h1>{{ d.trabajador.nombre }}</h1>
      <p class="muted">{{ d.organizacion }} · {{ d.trabajador.puesto }} · turno {{ d.trabajador.turno }}</p>

      <section class="card resumen">
        <div><span class="muted">Riesgo</span><br /><app-riesgo-badge [nivel]="d.riesgo" /></div>
        <div>
          <span class="muted">Dosis típica</span><br />
          <strong>{{ d.dosis_mediana === null ? '—' : (d.dosis_mediana | number: '1.0-0') + ' %' }}</strong>
        </div>
        <div>
          <span class="muted">Rango típico</span><br />
          <strong>{{ d.dosis_baja === null ? '—' : (d.dosis_baja | number: '1.0-0') + '–' + (d.dosis_alta | number: '1.0-0') + ' %' }}</strong>
        </div>
        <div><span class="muted">Jornadas sobre el límite</span><br /><strong>{{ d.jornadas_sobre_limite }}</strong></div>
        <div><span class="muted">Alertas del 50 %</span><br /><strong>{{ d.alertas_50 }}</strong></div>
        <div><span class="muted">Alertas del 100 %</span><br /><strong>{{ d.alertas_100 }}</strong></div>
      </section>

      <h2>Jornadas</h2>
      <div class="card tabla">
        <table>
          <caption class="sr-only">Jornadas del trabajador, de la más reciente a la más antigua</caption>
          <thead>
            <tr>
              <th scope="col">Fecha</th><th scope="col">Duración</th><th scope="col">LAeq</th>
              <th scope="col">Dosis</th><th scope="col">Rango</th><th scope="col">Alertas</th><th scope="col">Datos</th>
            </tr>
          </thead>
          <tbody>
            @for (j of d.jornadas; track j.inicio) {
              <tr>
                <td>{{ j.inicio | date: 'dd/MM/yyyy HH:mm' }}</td>
                <td>{{ horas(j.inicio, j.fin) }}</td>
                <td>{{ j.laeq_db === null ? '—' : (j.laeq_db | number: '1.1-1') + ' dB(A)' }}</td>
                <td><strong>{{ j.dosis | number: '1.0-0' }} %</strong></td>
                <td>{{ j.dosis_baja | number: '1.0-0' }}–{{ j.dosis_alta | number: '1.0-0' }} %</td>
                <td>
                  @for (a of j.alertas; track a.umbral) {
                    <span class="alerta">{{ a.umbral }} % a las {{ a.hora | date: 'HH:mm' }}</span>
                  } @empty { <span class="muted">—</span> }
                </td>
                <td>
                  @if (j.estado === 'insufficient_data') { Datos insuficientes (no cuenta) }
                  @else { Suficientes }
                  @if (j.sin_calibrar) { · sin calibrar }
                  @if (j.segundos_en_bolsillo > 0) { · {{ minutos(j.segundos_en_bolsillo) }} min en bolsillo }
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>
      <p class="muted">
        «Alertas»: los avisos del 50 % y del 100 % de la dosis diaria que la app le dio en el celular durante esa
        jornada. «Sin calibrar»: el modelo de teléfono todavía no tiene perfil y la cifra es aproximada. Los minutos en bolsillo
        indican que el nivel real pudo ser mayor.
      </p>
      <button type="button" class="sin-imprimir secundario" (click)="imprimir()">Imprimir / guardar como PDF</button>
    }
  `,
  styles: `
    .resumen { display: grid; grid-template-columns: repeat(auto-fit, minmax(10rem, 1fr)); gap: 1rem; }
    .resumen strong { font-size: 1.4rem; }
    .alerta { display: block; white-space: nowrap; }
    .tabla { overflow-x: auto; }
    .sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
  `,
})
export class Trabajador implements OnInit {
  private readonly http = inject(HttpClient);

  // Parámetros de la ruta (/trabajadores/:org/:id): se reciben como entradas del componente.
  readonly org = input.required<string>();
  readonly id = input.required<string>();

  protected readonly data = signal<DetalleTrabajador | null>(null);
  protected readonly error = signal('');

  ngOnInit(): void {
    this.http.get<DetalleTrabajador>(`/api/v1/organizaciones/${this.org()}/trabajadores/${this.id()}`).subscribe({
      next: (r) => this.data.set(r),
      error: () => this.error.set('Este trabajador no está disponible: no compartió sus datos, ya no los comparte, o no existe.'),
    });
  }

  protected horas(inicio: string, fin: string): string {
    const min = Math.round((new Date(fin).getTime() - new Date(inicio).getTime()) / 60000);
    return `${Math.floor(min / 60)} h ${String(min % 60).padStart(2, '0')} min`;
  }

  protected minutos(segundos: number): number {
    return Math.round(segundos / 60);
  }

  protected imprimir(): void {
    window.print();
  }
}
