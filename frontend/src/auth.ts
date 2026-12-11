import { UserManager, WebStorageStateStore, type User } from 'oidc-client-ts';

/** Laufzeitkonfiguration (ohne Neubuild änderbar, z. B. für einen zentralen IdP – IAM-07). */
export interface RuntimeConfig {
  authority: string;
  clientId: string;
}

let manager: UserManager | null = null;

export async function initAuth(): Promise<UserManager> {
  if (manager) return manager;
  const res = await fetch('/config.json', { cache: 'no-store' });
  const cfg = (await res.json()) as RuntimeConfig;
  manager = new UserManager({
    authority: cfg.authority,
    client_id: cfg.clientId,
    redirect_uri: `${window.location.origin}/`,
    post_logout_redirect_uri: `${window.location.origin}/`,
    response_type: 'code',
    scope: 'openid profile',
    automaticSilentRenew: true,
    // Token nur für die Dauer der Browsersitzung (kein localStorage)
    userStore: new WebStorageStateStore({ store: window.sessionStorage }),
  });
  return manager;
}

let pending: Promise<User | null> | null = null;

/** Verarbeitet die Rückkehr vom IdP oder liefert den angemeldeten Benutzer (nur einmal je Seitenaufruf). */
export function currentUser(): Promise<User | null> {
  pending ??= resolveUser();
  return pending;
}

async function resolveUser(): Promise<User | null> {
  const um = await initAuth();
  const params = new URLSearchParams(window.location.search);
  if (params.has('code') && params.has('state')) {
    const user = await um.signinRedirectCallback();
    window.history.replaceState({}, document.title, window.location.pathname + window.location.hash);
    return user;
  }
  const user = await um.getUser();
  return user && !user.expired ? user : null;
}

export async function login(): Promise<void> {
  await (await initAuth()).signinRedirect();
}

export async function logout(): Promise<void> {
  await (await initAuth()).signoutRedirect();
}

export async function accessToken(): Promise<string | null> {
  const um = await initAuth();
  let user = await um.getUser();
  if (user && user.expired) {
    try {
      user = await um.signinSilent();
    } catch {
      return null;
    }
  }
  return user?.access_token ?? null;
}
