import { useState } from 'react';
import { api, type Me, type PermissionInfo, type Role } from '../api';
import { hasTenantWide } from '../model';
import { Badge, Dialog, Field, Notice, Panel, useLoad, useSubmit } from '../ui';

export function RolesPage({ me }: { me: Me }) {
  const roles = useLoad(() => api.get<Role[]>('/api/iam/roles'), []);
  const perms = useLoad(() => api.get<PermissionInfo[]>('/api/iam/permissions').catch(() => [] as PermissionInfo[]), []);
  const [editing, setEditing] = useState<Role | 'new' | null>(null);
  const canEdit = hasTenantWide(me, 'IAM_ROLE_EDIT');
  const held = new Set(me.grants.map((g) => g.roleKey));

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>Rollen</h1>
          <p className="subtitle">Rollen sind konfigurierbare Bündel aus einem festen Rechtekatalog. Vorlagen sind organisationsneutral und anpassbar.</p>
        </div>
        {canEdit && (
          <button className="btn btn-primary" onClick={() => setEditing('new')}>
            + Rolle anlegen
          </button>
        )}
      </div>
      {roles.error && <Notice kind="error">{roles.error}</Notice>}
      <div className="cards">
        {(roles.data ?? []).map((r) => (
          <Panel
            key={r.id}
            title={
              <>
                {r.name} {r.template && <Badge tone="muted">Vorlage</Badge>} {held.has(r.key) && <Badge tone="accent">eigene Rolle</Badge>}
              </>
            }
            actions={
              canEdit &&
              !held.has(r.key) && (
                <button className="btn btn-small" onClick={() => setEditing(r)}>
                  Bearbeiten
                </button>
              )
            }
          >
            <p className="muted small">
              <code>{r.key}</code>
              {r.description && ` · ${r.description}`}
            </p>
            <div className="chips">
              {r.permissions.length === 0 ? <span className="muted">keine Rechte</span> : r.permissions.map((p) => <span key={p} className={`chip ${p.startsWith('RESULT') ? 'chip-strong' : ''}`}>{p}</span>)}
            </div>
          </Panel>
        ))}
      </div>
      {editing && (
        <RoleDialog
          role={editing === 'new' ? null : editing}
          catalog={perms.data ?? []}
          onClose={() => setEditing(null)}
          onDone={() => {
            setEditing(null);
            roles.reload();
          }}
        />
      )}
    </div>
  );
}

function RoleDialog({ role, catalog, onClose, onDone }: { role: Role | null; catalog: PermissionInfo[]; onClose: () => void; onDone: () => void }) {
  const [key, setKey] = useState(role?.key ?? '');
  const [name, setName] = useState(role?.name ?? '');
  const [description, setDescription] = useState(role?.description ?? '');
  const [selected, setSelected] = useState<Set<string>>(new Set(role?.permissions ?? []));
  const domains = [...new Set(catalog.map((p) => p.domain))];
  const { busy, error, submit } = useSubmit(async () => {
    const body = { key, name, description: description || null, permissions: [...selected] };
    if (role) await api.put(`/api/iam/roles/${role.id}`, body);
    else await api.post('/api/iam/roles', body);
    onDone();
  });
  const toggle = (p: string) =>
    setSelected((s) => {
      const n = new Set(s);
      if (n.has(p)) n.delete(p);
      else n.add(p);
      return n;
    });
  return (
    <Dialog title={role ? `Rolle «${role.name}» bearbeiten` : 'Rolle anlegen'} onClose={onClose}>
      <form className="form" onSubmit={submit}>
        <div className="row">
          <Field label="Schlüssel">
            <input value={key} onChange={(e) => setKey(e.target.value.toUpperCase())} disabled={!!role} required pattern="[A-Z0-9_]{2,40}" />
          </Field>
          <Field label="Name">
            <input value={name} onChange={(e) => setName(e.target.value)} required />
          </Field>
        </div>
        <Field label="Beschreibung">
          <input value={description} onChange={(e) => setDescription(e.target.value)} />
        </Field>
        <div className="perm-grid">
          {domains.map((d) => (
            <fieldset key={d}>
              <legend>{d}</legend>
              {catalog
                .filter((p) => p.domain === d)
                .map((p) => (
                  <label key={p.key} className="check" title={p.description}>
                    <input type="checkbox" checked={selected.has(p.key)} onChange={() => toggle(p.key)} /> <code>{p.key}</code>
                    <span className="muted small"> {p.description}</span>
                  </label>
                ))}
            </fieldset>
          ))}
        </div>
        <Notice>Änderungen werden abgelehnt, wenn bestehende Inhaberinnen und Inhaber dadurch unvereinbare Rechte erhielten (SoD).</Notice>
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
