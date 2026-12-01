import { Component, inject, OnInit, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { ApiService, errorMessage } from '../../core/api.service';
import { Environment, EvaluationResult, Reason } from '../../core/models';
import { parseAttributes } from '../../core/parsing';

const REASONS: Record<Reason, string> = {
  FLAG_NOT_FOUND: 'Flag not found',
  DISABLED: 'Off in this environment',
  TARGETING_MATCH: 'Matched a targeting rule',
  FULL_ROLLOUT: 'On for everyone',
  PERCENTAGE_ROLLOUT: 'Percentage rollout',
  MISSING_TARGETING_KEY: 'No targeting key for a partial rollout',
};

@Component({
  selector: 'app-playground',
  imports: [
    ReactiveFormsModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
    MatIconModule,
    MatTableModule,
  ],
  template: `
    <header class="page-header">
      <div>
        <h1>Playground</h1>
        <p class="subtitle">
          What would this user get? Same evaluation path the SDK endpoints use.
        </p>
      </div>
    </header>

    <div class="layout">
      <mat-card appearance="outlined">
        <mat-card-content>
          <form [formGroup]="form" (ngSubmit)="evaluate()">
            <mat-form-field appearance="outline">
              <mat-label>Environment</mat-label>
              <mat-select formControlName="environment">
                @for (env of environments(); track env.key) {
                  <mat-option [value]="env.key">{{ env.name }}</mat-option>
                }
              </mat-select>
            </mat-form-field>
            <mat-form-field appearance="outline">
              <mat-label>Targeting key (user id)</mat-label>
              <input matInput formControlName="targetingKey" placeholder="user-42" />
            </mat-form-field>
            <mat-form-field appearance="outline">
              <mat-label>Attributes (one key=value per line)</mat-label>
              <textarea
                matInput
                formControlName="attributes"
                rows="5"
                placeholder="country=BR&#10;plan=premium"
              ></textarea>
            </mat-form-field>
            <button mat-flat-button type="submit" [disabled]="!form.controls.environment.value">
              <mat-icon>play_arrow</mat-icon> Evaluate
            </button>
          </form>
        </mat-card-content>
      </mat-card>

      <div>
        @if (error()) {
          <p class="notice">{{ error() }}</p>
        }
        @if (results(); as results) {
          <table mat-table [dataSource]="results">
            <ng-container matColumnDef="flag">
              <th mat-header-cell *matHeaderCellDef>Flag</th>
              <td mat-cell *matCellDef="let r">
                <code>{{ r.flagKey }}</code>
              </td>
            </ng-container>
            <ng-container matColumnDef="value">
              <th mat-header-cell *matHeaderCellDef>Value</th>
              <td mat-cell *matCellDef="let r">
                <span class="value" [class.on]="r.value">{{ r.value }}</span>
              </td>
            </ng-container>
            <ng-container matColumnDef="reason">
              <th mat-header-cell *matHeaderCellDef>Why</th>
              <td mat-cell *matCellDef="let r">
                {{ reasonLabel(r) }}
              </td>
            </ng-container>
            <tr mat-header-row *matHeaderRowDef="columns"></tr>
            <tr mat-row *matRowDef="let row; columns: columns"></tr>
            <tr class="mat-row" *matNoDataRow>
              <td class="mat-cell muted" colspan="3">No active flags in this environment.</td>
            </tr>
          </table>
        } @else {
          <p class="muted">Results appear here.</p>
        }
      </div>
    </div>
  `,
  styles: `
    .layout {
      display: grid;
      grid-template-columns: minmax(280px, 360px) 1fr;
      gap: 24px;
      align-items: start;
    }
    form {
      display: flex;
      flex-direction: column;
    }
    .value {
      font-family: monospace;
      font-weight: 600;
      color: var(--mat-sys-on-surface-variant);
    }
    .value.on {
      color: #2e7d32;
    }
    @media (max-width: 800px) {
      .layout {
        grid-template-columns: 1fr;
      }
    }
  `,
})
export class PlaygroundPage implements OnInit {
  private readonly api = inject(ApiService);

  protected readonly environments = signal<Environment[]>([]);
  protected readonly results = signal<EvaluationResult[] | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly columns = ['flag', 'value', 'reason'];
  protected readonly form = inject(NonNullableFormBuilder).group({
    environment: [''],
    targetingKey: ['user-42'],
    attributes: ['country=BR\nplan=premium'],
  });

  ngOnInit(): void {
    this.api.listEnvironments().subscribe((environments) => {
      this.environments.set(environments);
      const production = environments.find((e) => e.key === 'production') ?? environments[0];
      if (production) {
        this.form.controls.environment.setValue(production.key);
      }
    });
  }

  evaluate(): void {
    const { environment, targetingKey, attributes } = this.form.getRawValue();
    this.error.set(null);
    this.api
      .evaluate(environment, {
        targetingKey: targetingKey.trim() || undefined,
        attributes: parseAttributes(attributes),
      })
      .subscribe({
        next: (results) => this.results.set(Object.values(results)),
        error: (err: unknown) => this.error.set(errorMessage(err)),
      });
  }

  reasonLabel(result: EvaluationResult): string {
    const label = REASONS[result.reason];
    if (result.reason === 'TARGETING_MATCH' && result.ruleIndex !== undefined) {
      return `${label} (#${result.ruleIndex + 1})`;
    }
    if (result.reason === 'PERCENTAGE_ROLLOUT' && result.bucket !== undefined) {
      return `${label} (bucket ${result.bucket})`;
    }
    return label;
  }
}
