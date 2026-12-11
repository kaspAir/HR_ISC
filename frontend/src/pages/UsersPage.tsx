import { useMemo, useState } from 'react';
import { api, type Assignment, type LookupResult, type Me, type OrgUnit, type Role, type SodEntry, type User } from '../api';
import { buildTree, flatten, formatDate, hasAnywhere, hasTenantWide, scopeLabel, todayIso } from '../model';
import { Badge, Dialog, Empty, Field, Notice, Panel, useLoad, useSubmit } from '../ui';

export function UsersPage({ me }: { me: Me }) {
  const users = useLoad(() => api.get<User[]>('/api/iam/users'), []);
  const canAssign = hasAnywhere(me, 'IAM_ASSIGN');
  const roles = useLoad(() => (canAssign ? api.get<Role[]>('/api/iam/roles') : Promise.resolve([] as Role[])), [canAssign]);
  const units = useLoad(() => api.get<OrgUnit[]>('/api/org/units'), []);
  const tenantAdmin = hasTenantWide(me, 'IAM_ASSIGN');
  const sod = useLoad(() => (tenantAdmin ? api.get<SodEntry[]>('/api/iam/sod-report') : Promise.resolve([])), [tenantAdmin]);
  const [selected, setSelected] = useState<string | null>(null);
  const [filter, setFilter] = useState('');
  const [creating, setCreating] = useState(false);

  const [found, setFound] = useState<User[]>([]);
  const all = [...(users.data ?? []), ...found.filter((f) => !(users.data ?? []).some((u) => u.id === f.id))];
  const list = all.filter((u) => `${u.displayName} ${u.username}`.toLowerCase().includes(filter.toLowerCase()));
  const user = all.find((u) => u.id === selected) ?? null;
  const [lookup, setLookup] = useState('');
  const search = useSubmit(async () => {
    const r = await api.get<LookupResult>(`/api/iam/users/lookup?username=${encodeURIComponent(lookup.trim().toLowerCase())}`);
    const u: User = { ...r, email: null };
    setFound((f) => [...f.filter((x) => x.id !== u.id), u]);
    setSelected(u.id);
    setLookup('');
  });

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>Benutzer &amp; Berechtigungen</h1>
          <p className="subtitle">
            Rollen werden je Organisationseinheit vergeben, optional mit Vererbung auf Untereinheiten. Unvereinbare Kombinationen werden serverseitig abgelehnt.
          </p>
        </div>
        <button className="btn btn-primary" onClick={() => setCreating(true)}>
          + Benutzer erfassen
        </button>
      </div>
      {(sod.data ?? []).length > 0 && (
        <Notice kind="warn">
          <strong>Unvereinbarkeiten im Bestand:</strong>{' '}
          {(sod.data ?? []).map((s) => `${s.username} (${s.violations.map((v) => v.rule).join(', ')})`).join(' · ')}
        </Notice>
      )}
      {users.error && <Notice kind="error">{users.error}</Notice>}
      <div className="split narrow-left">
        <Panel title={`Benutzer (${users.data?.length ?? 0})`} actions={<input className="search" placeholder="Suchen …" value={filter} onChange={(e) => setFilter(e.target.value)} aria-label="Benutzer suchen" />}>
          <ul className="list">
            {list.map((u) => (
              <li key={u.id}>
                <button className={`list-item ${selected === u.id ? 'selected' : ''}`} onClick={() => setSelected(u.id)}>
                  <span className="li-title">{u.displayName}</span>
                  <span className="li-sub">
                    {u.username}
                    {u.status === 'DISABLED' && <Badge tone="muted">deaktiviert</Badge>}
                    {!u.linked && <Badge tone="warn">noch nie angemeldet</Badge>}
                  </span>
                </button>
              </li>
            ))}
          </ul>
          <form className="lookup" onSubmit={search.submit}>
            <Field label="Bestehendes Konto eines anderen Bereichs" hint="Exakter Benutzername – fremde Konten werden nicht aufgelistet.">
              <input value={lookup} onChange={(e) => setLookup(e.target.value)} placeholder="benutzername" />
            </Field>
            <button className="btn" disabled={search.busy || !lookup.trim()}>Suchen</button>
          </form>
          {search.error && <Notice kind="error">{search.error.includes('nicht gefunden') ? 'Kein Konto mit diesem Benutzernamen.' : search.error}</Notice>}
        </Panel>
        <div className="detail-col">
          {user ? (
            <UserDetail key={user.id} user={user} me={me} roles={roles.data ?? []} units={units.data ?? []} onChanged={() => { users.reload(); sod.reload(); }} />
          ) : (
            <Panel title="Details">
              <Empty>Wählen Sie links einen Benutzer aus.</Empty>
            </Panel>
          )}
        </div>
      </div>
      {creating && (
        <CreateUserDialog
          userAdmin={hasTenantWide(me, 'IAM_USER_ADMIN')}
          onClose={() => setCreating(false)}
          onDone={(u) => {
            setCreating(false);
            users.reload();
            setSelected(u.id);
          }}
        />
      )}
    </div>
  );
}

function UserDetail({ user, me, roles, units, onChanged }: { user: User; me: Me; roles: Role[]; units: OrgUnit[]; onChanged: () => void }) {
  const canAssign = hasAnywhere(me, 'IAM_ASSIGN');
  const assignments = useLoad(
    () => (canAssign ? api.get<Assignment[]>(`/api/iam/assignments?userId=${user.id}`) : Promise.resolve([] as Assignment[])),
    [user.id, canAssign],
  );
  const [adding, setAdding] = useState(false);
  const [msg, setMsg] = useState<string | null>(null);
  const toggleStatus = useSubmit(async () => {
    await api.put(`/api/iam/users/${user.id}`, { status: user.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE' });
    onChanged();
  });
  const [assigningIdentity, setAssigningIdentity] = useState(false);
  const revoke = async (a: Assignment) => {
    setMsg(null);
    try {
      await api.post(`/api/iam/assignments/${a.id}/revoke`);
      setMsg('Zuweisung widerrufen.');
      assignments.reload();
      onChanged();
    } catch (e) {
      setMsg(e instanceof Error ? e.message : String(e));
    }
  };
  const roleName = (id: string) => roles.find((r) => r.id === id)?.name ?? '–';
  const isMe = user.id === me.id;
  const today = todayIso();

  return (
    <>
      <Panel
        title={user.displayName}
        actions={
          user.administrable && (
            <>
              {!user.linked && (
                <button className="btn" onClick={() => setAssigningIdentity(true)}>
                  Identität zuordnen
                </button>
              )}
              {!isMe && (
                <button className={`btn ${user.status === 'ACTIVE' ? 'btn-danger' : ''}`} onClick={() => toggleStatus.submit()} disabled={toggleStatus.busy}>
                  {user.status === 'ACTIVE' ? 'Deaktivieren' : 'Aktivieren'}
                </button>
              )}
            </>
          )
        }
      >
        <dl className="facts">
          <dt>Benutzername</dt>
          <dd><code>{user.username}</code></dd>
          <dt>Status</dt>
          <dd>{user.status === undefined ? '–' : user.status === 'ACTIVE' ? <Badge tone="ok">aktiv</Badge> : <Badge tone="muted">deaktiviert</Badge>}</dd>
          <dt>Identität</dt>
          <dd>{user.linked === undefined ? '–' : user.linked ? 'zugeordnet' : 'noch nicht zugeordnet'}</dd>
          {user.administrable && (
            <>
              <dt>E-Mail</dt>
              <dd>{user.email ?? '–'}</dd>
            </>
          )}
        </dl>
        {!user.administrable && (
          <p className="hint">
            {user.manageable === false || user.manageable === undefined
              ? 'Dieses Konto hat auch Zuweisungen ausserhalb Ihres Bereichs. Sie können Rollen nur in Ihrem Bereich zuweisen.'
              : 'Deaktivierung, E-Mail und Identitätszuordnung sind der mandantenweiten Benutzeradministration vorbehalten.'}
          </p>
        )}
        {toggleStatus.error && <Notice kind="error">{toggleStatus.error}</Notice>}
      </Panel>
      {assigningIdentity && (
        <IdentityDialog
          user={user}
          onClose={() => setAssigningIdentity(false)}
          onDone={() => {
            setAssigningIdentity(false);
            onChanged();
          }}
        />
      )}
      <Panel
        title="Rollenzuweisungen"
        actions={
          !isMe && canAssign && (
            <button className="btn btn-primary" onClick={() => setAdding(true)} disabled={user.status !== 'ACTIVE'}>
              + Rolle zuweisen
            </button>
          )
        }
      >
        {isMe && <p className="hint">Eigene Zuweisungen können nicht selbst geändert werden (SoD-3).</p>}
        {msg && <Notice>{msg}</Notice>}
        {assignments.error && <Notice kind="error">{assignments.error}</Notice>}
        {(assignments.data ?? []).length === 0 ? (
          <Empty>Keine sichtbaren Zuweisungen.</Empty>
        ) : (
          <table className="table">
            <thead>
              <tr>
                <th>Rolle</th>
                <th>Geltungsbereich</th>
                <th>Gültigkeit</th>
                <th>Status</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {(assignments.data ?? []).map((a) => {
                const expired = a.validTo !== null && a.validTo <= today;
                const future = a.validFrom > today;
                return (
                  <tr key={a.id} className={a.revoked || expired ? 'dim' : ''}>
                    <td>{roleName(a.roleId)}</td>
                    <td>{scopeLabel(a, units)}</td>
                    <td>
                      {formatDate(a.validFrom)} – {a.validTo ? formatDate(a.validTo) : 'unbefristet'}
                    </td>
                    <td>
                      {a.revoked ? <Badge tone="muted">widerrufen</Badge> : expired ? <Badge tone="muted">abgelaufen</Badge> : future ? <Badge tone="warn">künftig</Badge> : <Badge tone="ok">wirksam</Badge>}
                    </td>
                    <td className="right">
                      {!a.revoked && !isMe && (
                        <button className="btn btn-small" onClick={() => revoke(a)}>
                          Widerrufen
                        </button>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        )}
      </Panel>
      {adding && (
        <AssignDialog
          user={user}
          roles={roles}
          units={units}
          me={me}
          onClose={() => setAdding(false)}
          onDone={() => {
            setAdding(false);
            setMsg('Rolle zugewiesen.');
            assignments.reload();
            onChanged();
          }}
        />
      )}
    </>
  );
}

function AssignDialog({ user, roles, units, me, onClose, onDone }: { user: User; roles: Role[]; units: OrgUnit[]; me: Me; onClose: () => void; onDone: () => void }) {
  const [roleId, setRoleId] = useState(roles[0]?.id ?? '');
  const [scope, setScope] = useState<string>(hasTenantWide(me, 'IAM_ASSIGN') ? '' : (units[0]?.id ?? ''));
  const [inherit, setInherit] = useState(true);
  const [validFrom, setValidFrom] = useState(todayIso());
  const [validTo, setValidTo] = useState('');
  const [note, setNote] = useState('');
  const options = useMemo(() => flatten(buildTree(units.filter((u) => u.status === 'ACTIVE'))), [units]);
  const role = roles.find((r) => r.id === roleId);
  const { busy, error, submit } = useSubmit(async () => {
    await api.post('/api/iam/assignments', {
      userId: user.id,
      roleId,
      orgUnitId: scope || null,
      includeDescendants: scope ? inherit : false,
      validFrom,
      validTo: validTo || null,
      note: note || null,
    });
    onDone();
  });
  return (
    <Dialog title={`Rolle zuweisen: ${user.displayName}`} onClose={onClose}>
      <form className="form" onSubmit={submit}>
        <Field label="Rolle">
          <select value={roleId} onChange={(e) => setRoleId(e.target.value)}>
            {roles.map((r) => (
              <option key={r.id} value={r.id}>
                {r.name}
              </option>
            ))}
          </select>
        </Field>
        {role && (
          <div className="chips" aria-label="Rechte der Rolle">
            {role.permissions.map((p) => (
              <span key={p} className="chip">{p}</span>
            ))}
          </div>
        )}
        <Field label="Geltungsbereich">
          <select value={scope} onChange={(e) => setScope(e.target.value)}>
            <option value="">Gesamter Mandant</option>
            {options.map((n) => (
              <option key={n.unit.id} value={n.unit.id}>
                {'  '.repeat(n.depth)}
                {n.unit.name}
              </option>
            ))}
          </select>
        </Field>
        {scope && (
          <label className="check">
            <input type="checkbox" checked={inherit} onChange={(e) => setInherit(e.target.checked)} /> Auf alle Untereinheiten vererben
          </label>
        )}
        <div className="row">
          <Field label="Gültig ab">
            <input type="date" value={validFrom} onChange={(e) => setValidFrom(e.target.value)} required />
          </Field>
          <Field label="Gültig bis (optional, exklusiv)">
            <input type="date" value={validTo} onChange={(e) => setValidTo(e.target.value)} />
          </Field>
        </div>
        <Field label="Bemerkung (optional)">
          <input value={note} onChange={(e) => setNote(e.target.value)} maxLength={500} />
        </Field>
        {error && <Notice kind="error">{error}</Notice>}
        <div className="form-actions">
          <button type="button" className="btn" onClick={onClose}>
            Abbrechen
          </button>
          <button className="btn btn-primary" disabled={busy || !roleId}>
            Zuweisen
          </button>
        </div>
      </form>
    </Dialog>
  );
}

function IdentityDialog({ user, onClose, onDone }: { user: User; onClose: () => void; onDone: () => void }) {
  const [issuer, setIssuer] = useState('');
  const [subject, setSubject] = useState('');
  const { busy, error, submit } = useSubmit(async () => {
    await api.put(`/api/iam/users/${user.id}`, { issuer, subject });
    onDone();
  });
  return (
    <Dialog title={`Identität zuordnen: ${user.displayName}`} onClose={onClose}>
      <form className="form" onSubmit={submit}>
        <Notice>Die Identität (Aussteller und Subjekt des Identity Providers) wird vorab und unveränderlich zugeordnet. Eine spätere Änderung ist nur über das kontrollierte Verfahren möglich (US-313).</Notice>
        <Field label="Aussteller (issuer)">
          <input value={issuer} onChange={(e) => setIssuer(e.target.value)} required />
        </Field>
        <Field label="Subjekt (sub)">
          <input value={subject} onChange={(e) => setSubject(e.target.value)} required />
        </Field>
        {error && <Notice kind="error">{error}</Notice>}
        <div className="form-actions">
          <button type="button" className="btn" onClick={onClose}>Abbrechen</button>
          <button className="btn btn-primary" disabled={busy}>Zuordnen</button>
        </div>
      </form>
    </Dialog>
  );
}

function CreateUserDialog({ onClose, onDone, userAdmin }: { onClose: () => void; onDone: (u: User) => void; userAdmin: boolean }) {
  const [username, setUsername] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [email, setEmail] = useState('');
  const [issuer, setIssuer] = useState('');
  const [subject, setSubject] = useState('');
  const { busy, error, submit } = useSubmit(async () => {
    const u = await api.post<User>('/api/iam/users', userAdmin ? { username, displayName, email: email || null, issuer: issuer || null, subject: subject || null } : { username, displayName });
    onDone(u);
  });
  return (
    <Dialog title="Benutzer erfassen" onClose={onClose}>
      <form className="form" onSubmit={submit}>
        <Notice>
          Erfasst werden nur administrative Benutzer. Die Anmeldung erfolgt über den Identity Provider; das Konto wird beim ersten Login über den Benutzernamen verknüpft. Teilnehmende an Umfragen werden nie erfasst.
        </Notice>
        <Field label="Benutzername (wie im Identity Provider)">
          <input value={username} onChange={(e) => setUsername(e.target.value.toLowerCase())} required pattern="[a-z0-9][a-z0-9._\-]{1,62}" autoFocus />
        </Field>
        <Field label="Anzeigename">
          <input value={displayName} onChange={(e) => setDisplayName(e.target.value)} required maxLength={200} />
        </Field>
        {userAdmin ? (
          <>
            <Field label="E-Mail (optional, bindungsrelevant)">
              <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} maxLength={200} />
            </Field>
            <div className="row">
              <Field label="Aussteller / issuer (optional)">
                <input value={issuer} onChange={(e) => setIssuer(e.target.value)} />
              </Field>
              <Field label="Subjekt / sub (optional)">
                <input value={subject} onChange={(e) => setSubject(e.target.value)} />
              </Field>
            </div>
          </>
        ) : (
          <Notice>E-Mail und Identitätszuordnung ergänzt die mandantenweite Benutzeradministration.</Notice>
        )}
        {error && <Notice kind="error">{error}</Notice>}
        <div className="form-actions">
          <button type="button" className="btn" onClick={onClose}>
            Abbrechen
          </button>
          <button className="btn btn-primary" disabled={busy}>
            Erfassen
          </button>
        </div>
      </form>
    </Dialog>
  );
}
