import { Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatToolbarModule } from '@angular/material/toolbar';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './core/auth.service';

@Component({
  selector: 'app-root',
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    MatToolbarModule,
    MatButtonModule,
    MatIconModule,
  ],
  template: `
    @if (auth.isAuthenticated()) {
      <mat-toolbar class="toolbar">
        <a routerLink="/flags" class="brand">
          <mat-icon>flag</mat-icon>
          <span>Feature Flags</span>
        </a>
        <nav>
          <a mat-button routerLink="/flags" routerLinkActive="active">Flags</a>
          <a mat-button routerLink="/playground" routerLinkActive="active">Playground</a>
          <a mat-button routerLink="/audit" routerLinkActive="active">Audit log</a>
          <a mat-button routerLink="/environments" routerLinkActive="active">Environments</a>
        </nav>
        <span class="spacer"></span>
        <span class="user">
          <mat-icon>person</mat-icon>
          {{ auth.username() }}
          <small>{{ auth.isAdmin() ? 'admin' : 'viewer' }}</small>
        </span>
        <button mat-icon-button (click)="auth.logout()" aria-label="Sign out" title="Sign out">
          <mat-icon>logout</mat-icon>
        </button>
      </mat-toolbar>
    }
    <main>
      <router-outlet />
    </main>
  `,
  styles: `
    .toolbar {
      gap: 8px;
      background: var(--mat-sys-surface-container);
      border-bottom: 1px solid var(--mat-sys-outline-variant);
    }
    .brand {
      display: flex;
      align-items: center;
      gap: 8px;
      color: inherit;
      text-decoration: none;
      margin-right: 16px;
      font-weight: 500;
    }
    .active {
      background: var(--mat-sys-secondary-container);
    }
    .spacer {
      flex: 1;
    }
    .user {
      display: flex;
      align-items: center;
      gap: 6px;
      font: var(--mat-sys-body-medium);
    }
    .user small {
      color: var(--mat-sys-on-surface-variant);
    }
    main {
      max-width: 1200px;
      margin: 0 auto;
      padding: 24px;
    }
    @media (max-width: 800px) {
      nav,
      .user {
        display: none;
      }
    }
  `,
})
export class App {
  protected readonly auth = inject(AuthService);
}
