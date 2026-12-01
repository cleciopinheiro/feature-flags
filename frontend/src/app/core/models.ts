export type Operator = 'IN' | 'NOT_IN' | 'STARTS_WITH' | 'ENDS_WITH' | 'CONTAINS';

export const OPERATORS: { value: Operator; label: string }[] = [
  { value: 'IN', label: 'is one of' },
  { value: 'NOT_IN', label: 'is not one of' },
  { value: 'STARTS_WITH', label: 'starts with' },
  { value: 'ENDS_WITH', label: 'ends with' },
  { value: 'CONTAINS', label: 'contains' },
];

export interface TargetingRule {
  attribute: string;
  operator: Operator;
  values: string[];
}

export interface EnvironmentConfig {
  enabled: boolean;
  rolloutPercentage: number;
  rules: TargetingRule[];
  version: number;
  updatedAt: string;
}

export interface Flag {
  key: string;
  name: string;
  description: string | null;
  archived: boolean;
  createdAt: string;
  updatedAt: string;
  environments: Record<string, EnvironmentConfig>;
}

export interface UpdateEnvironmentConfig {
  enabled: boolean;
  rolloutPercentage: number;
  rules: TargetingRule[];
  version: number;
}

export interface Environment {
  key: string;
  name: string;
  apiKey: string;
}

export type Reason =
  | 'FLAG_NOT_FOUND'
  | 'DISABLED'
  | 'TARGETING_MATCH'
  | 'FULL_ROLLOUT'
  | 'PERCENTAGE_ROLLOUT'
  | 'MISSING_TARGETING_KEY';

export interface EvaluationResult {
  flagKey: string;
  value: boolean;
  reason: Reason;
  ruleIndex?: number;
  bucket?: number;
}

export interface EvaluationContext {
  targetingKey?: string;
  attributes?: Record<string, string>;
}

export interface AuditEvent {
  id: number;
  occurredAt: string;
  actor: string;
  action: string;
  flagKey: string | null;
  environmentKey: string | null;
  details: Record<string, unknown> | null;
}

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export type Role = 'ADMIN' | 'VIEWER';

export interface Session {
  token: string;
  expiresAt: string;
  username: string;
  roles: Role[];
}

/** RFC 9457 Problem Details, as returned by the API on errors. */
export interface ProblemDetail {
  title?: string;
  detail?: string;
  status?: number;
}
