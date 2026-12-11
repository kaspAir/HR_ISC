import { useEffect, useState } from 'react';
import { api, type Me } from './api';
import { currentUser, login, logout } from './auth';
import { hasAnywhere, hasTenantWide } from './model';
import { describe, Notice } from './ui';
import { StructurePage } from './pages/StructurePage';
import { TypesPage } from './pages/TypesPage';
import { UsersPage } from './pages/UsersPage';
import { RolesPage } from './pages/RolesPage';
import { AuditPage } from './pages/AuditPage';
import { QuestionnairePage } from './pages/QuestionnairePage';

type PageKey = 'struktur' | 'typen' | 'fragebogen' | 'benutzer' | 'rollen' | 'audit';

interface NavItem {
  key: PageKey;
  label: string;
  visible: (me: Me) => boolean;
}

const NAV: NavItem[] = [
  { key: 'struktur', label: 'Organisation', visible: (me) => hasAnywhere(me, 'ORG_READ') },
  { key: 'typen', label: 'Einheitstypen', visible: (me) => hasAnywhere(me, 'ORG_READ') },
  {
    key: 'fragebogen',
    label: 'Fragebogen',
    visible: (me) => hasAnywhere(me, 'QNR_EDIT_CORE') || hasAnywhere(me, 'QNR_EDIT_SUPPLEMENT') || hasAnywhere(me, 'CAMPAIGN_MANAGE'),
  },
  { key: 'benutzer', label: 'Benutzer & Berechtigungen', visible: (me) => hasAnywhere(me, 'IAM_ASSIGN') || hasTenantWide(me, 'IAM_USER_ADMIN') },
  { key: 'rollen', label: 'Rollen', visible: (me) => hasAnywhere(me, 'IAM_ASSIGN') || hasTenantWide(me, 'IAM_ROLE_EDIT') },
  { key: 'audit', label: 'Audit-Protokoll', visible: (me) => hasTenantWide(me, 'AUDIT_READ') },
];

function pageFromHash(): PageKey {
  const h = window.location.hash.replace('#/', '') as PageKey;
  return NAV.some((n) => n.key === h) ? h : 'struktur';
}

export function App() {
  const [state, setState] = useState<'loading' | 'anonymous' | 'ready' | 'denied' | 'error'>('loading');
  const [me, setMe] = useState<Me | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [page, setPage] = useState<PageKey>(pageFromHash());

  useEffect(() => {
    const onHash = () => setPage(pageFromHash());
    window.addEventListener('hashchange', onHash);
    return () => window.removeEventListener('hashchange', onHash);
  }, []);

  useEffect(() => {
    (async () => {
      try {
        const user = await currentUser();
        if (!user) {
          setState('anonymous');
          return;
        }
        const m = await api.get<Me>('/api/me');
        setMe(m);
        setState('ready');
      } catch (e) {
        const msg = describe(e);
        setError(msg);
        setState(msg.includes('Berechtigung') ? 'denied' : 'error');
      }
    })();
  }, []);

  if (state === 'loading') return <div className="splash">TeamPulse wird geladen …</div>;

  if (state === 'anonymous')
    return (
      <div className="login">
        <div className="login-card">
          <Logo />
          <h1>TeamPulse</h1>
          <p className="lead">Administration der Organisationsstruktur und Berechtigungen.</p>
          <button className="btn btn-primary btn-lg" onClick={() => login()}>
            Anmelden
          </button>
          <p className="fineprint">
            Entwicklungs- und Teststand. Es werden ausschliesslich synthetische Daten verwendet.
          </p>
        </div>
      </div>
    );

  if (state !== 'ready' || !me)
    return (
      <div className="login">
        <div className="login-card">
          <Logo />
          <h1>Kein Zugang</h1>
          <Notice kind="error">
            {state === 'denied'
              ? 'Für Ihr Konto ist in TeamPulse kein Zugang eingerichtet. Wenden Sie sich an die Organisationsadministration.'
              : error}
          </Notice>
          <button className="btn" onClick={() => logout()}>
            Abmelden
          </button>
        </div>
      </div>
    );

  const visibleNav = NAV.filter((n) => n.visible(me));
  const active = visibleNav.some((n) => n.key === page) ? page : visibleNav[0]?.key;

  return (
    <div className="shell">
      <header className="topbar">
        <div className="brand">
          <Logo />
          <span className="brand-name">TeamPulse</span>
          <span className="env-badge" title="Freigabe nur für Entwicklung und Test">
            Entwicklung · synthetische Daten
          </span>
        </div>
        <div className="userbox">
          <span className="user-name">{me.displayName}</span>
          <span className="user-login">{me.username}</span>
          <button className="btn btn-ghost" onClick={() => logout()}>
            Abmelden
          </button>
        </div>
      </header>
      <nav className="nav" aria-label="Hauptnavigation">
        {visibleNav.map((n) => (
          <a key={n.key} href={`#/${n.key}`} className={n.key === active ? 'active' : ''} aria-current={n.key === active ? 'page' : undefined}>
            {n.label}
          </a>
        ))}
      </nav>
      <main className="content">
        {!active && <Notice>Ihrem Konto sind keine administrativen Funktionen zugewiesen.</Notice>}
        {active === 'struktur' && <StructurePage me={me} />}
        {active === 'typen' && <TypesPage me={me} />}
        {active === 'fragebogen' && <QuestionnairePage me={me} />}
        {active === 'benutzer' && <UsersPage me={me} />}
        {active === 'rollen' && <RolesPage me={me} />}
        {active === 'audit' && <AuditPage />}
      </main>
    </div>
  );
}

function Logo() {
  return (
    <svg className="logo" viewBox="0 0 32 32" aria-hidden="true">
      <rect width="32" height="32" rx="7" />
      <path d="M5 17h6l3-7 4 13 3-6h6" />
    </svg>
  );
}
