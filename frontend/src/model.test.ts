import { describe, expect, it } from 'vitest';
import type { Me, OrgUnit } from './api';
import { buildTree, descendantIds, flatten, formatDate, hasAnywhere, hasTenantWide, matchesFilter, pathTo, scopeLabel } from './model';

const u = (id: string, parentId: string | null, name = id, typeId = 't'): OrgUnit => ({
  id,
  versionId: `v-${id}`,
  parentId,
  typeId,
  name,
  externalRef: null,
  sizeBand: null,
  status: 'ACTIVE',
  validFrom: '2026-01-01',
  validTo: null,
  changeKind: 'CREATE',
  changeReason: null,
  canEdit: false,
});

describe('Baumaufbau', () => {
  const units = [u('b', 'a', 'Beta'), u('a', null, 'Alpha'), u('c', 'a', 'Charlie'), u('d', 'c', 'Delta'), u('x', 'unsichtbar', 'Xenon')];

  it('baut Wald, sortiert und setzt Tiefe', () => {
    const tree = buildTree(units);
    expect(tree.map((n) => n.unit.id)).toEqual(['a', 'x']);
    expect(tree[0].children.map((n) => n.unit.name)).toEqual(['Beta', 'Charlie']);
    expect(flatten(tree).map((n) => `${n.unit.id}:${n.depth}`)).toEqual(['a:0', 'b:1', 'c:1', 'd:2', 'x:0']);
  });

  it('übersteht fehlerhafte Zyklen in Daten', () => {
    const tree = buildTree([u('p', 'q'), u('q', 'p')]);
    expect(flatten(tree).length).toBeLessThanOrEqual(2);
  });

  it('findet Nachfahren und Pfad', () => {
    expect([...descendantIds(units, 'a')].sort()).toEqual(['a', 'b', 'c', 'd']);
    expect(pathTo(units, 'd').map((x) => x.id)).toEqual(['a', 'c', 'd']);
  });

  it('Filter behält Vorfahren von Treffern', () => {
    const keep = matchesFilter(buildTree(units), 'delt');
    expect([...keep].sort()).toEqual(['a', 'c', 'd']);
  });
});

describe('Rechteanzeige', () => {
  const me: Me = {
    id: '1',
    username: 'x',
    displayName: 'X',
    grants: [
      { assignmentId: 'g1', roleKey: 'LEADER', permissions: ['ORG_READ'], orgUnitId: 'a', includeDescendants: true, validFrom: '2026-01-01', validTo: null, activeToday: true },
      { assignmentId: 'g2', roleKey: 'AUDITOR', permissions: ['AUDIT_READ'], orgUnitId: null, includeDescendants: false, validFrom: '2027-01-01', validTo: null, activeToday: false },
    ],
  };
  it('berücksichtigt Geltungsbereich und Gültigkeit', () => {
    expect(hasAnywhere(me, 'ORG_READ')).toBe(true);
    expect(hasTenantWide(me, 'ORG_READ')).toBe(false);
    expect(hasAnywhere(me, 'AUDIT_READ')).toBe(false);
  });
  it('beschriftet Geltungsbereiche', () => {
    expect(scopeLabel({ orgUnitId: null, includeDescendants: false }, [])).toBe('Gesamter Mandant');
    expect(scopeLabel({ orgUnitId: 'a', includeDescendants: true }, [u('a', null, 'Alpha')])).toBe('Alpha inkl. Untereinheiten');
  });
});

describe('Formatierung', () => {
  it('formatiert Datum schweizerisch', () => {
    expect(formatDate('2026-12-11')).toBe('11.12.2026');
    expect(formatDate(null)).toBe('–');
  });
});
