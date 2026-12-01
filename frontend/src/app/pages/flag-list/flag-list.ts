import { DatePipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Router, RouterLink } from '@angular/router';
import { forkJoin, Subject, debounceTime } from 'rxjs';
import { ApiService, errorMessage } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Environment, EnvironmentConfig, Flag } from '../../core/models';
import { CreateFlagDialog } from './create-flag-dialog';

@Component({
  selector: 'app-flag-list',
  imports: [
    DatePipe,
    FormsModule,
    RouterLink,
    MatTableModule,
    MatSlideToggleModule,
    MatButtonModule,
    MatIconModule,
    MatFormFieldModule,
    MatInputModule,
    MatCheckboxModule,
    MatProgressBarModule,
    MatTooltipModule,
  ],
  template: `
    <header class="page-header">
      <div>
        <h1>Flags</h1>
        <p class="subtitle">Turn features on and off per environment, without a deploy.</p>
      </div>
      @if (auth.isAdmin()) {
        <button mat-flat-button (click)="openCreate()"><mat-icon>add</mat-icon> New flag</button>
      }
    </header>

    <div class="filters">
      <mat-form-field appearance="outline" subscriptSizing="dynamic">
        <mat-icon matPrefix>search</mat-icon>
        <mat-label>Search by key or name</mat-label>
        <input matInput [(ngModel)]="search" (ngModelChange)="searchChanged.next()" />
      </mat-form-field>
      <mat-checkbox [(ngModel)]="includeArchived" (change)="load()">Show archived</mat-checkbox>
    </div>

    @if (loading()) {
      <mat-progress-bar mode="indeterminate" />
    }

    <table mat-table [dataSource]="flags()" class="mat-elevation-z0">
      <ng-container matColumnDef="flag">
        <th mat-header-cell *matHeaderCellDef>Flag</th>
        <td mat-cell *matCellDef="let flag">
          <a [routerLink]="['/flags', flag.key]" class="flag-name">{{ flag.name }}</a>
          <code class="flag-key">{{ flag.key }}</code>
          @if (flag.archived) {
            <span class="badge">archived</span>
          }
        </td>
      </ng-container>

      @for (env of environments(); track env.key) {
        <ng-container [matColumnDef]="env.key">
          <th mat-header-cell *matHeaderCellDef class="env-col">{{ env.name }}</th>
          <td mat-cell *matCellDef="let flag" class="env-col">
            @let config = flag.environments[env.key];
            @if (config) {
              <mat-slide-toggle
                [checked]="config.enabled"
                [disabled]="!auth.isAdmin() || flag.archived || saving() === flag.key + env.key"
                (change)="toggle(flag, env.key, config, $event.checked)"
                [attr.aria-label]="'Toggle ' + flag.key + ' in ' + env.name"
              />
              @if (config.enabled && (config.rolloutPercentage < 100 || config.rules.length)) {
                <span class="partial" [matTooltip]="summary(config)">
                  {{ config.rolloutPercentage }}%{{ config.rules.length ? ' + rules' : '' }}
                </span>
              }
            }
          </td>
        </ng-container>
      }

      <ng-container matColumnDef="updatedAt">
        <th mat-header-cell *matHeaderCellDef>Updated</th>
        <td mat-cell *matCellDef="let flag" class="muted">{{ flag.updatedAt | date: 'short' }}</td>
      </ng-container>

      <tr mat-header-row *matHeaderRowDef="columns()"></tr>
      <tr mat-row *matRowDef="let row; columns: columns()"></tr>
      <tr class="mat-row" *matNoDataRow>
        <td class="mat-cell empty" [attr.colspan]="columns().length">
          @if (!loading()) {
            No flags yet{{ auth.isAdmin() ? ' — create the first one.' : '.' }}
          }
        </td>
      </tr>
    </table>
  `,
  styles: `
    .filters {
      display: flex;
      align-items: center;
      gap: 16px;
      margin-bottom: 16px;
    }
    .filters mat-form-field {
      flex: 1;
      max-width: 420px;
    }
    .flag-name {
      display: block;
      font-weight: 500;
      color: var(--mat-sys-primary);
      text-decoration: none;
    }
    .flag-key {
      font-size: 12px;
      color: var(--mat-sys-on-surface-variant);
    }
    .env-col {
      width: 170px;
      white-space: nowrap;
    }
    .partial {
      margin-left: 8px;
      font: var(--mat-sys-label-small);
      color: var(--mat-sys-on-surface-variant);
    }
    .empty {
      padding: 32px;
      text-align: center;
      color: var(--mat-sys-on-surface-variant);
    }
  `,
})
export class FlagListPage implements OnInit {
  private readonly api = inject(ApiService);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthService);

  protected readonly flags = signal<Flag[]>([]);
  protected readonly environments = signal<Environment[]>([]);
  protected readonly columns = signal<string[]>(['flag', 'updatedAt']);
  protected readonly loading = signal(true);
  protected readonly saving = signal<string | null>(null);
  protected readonly searchChanged = new Subject<void>();
  protected search = '';
  protected includeArchived = false;

  constructor() {
    this.searchChanged.pipe(debounceTime(250)).subscribe(() => this.load());
  }

  ngOnInit(): void {
    forkJoin({
      environments: this.api.listEnvironments(),
      flags: this.api.listFlags(),
    }).subscribe({
      next: ({ environments, flags }) => {
        this.environments.set(environments);
        this.columns.set(['flag', ...environments.map((e) => e.key), 'updatedAt']);
        this.flags.set(flags);
        this.loading.set(false);
      },
      error: (err: unknown) => this.fail(err),
    });
  }

  load(): void {
    this.loading.set(true);
    this.api.listFlags(this.search, this.includeArchived).subscribe({
      next: (flags) => {
        this.flags.set(flags);
        this.loading.set(false);
      },
      error: (err: unknown) => this.fail(err),
    });
  }

  toggle(flag: Flag, environment: string, config: EnvironmentConfig, enabled: boolean): void {
    this.saving.set(flag.key + environment);
    this.api
      .updateEnvironment(flag.key, environment, {
        enabled,
        rolloutPercentage: config.rolloutPercentage,
        rules: config.rules,
        version: config.version,
      })
      .subscribe({
        next: (updated) => {
          this.flags.update((flags) =>
            flags.map((f) =>
              f.key === flag.key
                ? { ...f, environments: { ...f.environments, [environment]: updated } }
                : f,
            ),
          );
          this.saving.set(null);
          this.snackBar.open(
            `${flag.key} ${enabled ? 'enabled' : 'disabled'} in ${environment}`,
            undefined,
            {
              duration: 2500,
            },
          );
        },
        error: (err: unknown) => {
          this.saving.set(null);
          this.fail(err);
          this.load(); // e.g. 409: someone else changed it; show the current state
        },
      });
  }

  openCreate(): void {
    this.dialog
      .open<CreateFlagDialog, void, Flag>(CreateFlagDialog)
      .afterClosed()
      .subscribe((flag) => {
        if (flag) {
          void this.router.navigate(['/flags', flag.key]);
        }
      });
  }

  summary(config: EnvironmentConfig): string {
    const rules = config.rules.length;
    return `${rules} targeting rule${rules === 1 ? '' : 's'}, then ${config.rolloutPercentage}% of everyone else`;
  }

  private fail(err: unknown): void {
    this.loading.set(false);
    this.snackBar.open(errorMessage(err), 'Dismiss', { duration: 5000 });
  }
}
