-- Inkrement 2.1 – Fragebogenmanagement (Dok. 04; FB-01…FB-07, E-11, E-12)
-- Kernfragen/-kategorien/-fragebogen: owner_org_unit_id IS NULL. Zusatz: owner_org_unit_id = OE.
-- Mehrsprachige Inhalte im Datenmodell (DE Pflicht; FR/IT/EN optional).

create table question_category (
    id                 uuid primary key,
    tenant_id          uuid not null references tenant(id),
    owner_org_unit_id  uuid references org_unit(id),
    key                text not null check (key ~ '^[A-Z0-9_]{2,40}$'),
    label_de           text not null check (length(trim(label_de)) between 1 and 200),
    label_fr           text,
    label_it           text,
    label_en           text,
    sort_order         integer not null default 0,
    status             text not null check (status in ('ACTIVE','ARCHIVED')),
    created_at         timestamptz not null default now(),
    created_by         uuid references user_account(id)
);
create unique index question_category_key on question_category
    (tenant_id, coalesce(owner_org_unit_id, '00000000-0000-0000-0000-000000000000'::uuid), key);

-- Stabile Identität einer Frage (FB-04). Inhalt liegt ausschliesslich in Versionen.
create table question (
    id                 uuid primary key,
    tenant_id          uuid not null references tenant(id),
    key                text not null check (key ~ '^[A-Z0-9][A-Z0-9_.]{1,59}$'),
    owner_org_unit_id  uuid references org_unit(id),
    status             text not null check (status in ('ACTIVE','ARCHIVED')),
    created_at         timestamptz not null default now(),
    created_by         uuid references user_account(id),
    unique (tenant_id, key)
);

create table question_version (
    id                   uuid primary key,
    tenant_id            uuid not null references tenant(id),
    question_id          uuid not null references question(id),
    version_no           integer not null check (version_no >= 1),
    status               text not null check (status in ('DRAFT','PUBLISHED')),
    text_de              text not null check (length(trim(text_de)) between 1 and 500),
    text_fr              text,
    text_it              text,
    text_en              text,
    help_de              text,
    help_fr              text,
    help_it              text,
    help_en              text,
    category_id          uuid not null references question_category(id),
    -- E-12: Zustimmungsskala 1–5; «Nicht beurteilbar» optional je Frage; unbeantwortet ist immer zulässig.
    scale                text not null check (scale in ('AGREEMENT_1_5')),
    allow_not_applicable boolean not null default true,
    polarity             text not null check (polarity in ('POSITIVE','NEGATIVE')),
    content_hash         text,
    created_at           timestamptz not null default now(),
    created_by           uuid references user_account(id),
    published_at         timestamptz,
    published_by         uuid references user_account(id),
    unique (question_id, version_no),
    check ((status = 'PUBLISHED') = (published_at is not null and content_hash is not null))
);
create unique index question_one_draft on question_version(question_id) where status = 'DRAFT';

create table questionnaire (
    id                 uuid primary key,
    tenant_id          uuid not null references tenant(id),
    owner_org_unit_id  uuid references org_unit(id),
    kind               text not null check (kind in ('CORE','SUPPLEMENT')),
    name               text not null check (length(trim(name)) between 1 and 200),
    status             text not null check (status in ('ACTIVE','ARCHIVED')),
    created_at         timestamptz not null default now(),
    created_by         uuid references user_account(id),
    check ((kind = 'CORE') = (owner_org_unit_id is null))
);
create unique index questionnaire_one_core on questionnaire(tenant_id) where kind = 'CORE';
create unique index questionnaire_one_per_unit on questionnaire(tenant_id, owner_org_unit_id) where kind = 'SUPPLEMENT';

create table questionnaire_version (
    id                uuid primary key,
    tenant_id         uuid not null references tenant(id),
    questionnaire_id  uuid not null references questionnaire(id),
    version_no        integer not null check (version_no >= 1),
    status            text not null check (status in ('DRAFT','PUBLISHED')),
    content_hash      text,
    created_at        timestamptz not null default now(),
    created_by        uuid references user_account(id),
    published_at      timestamptz,
    published_by      uuid references user_account(id),
    unique (questionnaire_id, version_no),
    check ((status = 'PUBLISHED') = (published_at is not null and content_hash is not null))
);
create unique index questionnaire_one_draft on questionnaire_version(questionnaire_id) where status = 'DRAFT';

create table questionnaire_item (
    tenant_id                 uuid not null references tenant(id),
    questionnaire_version_id  uuid not null references questionnaire_version(id),
    question_version_id       uuid not null references question_version(id),
    question_id               uuid not null references question(id),
    position                  integer not null,
    binding_for_descendants   boolean not null default false,
    primary key (questionnaire_version_id, question_version_id),
    unique (questionnaire_version_id, question_id)
);

-- E-11: Vergleichbarkeit nur durch ausdrücklichen Entscheid mit Vier-Augen-Prinzip (auch auf DB-Ebene erzwungen).
create table comparability_declaration (
    id               uuid primary key,
    tenant_id        uuid not null references tenant(id),
    question_id      uuid not null references question(id),
    from_version_id  uuid not null references question_version(id),
    to_version_id    uuid not null references question_version(id),
    reason           text not null check (length(trim(reason)) between 5 and 1000),
    status           text not null check (status in ('REQUESTED','APPROVED','REJECTED')),
    requested_by     uuid not null references user_account(id),
    requested_at     timestamptz not null default now(),
    decided_by       uuid references user_account(id),
    decided_at       timestamptz,
    decision_note    text,
    check (from_version_id <> to_version_id),
    check (decided_by is null or decided_by <> requested_by),
    check ((status = 'REQUESTED') = (decided_by is null))
);
create unique index comparability_open_pair on comparability_declaration(from_version_id, to_version_id)
    where status in ('REQUESTED','APPROVED');

-- FB-06: Veröffentlichte Versionen sind unveränderlich (auch bei direktem SQL der Laufzeitrolle).
create function published_version_immutable() returns trigger language plpgsql as $$
begin
    if old.status = 'PUBLISHED' then
        raise exception 'Veroeffentlichte Version ist unveraenderlich (%)', tg_table_name;
    end if;
    return case when tg_op = 'DELETE' then old else new end;
end;
$$;
create trigger question_version_immutable before update or delete on question_version
    for each row execute function published_version_immutable();
create trigger questionnaire_version_immutable before update or delete on questionnaire_version
    for each row execute function published_version_immutable();

create function questionnaire_item_immutable() returns trigger language plpgsql as $$
declare
    st text;
begin
    select status into st from questionnaire_version
     where id = case when tg_op = 'DELETE' then old.questionnaire_version_id else new.questionnaire_version_id end;
    if st = 'PUBLISHED' then
        raise exception 'Inhalt einer veroeffentlichten Fragebogenversion ist unveraenderlich';
    end if;
    if tg_op = 'UPDATE' and old.questionnaire_version_id <> new.questionnaire_version_id then
        raise exception 'Zuordnung zur Fragebogenversion ist unveraenderlich';
    end if;
    return case when tg_op = 'DELETE' then old else new end;
end;
$$;
create trigger questionnaire_item_immutable before insert or update or delete on questionnaire_item
    for each row execute function questionnaire_item_immutable();

create function comparability_decided_immutable() returns trigger language plpgsql as $$
begin
    if tg_op = 'DELETE' or old.status <> 'REQUESTED' then
        raise exception 'Entschiedene Vergleichbarkeitserklaerungen sind unveraenderlich';
    end if;
    return new;
end;
$$;
create trigger comparability_immutable before update or delete on comparability_declaration
    for each row execute function comparability_decided_immutable();

grant select, insert, update on question_category, question, questionnaire, comparability_declaration to ${appRole};
grant select, insert, update, delete on question_version, questionnaire_version, questionnaire_item to ${appRole};
