import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import {
  AuditEvent,
  Environment,
  EnvironmentConfig,
  EvaluationContext,
  EvaluationResult,
  Flag,
  Page,
  ProblemDetail,
  UpdateEnvironmentConfig,
} from './models';

/** Thin typed client for the admin API (/api/admin/**). */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);

  listFlags(search = '', includeArchived = false): Observable<Flag[]> {
    const params = new HttpParams().set('search', search).set('includeArchived', includeArchived);
    return this.http.get<Flag[]>('/api/admin/flags', { params });
  }

  getFlag(key: string): Observable<Flag> {
    return this.http.get<Flag>(`/api/admin/flags/${encodeURIComponent(key)}`);
  }

  createFlag(body: { key: string; name: string; description?: string }): Observable<Flag> {
    return this.http.post<Flag>('/api/admin/flags', body);
  }

  updateFlag(key: string, body: { name: string; description: string | null }): Observable<Flag> {
    return this.http.put<Flag>(`/api/admin/flags/${encodeURIComponent(key)}`, body);
  }

  updateEnvironment(
    key: string,
    environment: string,
    body: UpdateEnvironmentConfig,
  ): Observable<EnvironmentConfig> {
    return this.http.put<EnvironmentConfig>(
      `/api/admin/flags/${encodeURIComponent(key)}/environments/${encodeURIComponent(environment)}`,
      body,
    );
  }

  setArchived(key: string, archived: boolean): Observable<Flag> {
    const action = archived ? 'archive' : 'restore';
    return this.http.post<Flag>(`/api/admin/flags/${encodeURIComponent(key)}/${action}`, null);
  }

  listEnvironments(): Observable<Environment[]> {
    return this.http.get<Environment[]>('/api/admin/environments');
  }

  rotateKey(environment: string): Observable<Environment> {
    return this.http.post<Environment>(
      `/api/admin/environments/${encodeURIComponent(environment)}/rotate-key`,
      null,
    );
  }

  audit(flagKey: string | null, page: number, size: number): Observable<Page<AuditEvent>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (flagKey) {
      params = params.set('flagKey', flagKey);
    }
    return this.http.get<Page<AuditEvent>>('/api/admin/audit', { params });
  }

  evaluate(
    environment: string,
    context: EvaluationContext,
  ): Observable<Record<string, EvaluationResult>> {
    return this.http.post<Record<string, EvaluationResult>>('/api/admin/playground/evaluate', {
      environment,
      context,
    });
  }
}

/** Human-readable message from an API error (Problem Details when available). */
export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    const problem = error.error as ProblemDetail | null;
    if (problem?.detail) {
      return problem.detail;
    }
    if (error.status === 0) {
      return 'Cannot reach the server.';
    }
    if (error.status === 403) {
      return 'You do not have permission to do this.';
    }
    return problem?.title ?? `Request failed (${error.status}).`;
  }
  return 'Unexpected error.';
}
