-- Abschliessende Nachbesserung Inkrement 1 (N-1, N-6, E-30a)

-- N-1: Änderungen sicherheitsrelevanter Mandanteneinstellungen nehmen dieselbe Invarianten-Sperre wie die Anwendung
-- (Schlüssel 'invariants:<tenant>', siehe InvariantLockRepository). Damit serialisieren sie mit Rollenvergaben,
-- Rollen- und Strukturänderungen; eine SoD-Prüfung sieht nie einen halb geänderten Zustand.
create function tenant_setting_invariant_lock() returns trigger language plpgsql as $$
begin
    perform pg_advisory_xact_lock(hashtext('invariants:' || coalesce(new.tenant_id, old.tenant_id)::text));
    return coalesce(new, old);
end;
$$;
create trigger tenant_setting_serialize before insert or update or delete on tenant_setting
    for each row execute function tenant_setting_invariant_lock();

-- E-30a: Globale Kontoverwaltung als eigenes Recht, getrennt von der organisatorischen Rollenvergabe.
insert into role (id, tenant_id, key, name, description, is_template) values
    ('00000000-0000-0000-0000-000000000210', '00000000-0000-0000-0000-000000000001', 'USER_ADMIN',
     'Benutzeradministration', 'Globale Kontoverwaltung: Deaktivierung, Reaktivierung, bindungsrelevante Merkmale (E-30a)', true);
insert into role_permission (role_id, permission) values
    ('00000000-0000-0000-0000-000000000210', 'IAM_USER_ADMIN'),
    ('00000000-0000-0000-0000-000000000210', 'ORG_READ');
