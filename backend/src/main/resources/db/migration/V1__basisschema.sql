-- TeamPulse – Basisschema Inkrement 1
-- Organisationsmodell (zeitabhängig), Benutzer/Rollen/Berechtigungen, Audit-Protokoll.
-- Alle fachlichen Tabellen tragen tenant_id (ARC-02).
-- Hinweis: Es werden keine Teilnehmenden gespeichert (ORG-08, IAM-08).

create extension if not exists btree_gist;

create table tenant (
    id          uuid primary key,
    key         text not null unique,
    name        text not null,
    created_at  timestamptz not null default now()
);

create table tenant_setting (
    tenant_id   uuid not null references tenant(id),
    key         text not null,
    value       text not null,
    primary key (tenant_id, key)
);

-- Vorbereitung paralleler Hierarchien (E-04). Im MVP existiert je Mandant genau eine Standardhierarchie.
create table hierarchy (
    id          uuid primary key,
    tenant_id   uuid not null references tenant(id),
    key         text not null,
    name        text not null,
    is_default  boolean not null default false,
    unique (tenant_id, key)
);
create unique index hierarchy_one_default on hierarchy(tenant_id) where is_default;

create table org_unit_type (
    id                  uuid primary key,
    tenant_id           uuid not null references tenant(id),
    key                 text not null,
    label_de            text not null,
    label_fr            text,
    label_it            text,
    label_en            text,
    may_be_survey_unit  boolean not null default false,
    sort_order          integer not null default 0,
    active              boolean not null default true,
    unique (tenant_id, key),
    check (key ~ '^[A-Z0-9_]{2,40}$')
);

create table org_unit (
    id            uuid primary key,
    tenant_id     uuid not null references tenant(id),
    hierarchy_id  uuid not null references hierarchy(id),
    created_at    timestamptz not null default now()
);

-- Gültigkeitsbezogene Versionen einer Organisationseinheit (ORG-05, ORG-06).
-- valid_to ist exklusiv; NULL = offen. Keine Überlappung je Einheit (Exclusion-Constraint).
create table org_unit_version (
    id             uuid primary key,
    tenant_id      uuid not null references tenant(id),
    org_unit_id    uuid not null references org_unit(id),
    hierarchy_id   uuid not null references hierarchy(id),
    valid_from     date not null,
    valid_to       date,
    parent_id      uuid references org_unit(id),
    type_id        uuid not null references org_unit_type(id),
    name           text not null check (length(trim(name)) between 1 and 200),
    external_ref   text,
    size_band      text check (size_band in ('1-4','5-9','10-14','15-19','20+')),
    status         text not null check (status in ('ACTIVE','ARCHIVED')),
    change_kind    text not null check (change_kind in ('CREATE','UPDATE','MOVE','ARCHIVE')),
    change_reason  text,
    changed_by     uuid,
    created_at     timestamptz not null default now(),
    check (valid_to is null or valid_to > valid_from),
    check (parent_id is null or parent_id <> org_unit_id),
    exclude using gist (org_unit_id with =, daterange(valid_from, valid_to, '[)') with &&)
);
create index org_unit_version_tenant_date on org_unit_version(tenant_id, valid_from, valid_to);
create index org_unit_version_parent on org_unit_version(parent_id);

create table user_account (
    id             uuid primary key,
    tenant_id      uuid not null references tenant(id),
    username       text not null,
    display_name   text not null,
    email          text,
    issuer         text,
    subject        text,
    status         text not null check (status in ('ACTIVE','DISABLED')),
    created_at     timestamptz not null default now(),
    linked_at      timestamptz,
    unique (tenant_id, username),
    unique (issuer, subject)
);

create table role (
    id                uuid primary key,
    tenant_id         uuid not null references tenant(id),
    key               text not null,
    name              text not null,
    description       text,
    is_template       boolean not null default false,
    unique (tenant_id, key),
    check (key ~ '^[A-Z0-9_]{2,40}$')
);

create table role_permission (
    role_id     uuid not null references role(id) on delete cascade,
    permission  text not null,
    primary key (role_id, permission)
);

-- Rollenzuweisung mit Geltungsbereich (org_unit_id NULL = gesamter Mandant), Vererbung und Gültigkeit.
create table role_assignment (
    id                   uuid primary key,
    tenant_id            uuid not null references tenant(id),
    user_id              uuid not null references user_account(id),
    role_id              uuid not null references role(id),
    org_unit_id          uuid references org_unit(id),
    include_descendants  boolean not null,
    valid_from           date not null,
    valid_to             date,
    granted_by           uuid references user_account(id),
    note                 text,
    created_at           timestamptz not null default now(),
    revoked_at           timestamptz,
    revoked_by           uuid references user_account(id),
    check (valid_to is null or valid_to > valid_from)
);
create index role_assignment_user on role_assignment(tenant_id, user_id);

-- Hash-verkettetes Audit-Protokoll (IAM-09). Enthält nie Teilnahme- oder Antwortdaten.
create table audit_event (
    seq           bigint generated always as identity primary key,
    tenant_id     uuid not null references tenant(id),
    at            timestamptz not null,
    actor_user_id uuid,
    actor_label   text not null,
    action        text not null,
    object_type   text not null,
    object_id     text,
    details_json  text not null,
    prev_hash     text not null,
    hash          text not null unique
);
create index audit_event_tenant_seq on audit_event(tenant_id, seq);

create function audit_event_immutable() returns trigger language plpgsql as $$
begin
    raise exception 'audit_event ist unveraenderlich (append-only)';
end;
$$;
create trigger audit_event_no_update before update or delete on audit_event
    for each row execute function audit_event_immutable();
create trigger audit_event_no_truncate before truncate on audit_event
    for each statement execute function audit_event_immutable();

-- Rechte der Laufzeitrolle (Trennung Migration/Laufzeit, Dok. 13 §1).
grant usage on schema ${schema} to ${appRole};
grant select on tenant, hierarchy to ${appRole};
grant select, insert, update on tenant_setting, org_unit_type, org_unit, org_unit_version,
    user_account, role, role_assignment to ${appRole};
grant select, insert, delete on role_permission to ${appRole};
grant select, insert on audit_event to ${appRole};
