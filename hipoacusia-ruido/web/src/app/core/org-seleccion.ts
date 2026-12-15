import { Injectable, signal } from '@angular/core';

/** Organización elegida por el administrador; se recuerda al pasar de una pantalla a otra. */
@Injectable({ providedIn: 'root' })
export class OrgSeleccion {
  readonly id = signal<number | null>(null);
}
