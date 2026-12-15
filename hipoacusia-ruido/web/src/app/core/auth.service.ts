import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { tap } from 'rxjs';

export type Rol = 'admin' | 'organizacion';

export interface Session {
  token: string;
  rol: Rol;
  organizacionId: number | null;
  debeCambiar: boolean;
}

interface LoginResponse {
  access_token: string;
  rol: Rol;
  organizacion_id: number | null;
  debe_cambiar_password: boolean;
}

const KEY = 'session';

function load(): Session | null {
  try {
    const raw = sessionStorage.getItem(KEY);
    return raw ? (JSON.parse(raw) as Session) : null;
  } catch {
    return null; // almacenamiento no disponible: la sesión vive solo en memoria
  }
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly _session = signal<Session | null>(load());

  readonly session = this._session.asReadonly();
  readonly isLoggedIn = computed(() => this._session() !== null);
  readonly isAdmin = computed(() => this._session()?.rol === 'admin');
  readonly mustChangePassword = computed(() => this._session()?.debeCambiar === true);

  login(email: string, password: string) {
    return this.http.post<LoginResponse>('/api/v1/auth/login', { email, password }).pipe(
      tap((r) => {
        const s: Session = { token: r.access_token, rol: r.rol, organizacionId: r.organizacion_id, debeCambiar: r.debe_cambiar_password };
        this.store(s);
      }),
    );
  }

  changePassword(actual: string, nueva: string) {
    return this.http.post<void>('/api/v1/auth/cambiar-password', { actual, nueva }).pipe(
      tap(() => {
        const s = this._session();
        if (s) this.store({ ...s, debeCambiar: false });
      }),
    );
  }

  private store(s: Session): void {
    this._session.set(s);
    try {
      sessionStorage.setItem(KEY, JSON.stringify(s));
    } catch {
      /* sin almacenamiento */
    }
  }

  logout(): void {
    this._session.set(null);
    try {
      sessionStorage.removeItem(KEY);
    } catch {
      /* sin almacenamiento */
    }
  }

  token(): string | null {
    return this._session()?.token ?? null;
  }
}
