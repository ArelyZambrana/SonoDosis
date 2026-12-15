import { HttpClient } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { descargar } from '../core/download';
import { Organizacion, Reporte as ReporteData } from '../core/models';
import { OrgSeleccion } from '../core/org-seleccion';
import { CodigoInvitacion } from './codigo-invitacion';
import { GroupCard } from './group-card';

@Component({
  selector: 'app-reporte',
  imports: [FormsModule, RouterLink, GroupCard, CodigoInvitacion],
  template: `
    <h1>Exposición al ruido del grupo</h1>

    <section class="card filters">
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
      <p class="muted">{{ d.organizacion }} · Criterio: {{ d.criterio }}</p>
      <app-codigo-invitacion [codigo]="d.codigo_invitacion" />

      <div class="actions sin-imprimir">
        <button type="button" (click)="bajar('grupos')">Descargar CSV (grupos)</button>
        <button type="button" (click)="bajar('trabajadores')">Descargar CSV (trabajadores)</button>
        <button type="button" class="secundario" (click)="imprimir()">Imprimir / guardar como PDF</button>
        <a routerLink="/trabajadores" class="ir">Ver riesgo por trabajador →</a>
      </div>

      <p class="muted">
        {{ d.trabajadores_registrados }} trabajador(es) registrado(s).
        @if (d.trabajadores_que_comparten !== null) {
          {{ d.trabajadores_que_comparten }} aceptó/aceptaron compartir su nombre y sus jornadas con la organización.
        } @else {
          La lista por trabajador se muestra cuando suficientes personas aceptan compartir su nombre.
        }
        Las cifras de grupo incluyen a todos.
      </p>

      <app-group-card titulo="Todos los trabajadores" [grupo]="d.general" />

      <h2>Por puesto</h2>
      @for (o of puestos(); track o[0]) {
        <app-group-card [titulo]="o[0]" [grupo]="o[1]" />
      } @empty {
        <p class="muted">No hay desglose por puesto: los grupos son demasiado pequeños para publicarse por separado sin identificar a alguien.</p>
      }

      <h2>Por turno</h2>
      @for (o of turnos(); track o[0]) {
        <app-group-card [titulo]="o[0]" [grupo]="o[1]" />
      } @empty {
        <p class="muted">No hay desglose por turno: los grupos son demasiado pequeños para publicarse por separado sin identificar a alguien.</p>
      }
    }
  `,
  styles: `
    .actions { display: flex; gap: .75rem; flex-wrap: wrap; align-items: center; margin: 1rem 0; }
    .ir { margin-left: auto; }
  `,
})
export class Reporte implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly seleccion = inject(OrgSeleccion);
  protected readonly auth = inject(AuthService);

  protected readonly orgs = signal<Organizacion[]>([]);
  protected readonly data = signal<ReporteData | null>(null);
  protected readonly error = signal('');
  protected readonly cargando = signal(false);
  protected readonly puestos = computed(() => Object.entries(this.data()?.por_ocupacion ?? {}));
  protected readonly turnos = computed(() => Object.entries(this.data()?.por_turno ?? {}));

  protected orgId: number | null = this.auth.session()?.organizacionId ?? this.seleccion.id();
  protected desde = '';
  protected hasta = '';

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
    this.http.get<ReporteData>(`/api/v1/organizaciones/${this.orgId}/reporte`, { params: this.params() }).subscribe({
      next: (r) => {
        this.data.set(r);
        this.cargando.set(false);
      },
      error: () => {
        this.cargando.set(false);
        this.error.set('No se pudo cargar el reporte.');
      },
    });
  }

  protected bajar(tipo: 'grupos' | 'trabajadores'): void {
    if (this.orgId === null) return;
    descargar(
      this.http,
      `/api/v1/organizaciones/${this.orgId}/reporte.csv`,
      { ...this.params(), tipo },
      `reporte_${tipo}.csv`,
      () => this.error.set('No se pudo descargar el archivo.'),
    );
  }

  protected imprimir(): void {
    window.print();
  }
}
