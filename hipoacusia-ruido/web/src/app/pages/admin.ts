import { HttpClient } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AuditoriaItem, Grupo, Modelo, Organizacion, UsuarioOrg, Validacion } from '../core/models';

@Component({
  selector: 'app-admin',
  imports: [FormsModule, DatePipe, DecimalPipe],
  template: `
    <h1>Administración</h1>
    @if (mensaje()) {
      <p class="notice" role="status">{{ mensaje() }}</p>
    }
    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }

    <section class="card">
      <h2>Organizaciones</h2>
      <p class="muted">El código de invitación lo entrega la organización a sus afiliados; unirse es voluntario.</p>
      <form class="row" (ngSubmit)="crearOrg()">
        <input name="nombre" placeholder="Nombre" required [(ngModel)]="org.nombre" />
        <select name="tipo" [(ngModel)]="org.tipo">
          <option value="sindicato">Sindicato</option>
          <option value="empresa">Empresa</option>
        </select>
        <label class="inline">Tamaño mínimo de grupo
          <input name="k" type="number" min="3" max="50" [(ngModel)]="org.min_group_size" />
        </label>
        <button type="submit">Crear</button>
      </form>
      <table>
        <thead><tr><th>Nombre</th><th>Tipo</th><th>Código de invitación</th><th>Grupo mínimo</th></tr></thead>
        <tbody>
          @for (o of orgs(); track o.id) {
            <tr><td>{{ o.nombre }}</td><td>{{ o.tipo }}</td><td><code>{{ o.codigo_invitacion }}</code></td><td>{{ o.min_group_size }}</td></tr>
          } @empty {
            <tr><td colspan="4" class="muted">Sin organizaciones.</td></tr>
          }
        </tbody>
      </table>
    </section>

    <section class="card">
      <h2>Usuarios del panel de una organización</h2>
      <p class="muted">Se crea con una contraseña temporal que se muestra una sola vez; la persona deberá cambiarla al ingresar.</p>
      <div class="row">
        <label class="inline">Organización
          <select name="uorg" [ngModel]="usuarioOrgId" (ngModelChange)="elegirOrgUsuarios($event)">
            <option [ngValue]="null" disabled>Elegir…</option>
            @for (o of orgs(); track o.id) {
              <option [ngValue]="o.id">{{ o.nombre }}</option>
            }
          </select>
        </label>
        <label class="inline">Correo
          <input name="uemail" type="email" placeholder="persona@organizacion.org" [(ngModel)]="usuarioEmail" />
        </label>
        <button type="button" (click)="crearUsuario()" [disabled]="usuarioOrgId === null || !usuarioEmail">Crear usuario</button>
      </div>
      @if (passwordTemporal(); as t) {
        <p class="notice" role="status">
          Usuario creado: <strong>{{ t.email }}</strong>. Contraseña temporal: <code>{{ t.password }}</code>
          — entrégala por un canal seguro; no se podrá volver a ver.
        </p>
      }
      <table>
        <thead><tr><th>Correo</th><th>Estado</th></tr></thead>
        <tbody>
          @for (u of usuarios(); track u.id) {
            <tr><td>{{ u.email }}</td><td>{{ u.debe_cambiar_password ? 'Debe cambiar la contraseña' : 'Activo' }}</td></tr>
          } @empty {
            <tr><td colspan="2" class="muted">{{ usuarioOrgId === null ? 'Elige una organización.' : 'Sin usuarios.' }}</td></tr>
          }
        </tbody>
      </table>
    </section>

    <section class="card">
      <h2>Grupos de micrófono</h2>
      <form class="row" (ngSubmit)="crearGrupo()">
        <input name="gdesc" placeholder="Descripción (p. ej. micrófono con control automático de volumen)" required [(ngModel)]="grupoDesc" />
        <button type="submit">Crear grupo</button>
      </form>
      <ul>
        @for (g of grupos(); track g.id) {
          <li>#{{ g.id }} · {{ g.descripcion }}</li>
        }
      </ul>
    </section>

    <section class="card">
      <h2>Modelos de teléfono</h2>
      <form class="row" (ngSubmit)="crearModelo()">
        <input name="marca" placeholder="Marca" required [(ngModel)]="modelo.marca" />
        <input name="mod" placeholder="Modelo" required [(ngModel)]="modelo.modelo" />
        <select name="mgrupo" [(ngModel)]="modelo.grupo_id">
          <option [ngValue]="null">Sin grupo (sin calibrar)</option>
          @for (g of grupos(); track g.id) {
            <option [ngValue]="g.id">#{{ g.id }} {{ g.descripcion }}</option>
          }
        </select>
        <button type="submit">Registrar</button>
      </form>
      <table>
        <thead><tr><th>Marca</th><th>Modelo</th><th>Grupo</th></tr></thead>
        <tbody>
          @for (m of modelos(); track m.id) {
            <tr><td>{{ m.marca }}</td><td>{{ m.modelo }}</td><td>{{ m.grupo_id ?? 'sin calibrar' }}</td></tr>
          }
        </tbody>
      </table>
    </section>

    <section class="card">
      <h2>Cargar perfil de calibración</h2>
      <p class="muted">Un perfil nuevo reemplaza al vigente del grupo; el anterior queda en el historial.</p>
      <form class="grid" (ngSubmit)="cargarPerfil()">
        <label>Grupo
          <select name="pgrupo" required [(ngModel)]="perfil.grupo_id">
            <option [ngValue]="null" disabled>Elegir…</option>
            @for (g of grupos(); track g.id) {
              <option [ngValue]="g.id">#{{ g.id }} {{ g.descripcion }}</option>
            }
          </select>
        </label>
        <label>Corrección (dB)<input name="off" type="number" step="0.1" required [(ngModel)]="perfil.offset_db" /></label>
        <label>Incertidumbre ± (dB)<input name="unc" type="number" step="0.1" min="0" required [(ngModel)]="perfil.uncertainty_db" /></label>
        <label>Saturación (dB)<input name="sat" type="number" step="1" required [(ngModel)]="perfil.saturation_db" /></label>
        <label>Error medido (dB)<input name="err" type="number" step="0.1" min="0" [(ngModel)]="perfil.error_medido_db" /></label>
        <button type="submit">Guardar perfil</button>
      </form>
    </section>

    <section class="card">
      <h2>Resultados de validación por modelo</h2>
      <p class="muted">
        Corrección vigente y error medido frente al sonómetro, por modelo de teléfono. La meta del proyecto es un error de
        ±{{ validacion()?.meta_error_db ?? 2 }} dB(A). El error medido es el que se cargó con el perfil de su grupo:
        <strong>si está vacío es porque todavía no hay mediciones con sonómetro; no se estima.</strong>
      </p>
      <div style="overflow-x: auto">
        <table>
          <thead>
            <tr>
              <th scope="col">Marca</th><th scope="col">Modelo</th><th scope="col">Grupo</th>
              <th scope="col">Corrección</th><th scope="col">Incertidumbre</th><th scope="col">Error medido</th>
              <th scope="col">Resultado</th><th scope="col">Perfil</th>
            </tr>
          </thead>
          <tbody>
            @for (v of validacion()?.modelos ?? []; track v.marca + v.modelo) {
              <tr>
                <td>{{ v.marca }}</td>
                <td>{{ v.modelo }}</td>
                <td>{{ v.grupo ?? 'sin grupo' }}</td>
                <td>{{ v.offset_db === null ? '—' : (v.offset_db | number: '1.1-1') + ' dB' }}</td>
                <td>{{ v.uncertainty_db === null ? '—' : '± ' + (v.uncertainty_db | number: '1.1-1') + ' dB' }}</td>
                <td>{{ v.error_medido_db === null ? '—' : (v.error_medido_db | number: '1.1-1') + ' dB' }}</td>
                <td>
                  @if (!v.calibrado) {
                    Sin calibrar
                  } @else if (v.dentro_de_meta === null) {
                    Sin medición todavía
                  } @else if (v.dentro_de_meta) {
                    Dentro de la meta
                  } @else {
                    Fuera de la meta
                  }
                </td>
                <td>
                  {{ v.perfil_id === null ? '—' : '#' + v.perfil_id }}
                  @if (v.fecha) { <span class="muted"> · {{ v.fecha | date: 'dd/MM/yyyy' }}</span> }
                  @if (v.perfiles_anteriores > 0) { <span class="muted"> · {{ v.perfiles_anteriores }} anterior(es)</span> }
                </td>
              </tr>
            } @empty {
              <tr><td colspan="8" class="muted">Todavía no hay modelos registrados.</td></tr>
            }
          </tbody>
        </table>
      </div>
    </section>

    <section class="card">
      <h2>Registro de cambios</h2>
      <table>
        <thead><tr><th>Fecha</th><th>Usuario</th><th>Acción</th><th>Entidad</th></tr></thead>
        <tbody>
          @for (a of auditoria(); track $index) {
            <tr><td>{{ a.fecha | date: 'dd/MM/yyyy HH:mm' }}</td><td>#{{ a.usuario_id }}</td><td>{{ a.accion }}</td><td>{{ a.entidad }} #{{ a.entidad_id }}</td></tr>
          } @empty {
            <tr><td colspan="4" class="muted">Sin cambios registrados.</td></tr>
          }
        </tbody>
      </table>
    </section>
  `,
})
export class Admin implements OnInit {
  private readonly http = inject(HttpClient);

  protected readonly orgs = signal<Organizacion[]>([]);
  protected readonly grupos = signal<Grupo[]>([]);
  protected readonly modelos = signal<Modelo[]>([]);
  protected readonly auditoria = signal<AuditoriaItem[]>([]);
  protected readonly validacion = signal<Validacion | null>(null);
  protected readonly usuarios = signal<UsuarioOrg[]>([]);
  protected readonly passwordTemporal = signal<{ email: string; password: string } | null>(null);
  protected readonly mensaje = signal('');
  protected readonly error = signal('');

  protected org = { nombre: '', tipo: 'sindicato', min_group_size: 5 };
  protected usuarioOrgId: number | null = null;
  protected usuarioEmail = '';
  protected grupoDesc = '';
  protected modelo: { marca: string; modelo: string; grupo_id: number | null } = { marca: '', modelo: '', grupo_id: null };
  protected perfil: { grupo_id: number | null; offset_db: number | null; uncertainty_db: number | null; saturation_db: number | null; error_medido_db: number | null } = {
    grupo_id: null, offset_db: null, uncertainty_db: null, saturation_db: 100, error_medido_db: null,
  };

  ngOnInit(): void {
    this.refrescar();
  }

  private refrescar(): void {
    this.http.get<Organizacion[]>('/api/v1/admin/organizaciones').subscribe((r) => this.orgs.set(r));
    this.http.get<Grupo[]>('/api/v1/admin/grupos').subscribe((r) => this.grupos.set(r));
    this.http.get<Modelo[]>('/api/v1/admin/modelos').subscribe((r) => this.modelos.set(r));
    this.http.get<AuditoriaItem[]>('/api/v1/admin/auditoria').subscribe((r) => this.auditoria.set(r));
    this.http.get<Validacion>('/api/v1/admin/validacion').subscribe((r) => this.validacion.set(r));
  }

  private enviar(url: string, body: object, ok: string, despues?: () => void): void {
    this.mensaje.set('');
    this.error.set('');
    this.http.post(url, body).subscribe({
      next: () => {
        this.mensaje.set(ok);
        despues?.();
        this.refrescar();
      },
      error: (e) => this.error.set(e.status === 409 ? 'Ya existe.' : 'No se pudo guardar. Revisa los datos.'),
    });
  }

  protected elegirOrgUsuarios(id: number | null): void {
    this.usuarioOrgId = id;
    this.passwordTemporal.set(null);
    this.cargarUsuarios();
  }

  private cargarUsuarios(): void {
    if (this.usuarioOrgId === null) return;
    this.http
      .get<UsuarioOrg[]>(`/api/v1/admin/organizaciones/${this.usuarioOrgId}/usuarios`)
      .subscribe((r) => this.usuarios.set(r));
  }

  protected crearUsuario(): void {
    if (this.usuarioOrgId === null) return;
    this.mensaje.set('');
    this.error.set('');
    this.passwordTemporal.set(null);
    this.http
      .post<{ email: string; password_temporal: string }>(`/api/v1/admin/organizaciones/${this.usuarioOrgId}/usuarios`, { email: this.usuarioEmail })
      .subscribe({
        next: (r) => {
          this.passwordTemporal.set({ email: r.email, password: r.password_temporal });
          this.usuarioEmail = '';
          this.cargarUsuarios();
          this.refrescar();
        },
        error: (e) =>
          this.error.set(e.status === 409 ? 'Ese correo ya tiene una cuenta.' : e.status === 422 ? 'El correo no es válido.' : 'No se pudo crear el usuario.'),
      });
  }

  protected crearOrg(): void {
    this.enviar('/api/v1/admin/organizaciones', this.org, 'Organización creada.', () => (this.org.nombre = ''));
  }

  protected crearGrupo(): void {
    this.enviar('/api/v1/admin/grupos', { descripcion: this.grupoDesc }, 'Grupo creado.', () => (this.grupoDesc = ''));
  }

  protected crearModelo(): void {
    this.enviar('/api/v1/admin/modelos', this.modelo, 'Modelo registrado.', () => {
      this.modelo = { marca: '', modelo: '', grupo_id: null };
    });
  }

  protected cargarPerfil(): void {
    this.enviar('/api/v1/admin/perfiles', this.perfil, 'Perfil guardado.');
  }
}
