import { useMemo, useState } from 'react';
import {
  api,
  type Labels,
  type Me,
  type OrgUnit,
  type QCategory,
  type QDeclaration,
  type QPreview,
  type QQuestion,
  type QQuestionnaire,
  type QnrScope,
  type QVersion,
} from '../api';
import { buildTree, flatten, formatDate, formatDateTime } from '../model';
import { Badge, Dialog, Empty, Field, Notice, Panel, useLoad, useSubmit } from '../ui';

type Tab = 'fragen' | 'kategorien' | 'fragebogen' | 'vorschau' | 'vergleichbarkeit';
const CORE = 'core';

const latestPublished = (q: QQuestion) => [...q.versions].reverse().find((v) => v.status === 'PUBLISHED') ?? null;
const draftOf = (q: QQuestion) => q.versions.find((v) => v.status === 'DRAFT') ?? null;
const ownerParam = (owner: string) => (owner === CORE ? 'core' : owner);

export function QuestionnairePage({ me }: { me: Me }) {
  const scope = useLoad(() => api.get<QnrScope>('/api/qnr/scope'), []);
  const units = useLoad(() => api.get<OrgUnit[]>('/api/org/units').catch(() => [] as OrgUnit[]), []);
  const [owner, setOwner] = useState<string | null>(null);
  const [tab, setTab] = useState<Tab>('fragen');

  const readable = useMemo(() => new Set(scope.data?.readableUnits ?? []), [scope.data]);
  const unitOptions = useMemo(
    () => flatten(buildTree((units.data ?? []).filter((u) => u.status === 'ACTIVE'))).filter((n) => readable.has(n.unit.id)),
    [units.data, readable],
  );
  const effectiveOwner = owner ?? (scope.data?.canReadCore ? CORE : (unitOptions[0]?.unit.id ?? CORE));
  const editable = effectiveOwner === CORE ? !!scope.data?.canEditCore : !!scope.data?.editableUnits.includes(effectiveOwner);
  const unitName = (id: string | null) => (id === null ? 'Kern (organisationsweit)' : (units.data ?? []).find((u) => u.id === id)?.name ?? 'Einheit');

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>Fragebogen</h1>
          <p className="subtitle">
            Organisationsweite Kernfragen und Zusatzfragen je Einheit. Veröffentlichte Versionen sind unveränderlich; Änderungen erzeugen neue Versionen.
            Geänderte Fragen sind nur nach ausdrücklicher Vergleichbarkeitserklärung (Vier-Augen-Prinzip) mit früheren Versionen vergleichbar.
          </p>
        </div>
        <div className="toolbar">
          <Field label="Bereich">
            <select value={effectiveOwner} onChange={(e) => setOwner(e.target.value)} aria-label="Bereich wählen">
              {scope.data?.canReadCore && <option value={CORE}>Kern (organisationsweit)</option>}
              {unitOptions.map((n) => (
                <option key={n.unit.id} value={n.unit.id}>
                  {'  '.repeat(n.depth)}
                  {n.unit.name}
                </option>
              ))}
            </select>
          </Field>
        </div>
      </div>
      {scope.error && <Notice kind="error">{scope.error}</Notice>}
      <div className="tabs" role="tablist">
        {(
          [
            ['fragen', 'Fragen'],
            ['kategorien', 'Kategorien'],
            ['fragebogen', 'Fragebogen'],
            ['vorschau', 'Vorschau'],
            ['vergleichbarkeit', 'Vergleichbarkeit'],
          ] as [Tab, string][]
        ).map(([k, l]) => (
          <button key={k} role="tab" aria-selected={tab === k} className={`tab ${tab === k ? 'active' : ''}`} onClick={() => setTab(k)}>
            {l}
          </button>
        ))}
        <span className="tab-info">
          {unitName(effectiveOwner === CORE ? null : effectiveOwner)} · {editable ? <Badge tone="ok">bearbeitbar</Badge> : <Badge tone="muted">nur lesend</Badge>}
        </span>
      </div>
      {scope.data && (
        <>
          {tab === 'fragen' && <QuestionsTab key={effectiveOwner} owner={effectiveOwner} editable={editable} />}
          {tab === 'kategorien' && <CategoriesTab key={effectiveOwner} owner={effectiveOwner} editable={editable} />}
          {tab === 'fragebogen' && <QuestionnaireTab key={effectiveOwner} owner={effectiveOwner} editable={editable} />}
          {tab === 'vorschau' && <PreviewTab units={unitOptions.map((n) => ({ id: n.unit.id, label: `${'  '.repeat(n.depth)}${n.unit.name}` }))} unitName={unitName} />}
          {tab === 'vergleichbarkeit' && <ComparabilityTab key={effectiveOwner} owner={effectiveOwner} editable={editable} me={me} />}
        </>
      )}
    </div>
  );
}

// ----------------------------------------------------------------- Kategorien

function CategoriesTab({ owner, editable }: { owner: string; editable: boolean }) {
  const cats = useLoad(() => api.get<QCategory[]>(`/api/qnr/categories?owner=${ownerParam(owner)}`), [owner]);
  const [editing, setEditing] = useState<QCategory | 'new' | null>(null);
  return (
    <Panel
      title="Kategorien"
      actions={
        editable && (
          <button className="btn btn-primary" onClick={() => setEditing('new')}>
            + Kategorie
          </button>
        )
      }
    >
      {cats.error && <Notice kind="error">{cats.error}</Notice>}
      {(cats.data ?? []).length === 0 ? (
        <Empty>Keine Kategorien in diesem Bereich.</Empty>
      ) : (
        <table className="table">
          <thead>
            <tr>
              <th>Reihenfolge</th>
              <th>Schlüssel</th>
              <th>Bezeichnung</th>
              <th>Status</th>
              {editable && <th />}
            </tr>
          </thead>
          <tbody>
            {(cats.data ?? []).map((c) => (
              <tr key={c.id} className={c.status === 'ARCHIVED' ? 'dim' : ''}>
                <td>{c.sortOrder}</td>
                <td>
                  <code>{c.key}</code>
                </td>
                <td>{c.labels.de}</td>
                <td>{c.status === 'ACTIVE' ? <Badge tone="ok">aktiv</Badge> : <Badge tone="muted">archiviert</Badge>}</td>
                {editable && (
                  <td className="right">
                    <button className="btn btn-small" onClick={() => setEditing(c)}>
                      Bearbeiten
                    </button>
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {editing && (
        <CategoryDialog
          owner={owner}
          category={editing === 'new' ? null : editing}
          onClose={() => setEditing(null)}
          onDone={() => {
            setEditing(null);
            cats.reload();
          }}
        />
      )}
    </Panel>
  );
}

function CategoryDialog({ owner, category, onClose, onDone }: { owner: string; category: QCategory | null; onClose: () => void; onDone: () => void }) {
  const [key, setKey] = useState(category?.key ?? '');
  const [de, setDe] = useState(category?.labels.de ?? '');
  const [fr, setFr] = useState(category?.labels.fr ?? '');
  const [sortOrder, setSortOrder] = useState(category?.sortOrder ?? 10);
  const [archived, setArchived] = useState(category?.status === 'ARCHIVED');
  const { busy, error, submit } = useSubmit(async () => {
    const labels = { de, fr: fr || null };
    if (category) await api.put(`/api/qnr/categories/${category.id}`, { labels, sortOrder, archived });
    else await api.post('/api/qnr/categories', { owner: ownerParam(owner), key, labels, sortOrder });
    onDone();
  });
  return (
    <Dialog title={category ? `Kategorie «${category.labels.de}»` : 'Kategorie anlegen'} onClose={onClose}>
      <form className="form" onSubmit={submit}>
        <div className="row">
          <Field label="Schlüssel" hint="A–Z, 0–9, _ · nicht änderbar">
            <input value={key} onChange={(e) => setKey(e.target.value.toUpperCase())} disabled={!!category} required pattern="[A-Z0-9_]{2,40}" />
          </Field>
          <Field label="Reihenfolge">
            <input type="number" value={sortOrder} onChange={(e) => setSortOrder(Number(e.target.value))} />
          </Field>
        </div>
        <Field label="Bezeichnung Deutsch">
          <input value={de} onChange={(e) => setDe(e.target.value)} required />
        </Field>
        <Field label="Bezeichnung Französisch (optional)">
          <input value={fr ?? ''} onChange={(e) => setFr(e.target.value)} />
        </Field>
        {category && (
          <label className="check">
            <input type="checkbox" checked={archived} onChange={(e) => setArchived(e.target.checked)} /> Archiviert (nicht mehr für neue Fragen wählbar)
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

// ----------------------------------------------------------------- Fragen

function QuestionsTab({ owner, editable }: { owner: string; editable: boolean }) {
  const questions = useLoad(() => api.get<QQuestion[]>(`/api/qnr/questions?owner=${ownerParam(owner)}`), [owner]);
  const cats = useLoad(() => api.get<QCategory[]>(`/api/qnr/categories?owner=${ownerParam(owner)}&includeInherited=true`), [owner]);
  const [selected, setSelected] = useState<string | null>(null);
  const [creating, setCreating] = useState(false);
  const q = questions.data?.find((x) => x.id === selected) ?? null;
  const catLabel = (id: string) => cats.data?.find((c) => c.id === id)?.labels.de ?? '–';

  return (
    <div className="split">
      <Panel
        title={`Fragen (${questions.data?.length ?? 0})`}
        actions={
          editable && (
            <button className="btn btn-primary" onClick={() => setCreating(true)}>
              + Frage
            </button>
          )
        }
      >
        {questions.error && <Notice kind="error">{questions.error}</Notice>}
        {(questions.data ?? []).length === 0 ? (
          <Empty>Keine Fragen in diesem Bereich.</Empty>
        ) : (
          <ul className="list">
            {(questions.data ?? []).map((x) => {
              const pub = latestPublished(x);
              const dr = draftOf(x);
              return (
                <li key={x.id}>
                  <button className={`list-item ${selected === x.id ? 'selected' : ''}`} onClick={() => setSelected(x.id)}>
                    <span className="li-title">{(pub ?? dr)?.text.de}</span>
                    <span className="li-sub">
                      <code>{x.key}</code>
                      {pub && <Badge tone="ok">v{pub.versionNo} veröffentlicht</Badge>}
                      {dr && <Badge tone="warn">v{dr.versionNo} Entwurf</Badge>}
                      {x.status === 'ARCHIVED' && <Badge tone="muted">archiviert</Badge>}
                    </span>
                  </button>
                </li>
              );
            })}
          </ul>
        )}
      </Panel>
      <div className="detail-col">
        {q ? (
          <QuestionDetail
            key={q.id + q.versions.length}
            question={q}
            categories={(cats.data ?? []).filter((c) => c.status === 'ACTIVE')}
            catLabel={catLabel}
            editable={editable}
            onChanged={questions.reload}
          />
        ) : (
          <Panel title="Details">
            <Empty>Wählen Sie links eine Frage aus.</Empty>
          </Panel>
        )}
      </div>
      {creating && (
        <QuestionDialog
          owner={owner}
          categories={(cats.data ?? []).filter((c) => c.status === 'ACTIVE')}
          onClose={() => setCreating(false)}
          onDone={(id) => {
            setCreating(false);
            questions.reload();
            setSelected(id);
          }}
        />
      )}
    </div>
  );
}

function ContentFields({
  value,
  onChange,
  categories,
}: {
  value: ContentState;
  onChange: (v: ContentState) => void;
  categories: QCategory[];
}) {
  const set = <K extends keyof ContentState>(k: K, v: ContentState[K]) => onChange({ ...value, [k]: v });
  return (
    <>
      <Field label="Fragetext Deutsch">
        <textarea value={value.de} onChange={(e) => set('de', e.target.value)} required maxLength={500} rows={2} />
      </Field>
      <details>
        <summary>Weitere Sprachen und Hilfetext</summary>
        <div className="form">
          <Field label="Französisch">
            <input value={value.fr} onChange={(e) => set('fr', e.target.value)} />
          </Field>
          <Field label="Italienisch">
            <input value={value.it} onChange={(e) => set('it', e.target.value)} />
          </Field>
          <Field label="Englisch">
            <input value={value.en} onChange={(e) => set('en', e.target.value)} />
          </Field>
          <Field label="Hilfetext Deutsch">
            <input value={value.helpDe} onChange={(e) => set('helpDe', e.target.value)} />
          </Field>
        </div>
      </details>
      <div className="row">
        <Field label="Kategorie">
          <select value={value.categoryId} onChange={(e) => set('categoryId', e.target.value)} required>
            <option value="">– wählen –</option>
            {categories.map((c) => (
              <option key={c.id} value={c.id}>
                {c.labels.de}
                {c.ownerOrgUnitId === null ? ' (Kern)' : ''}
              </option>
            ))}
          </select>
        </Field>
        <Field label="Polarität" hint="Negativ formulierte Fragen werden in Kategoriewerten umgepolt.">
          <select value={value.polarity} onChange={(e) => set('polarity', e.target.value as ContentState['polarity'])}>
            <option value="POSITIVE">positiv formuliert</option>
            <option value="NEGATIVE">negativ formuliert</option>
          </select>
        </Field>
      </div>
      <label className="check">
        <input type="checkbox" checked={value.allowNotApplicable} onChange={(e) => set('allowNotApplicable', e.target.checked)} /> Antwortoption «Nicht
        beurteilbar» anbieten
      </label>
      <p className="hint">Skala 1–5 (trifft gar nicht zu … trifft voll zu). Jede Frage darf unbeantwortet bleiben.</p>
    </>
  );
}

interface ContentState {
  de: string;
  fr: string;
  it: string;
  en: string;
  helpDe: string;
  categoryId: string;
  polarity: 'POSITIVE' | 'NEGATIVE';
  allowNotApplicable: boolean;
}

const toState = (v: QVersion | null): ContentState => ({
  de: v?.text.de ?? '',
  fr: v?.text.fr ?? '',
  it: v?.text.it ?? '',
  en: v?.text.en ?? '',
  helpDe: v?.help?.de ?? '',
  categoryId: v?.categoryId ?? '',
  polarity: v?.polarity ?? 'POSITIVE',
  allowNotApplicable: v?.allowNotApplicable ?? true,
});

const toContent = (s: ContentState) => ({
  text: { de: s.de, fr: s.fr || null, it: s.it || null, en: s.en || null } as Labels,
  help: { de: s.helpDe || null },
  categoryId: s.categoryId || null,
  polarity: s.polarity,
  allowNotApplicable: s.allowNotApplicable,
});

function QuestionDialog({ owner, categories, onClose, onDone }: { owner: string; categories: QCategory[]; onClose: () => void; onDone: (id: string) => void }) {
  const [key, setKey] = useState('');
  const [content, setContent] = useState<ContentState>(toState(null));
  const { busy, error, submit } = useSubmit(async () => {
    const q = await api.post<QQuestion>('/api/qnr/questions', { owner: ownerParam(owner), key, content: toContent(content) });
    onDone(q.id);
  });
  return (
    <Dialog title="Frage anlegen (Entwurf)" onClose={onClose}>
      <form className="form" onSubmit={submit}>
        <Field label="Stabiler Schlüssel" hint="z. B. KERN.ZUSAMMENARBEIT.01 – bleibt über alle Versionen gleich">
          <input value={key} onChange={(e) => setKey(e.target.value.toUpperCase())} required pattern="[A-Z0-9][A-Z0-9_.]{1,59}" />
        </Field>
        <ContentFields value={content} onChange={setContent} categories={categories} />
        {error && <Notice kind="error">{error}</Notice>}
        <div className="form-actions">
          <button type="button" className="btn" onClick={onClose}>
            Abbrechen
          </button>
          <button className="btn btn-primary" disabled={busy}>
            Entwurf anlegen
          </button>
        </div>
      </form>
    </Dialog>
  );
}

function QuestionDetail({
  question,
  categories,
  catLabel,
  editable,
  onChanged,
}: {
  question: QQuestion;
  categories: QCategory[];
  catLabel: (id: string) => string;
  editable: boolean;
  onChanged: () => void;
}) {
  const draft = draftOf(question);
  const [content, setContent] = useState<ContentState>(toState(draft));
  const [msg, setMsg] = useState<string | null>(null);
  const canEdit = editable && question.status === 'ACTIVE';
  const act = (fn: () => Promise<unknown>, text: string) =>
    useSubmitAction(fn, () => {
      setMsg(text);
      onChanged();
    });
  const save = act(() => api.put(`/api/qnr/questions/${question.id}/draft`, toContent(content)), 'Entwurf gespeichert.');
  const publish = act(() => api.post(`/api/qnr/questions/${question.id}/publish`), 'Version veröffentlicht – sie ist nun unveränderlich.');
  const newVersion = act(() => api.post(`/api/qnr/questions/${question.id}/new-version`), 'Neue Version als Entwurf angelegt.');
  const discard = act(() => api.post(`/api/qnr/questions/${question.id}/discard-draft`), 'Entwurf verworfen.');
  const archive = act(
    () => api.post(`/api/qnr/questions/${question.id}/${question.status === 'ACTIVE' ? 'archive' : 'reactivate'}`),
    question.status === 'ACTIVE' ? 'Frage archiviert.' : 'Frage reaktiviert.',
  );
  const errors = [save, publish, newVersion, discard, archive].map((a) => a.error).filter(Boolean);

  return (
    <>
      <Panel
        title={
          <>
            <code>{question.key}</code> {question.ownerOrgUnitId === null ? <Badge tone="accent">Kern</Badge> : <Badge tone="neutral">Zusatz</Badge>}
            {question.status === 'ARCHIVED' && <Badge tone="muted">archiviert</Badge>}
          </>
        }
        actions={
          editable && (
            <>
              {canEdit && !draft && (
                <button className="btn" onClick={() => newVersion.run()} disabled={newVersion.busy}>
                  Neue Version
                </button>
              )}
              <button className="btn" onClick={() => archive.run()} disabled={archive.busy}>
                {question.status === 'ACTIVE' ? 'Archivieren' : 'Reaktivieren'}
              </button>
            </>
          )
        }
      >
        {msg && <Notice kind="success">{msg}</Notice>}
        {errors.map((e) => (
          <Notice key={e} kind="error">
            {e}
          </Notice>
        ))}
        {draft && canEdit ? (
          <form
            className="form flush"
            onSubmit={(e) => {
              e.preventDefault();
              save.run();
            }}
          >
            <Notice kind="warn">Entwurf Version {draft.versionNo}: bearbeitbar bis zur Veröffentlichung.</Notice>
            <ContentFields value={content} onChange={setContent} categories={categories} />
            <div className="form-actions">
              {question.versions.length > 1 && (
                <button type="button" className="btn btn-danger" onClick={() => discard.run()} disabled={discard.busy}>
                  Entwurf verwerfen
                </button>
              )}
              <button type="submit" className="btn" disabled={save.busy}>
                Entwurf speichern
              </button>
              <button type="button" className="btn btn-primary" onClick={() => publish.run()} disabled={publish.busy}>
                Veröffentlichen
              </button>
            </div>
          </form>
        ) : (
          !draft && <p className="hint">Veröffentlichte Versionen sind unveränderlich. Für Änderungen legen Sie eine neue Version an.</p>
        )}
      </Panel>
      <Panel title="Versionen">
        <ol className="timeline">
          {[...question.versions].reverse().map((v) => (
            <li key={v.id}>
              <div className="tl-date">
                Version {v.versionNo}
                <br />
                {v.status === 'PUBLISHED' ? `veröffentlicht ${formatDate(v.publishedAt)}` : 'Entwurf'}
              </div>
              <div className="tl-body">
                <strong>{v.text.de}</strong>
                <div className="muted small">
                  {catLabel(v.categoryId)} · {v.polarity === 'NEGATIVE' ? 'negativ formuliert' : 'positiv formuliert'} ·{' '}
                  {v.allowNotApplicable ? 'mit «Nicht beurteilbar»' : 'ohne «Nicht beurteilbar»'}
                  {v.contentHash && (
                    <>
                      {' '}
                      · Prüfsumme <code>{v.contentHash.slice(0, 10)}…</code>
                    </>
                  )}
                </div>
              </div>
            </li>
          ))}
        </ol>
      </Panel>
    </>
  );
}

/** Kleine Hilfe für Schaltflächen-Aktionen mit eigener Fehler- und Ladeanzeige. */
function useSubmitAction(fn: () => Promise<unknown>, onOk: () => void) {
  const s = useSubmit(async () => {
    await fn();
    onOk();
  });
  return { run: () => s.submit(), busy: s.busy, error: s.error };
}

// ----------------------------------------------------------------- Fragebogen

function QuestionnaireTab({ owner, editable }: { owner: string; editable: boolean }) {
  const qnr = useLoad(() => api.get<QQuestionnaire | null>(`/api/qnr/questionnaires?owner=${ownerParam(owner)}`), [owner]);
  const questions = useLoad(() => api.get<QQuestion[]>(`/api/qnr/questions?owner=${ownerParam(owner)}`), [owner]);
  const [msg, setMsg] = useState<string | null>(null);
  const create = useSubmit(async () => {
    await api.post('/api/qnr/questionnaires', { owner: ownerParam(owner) });
    qnr.reload();
  });
  if (qnr.loading && !qnr.data) return <Empty>Wird geladen …</Empty>;
  if (qnr.error) return <Notice kind="error">{qnr.error}</Notice>;
  if (!qnr.data)
    return (
      <Panel title="Fragebogen">
        <Empty>Für diesen Bereich besteht noch kein Fragebogen.</Empty>
        {editable && (
          <button className="btn btn-primary" onClick={() => create.submit()} disabled={create.busy}>
            {owner === CORE ? 'Kernfragebogen anlegen' : 'Zusatzfragebogen anlegen'}
          </button>
        )}
        {create.error && <Notice kind="error">{create.error}</Notice>}
      </Panel>
    );
  return (
    <QuestionnaireEditor
      key={qnr.data.versions.map((v) => v.id + v.status).join()}
      questionnaire={qnr.data}
      questions={questions.data ?? []}
      editable={editable}
      msg={msg}
      setMsg={setMsg}
      onChanged={() => {
        qnr.reload();
        questions.reload();
      }}
    />
  );
}

function QuestionnaireEditor({
  questionnaire,
  questions,
  editable,
  msg,
  setMsg,
  onChanged,
}: {
  questionnaire: QQuestionnaire;
  questions: QQuestion[];
  editable: boolean;
  msg: string | null;
  setMsg: (m: string | null) => void;
  onChanged: () => void;
}) {
  const draft = questionnaire.versions.find((v) => v.status === 'DRAFT') ?? null;
  const published = [...questionnaire.versions].reverse().filter((v) => v.status === 'PUBLISHED');
  const versionIndex = useMemo(() => {
    const m = new Map<string, { q: QQuestion; v: QVersion }>();
    questions.forEach((q) => q.versions.forEach((v) => m.set(v.id, { q, v })));
    return m;
  }, [questions]);
  const [items, setItems] = useState(draft?.items.map((i) => ({ questionVersionId: i.questionVersionId, binding: i.bindingForDescendants })) ?? []);
  const [adding, setAdding] = useState('');
  const isCore = questionnaire.kind === 'CORE';
  const inDraft = new Set(items.map((i) => versionIndex.get(i.questionVersionId)?.q.id));
  const candidates = questions.filter((q) => q.status === 'ACTIVE' && latestPublished(q) && !inDraft.has(q.id));

  const save = useSubmitAction(
    () => api.put(`/api/qnr/questionnaires/${questionnaire.id}/draft`, { items: items.map((i) => ({ questionVersionId: i.questionVersionId, bindingForDescendants: i.binding })) }),
    () => {
      setMsg('Entwurf gespeichert.');
      onChanged();
    },
  );
  const publish = useSubmitAction(
    () => api.post(`/api/qnr/questionnaires/${questionnaire.id}/publish`),
    () => {
      setMsg('Fragebogen veröffentlicht – die Version ist unveränderlich.');
      onChanged();
    },
  );
  const newVersion = useSubmitAction(
    () => api.post(`/api/qnr/questionnaires/${questionnaire.id}/new-version`),
    () => {
      setMsg('Neue Version als Entwurf angelegt.');
      onChanged();
    },
  );
  const move = (i: number, d: number) =>
    setItems((list) => {
      const n = [...list];
      const j = i + d;
      if (j < 0 || j >= n.length) return n;
      [n[i], n[j]] = [n[j], n[i]];
      return n;
    });

  return (
    <div className="split">
      <Panel
        title={
          <>
            {questionnaire.name} {draft ? <Badge tone="warn">Entwurf v{draft.versionNo}</Badge> : <Badge tone="ok">veröffentlicht</Badge>}
          </>
        }
        actions={
          editable &&
          !draft && (
            <button className="btn" onClick={() => newVersion.run()} disabled={newVersion.busy}>
              Neue Version
            </button>
          )
        }
      >
        {msg && <Notice kind="success">{msg}</Notice>}
        {[save.error, publish.error, newVersion.error].filter(Boolean).map((e) => (
          <Notice key={e} kind="error">
            {e}
          </Notice>
        ))}
        {!draft && <p className="hint">Kein Entwurf. Veröffentlichte Versionen sind unveränderlich.</p>}
        {draft && (
          <>
            {!isCore && (
              <p className="hint">
                «Für Untereinheiten verbindlich»: Die Frage erscheint auch in allen untergeordneten Einheiten. Sonst gilt sie nur für diese Einheit selbst.
                Kernfragen sind immer enthalten und können hier weder entfernt noch verändert werden.
              </p>
            )}
            <table className="table">
              <thead>
                <tr>
                  <th>#</th>
                  <th>Frage</th>
                  <th>Version</th>
                  {!isCore && <th>verbindlich</th>}
                  {editable && <th />}
                </tr>
              </thead>
              <tbody>
                {items.map((it, i) => {
                  const e = versionIndex.get(it.questionVersionId);
                  return (
                    <tr key={it.questionVersionId}>
                      <td>{i + 1}</td>
                      <td>
                        {e?.v.text.de} <div className="muted small"><code>{e?.q.key}</code></div>
                      </td>
                      <td>
                        v{e?.v.versionNo} {e?.v.status === 'DRAFT' && <Badge tone="warn">Entwurf</Badge>}
                        {e && latestPublished(e.q)?.id !== e.v.id && e.v.status === 'PUBLISHED' && <Badge tone="warn">neuere Version vorhanden</Badge>}
                      </td>
                      {!isCore && (
                        <td>
                          <input
                            type="checkbox"
                            aria-label="Für Untereinheiten verbindlich"
                            checked={it.binding}
                            disabled={!editable}
                            onChange={(ev) => setItems((l) => l.map((x, k) => (k === i ? { ...x, binding: ev.target.checked } : x)))}
                          />
                        </td>
                      )}
                      {editable && (
                        <td className="right nowrap">
                          <button className="btn btn-small" aria-label="Nach oben" onClick={() => move(i, -1)}>
                            ↑
                          </button>{' '}
                          <button className="btn btn-small" aria-label="Nach unten" onClick={() => move(i, 1)}>
                            ↓
                          </button>{' '}
                          {e && latestPublished(e.q) && latestPublished(e.q)!.id !== e.v.id && (
                            <button
                              className="btn btn-small"
                              onClick={() => setItems((l) => l.map((x, k) => (k === i ? { ...x, questionVersionId: latestPublished(e.q)!.id } : x)))}
                            >
                              Auf neueste Version
                            </button>
                          )}{' '}
                          <button className="btn btn-small btn-danger" onClick={() => setItems((l) => l.filter((_, k) => k !== i))}>
                            Entfernen
                          </button>
                        </td>
                      )}
                    </tr>
                  );
                })}
              </tbody>
            </table>
            {editable && (
              <>
                <div className="lookup">
                  <Field label="Veröffentlichte Frage hinzufügen">
                    <select value={adding} onChange={(e) => setAdding(e.target.value)}>
                      <option value="">– wählen –</option>
                      {candidates.map((q) => (
                        <option key={q.id} value={latestPublished(q)!.id}>
                          {q.key} – {latestPublished(q)!.text.de}
                        </option>
                      ))}
                    </select>
                  </Field>
                  <button
                    className="btn"
                    disabled={!adding}
                    onClick={() => {
                      setItems((l) => [...l, { questionVersionId: adding, binding: false }]);
                      setAdding('');
                    }}
                  >
                    Hinzufügen
                  </button>
                </div>
                <div className="form-actions">
                  <button className="btn" onClick={() => save.run()} disabled={save.busy}>
                    Entwurf speichern
                  </button>
                  <button className="btn btn-primary" onClick={() => publish.run()} disabled={publish.busy}>
                    Veröffentlichen
                  </button>
                </div>
              </>
            )}
          </>
        )}
      </Panel>
      <Panel title="Veröffentlichte Versionen">
        {published.length === 0 ? (
          <Empty>Noch keine veröffentlichte Version.</Empty>
        ) : (
          <ol className="timeline">
            {published.map((v) => (
              <li key={v.id}>
                <div className="tl-date">
                  Version {v.versionNo}
                  <br />
                  {v.publishedAt && formatDateTime(v.publishedAt)}
                </div>
                <div className="tl-body">
                  {v.items.length} Fragen
                  <ul className="compact">
                    {v.items.map((i) => {
                      const e = versionIndex.get(i.questionVersionId);
                      return (
                        <li key={i.questionVersionId}>
                          {e?.v.text.de ?? i.questionVersionId} <span className="muted">v{e?.v.versionNo}</span>
                          {i.bindingForDescendants && <Badge tone="accent">verbindlich</Badge>}
                        </li>
                      );
                    })}
                  </ul>
                </div>
              </li>
            ))}
          </ol>
        )}
      </Panel>
    </div>
  );
}

// ----------------------------------------------------------------- Vorschau

function PreviewTab({ units, unitName }: { units: { id: string; label: string }[]; unitName: (id: string | null) => string }) {
  const [unit, setUnit] = useState(units[units.length - 1]?.id ?? '');
  const [drafts, setDrafts] = useState(false);
  const preview = useLoad(
    () => (unit ? api.get<QPreview>(`/api/qnr/preview?unitId=${unit}&drafts=${drafts}`) : Promise.resolve(null as QPreview | null)),
    [unit, drafts],
  );
  const originLabel = (e: QPreview['entries'][number]) =>
    e.origin === 'CORE' ? <Badge tone="accent">Kern</Badge> : e.origin === 'OWN' ? <Badge tone="ok">eigene Zusatzfrage</Badge> : <Badge tone="neutral">vererbt von {e.originOrgUnitName ?? unitName(e.originOrgUnitId)}</Badge>;
  return (
    <Panel
      title="Vorschau des effektiven Fragebogens"
      actions={
        <>
          <select value={unit} onChange={(e) => setUnit(e.target.value)} aria-label="Einheit für Vorschau">
            <option value="">– Einheit wählen –</option>
            {units.map((u) => (
              <option key={u.id} value={u.id}>
                {u.label}
              </option>
            ))}
          </select>
          <label className="check">
            <input type="checkbox" checked={drafts} onChange={(e) => setDrafts(e.target.checked)} /> Eigene Entwürfe einbeziehen
          </label>
        </>
      }
    >
      {preview.error && <Notice kind="error">{preview.error}</Notice>}
      {!unit && <Empty>Wählen Sie eine Einheit.</Empty>}
      {preview.data && (
        <>
          {preview.data.notes.map((n) => (
            <Notice key={n} kind="warn">
              {n}
            </Notice>
          ))}
          <p className="hint">
            Antwortskala: {preview.data.scale.values.map((v) => `${v.value} = ${v.labelDe}`).join(' · ')} · zusätzlich «{preview.data.scale.notApplicableLabelDe}»
            (sofern angeboten) · jede Frage darf unbeantwortet bleiben.
          </p>
          <ol className="preview">
            {preview.data.entries.map((e) => (
              <li key={e.versionId}>
                <div className="pv-head">
                  <span className="pv-num">{e.number}</span>
                  <span className="pv-text">{e.text.de}</span>
                </div>
                <div className="pv-meta">
                  {originLabel(e)} <span className="muted">{e.category?.labels.de}</span> <code>{e.questionKey}</code>{' '}
                  <span className="muted">v{e.versionNo}</span>
                  {e.versionStatus === 'DRAFT' && <Badge tone="warn">Entwurf</Badge>}
                  {e.polarity === 'NEGATIVE' && <Badge tone="neutral">negativ formuliert</Badge>}
                  {e.comparableWithEarlierVersions && <Badge tone="ok">vergleichbar erklärt</Badge>}
                </div>
                <div className="pv-scale" aria-hidden="true">
                  {preview.data!.scale.values.map((v) => (
                    <span key={v.value} className="pv-opt">
                      {v.value}
                    </span>
                  ))}
                  {e.allowNotApplicable && <span className="pv-opt pv-na">{preview.data!.scale.notApplicableLabelDe}</span>}
                </div>
              </li>
            ))}
          </ol>
        </>
      )}
    </Panel>
  );
}

// ----------------------------------------------------------------- Vergleichbarkeit

function ComparabilityTab({ owner, editable, me }: { owner: string; editable: boolean; me: Me }) {
  const questions = useLoad(() => api.get<QQuestion[]>(`/api/qnr/questions?owner=${ownerParam(owner)}`), [owner]);
  const decls = useLoad(() => api.get<QDeclaration[]>('/api/qnr/comparability'), [owner]);
  const [requesting, setRequesting] = useState(false);
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);
  const qIds = new Set((questions.data ?? []).map((q) => q.id));
  const list = (decls.data ?? []).filter((d) => qIds.has(d.questionId));
  const vLabel = (qid: string, vid: string) => {
    const q = questions.data?.find((x) => x.id === qid);
    return `v${q?.versions.find((v) => v.id === vid)?.versionNo ?? '?'}`;
  };
  const decide = async (d: QDeclaration, approve: boolean) => {
    setErr(null);
    setMsg(null);
    try {
      await api.post(`/api/qnr/comparability/${d.id}/${approve ? 'approve' : 'reject'}`, { note: null });
      setMsg(approve ? 'Vergleichbarkeit genehmigt.' : 'Antrag abgelehnt.');
      decls.reload();
    } catch (e) {
      setErr(e instanceof Error ? e.message : String(e));
    }
  };
  return (
    <Panel
      title="Vergleichbarkeitserklärungen"
      actions={
        editable && (
          <button className="btn btn-primary" onClick={() => setRequesting(true)}>
            + Antrag
          </button>
        )
      }
    >
      <p className="hint">
        Geänderte Fragen gelten nie automatisch als vergleichbar. Eine Erklärung wird beantragt und von einer anderen berechtigten Person genehmigt
        (Vier-Augen-Prinzip). Skalen-, Polaritäts- und Antwortoptionswechsel sind nicht erklärbar.
      </p>
      {msg && <Notice kind="success">{msg}</Notice>}
      {err && <Notice kind="error">{err}</Notice>}
      {list.length === 0 ? (
        <Empty>Keine Anträge in diesem Bereich.</Empty>
      ) : (
        <table className="table">
          <thead>
            <tr>
              <th>Frage</th>
              <th>Versionen</th>
              <th>Begründung</th>
              <th>Status</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {list.map((d) => {
              const q = questions.data?.find((x) => x.id === d.questionId);
              const own = d.requestedBy === me.id;
              return (
                <tr key={d.id}>
                  <td>
                    <code>{q?.key}</code>
                  </td>
                  <td>
                    {vLabel(d.questionId, d.fromVersionId)} ↔ {vLabel(d.questionId, d.toVersionId)}
                  </td>
                  <td>{d.reason}</td>
                  <td>
                    {d.status === 'REQUESTED' ? <Badge tone="warn">beantragt</Badge> : d.status === 'APPROVED' ? <Badge tone="ok">genehmigt</Badge> : <Badge tone="muted">abgelehnt</Badge>}
                    <div className="muted small">
                      {formatDateTime(d.requestedAt)}
                      {own && ' · von Ihnen'}
                    </div>
                  </td>
                  <td className="right nowrap">
                    {editable && d.status === 'REQUESTED' && (
                      <>
                        <button className="btn btn-small btn-primary" onClick={() => decide(d, true)} title={own ? 'Vier-Augen-Prinzip: nur eine andere Person darf entscheiden' : ''}>
                          Genehmigen
                        </button>{' '}
                        <button className="btn btn-small" onClick={() => decide(d, false)}>
                          Ablehnen
                        </button>
                      </>
                    )}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      )}
      {requesting && (
        <DeclarationDialog
          questions={(questions.data ?? []).filter((q) => q.versions.filter((v) => v.status === 'PUBLISHED').length >= 2)}
          onClose={() => setRequesting(false)}
          onDone={() => {
            setRequesting(false);
            setMsg('Antrag erfasst – eine andere berechtigte Person muss ihn genehmigen.');
            decls.reload();
          }}
        />
      )}
    </Panel>
  );
}

function DeclarationDialog({ questions, onClose, onDone }: { questions: QQuestion[]; onClose: () => void; onDone: () => void }) {
  const [qid, setQid] = useState(questions[0]?.id ?? '');
  const q = questions.find((x) => x.id === qid);
  const pubs = q?.versions.filter((v) => v.status === 'PUBLISHED') ?? [];
  const [from, setFrom] = useState(pubs[pubs.length - 2]?.id ?? '');
  const [to, setTo] = useState(pubs[pubs.length - 1]?.id ?? '');
  const [reason, setReason] = useState('');
  const { busy, error, submit } = useSubmit(async () => {
    await api.post('/api/qnr/comparability', { fromVersionId: from, toVersionId: to, reason });
    onDone();
  });
  return (
    <Dialog title="Vergleichbarkeit beantragen" onClose={onClose}>
      <form className="form" onSubmit={submit}>
        {questions.length === 0 && <Notice>Keine Frage mit mindestens zwei veröffentlichten Versionen.</Notice>}
        <Field label="Frage">
          <select
            value={qid}
            onChange={(e) => {
              setQid(e.target.value);
              const p = questions.find((x) => x.id === e.target.value)?.versions.filter((v) => v.status === 'PUBLISHED') ?? [];
              setFrom(p[p.length - 2]?.id ?? '');
              setTo(p[p.length - 1]?.id ?? '');
            }}
          >
            {questions.map((x) => (
              <option key={x.id} value={x.id}>
                {x.key}
              </option>
            ))}
          </select>
        </Field>
        <div className="row">
          <Field label="Frühere Version">
            <select value={from} onChange={(e) => setFrom(e.target.value)}>
              {pubs.map((v) => (
                <option key={v.id} value={v.id}>
                  v{v.versionNo}: {v.text.de}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Neuere Version">
            <select value={to} onChange={(e) => setTo(e.target.value)}>
              {pubs.map((v) => (
                <option key={v.id} value={v.id}>
                  v{v.versionNo}: {v.text.de}
                </option>
              ))}
            </select>
          </Field>
        </div>
        <Field label="Fachliche Begründung" hint="z. B. reine Korrektur eines Tippfehlers; Bedeutung unverändert">
          <textarea value={reason} onChange={(e) => setReason(e.target.value)} required minLength={5} rows={3} />
        </Field>
        {error && <Notice kind="error">{error}</Notice>}
        <div className="form-actions">
          <button type="button" className="btn" onClick={onClose}>
            Abbrechen
          </button>
          <button className="btn btn-primary" disabled={busy || !from || !to}>
            Beantragen
          </button>
        </div>
      </form>
    </Dialog>
  );
}
