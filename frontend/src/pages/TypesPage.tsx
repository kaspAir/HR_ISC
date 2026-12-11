import { useState } from 'react';
import { api, type Me, type OrgType } from '../api';
import { hasTenantWide } from '../model';
import { Badge, Dialog, Empty, Field, Notice, Panel, useLoad, useSubmit } from '../ui';

export function TypesPage({ me }: { me: Me }) {
  const types = useLoad(() => api.get<OrgType[]>('/api/org/types'), []);
  const [editing, setEditing] = useState<OrgType | 'new' | null>(null);
  const canEdit = hasTenantWide(me, 'ORG_EDIT');

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>Einheitstypen</h1>
          <p className="subtitle">
            Bezeichnungen der Organisationsebenen sind Konfiguration, nicht Programmcode (ARC-01). Die Anzahl der Ebenen ist nicht vorgegeben.
          </p>
        </div>
        {canEdit && (
          <button className="btn btn-primary" onClick={() => setEditing('new')}>
            + Typ anlegen
          </button>
        )}
      </div>
      {types.error && <Notice kind="error">{types.error}</Notice>}
      <Panel title="Konfigurierte Typen">
        {(types.data ?? []).length === 0 ? (
          <Empty>Noch keine Typen konfiguriert.</Empty>
        ) : (
          <table className="table">
            <thead>
              <tr>
                <th>Reihenfolge</th>
                <th>Schlüssel</th>
                <th>Bezeichnung DE</th>
                <th>FR / IT / EN</th>
                <th>Befragungseinheit möglich</th>
                <th>Status</th>
                {canEdit && <th />}
              </tr>
            </thead>
            <tbody>
              {(types.data ?? []).map((t) => (
                <tr key={t.id}>
                  <td>{t.sortOrder}</td>
                  <td>
                    <code>{t.key}</code>
                  </td>
                  <td>{t.labelDe}</td>
                  <td className="muted">{[t.labelFr, t.labelIt, t.labelEn].map((x) => x || '–').join(' / ')}</td>
                  <td>{t.maySurveyUnit ? 'ja' : 'nein'}</td>
                  <td>{t.active ? <Badge tone="ok">aktiv</Badge> : <Badge tone="muted">inaktiv</Badge>}</td>
                  {canEdit && (
                    <td className="right">
                      <button className="btn btn-small" onClick={() => setEditing(t)}>
                        Bearbeiten
                      </button>
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </Panel>
      {editing && (
        <TypeDialog
          type={editing === 'new' ? null : editing}
          onClose={() => setEditing(null)}
          onDone={() => {
            setEditing(null);
            types.reload();
          }}
        />
      )}
    </div>
  );
}

function TypeDialog({ type, onClose, onDone }: { type: OrgType | null; onClose: () => void; onDone: () => void }) {
  const [t, setT] = useState<OrgType>(
    type ?? { id: '', key: '', labelDe: '', labelFr: '', labelIt: '', labelEn: '', maySurveyUnit: false, sortOrder: 10, active: true },
  );
  const set = <K extends keyof OrgType>(k: K, v: OrgType[K]) => setT((x) => ({ ...x, [k]: v }));
  const { busy, error, submit } = useSubmit(async () => {
    if (type) await api.put(`/api/org/types/${type.id}`, t);
    else await api.post('/api/org/types', t);
    onDone();
  });
  return (
    <Dialog title={type ? `Typ «${type.labelDe}» bearbeiten` : 'Typ anlegen'} onClose={onClose}>
      <form className="form" onSubmit={submit}>
        <div className="row">
          <Field label="Schlüssel" hint="A–Z, 0–9, _ · nicht änderbar">
            <input value={t.key} onChange={(e) => set('key', e.target.value.toUpperCase())} disabled={!!type} required pattern="[A-Z0-9_]{2,40}" />
          </Field>
          <Field label="Reihenfolge">
            <input type="number" value={t.sortOrder} onChange={(e) => set('sortOrder', Number(e.target.value))} />
          </Field>
        </div>
        <Field label="Bezeichnung Deutsch">
          <input value={t.labelDe} onChange={(e) => set('labelDe', e.target.value)} required />
        </Field>
        <div className="row three">
          <Field label="Französisch">
            <input value={t.labelFr ?? ''} onChange={(e) => set('labelFr', e.target.value)} />
          </Field>
          <Field label="Italienisch">
            <input value={t.labelIt ?? ''} onChange={(e) => set('labelIt', e.target.value)} />
          </Field>
          <Field label="Englisch">
            <input value={t.labelEn ?? ''} onChange={(e) => set('labelEn', e.target.value)} />
          </Field>
        </div>
        <label className="check">
          <input type="checkbox" checked={t.maySurveyUnit} onChange={(e) => set('maySurveyUnit', e.target.checked)} /> Kann Befragungseinheit sein (z. B. Teams)
        </label>
        {type && (
          <label className="check">
            <input type="checkbox" checked={t.active} onChange={(e) => set('active', e.target.checked)} /> Aktiv (inaktive Typen sind für neue Einheiten nicht wählbar)
          </label>
        )}
        {error && <Notice kind="error">{error}</Notice>}
        <div className="form-actions">
          <button type="button" className="btn" onClick={onClose}>
            Abbrechen
          </button>
          <button className="btn btn-primary" disabled={busy}>
            Speichern
          </button>
        </div>
      </form>
    </Dialog>
  );
}
