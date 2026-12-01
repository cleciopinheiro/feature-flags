import { DatePipe } from '@angular/common';
import { Component, effect, inject, input, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTabsModule } from '@angular/material/tabs';
import { RouterLink } from '@angular/router';
import { ApiService, errorMessage } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { AuditEvent, Environment, EnvironmentConfig, Flag } from '../../core/models';
import { EnvironmentEditor } from './environment-editor';

@Component({
  selector: 'app-flag-detail',
  imports: [
    DatePipe,
    RouterLink,
    ReactiveFormsModule,
    MatTabsModule,
    MatButtonModule,
    MatIconModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
    EnvironmentEditor,
  ],
  template: `
    <a mat-button routerLink="/flags"><mat-icon>arrow_back</mat-icon> All flags</a>

    @if (flag(); as flag) {
      <header class="page-header">
        @if (editing()) {
          <form [formGroup]="metadata" (ngSubmit)="saveMetadata()" class="metadata">
            <mat-form-field appearance="outline">
              <mat-label>Name</mat-label>
              <input matInput formControlName="name" />
            </mat-form-field>
            <mat-form-field appearance="outline">
              <mat-label>Description</mat-label>
              <textarea matInput formControlName="description" rows="2"></textarea>
            </mat-form-field>
            <div>
              <button mat-button type="button" (click)="editing.set(false)">Cancel</button>
              <button mat-flat-button type="submit" [disabled]="metadata.invalid">Save</button>
            </div>
          </form>
        } @else {
          <div>
            <h1>
              {{ flag.name }}
              @if (flag.archived) {
                <span class="badge">archived</span>
              }
            </h1>
            <code>{{ flag.key }}</code>
            @if (flag.description) {
              <p class="subtitle">{{ flag.description }}</p>
            }
          </div>
          @if (auth.isAdmin()) {
            <div class="header-actions">
              <button mat-stroked-button (click)="startEditing(flag)">
                <mat-icon>edit</mat-icon> Edit
              </button>
              <button mat-stroked-button (click)="setArchived(!flag.archived)">
                <mat-icon>{{ flag.archived ? 'unarchive' : 'archive' }}</mat-icon>
                {{ flag.archived ? 'Restore' : 'Archive' }}
              </button>
            </div>
          }
        }
      </header>

      @if (flag.archived) {
        <p class="notice">Archived flags evaluate to <code>false</code> in every environment.</p>
      }

      <mat-card appearance="outlined">
        <mat-tab-group mat-stretch-tabs="false" animationDuration="0ms">
          @for (env of environments(); track env.key) {
            @let config = flag.environments[env.key];
            @if (config) {
              <mat-tab>
                <ng-template mat-tab-label>
                  <span class="dot" [class.on]="config.enabled"></span>
                  {{ env.name }}
                </ng-template>
                <div class="tab-body">
                  <app-environment-editor
                    [flagKey]="flag.key"
                    [environment]="env.key"
                    [config]="config"
                    [readonly]="!auth.isAdmin() || flag.archived"
                    (saved)="onSaved(env.key, $event)"
                  />
                </div>
              </mat-tab>
            }
          }
        </mat-tab-group>
      </mat-card>

      <h2>History</h2>
      <ul class="history">
        @for (event of history(); track event.id) {
          <li>
            <span class="muted">{{ event.occurredAt | date: 'medium' }}</span>
            <strong>{{ event.actor }}</strong>
            {{ describe(event) }}
          </li>
        } @empty {
          <li class="muted">No changes yet.</li>
        }
      </ul>
    } @else if (error()) {
      <p class="notice">{{ error() }}</p>
    } @else {
      <mat-progress-bar mode="indeterminate" />
    }
  `,
  styles: `
    .header-actions {
      display: flex;
      gap: 8px;
    }
    .metadata {
      display: flex;
      flex-direction: column;
      width: 100%;
      max-width: 600px;
    }
    .tab-body {
      padding: 24px;
    }
    .dot {
      width: 8px;
      height: 8px;
      border-radius: 50%;
      margin-right: 8px;
      background: var(--mat-sys-outline);
    }
    .dot.on {
      background: #2e7d32;
    }
    .history {
      list-style: none;
      padding: 0;
    }
    .history li {
      padding: 8px 0;
      border-bottom: 1px solid var(--mat-sys-outline-variant);
      display: flex;
      gap: 12px;
    }
  `,
})
export class FlagDetailPage {
  private readonly api = inject(ApiService);
  private readonly snackBar = inject(MatSnackBar);
  protected readonly auth = inject(AuthService);

  /** Bound from the route parameter (withComponentInputBinding). */
  readonly key = input.required<string>();

  protected readonly flag = signal<Flag | null>(null);
  protected readonly environments = signal<Environment[]>([]);
  protected readonly history = signal<AuditEvent[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly editing = signal(false);
  protected readonly metadata = inject(NonNullableFormBuilder).group({
    name: ['', [Validators.required, Validators.maxLength(200)]],
    description: ['', Validators.maxLength(2000)],
  });

  constructor() {
    this.api.listEnvironments().subscribe((environments) => this.environments.set(environments));
    effect(() => this.load(this.key()));
  }

  load(key: string): void {
    this.api.getFlag(key).subscribe({
      next: (flag) => this.flag.set(flag),
      error: (err: unknown) => this.error.set(errorMessage(err)),
    });
    this.loadHistory(key);
  }

  onSaved(environment: string, config: EnvironmentConfig): void {
    this.flag.update((flag) =>
      flag ? { ...flag, environments: { ...flag.environments, [environment]: config } } : flag,
    );
    this.loadHistory(this.key());
  }

  startEditing(flag: Flag): void {
    this.metadata.setValue({ name: flag.name, description: flag.description ?? '' });
    this.editing.set(true);
  }

  saveMetadata(): void {
    const { name, description } = this.metadata.getRawValue();
    this.api.updateFlag(this.key(), { name, description: description || null }).subscribe({
      next: (flag) => {
        this.flag.set(flag);
        this.editing.set(false);
        this.loadHistory(this.key());
      },
      error: (err: unknown) => this.snackBar.open(errorMessage(err), 'Dismiss'),
    });
  }

  setArchived(archived: boolean): void {
    this.api.setArchived(this.key(), archived).subscribe({
      next: (flag) => {
        this.flag.set(flag);
        this.loadHistory(this.key());
      },
      error: (err: unknown) => this.snackBar.open(errorMessage(err), 'Dismiss'),
    });
  }

  describe(event: AuditEvent): string {
    const where = event.environmentKey ? ` in ${event.environmentKey}` : '';
    const labels: Record<string, string> = {
      FLAG_CREATED: 'created the flag',
      FLAG_UPDATED: 'edited name/description',
      CONFIG_UPDATED: 'changed the configuration',
      FLAG_ARCHIVED: 'archived the flag',
      FLAG_RESTORED: 'restored the flag',
    };
    return (labels[event.action] ?? event.action) + where;
  }

  private loadHistory(key: string): void {
    this.api.audit(key, 0, 20).subscribe((page) => this.history.set(page.content));
  }
}
