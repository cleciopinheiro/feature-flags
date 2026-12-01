import { Component, effect, inject, input, output, signal } from '@angular/core';
import {
  FormArray,
  FormGroup,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { FormControl } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatSliderModule } from '@angular/material/slider';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ApiService, errorMessage } from '../../core/api.service';
import { EnvironmentConfig, Operator, OPERATORS, TargetingRule } from '../../core/models';
import { parseValues } from '../../core/parsing';

type RuleForm = FormGroup<{
  attribute: FormControl<string>;
  operator: FormControl<Operator>;
  values: FormControl<string>;
}>;

/** Edits how one flag behaves in one environment: on/off, targeting rules and rollout. */
@Component({
  selector: 'app-environment-editor',
  imports: [
    ReactiveFormsModule,
    MatSlideToggleModule,
    MatSliderModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
    MatIconModule,
  ],
  template: `
    <form [formGroup]="form" (ngSubmit)="save()">
      <section>
        <mat-slide-toggle formControlName="enabled">
          {{ form.controls.enabled.value ? 'On' : 'Off' }} in {{ environment() }}
        </mat-slide-toggle>
        <p class="help">When off, everyone gets <code>false</code>.</p>
      </section>

      <section>
        <h3>1. Targeting rules</h3>
        <p class="help">
          Users matching <strong>any</strong> rule get the feature. Use them for internal users,
          beta testers or specific regions.
        </p>
        <div formArrayName="rules">
          @for (rule of rules.controls; track rule; let i = $index) {
            <div class="rule" [formGroupName]="i">
              <mat-form-field appearance="outline" subscriptSizing="dynamic">
                <mat-label>Attribute</mat-label>
                <input matInput formControlName="attribute" placeholder="country" />
              </mat-form-field>
              <mat-form-field appearance="outline" subscriptSizing="dynamic" class="operator">
                <mat-label>Operator</mat-label>
                <mat-select formControlName="operator">
                  @for (op of operators; track op.value) {
                    <mat-option [value]="op.value">{{ op.label }}</mat-option>
                  }
                </mat-select>
              </mat-form-field>
              <mat-form-field appearance="outline" subscriptSizing="dynamic" class="values">
                <mat-label>Values (comma-separated)</mat-label>
                <input matInput formControlName="values" placeholder="BR, PT" />
              </mat-form-field>
              @if (!readonly()) {
                <button
                  mat-icon-button
                  type="button"
                  (click)="removeRule(i)"
                  aria-label="Remove rule"
                >
                  <mat-icon>delete</mat-icon>
                </button>
              }
            </div>
          } @empty {
            <p class="muted">No rules.</p>
          }
        </div>
        @if (!readonly()) {
          <button mat-stroked-button type="button" (click)="addRule()">
            <mat-icon>add</mat-icon> Add rule
          </button>
        }
      </section>

      <section>
        <h3>2. Percentage rollout</h3>
        <p class="help">
          Everyone else: a stable share of users, picked by hashing their <code>targetingKey</code>.
          Raising the percentage only adds users.
        </p>
        <div class="rollout">
          <mat-slider min="0" max="100" step="5" discrete [disabled]="readonly()">
            <input matSliderThumb formControlName="rolloutPercentage" />
          </mat-slider>
          <strong>{{ form.controls.rolloutPercentage.value }}%</strong>
        </div>
      </section>

      @if (!readonly()) {
        <div class="actions">
          <button mat-button type="button" (click)="reset()" [disabled]="form.pristine || saving()">
            Discard
          </button>
          <button
            mat-flat-button
            type="submit"
            [disabled]="form.pristine || form.invalid || saving()"
          >
            Save {{ environment() }}
          </button>
        </div>
      }
    </form>
  `,
  styles: `
    section {
      margin-bottom: 28px;
    }
    h3 {
      margin: 0 0 4px;
      font: var(--mat-sys-title-medium);
    }
    .help {
      margin: 4px 0 12px;
      color: var(--mat-sys-on-surface-variant);
    }
    .rule {
      display: flex;
      gap: 8px;
      align-items: center;
      margin-bottom: 12px;
      flex-wrap: wrap;
    }
    .operator {
      width: 170px;
    }
    .values {
      flex: 1;
      min-width: 200px;
    }
    .rollout {
      display: flex;
      align-items: center;
      gap: 16px;
    }
    mat-slider {
      width: 320px;
    }
    .actions {
      display: flex;
      justify-content: flex-end;
      gap: 8px;
      position: sticky;
      bottom: 0;
      padding: 12px 0;
      background: var(--mat-sys-surface);
    }
  `,
})
export class EnvironmentEditor {
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly api = inject(ApiService);
  private readonly snackBar = inject(MatSnackBar);

  readonly flagKey = input.required<string>();
  readonly environment = input.required<string>();
  readonly config = input.required<EnvironmentConfig>();
  readonly readonly = input(false);
  readonly saved = output<EnvironmentConfig>();

  protected readonly operators = OPERATORS;
  protected readonly saving = signal(false);
  protected readonly rules = this.fb.array<RuleForm>([]);
  protected readonly form = this.fb.group({
    enabled: false,
    rolloutPercentage: [100, [Validators.min(0), Validators.max(100)]],
    rules: this.rules as FormArray<RuleForm>,
  });

  constructor() {
    // Re-populate the form whenever a new configuration arrives (initial load or after saving).
    effect(() => this.populate(this.config()));
    effect(() => (this.readonly() ? this.form.disable() : this.form.enable()));
  }

  addRule(rule?: TargetingRule): void {
    this.rules.push(
      this.fb.group({
        attribute: [rule?.attribute ?? '', [Validators.required, Validators.maxLength(100)]],
        operator: this.fb.control<Operator>(rule?.operator ?? 'IN'),
        values: [rule?.values.join(', ') ?? '', Validators.required],
      }),
    );
    this.form.markAsDirty();
  }

  removeRule(index: number): void {
    this.rules.removeAt(index);
    this.form.markAsDirty();
  }

  reset(): void {
    this.populate(this.config());
  }

  save(): void {
    const value = this.form.getRawValue();
    this.saving.set(true);
    this.api
      .updateEnvironment(this.flagKey(), this.environment(), {
        enabled: value.enabled,
        rolloutPercentage: value.rolloutPercentage,
        rules: value.rules.map((rule) => ({
          attribute: rule.attribute.trim(),
          operator: rule.operator,
          values: parseValues(rule.values),
        })),
        version: this.config().version,
      })
      .subscribe({
        next: (config) => {
          this.saving.set(false);
          this.snackBar.open(`Saved ${this.environment()}`, undefined, { duration: 2500 });
          this.saved.emit(config);
        },
        error: (err: unknown) => {
          this.saving.set(false);
          this.snackBar.open(errorMessage(err), 'Dismiss', { duration: 6000 });
        },
      });
  }

  private populate(config: EnvironmentConfig): void {
    this.rules.clear();
    config.rules.forEach((rule) => this.addRule(rule));
    this.form.patchValue({ enabled: config.enabled, rolloutPercentage: config.rolloutPercentage });
    this.form.markAsPristine();
  }
}
