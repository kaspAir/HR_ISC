import { accessToken } from './auth';

export class ApiError extends Error {
  constructor(
    public readonly status: number,
    public readonly code: string,
    message: string,
  ) {
    super(message);
  }
}

async function request<T>(method: string, url: string, body?: unknown): Promise<T> {
  const token = await accessToken();
  const res = await fetch(url, {
    method,
    headers: {
      Accept: 'application/json',
      ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  if (res.status === 204) return undefined as T;
  const text = await res.text();
  const data = text ? JSON.parse(text) : undefined;
  if (!res.ok) {
    const code = data?.code ?? `HTTP_${res.status}`;
    const message =
      res.status === 401 ? 'Sitzung abgelaufen – bitte neu anmelden.' : (data?.message ?? 'Unbekannter Fehler.');
    throw new ApiError(res.status, code, message);
  }
  return data as T;
}

export const api = {
  get: <T>(url: string) => request<T>('GET', url),
  post: <T>(url: string, body?: unknown) => request<T>('POST', url, body ?? {}),
  put: <T>(url: string, body: unknown) => request<T>('PUT', url, body),
};

// ---------- Typen der API ----------

export type Permission = string;

export interface Grant {
  assignmentId: string;
  roleKey: string;
  permissions: Permission[];
  orgUnitId: string | null;
  includeDescendants: boolean;
  validFrom: string;
  validTo: string | null;
  activeToday: boolean;
}

export interface Me {
  id: string;
  username: string;
  displayName: string;
  grants: Grant[];
}

export interface OrgType {
  id: string;
  key: string;
  labelDe: string;
  labelFr?: string | null;
  labelIt?: string | null;
  labelEn?: string | null;
  maySurveyUnit: boolean;
  sortOrder: number;
  active: boolean;
}

export interface OrgUnit {
  id: string;
  versionId: string;
  parentId: string | null;
  typeId: string;
  name: string;
  externalRef: string | null;
  sizeBand: string | null;
  status: 'ACTIVE' | 'ARCHIVED';
  validFrom: string;
  validTo: string | null;
  changeKind: string;
  changeReason: string | null;
  canEdit: boolean;
}

export interface User {
  id: string;
  username: string;
  displayName: string;
  email: string | null;
  /** Fehlt bei Treffern der exakten Suche (Minimalantwort, N-7). */
  status?: 'ACTIVE' | 'DISABLED';
  linked?: boolean;
  /** Anzeigename änderbar (serverseitig bestimmt) */
  manageable?: boolean;
  /** Globale Kontoverwaltung: Status, E-Mail, Identität (nur mandantenweites IAM_USER_ADMIN, E-30a) */
  administrable?: boolean;
  issuer?: string | null;
}

export interface LookupResult {
  id: string;
  username: string;
  displayName: string;
}

export interface Role {
  id: string;
  key: string;
  name: string;
  description: string | null;
  template: boolean;
  permissions: Permission[];
}

export interface PermissionInfo {
  key: string;
  domain: string;
  description: string;
}

export interface Assignment {
  id: string;
  userId: string;
  roleId: string;
  orgUnitId: string | null;
  includeDescendants: boolean;
  validFrom: string;
  validTo: string | null;
  grantedBy: string | null;
  note: string | null;
  revoked: boolean;
}

export interface AuditEvent {
  seq: number;
  at: string;
  actorUserId: string | null;
  actorLabel: string;
  action: string;
  objectType: string;
  objectId: string | null;
  detailsJson: string;
  prevHash: string;
  hash: string;
}

export interface AuditVerification {
  intact: boolean;
  checkedEvents: number;
  firstBrokenSeq: number | null;
  headHash: string;
}

export interface SodEntry {
  userId: string;
  username: string;
  violations: { rule: string; message: string }[];
}
