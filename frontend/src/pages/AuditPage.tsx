import { Fragment, useState } from 'react';
import { api, type AuditEvent, type AuditVerification } from '../api';
import { actionLabel, formatDateTime } from '../model';
import { Badge, Notice, Panel, useLoad, useSubmit } from '../ui';

export function AuditPage() {
  const [events, setEvents] = useState<AuditEvent[]>([]);
  const [end, setEnd] = useState(false);
  const first = useLoad(async () => {
    const list = await api.get<AuditEvent[]>('/api/audit/events?limit=50');
    setEvents(list);
    setEnd(list.length < 50);
    return list;
  }, []);
  const [verification, setVerification] = useState<AuditVerification | null>(null);
  const verify = useSubmit(async () => setVerification(await api.get<AuditVerification>('/api/audit/verify')));
  const more = useSubmit(async () => {
    const last = events[events.length - 1];
    const list = await api.get<AuditEvent[]>(`/api/audit/events?limit=50&before=${last.seq}`);
    setEvents((e) => [...e, ...list]);
    setEnd(list.length < 50);
  });
  const [open, setOpen] = useState<number | null>(null);

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>Audit-Protokoll</h1>
          <p className="subtitle">
            Hash-verkettetes, unveränderliches Protokoll administrativer Handlungen (IAM-09). Es enthält keine Daten von Umfrageteilnehmenden.
          </p>
        </div>
        <button className="btn btn-primary" onClick={() => verify.submit()} disabled={verify.busy}>
          {verify.busy ? 'Prüfe …' : 'Kette prüfen'}
        </button>
      </div>
      {verify.error && <Notice kind="error">{verify.error}</Notice>}
      {verification &&
        (verification.intact ? (
          <Notice kind="success">
            Kette intakt: {verification.checkedEvents} Einträge geprüft. Kettenkopf <code>{verification.headHash.slice(0, 16)}…</code> (für externe Verankerung, E-08).
          </Notice>
        ) : (
          <Notice kind="error">Kette unterbrochen ab Eintrag #{verification.firstBrokenSeq}. Bitte Revision informieren.</Notice>
        ))}
      {first.error && <Notice kind="error">{first.error}</Notice>}
      <Panel title="Ereignisse (neueste zuerst)">
        <table className="table">
          <thead>
            <tr>
              <th>#</th>
              <th>Zeitpunkt</th>
              <th>Akteur</th>
              <th>Aktion</th>
              <th>Objekt</th>
              <th>Hash</th>
            </tr>
          </thead>
          <tbody>
            {events.map((e) => (
              <Fragment key={e.seq}>
                <tr className="clickable" onClick={() => setOpen(open === e.seq ? null : e.seq)}>
                  <td>{e.seq}</td>
                  <td>{formatDateTime(e.at)}</td>
                  <td>{e.actorLabel.startsWith('system:') ? <Badge tone="muted">{e.actorLabel}</Badge> : e.actorLabel}</td>
                  <td>{actionLabel(e.action)}</td>
                  <td className="muted">{e.objectType}</td>
                  <td>
                    <code className="hash">{e.hash.slice(0, 10)}…</code>
                  </td>
                </tr>
                {open === e.seq && (
                  <tr className="details-row">
                    <td colSpan={6}>
                      <pre>{JSON.stringify(JSON.parse(e.detailsJson), null, 2)}</pre>
                      <div className="muted small">
                        Vorgänger-Hash <code>{e.prevHash}</code>
                      </div>
                    </td>
                  </tr>
                )}
              </Fragment>
            ))}
          </tbody>
        </table>
        {!end && events.length > 0 && (
          <div className="center">
            <button className="btn" onClick={() => more.submit()} disabled={more.busy}>
              Ältere laden
            </button>
          </div>
        )}
      </Panel>
    </div>
  );
}
