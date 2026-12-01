import { DatePipe, JsonPipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatTableModule } from '@angular/material/table';
import { RouterLink } from '@angular/router';
import { ApiService } from '../../core/api.service';
import { AuditEvent } from '../../core/models';

@Component({
  selector: 'app-audit',
  imports: [DatePipe, JsonPipe, RouterLink, MatTableModule, MatPaginatorModule],
  template: `
    <header class="page-header">
      <div>
        <h1>Audit log</h1>
        <p class="subtitle">Every change, who made it and the state before and after.</p>
      </div>
    </header>

    <table mat-table [dataSource]="events()" multiTemplateDataRows>
      <ng-container matColumnDef="occurredAt">
        <th mat-header-cell *matHeaderCellDef>When</th>
        <td mat-cell *matCellDef="let e" class="muted">{{ e.occurredAt | date: 'medium' }}</td>
      </ng-container>
      <ng-container matColumnDef="actor">
        <th mat-header-cell *matHeaderCellDef>Who</th>
        <td mat-cell *matCellDef="let e">{{ e.actor }}</td>
      </ng-container>
      <ng-container matColumnDef="action">
        <th mat-header-cell *matHeaderCellDef>Action</th>
        <td mat-cell *matCellDef="let e">
          <code>{{ e.action }}</code>
        </td>
      </ng-container>
      <ng-container matColumnDef="flagKey">
        <th mat-header-cell *matHeaderCellDef>Flag</th>
        <td mat-cell *matCellDef="let e">
          @if (e.flagKey) {
            <a [routerLink]="['/flags', e.flagKey]">{{ e.flagKey }}</a>
          }
        </td>
      </ng-container>
      <ng-container matColumnDef="environmentKey">
        <th mat-header-cell *matHeaderCellDef>Environment</th>
        <td mat-cell *matCellDef="let e">{{ e.environmentKey ?? '—' }}</td>
      </ng-container>
      <ng-container matColumnDef="details">
        <td mat-cell *matCellDef="let e" [attr.colspan]="columns.length" class="details-cell">
          @if (expanded() === e.id) {
            <pre>{{ e.details | json }}</pre>
          }
        </td>
      </ng-container>

      <tr mat-header-row *matHeaderRowDef="columns"></tr>
      <tr
        mat-row
        *matRowDef="let e; columns: columns"
        class="clickable"
        (click)="toggle(e)"
        [title]="'Show details'"
      ></tr>
      <tr mat-row *matRowDef="let e; columns: ['details']" class="details-row"></tr>
    </table>

    <mat-paginator
      [length]="total()"
      [pageSize]="pageSize"
      [pageSizeOptions]="[20, 50, 100]"
      (page)="onPage($event)"
    />
  `,
  styles: `
    .clickable {
      cursor: pointer;
    }
    .clickable:hover {
      background: var(--mat-sys-surface-container-low);
    }
    .details-row {
      height: 0;
    }
    .details-cell {
      border-bottom-width: 0;
      padding: 0 16px;
    }
    pre {
      background: var(--mat-sys-surface-container);
      padding: 12px;
      border-radius: 8px;
      overflow: auto;
      font-size: 12px;
    }
  `,
})
export class AuditPage implements OnInit {
  private readonly api = inject(ApiService);

  protected readonly events = signal<AuditEvent[]>([]);
  protected readonly total = signal(0);
  protected readonly expanded = signal<number | null>(null);
  protected readonly columns = ['occurredAt', 'actor', 'action', 'flagKey', 'environmentKey'];
  protected pageSize = 20;

  ngOnInit(): void {
    this.load(0);
  }

  onPage(event: PageEvent): void {
    this.pageSize = event.pageSize;
    this.load(event.pageIndex);
  }

  toggle(event: AuditEvent): void {
    this.expanded.update((id) => (id === event.id ? null : event.id));
  }

  private load(page: number): void {
    this.api.audit(null, page, this.pageSize).subscribe((result) => {
      this.events.set(result.content);
      this.total.set(result.totalElements);
    });
  }
}
