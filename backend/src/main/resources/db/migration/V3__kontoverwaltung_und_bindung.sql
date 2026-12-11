-- Nachbesserung Inkrement 1 (B-001, B-002)
-- created_by: erfassende Person; bestimmt, wer ein noch nicht zugewiesenes Konto verwalten darf.
-- link_expires_at: Frist für die Erstbindung an die OIDC-Identität (NULL = keine Frist, z. B. Bootstrap).
alter table user_account add column created_by uuid references user_account(id);
alter table user_account add column link_expires_at timestamptz;
