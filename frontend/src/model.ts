import type { Grant, Me, OrgType, OrgUnit } from './api';

// ---------------- Baumstruktur ----------------

export interface TreeNode {
  unit: OrgUnit;
  children: TreeNode[];
  depth: number;
}

/**
 * Baut aus der flachen, bereits berechtigungsgefilterten Liste einen Wald.
 * Einheiten, deren übergeordnete Einheit nicht sichtbar ist, erscheinen als Wurzeln.
 */
export function buildTree(units: OrgUnit[], typeOrder: Map<string, number> = new Map()): TreeNode[] {
  const byId = new Map(units.map((u) => [u.id, u]));
  const children = new Map<string, OrgUnit[]>();
  const roots: OrgUnit[] = [];
  for (const u of units) {
    if (u.parentId && byId.has(u.parentId)) {
      const list = children.get(u.parentId) ?? [];
      list.push(u);
      children.set(u.parentId, list);
    } else {
      roots.push(u);
    }
  }
  const sort = (a: OrgUnit, b: OrgUnit) =>
    (typeOrder.get(a.typeId) ?? 0) - (typeOrder.get(b.typeId) ?? 0) || a.name.localeCompare(b.name, 'de-CH');
  const visit = (u: OrgUnit, depth: number, seen: Set<string>): TreeNode => {
    seen.add(u.id);
    const kids = (children.get(u.id) ?? []).filter((c) => !seen.has(c.id)).sort(sort);
    return { unit: u, depth, children: kids.map((c) => visit(c, depth + 1, seen)) };
  };
  const seen = new Set<string>();
  return roots.sort(sort).map((r) => visit(r, 0, seen));
}

/** Tiefensuche in Anzeigereihenfolge (z. B. für Auswahllisten mit Einrückung). */
export function flatten(nodes: TreeNode[]): TreeNode[] {
  const out: TreeNode[] = [];
  const walk = (n: TreeNode) => {
    out.push(n);
    n.children.forEach(walk);
  };
  nodes.forEach(walk);
  return out;
}

/** Einheit und alle Nachfahren (Client-seitiger Hinweis; die Prüfung erfolgt serverseitig). */
export function descendantIds(units: OrgUnit[], id: string): Set<string> {
  const result = new Set<string>([id]);
  let changed = true;
  while (changed) {
    changed = false;
    for (const u of units) {
      if (u.parentId && result.has(u.parentId) && !result.has(u.id)) {
        result.add(u.id);
        changed = true;
      }
    }
  }
  return result;
}

export function pathTo(units: OrgUnit[], id: string): OrgUnit[] {
  const byId = new Map(units.map((u) => [u.id, u]));
  const path: OrgUnit[] = [];
  const seen = new Set<string>();
  let cur = byId.get(id);
  while (cur && !seen.has(cur.id)) {
    seen.add(cur.id);
    path.unshift(cur);
    cur = cur.parentId ? byId.get(cur.parentId) : undefined;
  }
  return path;
}

export function matchesFilter(nodes: TreeNode[], text: string): Set<string> {
  const q = text.trim().toLocaleLowerCase('de-CH');
  const keep = new Set<string>();
  if (!q) return keep;
  const walk = (n: TreeNode, ancestors: string[]): void => {
    const hit =
      n.unit.name.toLocaleLowerCase('de-CH').includes(q) ||
      (n.unit.externalRef ?? '').toLocaleLowerCase('de-CH').includes(q);
    if (hit) [...ancestors, n.unit.id].forEach((id) => keep.add(id));
    n.children.forEach((c) => walk(c, [...ancestors, n.unit.id]));
  };
  nodes.forEach((n) => walk(n, []));
  return keep;
}

// ---------------- Rechte (nur für die Anzeige; massgebend ist der Server) ----------------

export function hasAnywhere(me: Me | null, permission: string): boolean {
  return !!me?.grants.some((g) => g.activeToday && g.permissions.includes(permission));
}

export function hasTenantWide(me: Me | null, permission: string): boolean {
  return !!me?.grants.some((g) => g.activeToday && g.orgUnitId === null && g.permissions.includes(permission));
}

export function scopeLabel(g: Pick<Grant, 'orgUnitId' | 'includeDescendants'>, units: OrgUnit[]): string {
  if (g.orgUnitId === null) return 'Gesamter Mandant';
  const u = units.find((x) => x.id === g.orgUnitId);
  const name = u ? u.name : 'Einheit ausserhalb Ihres Lesebereichs';
  return g.includeDescendants ? `${name} inkl. Untereinheiten` : `${name} (nur diese Einheit)`;
}

// ---------------- Darstellung ----------------

export function typeLabel(types: OrgType[], id: string): string {
  return types.find((t) => t.id === id)?.labelDe ?? '–';
}

export function formatDate(iso: string | null | undefined): string {
  if (!iso) return '–';
  const [y, m, d] = iso.slice(0, 10).split('-');
  return `${d}.${m}.${y}`;
}

export function formatDateTime(iso: string): string {
  const d = new Date(iso);
  return d.toLocaleString('de-CH', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Europe/Zurich' });
}

export function todayIso(): string {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Europe/Zurich' }).format(new Date());
}

const ACTIONS: Record<string, string> = {
  ORG_UNIT_CREATED: 'Einheit angelegt',
  ORG_UNIT_UPDATE: 'Einheit geändert',
  ORG_UNIT_MOVE: 'Einheit verschoben',
  ORG_UNIT_ARCHIVE: 'Einheit archiviert',
  ORG_TYPE_CREATED: 'Typ angelegt',
  ORG_TYPE_UPDATED: 'Typ geändert',
  USER_CREATED: 'Benutzer erfasst',
  USER_UPDATED: 'Benutzer geändert',
  USER_LINKED: 'Konto verknüpft (erster Login)',
  ROLE_CREATED: 'Rolle angelegt',
  ROLE_UPDATED: 'Rolle geändert',
  ROLE_ASSIGNED: 'Rolle zugewiesen',
  ROLE_REVOKED: 'Zuweisung widerrufen',
  SYNTHETIC_DATA_LOADED: 'Synthetische Testdaten geladen',
  USER_LOOKUP: 'Benutzersuche (exakt)',
  QNR_CATEGORY_CREATED: 'Fragekategorie angelegt',
  QNR_CATEGORY_UPDATED: 'Fragekategorie geändert',
  QNR_CATEGORY_ARCHIVED: 'Fragekategorie archiviert',
  QNR_QUESTION_CREATED: 'Frage angelegt',
  QNR_QUESTION_DRAFT_UPDATED: 'Frageentwurf geändert',
  QNR_QUESTION_VERSION_CREATED: 'Neue Frageversion angelegt',
  QNR_QUESTION_PUBLISHED: 'Frageversion veröffentlicht',
  QNR_QUESTION_DRAFT_DISCARDED: 'Frageentwurf verworfen',
  QNR_QUESTION_ARCHIVED: 'Frage archiviert',
  QNR_QUESTION_REACTIVATED: 'Frage reaktiviert',
  QNR_QUESTIONNAIRE_CREATED: 'Fragebogen angelegt',
  QNR_QUESTIONNAIRE_DRAFT_UPDATED: 'Fragebogenentwurf geändert',
  QNR_QUESTIONNAIRE_VERSION_CREATED: 'Neue Fragebogenversion angelegt',
  QNR_QUESTIONNAIRE_PUBLISHED: 'Fragebogen veröffentlicht',
  QNR_COMPARABILITY_REQUESTED: 'Vergleichbarkeit beantragt',
  QNR_COMPARABILITY_APPROVED: 'Vergleichbarkeit genehmigt (Vier-Augen)',
  QNR_COMPARABILITY_REJECTED: 'Vergleichbarkeit abgelehnt',
};

export function actionLabel(action: string): string {
  return ACTIONS[action] ?? action;
}

export const CHANGE_KIND: Record<string, string> = {
  CREATE: 'Angelegt',
  UPDATE: 'Geändert',
  MOVE: 'Verschoben',
  ARCHIVE: 'Archiviert',
};

export const SIZE_BANDS = ['1-4', '5-9', '10-14', '15-19', '20+'];

/** Übersetzt Fehlercodes des Servers in verständliche Meldungen (Fallback: Servertext). */
export function errorText(code: string, message: string): string {
  const map: Record<string, string> = {
    ACCESS_DENIED: 'Dafür fehlt Ihnen die Berechtigung in diesem Bereich.',
    SOD_1: 'Unvereinbar: Technische Administration und Ergebniszugriff (SoD-1).',
    SOD_2: 'Unvereinbar: Datenschutzkonfiguration und Ergebniszugriff im selben Bereich (SoD-2).',
    SOD_5: 'Unvereinbar: Ausgabe von Zugangscodes und Ergebniszugriff im selben Bereich (SoD-5).',
    SELF_ASSIGNMENT: 'Sie können sich selbst keine Rollen zuweisen.',
  };
  return map[code] ?? message;
}
