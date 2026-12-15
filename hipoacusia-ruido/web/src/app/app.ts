import { Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './core/auth.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <header class="bar">
      <span class="brand"><img src="logo.svg" alt="" width="32" height="32" /><strong>SonoDosis</strong></span>
      @if (auth.isLoggedIn()) {
        @if (!auth.mustChangePassword()) {
        <nav>
          <a routerLink="/reporte" routerLinkActive="on">Reporte del grupo</a>
          <a routerLink="/trabajadores" routerLinkActive="on">Trabajadores</a>
          @if (auth.isAdmin()) {
            <a routerLink="/admin" routerLinkActive="on">Administración</a>
          }
        </nav>
        }
        <button type="button" class="link" (click)="salir()">Salir</button>
      }
    </header>
    <main><router-outlet /></main>
  `,
  styles: `
    .bar { display: flex; align-items: center; gap: 1.5rem; padding: .6rem 1.5rem; border-bottom: 3px solid var(--marca); background: var(--panel); }
    .brand { display: flex; align-items: center; gap: .5rem; font-size: 1.15rem; color: var(--accent); }
    .brand img { border-radius: .45rem; }
    nav { display: flex; gap: 1rem; flex: 1; }
    nav a { color: var(--muted); text-decoration: none; padding: .25rem 0; border-bottom: 2px solid transparent; }
    nav a.on { color: var(--text); border-color: var(--accent); }
    main { max-width: 64rem; margin: 0 auto; padding: 1.5rem; }
  `,
})
export class App {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected salir(): void {
    this.auth.logout();
    this.router.navigate(['/login']);
  }
}
