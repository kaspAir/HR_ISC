import { useMemo, useState } from 'react';
import { api, type Me, type OrgType, type OrgUnit } from '../api';
import {
  buildTree,
  CHANGE_KIND,
  descendantIds,
  flatten,
  formatDate,
  hasTenantWide,
  matchesFilter,
  pathTo,
  SIZE_BANDS,
  todayIso,
  typeLabel,
  type TreeNode,
} from '../model';
import { Badge, Dialog, Empty, Field, Notice, Panel, useLoad, useSubmit } from '../ui';

type Mode = { kind: 'create'; parent: OrgUnit | null } | { kind: 'edit' | 'move' | 'archive'; unit: OrgUnit } | null;

export function StructurePage({ me }: { me: Me }) {
  const [date, setDate] = useState(todayIso());
  const [selected, setSelected] = useState<string | null>(null);
  const [filter, setFilter] = useState('');
  const [collapsed, setCollapsed] = useState<Set<string>>(new Set());
  const [mode, setMode] = useState<Mode>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [revision, setRevision] = useState(0);

  const types = useLoad(() => api.get<OrgType[]>('/api/org/types'), []);
  const units = useLoad(() => api.get<OrgUnit[]>(`/api/org/units?date=${date}`), [date]);

  const typeOrder = useMemo(() => new Map((types.data ?? []).map((t) => [t.id, t.sortOrder])), [types.data]);
  const tree = useMemo(() => buildTree(units.data ?? [], typeOrder), [units.data, typeOrder]);
  const keep = useMemo(() => matchesFilter(tree, filter), [tree, filter]);
  const unit = units.data?.find((u) => u.id === selected) ?? null;
  const isToday = date === todayIso();
  const canCreateRoot = hasTenantWide(me, 'ORG_EDIT');

  const done = (text: string) => {
    setMode(null);
    setMessage(text);
    setRevision((r) => r + 1);
    units.reload();
  };

  const toggle = (id: string) =>
    setCollapsed((c) => {
      const n = new Set(c);
      if (n.has(id)) n.delete(id);
      else n.add(id);
      return n;
    });

  const renderNode = (n: TreeNode) => {
    if (filter && !keep.has(n.unit.id)) return null;
    const open = filter ? true : !collapsed.has(n.unit.id);
    return (
      <li key={n.unit.id}>
        <div className={`tree-row ${selected === n.unit.id ? 'selected' : ''} ${n.unit.status === 'ARCHIVED' ? 'archived' : ''}`}>
          {n.children.length > 0 ? (
            <button className="twisty" onClick={() => toggle(n.unit.id)} aria-label={open ? 'Zuklappen' : 'Aufklappen'} aria-expanded={open}>
              {open ? '▾' : '▸'}
            </button>
          ) : (
            <span className="twisty-spacer" />
          )}
          <button className="tree-label" onClick={() => setSelected(n.unit.id)}>
            <span className="tree-name">{n.unit.name}</span>
            <span className="tree-type">{typeLabel(types.data ?? [], n.unit.typeId)}</span>
            {n.unit.sizeBand && <span className="tree-size">{n.unit.sizeBand}</span>}
            {n.unit.status === 'ARCHIVED' && <Badge tone="muted">archiviert</Badge>}
          </button>
        </div>
        {open && n.children.length > 0 && <ul>{n.children.map(renderNode)}</ul>}
      </li>
    );
  };

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>Organisation</h1>
          <p className="subtitle">Hierarchie mit beliebig vielen Ebenen. Änderungen gelten ab Stichtag und bleiben historisiert.</p>
        </div>
        <div className="toolbar">
          <Field label="Stichtag">
            <input type="date" value={date} onChange={(e) => e.target.value && setDate(e.target.value)} />
          </Field>
          {canCreateRoot && (
            <button className="btn btn-primary" onClick={() => setMode({ kind: 'create', parent: null })} disabled={!isToday}>
              + Oberste Einheit
            </button>
          )}
        </div>
      </div>
      {!isToday && <Notice kind="warn">Ansicht zum Stichtag {formatDate(date)}. Änderungen sind nur in der heutigen Ansicht möglich.</Notice>}
      {message && <Notice kind="success">{message}</Notice>}
      {(units.error || types.error) && <Notice kind="error">{units.error ?? types.error}</Notice>}

      <div className="split">
        <Panel
          title={`Struktur (${units.data?.length ?? 0} Einheiten)`}
          actions={<input className="search" placeholder="Suchen …" value={filter} onChange={(e) => setFilter(e.target.value)} aria-label="Einheiten durchsuchen" />}
        >
          {units.loading && !units.data ? <Empty>Wird geladen …</Empty> : tree.length === 0 ? <Empty>Keine Einheiten in Ihrem Bereich.</Empty> : <ul className="tree">{tree.map(renderNode)}</ul>}
        </Panel>

        <div className="detail-col">
          {unit ? (
            <UnitDetail
              unit={unit}
              units={units.data ?? []}
              types={types.data ?? []}
              editable={unit.canEdit && unit.status === 'ACTIVE' && isToday}
              revision={revision}
              onMode={setMode}
            />
          ) : (
            <Panel title="Details">
              <Empty>Wählen Sie links eine Einheit aus.</Empty>
            </Panel>
          )}
        </div>
      </div>

      {mode && (
        <UnitDialog
          mode={mode}
          units={units.data ?? []}
          types={(types.data ?? []).filter((t) => t.active)}
          onClose={() => setMode(null)}
          onDone={done}
        />
      )}
    </div>
  );
}

function UnitDetail({ unit, units, types, editable, revision, onMode }: { unit: OrgUnit; units: OrgUnit[]; types: OrgType[]; editable: boolean; revision: number; onMode: (m: Mode) => void }) {
  const history = useLoad(() => api.get<OrgUnit[]>(`/api/org/units/${unit.id}/history`), [unit.id, unit.versionId, revision]);
  const path = pathTo(units, unit.id);
  return (
    <>
      <Panel
        title={unit.name}
        actions={
          editable && (
            <>
              <button className="btn" onClick={() => onMode({ kind: 'create', parent: unit })}>+ Untereinheit</button>
              <button className="btn" onClick={() => onMode({ kind: 'edit', unit })}>Bearbeiten</button>
              <button className="btn" onClick={() => onMode({ kind: 'move', unit })}>Verschieben</button>
              <button className="btn btn-danger" onClick={() => onMode({ kind: 'archive', unit })}>Archivieren</button>
            </>
          )
        }
      >
        <nav className="breadcrumb" aria-label="Pfad">
          {path.map((p, i) => (
            <span key={p.id}>
              {i > 0 && <span className="sep">›</span>}
              {p.name}
            </span>
          ))}
        </nav>
        <dl className="facts">
          <dt>Typ</dt>
          <dd>{typeLabel(types, unit.typeId)}</dd>
          <dt>Status</dt>
          <dd>{unit.status === 'ACTIVE' ? <Badge tone="ok">aktiv</Badge> : <Badge tone="muted">archiviert</Badge>}</dd>
          <dt>Gültig seit</dt>
          <dd>{formatDate(unit.validFrom)}{unit.validTo && ` bis ${formatDate(unit.validTo)}`}</dd>
          <dt>Externe Referenz</dt>
          <dd>{unit.externalRef ?? '–'}</dd>
          <dt>Grössenband</dt>
          <dd>{unit.sizeBand ? `${unit.sizeBand} Personen` : '–'}</dd>
        </dl>
        {!unit.canEdit && <p className="hint">Nur lesend – Sie besitzen für diese Einheit kein Bearbeitungsrecht.</p>}
      </Panel>
      <Panel title="Historie">
        {history.error && <Notice kind="error">{history.error}</Notice>}
        <ol className="timeline">
          {(history.data ?? []).slice().reverse().map((v) => (
            <li key={v.versionId}>
              <div className="tl-date">
                {formatDate(v.validFrom)} – {v.validTo ? formatDate(v.validTo) : 'offen'}
              </div>
              <div className="tl-body">
                <strong>{CHANGE_KIND[v.changeKind] ?? v.changeKind}</strong>: {v.name}
                <span className="muted"> · {typeLabel(types, v.typeId)} · übergeordnet: {units.find((u) => u.id === v.parentId)?.name ?? (v.parentId ? 'ausserhalb Ihres Bereichs' : 'keine (oberste Ebene)')}</span>
                {v.status === 'ARCHIVED' && <Badge tone="muted">archiviert</Badge>}
                {v.changeReason && <div className="tl-reason">Begründung: {v.changeReason}</div>}
              </div>
            </li>
          ))}
        </ol>
      </Panel>
    </>
  );
}

function UnitDialog({ mode, units, types, onClose, onDone }: { mode: NonNullable<Mode>; units: OrgUnit[]; types: OrgType[]; onClose: () => void; onDone: (msg: string) => void }) {
  const base = mode.kind === 'create' ? null : mode.unit;
  const [name, setName] = useState(base?.name ?? '');
  const [typeId, setTypeId] = useState(base?.typeId ?? types[0]?.id ?? '');
  const [externalRef, setExternalRef] = useState(base?.externalRef ?? '');
  const [sizeBand, setSizeBand] = useState(base?.sizeBand ?? '');
  const [effectiveDate, setEffectiveDate] = useState(todayIso());
  const [reason, setReason] = useState('');
  const [newParent, setNewParent] = useState(base?.parentId ?? '');

  const excluded = base ? descendantIds(units, base.id) : new Set<string>();
  const parentOptions = flatten(buildTree(units)).filter((n) => !excluded.has(n.unit.id) && n.unit.status === 'ACTIVE' && n.unit.canEdit);

  const { busy, error, submit } = useSubmit(async () => {
    const content = { typeId, name, externalRef: externalRef || null, sizeBand: sizeBand || null, effectiveDate, reason: reason || null };
    if (mode.kind === 'create') {
      await api.post('/api/org/units', { ...content, parentId: mode.parent?.id ?? null });
      onDone(`«${name}» wurde angelegt.`);
    } else if (mode.kind === 'edit') {
      await api.put(`/api/org/units/${mode.unit.id}`, content);
      onDone(`«${name}» wurde geändert (gültig ab ${formatDate(effectiveDate)}).`);
    } else if (mode.kind === 'move') {
      await api.post(`/api/org/units/${mode.unit.id}/move`, { newParentId: newParent || null, effectiveDate, reason: reason || null });
      onDone(`«${mode.unit.name}» wurde verschoben (gültig ab ${formatDate(effectiveDate)}).`);
    } else {
      await api.post(`/api/org/units/${mode.unit.id}/archive`, { effectiveDate, reason: reason || null });
      onDone(`«${mode.unit.name}» wurde archiviert (ab ${formatDate(effectiveDate)}).`);
    }
  });

  const title =
    mode.kind === 'create'
      ? mode.parent
        ? `Untereinheit von «${mode.parent.name}» anlegen`
        : 'Oberste Einheit anlegen'
      : mode.kind === 'edit'
        ? `«${mode.unit.name}» bearbeiten`
        : mode.kind === 'move'
          ? `«${mode.unit.name}» verschieben`
          : `«${mode.unit.name}» archivieren`;

  return (
    <Dialog title={title} onClose={onClose}>
      <form onSubmit={submit} className="form">
        {(mode.kind === 'create' || mode.kind === 'edit') && (
          <>
            <Field label="Name">
              <input value={name} onChange={(e) => setName(e.target.value)} required maxLength={200} autoFocus />
            </Field>
            <Field label="Typ" hint="Typen werden unter «Einheitstypen» konfiguriert.">
              <select value={typeId} onChange={(e) => setTypeId(e.target.value)} required>
                {types.map((t) => (
                  <option key={t.id} value={t.id}>
                    {t.labelDe}
                  </option>
                ))}
              </select>
            </Field>
            <div className="row">
              <Field label="Externe Referenz (optional)">
                <input value={externalRef} onChange={(e) => setExternalRef(e.target.value)} maxLength={100} />
              </Field>
              <Field label="Grössenband (optional)" hint="Nur als Band, keine Personendaten.">
                <select value={sizeBand} onChange={(e) => setSizeBand(e.target.value)}>
                  <option value="">–</option>
                  {SIZE_BANDS.map((b) => (
                    <option key={b} value={b}>
                      {b} Personen
                    </option>
                  ))}
                </select>
              </Field>
            </div>
          </>
        )}
        {mode.kind === 'move' && (
          <Field label="Neue übergeordnete Einheit" hint="Die eigene Einheit und ihre Untereinheiten sind ausgeschlossen. Zyklen werden serverseitig verhindert.">
            <select value={newParent} onChange={(e) => setNewParent(e.target.value)}>
              <option value="">– oberste Ebene –</option>
              {parentOptions.map((n) => (
                <option key={n.unit.id} value={n.unit.id}>
                  {'  '.repeat(n.depth)}
                  {n.unit.name}
                </option>
              ))}
            </select>
          </Field>
        )}
        {mode.kind === 'archive' && (
          <Notice kind="warn">Archivierte Einheiten bleiben in der Historie erhalten, können aber nicht mehr geändert werden. Untereinheiten müssen vorher verschoben oder archiviert werden.</Notice>
        )}
        <div className="row">
          <Field label="Gültig ab" hint="Rückwirkende Änderungen sind nicht zulässig.">
            <input type="date" value={effectiveDate} min={todayIso()} onChange={(e) => setEffectiveDate(e.target.value)} required />
          </Field>
          <Field label="Begründung (für die Historie)">
            <input value={reason} onChange={(e) => setReason(e.target.value)} maxLength={500} placeholder="z. B. Reorganisation 2027" />
          </Field>
        </div>
        {error && <Notice kind="error">{error}</Notice>}
        <div className="form-actions">
          <button type="button" className="btn" onClick={onClose}>
            Abbrechen
          </button>
          <button type="submit" className={`btn ${mode.kind === 'archive' ? 'btn-danger' : 'btn-primary'}`} disabled={busy}>
            {busy ? 'Speichern …' : mode.kind === 'archive' ? 'Archivieren' : 'Speichern'}
          </button>
        </div>
      </form>
    </Dialog>
  );
}
