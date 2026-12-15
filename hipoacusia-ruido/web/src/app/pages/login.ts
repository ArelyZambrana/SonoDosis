import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../core/auth.service';

@Component({
  selector: 'app-login',
  imports: [FormsModule],
  template: `
    <section class="card narrow">
      <div class="marca">
        <img src="logo.svg" alt="" width="72" height="72" />
        <div>
          <p class="nombre">SonoDosis</p>
          <p class="muted">Dosis de ruido en el trabajo, estimada con el celular.</p>
        </div>
      </div>
      <h1>Ingresar</h1>
      <p class="muted">Panel para sindicatos, empresas y administradores.</p>
      <form (ngSubmit)="entrar()" #f="ngForm">
        <label>Correo
          <input name="email" type="email" autocomplete="username" required [(ngModel)]="email" />
        </label>
        <label>Contraseña
          <input name="password" type="password" autocomplete="current-password" required [(ngModel)]="password" />
        </label>
        @if (error()) {
          <p class="error" role="alert">{{ error() }}</p>
        }
        <button type="submit" [disabled]="f.invalid || cargando()">{{ cargando() ? 'Ingresando…' : 'Ingresar' }}</button>
      </form>
    </section>
  `,
  styles: `
    .marca { display: flex; align-items: center; gap: 1rem; margin-bottom: 1.25rem; }
    .marca img { border-radius: 1rem; }
    .marca p { margin: 0; }
    .nombre { font-size: 1.6rem; font-weight: 700; color: var(--accent); }
  `,
})
export class Login {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  // Los accesos directos del escritorio abren /login?correo=... para dejar el correo ya escrito.
  protected email = inject(ActivatedRoute).snapshot.queryParamMap.get('correo') ?? '';
  protected password = '';
  protected readonly error = signal('');
  protected readonly cargando = signal(false);

  protected entrar(): void {
    this.error.set('');
    this.cargando.set(true);
    this.auth.login(this.email, this.password).subscribe({
      next: (s) => this.router.navigate([s.debe_cambiar_password ? '/cambiar-password' : s.rol === 'admin' ? '/admin' : '/reporte']),
      error: (e) => {
        this.cargando.set(false);
        this.error.set(e.status === 401 ? 'Correo o contraseña incorrectos.' : 'No se pudo conectar con el servidor.');
      },
    });
  }
}
