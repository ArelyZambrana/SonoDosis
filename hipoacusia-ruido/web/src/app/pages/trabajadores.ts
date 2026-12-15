import { HttpClient } from '@angular/common/http';
import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { descargar } from '../core/download';
import { ListaTrabajadores, Organizacion, Riesgo } from '../core/models';
import { OrgSeleccion } from '../core/org-seleccion';
import { CodigoInvitacion } from './codigo-invitacion';
import { RiesgoBadge } from './riesgo-badge';

@Component({
  selector: 'app-trabajadores',
  imports: [FormsModule, RouterLink, DatePipe, DecimalPipe, RiesgoBadge, CodigoInvitacion],
  template: `
    <h1>Riesgo por trabajador</h1>

    <section class="card filters sin-imprimir">
      @if (auth.isAdmin()) {
        <label>Organización
          <select name="org" [ngModel]="orgId" (ngModelChange)="elegirOrg($event)">
            <option [ngValue]="null" disabled>Elegir…</option>
            @for (o of orgs(); track o.id) {
              <option [ngValue]="o.id">{{ o.nombre }}{{ o.es_demo ? ' (PRUEBA)' : '' }}</option>
            }
          </select>
        </label>
      }
      <label>Desde <input type="date" name="desde" [(ngModel)]="desde" /></label>
      <label>Hasta <input type="date" name="hasta" [(ngModel)]="hasta" /></label>
      <button type="button" (click)="cargar()" [disabled]="orgId === null || cargando()">Actualizar</button>
    </section>

    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }

    @if (data(); as d) {
      <p class="muted">{{ d.organizacion }} · Criterio: NTS-002/17</p>
      <app-codigo-invitacion [codigo]="d.codigo_invitacion" />

      @if (d.lista_oculta) {
        <div class="card" role="status">
          <h2>Lista de trabajadores no disponible todavía</h2>
          <p>{{ d.motivo_lista_oculta }}</p>
          <p class="muted">
            Es una protección de privacidad: con menos de {{ d.min_group_size }} personas visibles, alguien podría
            quedar identificado. Mientras tanto puedes ver las
            <a routerLink="/reporte">estadísticas de grupo</a>, que incluyen a todos sin mostrar nombres.
          </p>
        </div>
      } @else {
      <section class="card filters sin-imprimir">
        <label>Puesto
          <select name="puesto" [(ngModel)]="fPuesto">
            <option value="">Todos</option>
            @for (p of puestos(); track p) { <option [value]="p">{{ p }}</option> }
          </select>
        </label>
        <label>Turno
          <select name="turno" [(ngModel)]="fTurno">
            <option value="">Todos</option>
            @for (t of turnos(); track t) { <option [value]="t">{{ t }}</option> }
          </select>
        </label>
        <label>Riesgo
          <select name="riesgo" [(ngModel)]="fRiesgo">
            <option value="">Todos</option>
            <option value="alto">Alto</option>
            <option value="medio">Medio</option>
            <option value="bajo">Bajo</option>
            <option value="sin_datos">Sin datos suficientes</option>
          </select>
        </label>
        <button type="button" (click)="bajar()">Descargar CSV</button>
        <button type="button" class="secundario" (click)="imprimir()">Imprimir / guardar como PDF</button>
      </section>

      <p class="muted">
        Se muestran solo los trabajadores que aceptaron compartir su nombre y sus jornadas con la organización
        ({{ d.trabajadores.length }}).
        @if ((d.no_comparten ?? 0) > 0) {
          Otros {{ d.no_comparten }} no lo aceptaron: cuentan en las
          <a routerLink="/reporte">estadísticas de grupo</a> pero no aparecen aquí.
        }
      </p>

      <div class="card tabla">
        <table>
          <caption class="sr-only">Riesgo de exposición al ruido por trabajador</caption>
          <thead>
            <tr>
              <th scope="col">Trabajador</th><th scope="col">Puesto</th><th scope="col">Turno</th>
              <th scope="col">Riesgo</th><th scope="col">Dosis típica</th><th scope="col">Rango típico</th>
              <th scope="col">Jornadas</th><th scope="col">Sobre el límite</th>
              <th scope="col">Alertas 50 %</th><th scope="col">Alertas 100 %</th><th scope="col">Última</th>
            </tr>
          </thead>
          <tbody>
            @for (t of filas(); track t.id) {
              <tr>
                <th scope="row"><a [routerLink]="['/trabajadores', orgId, t.id]">{{ t.nombre }}</a></th>
                <td>{{ t.puesto }}</td>
                <td>{{ t.turno }}</td>
                <td><app-riesgo-badge [nivel]="t.riesgo" /></td>
                <td>{{ t.dosis_mediana === null ? '—' : (t.dosis_mediana | number: '1.0-0') + ' %' }}</td>
                <td>{{ t.dosis_baja === null ? '—' : (t.dosis_baja | number: '1.0-0') + '–' + (t.dosis_alta | number: '1.0-0') + ' %' }}</td>
                <td>{{ t.n_jornadas }}@if (t.n_insuficientes > 0) { <span class="muted"> (+{{ t.n_insuficientes }} insuf.)</span> }</td>
                <td>{{ t.jornadas_sobre_limite }}</td>
                <td>{{ t.alertas_50 }}</td>
                <td>{{ t.alertas_100 }}</td>
                <td>{{ t.ultima_jornada ? (t.ultima_jornada | date: 'dd/MM/yyyy') : '—' }}</td>
              </tr>
            } @empty {
              <tr><td colspan="11" class="muted">No hay trabajadores que coincidan con el filtro.</td></tr>
            }
          </tbody>
        </table>
      </div>
      <p class="muted">
        Alertas 50 % y 100 %: en cuántas jornadas la persona llegó a la mitad o al total de su dosis diaria.
      </p>

      <details class="card">
        <summary>¿Cómo se calcula el riesgo?</summary>
        <p>Alto: aun en el cálculo más favorable, la jornada típica llega al 100 % de la dosis diaria.</p>
        <p>Medio: llega al 50 %, o al 100 % en el cálculo más desfavorable. Bajo: menos que eso.</p>
      </details>
      }
    }
  `,
  styles: `
    .tabla { overflow-x: auto; }
    .sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
    th[scope='row'] { font-weight: 600; color: var(--text); }
  `,
})
export class Trabajadores implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly seleccion = inject(OrgSeleccion);
  protected readonly auth = inject(AuthService);

  protected readonly orgs = signal<Organizacion[]>([]);
  protected readonly data = signal<ListaTrabajadores | null>(null);
  protected readonly error = signal('');
  protected readonly cargando = signal(false);

  protected readonly fPuestoSig = signal('');
  protected readonly fTurnoSig = signal('');
  protected readonly fRiesgoSig = signal<'' | Riesgo>('');

  protected readonly puestos = computed(() => [...new Set((this.data()?.trabajadores ?? []).map((t) => t.puesto))].sort());
  protected readonly turnos = computed(() => [...new Set((this.data()?.trabajadores ?? []).map((t) => t.turno))].sort());
  protected readonly filas = computed(() =>
    (this.data()?.trabajadores ?? []).filter(
      (t) =>
        (!this.fPuestoSig() || t.puesto === this.fPuestoSig()) &&
        (!this.fTurnoSig() || t.turno === this.fTurnoSig()) &&
        (!this.fRiesgoSig() || t.riesgo === this.fRiesgoSig()),
    ),
  );

  protected orgId: number | null = this.auth.session()?.organizacionId ?? this.seleccion.id();
  protected desde = '';
  protected hasta = '';

  // ngModel con signals: se guardan en el signal al cambiar.
  protected get fPuesto() { return this.fPuestoSig(); }
  protected set fPuesto(v: string) { this.fPuestoSig.set(v); }
  protected get fTurno() { return this.fTurnoSig(); }
  protected set fTurno(v: string) { this.fTurnoSig.set(v); }
  protected get fRiesgo() { return this.fRiesgoSig(); }
  protected set fRiesgo(v: '' | Riesgo) { this.fRiesgoSig.set(v); }

  ngOnInit(): void {
    if (this.auth.isAdmin()) {
      this.http.get<Organizacion[]>('/api/v1/admin/organizaciones').subscribe((o) => this.orgs.set(o));
    }
    if (this.orgId !== null) this.cargar();
  }

  protected elegirOrg(id: number | null): void {
    this.orgId = id;
    this.seleccion.id.set(id);
    this.data.set(null);
    this.cargar();
  }

  private params(): Record<string, string> {
    const params: Record<string, string> = {};
    if (this.desde) params['desde'] = this.desde;
    if (this.hasta) params['hasta'] = this.hasta;
    return params;
  }

  protected cargar(): void {
    if (this.orgId === null) return;
    this.error.set('');
    this.cargando.set(true);
    this.http.get<ListaTrabajadores>(`/api/v1/organizaciones/${this.orgId}/trabajadores`, { params: this.params() }).subscribe({
      next: (r) => {
        this.data.set(r);
        this.cargando.set(false);
      },
      error: () => {
        this.cargando.set(false);
        this.error.set('No se pudo cargar la lista de trabajadores.');
      },
    });
  }

  protected bajar(): void {
    if (this.orgId === null) return;
    descargar(
      this.http,
      `/api/v1/organizaciones/${this.orgId}/reporte.csv`,
      { ...this.params(), tipo: 'trabajadores' },
      'reporte_trabajadores.csv',
      () => this.error.set('No se pudo descargar el archivo.'),
    );
  }

  protected imprimir(): void {
    window.print();
  }
}
