import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { describe, expect, it, beforeEach } from 'vitest';
import { AuthService } from './auth.service';

describe('AuthService', () => {
  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  });

  it('guarda la sesión al ingresar y la borra al salir', () => {
    const auth = TestBed.inject(AuthService);
    const http = TestBed.inject(HttpTestingController);
    expect(auth.isLoggedIn()).toBe(false);

    auth.login('a@b.c', 'x').subscribe();
    http.expectOne('/api/v1/auth/login').flush({ access_token: 't', rol: 'admin', organizacion_id: null });
    expect(auth.isLoggedIn()).toBe(true);
    expect(auth.isAdmin()).toBe(true);
    expect(auth.token()).toBe('t');

    auth.logout();
    expect(auth.token()).toBeNull();
    expect(sessionStorage.getItem('session')).toBeNull();
  });

  it('marca que debe cambiar la contraseña y lo limpia al cambiarla', () => {
    const auth = TestBed.inject(AuthService);
    const http = TestBed.inject(HttpTestingController);

    auth.login('a@b.c', 'temporal').subscribe();
    http.expectOne('/api/v1/auth/login').flush({ access_token: 't', rol: 'organizacion', organizacion_id: 3, debe_cambiar_password: true });
    expect(auth.mustChangePassword()).toBe(true);

    auth.changePassword('temporal', 'nueva-clave-larga').subscribe();
    http.expectOne('/api/v1/auth/cambiar-password').flush(null, { status: 204, statusText: 'No Content' });
    expect(auth.mustChangePassword()).toBe(false);
    expect(auth.session()?.organizacionId).toBe(3);
  });
});
