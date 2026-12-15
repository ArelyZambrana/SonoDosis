import { Component, input, signal } from '@angular/core';

/** Cuadro con el código de invitación de la organización, para que el responsable se lo pase a sus trabajadores. */
@Component({
  selector: 'app-codigo-invitacion',
  template: `
    @if (codigo()) {
      <section class="codigo card" aria-label="Código de invitación">
        <div>
          <span class="muted">Código de invitación para tus trabajadores</span><br />
          <strong class="valor">{{ codigo() }}</strong>
        </div>
        <button type="button" class="secundario sin-imprimir" (click)="copiar()">{{ copiado() ? 'Copiado' : 'Copiar' }}</button>
        <p class="muted">
          Pásalo a quienes quieras invitar: lo escriben en el campo «Código de invitación» al registrarse en la app.
          Unirse es voluntario.
        </p>
      </section>
    }
  `,
  styles: `
    .codigo { display: flex; flex-wrap: wrap; align-items: center; gap: 1rem; border: 2px solid var(--accent, #7a8b74); }
    .valor { font-size: 1.8rem; letter-spacing: .08em; font-family: ui-monospace, Consolas, monospace; user-select: all; }
    .codigo p { flex-basis: 100%; margin: 0; }
  `,
})
export class CodigoInvitacion {
  readonly codigo = input<string | null>(null);
  protected readonly copiado = signal(false);

  protected copiar(): void {
    const c = this.codigo();
    if (!c) return;
    navigator.clipboard?.writeText(c).then(() => {
      this.copiado.set(true);
      setTimeout(() => this.copiado.set(false), 2000);
    });
  }
}
