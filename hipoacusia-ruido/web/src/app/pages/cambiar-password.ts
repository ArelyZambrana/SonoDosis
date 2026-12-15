import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../core/auth.service';

@Component({
  selector: 'app-cambiar-password',
  imports: [FormsModule],
  template: `
    <section class="card narrow">
      <h1>Cambiar contraseña</h1>
      @if (auth.mustChangePassword()) {
        <p class="notice">Ingresaste con una contraseña temporal. Elige una nueva para continuar.</p>
      }
      <form (ngSubmit)="guardar()" #f="ngForm">
        <label>Contraseña actual
          <input name="actual" type="password" autocomplete="current-password" required [(ngModel)]="actual" />
        </label>
        <label>Contraseña nueva (mínimo 10 caracteres)
          <input name="nueva" type="password" autocomplete="new-password" required minlength="10" [(ngModel)]="nueva" />
        </label>
        <label>Repite la contraseña nueva
          <input name="repetir" type="password" autocomplete="new-password" required [(ngModel)]="repetir" />
        </label>
        @if (error()) {
          <p class="error" role="alert">{{ error() }}</p>
        }
        <button type="submit" [disabled]="f.invalid || cargando()">Guardar</button>
      </form>
    </section>
  `,
})
export class CambiarPassword {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected actual = '';
  protected nueva = '';
  protected repetir = '';
  protected readonly error = signal('');
  protected readonly cargando = signal(false);

  protected guardar(): void {
    if (this.nueva !== this.repetir) {
      this.error.set('Las contraseñas nuevas no coinciden.');
      return;
    }
    this.error.set('');
    this.cargando.set(true);
    this.auth.changePassword(this.actual, this.nueva).subscribe({
      next: () => this.router.navigate([this.auth.isAdmin() ? '/admin' : '/reporte']),
      error: (e) => {
        this.cargando.set(false);
        this.error.set(
          e.status === 403 ? 'La contraseña actual es incorrecta.' : e.status === 422 ? 'La contraseña nueva debe ser distinta de la actual y tener al menos 10 caracteres.' : 'No se pudo cambiar la contraseña.',
        );
      },
    });
  }
}
