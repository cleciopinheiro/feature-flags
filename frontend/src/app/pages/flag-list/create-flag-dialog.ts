import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ApiService, errorMessage } from '../../core/api.service';
import { Flag } from '../../core/models';

/** Turns "New Checkout Flow" into "new-checkout-flow". */
export function slugify(text: string): string {
  return text
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9._-]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 100);
}

@Component({
  selector: 'app-create-flag-dialog',
  imports: [
    ReactiveFormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
  ],
  template: `
    <h2 mat-dialog-title>New flag</h2>
    <form [formGroup]="form" (ngSubmit)="create()">
      <mat-dialog-content>
        <mat-form-field appearance="outline">
          <mat-label>Name</mat-label>
          <input matInput formControlName="name" (input)="suggestKey()" cdkFocusInitial />
        </mat-form-field>
        <mat-form-field appearance="outline">
          <mat-label>Key</mat-label>
          <input matInput formControlName="key" (input)="keyEdited = true" />
          <mat-hint>Used in code. Cannot be changed later.</mat-hint>
          @if (form.controls.key.hasError('pattern')) {
            <mat-error>Lowercase letters, digits, ".", "_" or "-" (2–100 characters)</mat-error>
          }
        </mat-form-field>
        <mat-form-field appearance="outline">
          <mat-label>Description</mat-label>
          <textarea matInput formControlName="description" rows="3"></textarea>
        </mat-form-field>
        @if (error()) {
          <p class="error" role="alert">{{ error() }}</p>
        }
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Cancel</button>
        <button mat-flat-button type="submit" [disabled]="form.invalid || saving()">Create</button>
      </mat-dialog-actions>
    </form>
  `,
  styles: `
    mat-form-field {
      width: 100%;
      margin-bottom: 8px;
    }
    mat-dialog-content {
      min-width: min(480px, 80vw);
    }
    .error {
      color: var(--mat-sys-error);
    }
  `,
})
export class CreateFlagDialog {
  private readonly api = inject(ApiService);
  private readonly dialogRef = inject<MatDialogRef<CreateFlagDialog, Flag>>(MatDialogRef);

  protected readonly form = inject(NonNullableFormBuilder).group({
    name: ['', [Validators.required, Validators.maxLength(200)]],
    key: ['', [Validators.required, Validators.pattern(/^[a-z0-9][a-z0-9._-]{1,99}$/)]],
    description: ['', Validators.maxLength(2000)],
  });
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);
  protected keyEdited = false;

  suggestKey(): void {
    if (!this.keyEdited) {
      this.form.controls.key.setValue(slugify(this.form.controls.name.value));
    }
  }

  create(): void {
    if (this.form.invalid) {
      return;
    }
    const { key, name, description } = this.form.getRawValue();
    this.saving.set(true);
    this.api.createFlag({ key, name, description: description || undefined }).subscribe({
      next: (flag) => this.dialogRef.close(flag),
      error: (err: unknown) => {
        this.error.set(errorMessage(err));
        this.saving.set(false);
      },
    });
  }
}
