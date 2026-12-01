import { Clipboard } from '@angular/cdk/clipboard';
import { Component, inject, OnInit, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ApiService, errorMessage } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Environment } from '../../core/models';

@Component({
  selector: 'app-environments',
  imports: [MatCardModule, MatButtonModule, MatIconModule],
  template: `
    <header class="page-header">
      <div>
        <h1>Environments</h1>
        <p class="subtitle">
          Each environment has its own SDK key. Applications send it in the
          <code>X-API-Key</code> header.
        </p>
      </div>
    </header>

    <div class="grid">
      @for (env of environments(); track env.key) {
        <mat-card appearance="outlined">
          <mat-card-header>
            <mat-card-title>{{ env.name }}</mat-card-title>
            <mat-card-subtitle
              ><code>{{ env.key }}</code></mat-card-subtitle
            >
          </mat-card-header>
          <mat-card-content>
            <p class="label">SDK key</p>
            <code class="key">{{ env.apiKey }}</code>
          </mat-card-content>
          @if (auth.isAdmin()) {
            <mat-card-actions>
              <button mat-button (click)="copy(env.apiKey)">
                <mat-icon>content_copy</mat-icon> Copy
              </button>
              <button mat-button (click)="rotate(env)">
                <mat-icon>autorenew</mat-icon> Rotate
              </button>
            </mat-card-actions>
          }
        </mat-card>
      }
    </div>

    @if (environments().length) {
      <h2>Try it</h2>
      <pre class="snippet">{{ example() }}</pre>
    }
  `,
  styles: `
    .grid {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
      gap: 16px;
    }
    .label {
      margin: 12px 0 4px;
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-label-medium);
    }
    .key {
      word-break: break-all;
    }
    .snippet {
      background: var(--mat-sys-surface-container);
      padding: 16px;
      border-radius: 8px;
      overflow: auto;
    }
  `,
})
export class EnvironmentsPage implements OnInit {
  private readonly api = inject(ApiService);
  private readonly clipboard = inject(Clipboard);
  private readonly snackBar = inject(MatSnackBar);
  protected readonly auth = inject(AuthService);

  protected readonly environments = signal<Environment[]>([]);

  ngOnInit(): void {
    this.api.listEnvironments().subscribe((environments) => this.environments.set(environments));
  }

  example(): string {
    const env = this.environments().find((e) => e.key === 'development') ?? this.environments()[0];
    const key = this.auth.isAdmin() ? env.apiKey : '<sdk-key>';
    return [
      `curl -X POST ${location.origin}/api/v1/evaluate \\`,
      `  -H 'X-API-Key: ${key}' \\`,
      `  -H 'Content-Type: application/json' \\`,
      `  -d '{"targetingKey": "user-42", "attributes": {"country": "BR"}}'`,
    ].join('\n');
  }

  copy(apiKey: string): void {
    this.clipboard.copy(apiKey);
    this.snackBar.open('SDK key copied', undefined, { duration: 2000 });
  }

  rotate(env: Environment): void {
    const ok = confirm(
      `Rotate the ${env.name} SDK key? Applications using the current key will stop working.`,
    );
    if (!ok) {
      return;
    }
    this.api.rotateKey(env.key).subscribe({
      next: (updated) => {
        this.environments.update((list) => list.map((e) => (e.key === updated.key ? updated : e)));
        this.snackBar.open(`${env.name} key rotated`, undefined, { duration: 2500 });
      },
      error: (err: unknown) => this.snackBar.open(errorMessage(err), 'Dismiss'),
    });
  }
}
