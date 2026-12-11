package org.teampulse.it;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Inkrement 2.1 – Fragebogenmanagement (FB-01…FB-07, E-11, E-12): Versionierung, Unveränderlichkeit,
 * Vererbung über mehrere Ebenen, Vier-Augen-Prinzip, Berechtigungen entlang der Hierarchie.
 */
class QuestionnaireIT extends AbstractIT {

    String core1, core2, leaderVs, teamLead, otherLeader, orgAdmin;
    UUID type, root, bereich, vs, team, otherVs;

    @BeforeEach
    void setUp() throws Exception {
        orgAdmin = newAdmin();
        type = typeId(orgAdmin);
        root = createUnit(orgAdmin, null, type, "Wurzel");
        bereich = createUnit(orgAdmin, root, type, "Bereich");
        vs = createUnit(orgAdmin, bereich, type, "VS");
        team = createUnit(orgAdmin, vs, type, "Team");
        otherVs = createUnit(orgAdmin, bereich, type, "Anderer VS");
        core1 = newUserWith("QNR_CORE", null, false);
        core2 = newUserWith("QNR_CORE", null, false);
        leaderVs = newUserWith("LEADER", vs, true);
        teamLead = newUserWith("TEAM_LEAD", team, false);
        otherLeader = newUserWith("LEADER", otherVs, true);
    }

    private Map<String, Object> m(Object... kv) {
        Map<String, Object> r = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) r.put((String) kv[i], kv[i + 1]);
        return r;
    }

    private String owner(UUID u) {
        return u == null ? "core" : u.toString();
    }

    private String category(String user, UUID owner, String key, int order) throws Exception {
        return body(postAs(user, "/api/qnr/categories", m("owner", owner(owner), "key", key + "_" + uniqueKey(),
                "labels", m("de", "Kategorie " + key), "sortOrder", order)).andReturnStatus(201)).get("id").asString();
    }

    private static String uniqueKey() {
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase().replace('-', '_');
    }

    private Map<String, Object> content(String text, String categoryId) {
        return m("text", m("de", text, "fr", "Texte " + text), "categoryId", categoryId, "polarity", "POSITIVE",
                "allowNotApplicable", true);
    }

    private JsonNode createQuestion(String user, UUID owner, String text, String categoryId) throws Exception {
        return body(postAs(user, "/api/qnr/questions", m("owner", owner(owner), "key", "T." + uniqueKey(),
                "content", content(text, categoryId))).andReturnStatus(201));
    }

    private JsonNode publishedQuestion(String user, UUID owner, String text, String categoryId) throws Exception {
        String id = createQuestion(user, owner, text, categoryId).get("id").asString();
        return body(postAs(user, "/api/qnr/questions/" + id + "/publish", null).andReturnStatus(200));
    }

    private String latestVersion(JsonNode q) {
        JsonNode vs = q.get("versions");
        return vs.get(vs.size() - 1).get("id").asString();
    }

    private String code(AbstractIT.Call c) throws Exception {
        return body(c.content()).get("code").asString();
    }

    private void publishQuestionnaire(String user, UUID owner, List<Map<String, Object>> items) throws Exception {
        JsonNode q = body(getAs(user, "/api/qnr/questionnaires?owner=" + owner(owner)).andReturnStatus(200));
        String id;
        if (q == null || q.isNull() || q.isMissingNode()) {
            id = body(postAs(user, "/api/qnr/questionnaires", m("owner", owner(owner))).andReturnStatus(201)).get("id").asString();
        } else {
            id = q.get("id").asString();
            boolean hasDraft = false;
            for (JsonNode v : q.get("versions")) if (v.get("status").asString().equals("DRAFT")) hasDraft = true;
            if (!hasDraft) postAs(user, "/api/qnr/questionnaires/" + id + "/new-version", null).andReturnStatus(200);
        }
        putAs(user, "/api/qnr/questionnaires/" + id + "/draft", m("items", items)).andReturnStatus(200);
        postAs(user, "/api/qnr/questionnaires/" + id + "/publish", null).andReturnStatus(200);
    }

    /** Kernfragebogen (mandantenweit einmalig, ggf. aus anderen Tests vorhanden) mit offenem Entwurf. */
    private String coreQuestionnaireWithDraft() throws Exception {
        JsonNode qn = body(getAs(core1, "/api/qnr/questionnaires?owner=core").andReturnStatus(200));
        if (qn == null || qn.isNull() || qn.isMissingNode()) {
            return body(postAs(core1, "/api/qnr/questionnaires", m("owner", "core")).andReturnStatus(201)).get("id").asString();
        }
        String qid = qn.get("id").asString();
        postAs(core1, "/api/qnr/questionnaires/" + qid + "/new-version", null); // 409, falls bereits Entwurf – unkritisch
        return qid;
    }

    // ---------------- Versionierung und Unveränderlichkeit ----------------

    @Test
    void entwurfVeroeffentlichenUndNeueVersion() throws Exception {
        String cat = category(core1, null, "ZUS", 10);
        JsonNode q = createQuestion(core1, null, "Erste Fassung", cat);
        String id = q.get("id").asString();
        putAs(core1, "/api/qnr/questions/" + id + "/draft", content("Erste Fassung korrigiert", cat)).andReturnStatus(200);
        JsonNode pub = body(postAs(core1, "/api/qnr/questions/" + id + "/publish", null).andReturnStatus(200));
        assertThat(pub.get("versions").get(0).get("status").asString()).isEqualTo("PUBLISHED");
        assertThat(pub.get("versions").get(0).get("contentHash").asString()).hasSize(64);
        // Veröffentlichte Version nicht änderbar (kein Entwurf)
        var c = putAs(core1, "/api/qnr/questions/" + id + "/draft", content("Unerlaubt", cat));
        assertThat(c.status()).isEqualTo(409);
        assertThat(code(c)).isEqualTo("NO_DRAFT");
        // Neue Version: gleiche stabile ID, Version 2, Version 1 unverändert
        postAs(core1, "/api/qnr/questions/" + id + "/new-version", null).andReturnStatus(200);
        assertThat(postAs(core1, "/api/qnr/questions/" + id + "/new-version", null).status()).isEqualTo(409);
        putAs(core1, "/api/qnr/questions/" + id + "/draft", content("Zweite Fassung", cat)).andReturnStatus(200);
        JsonNode v2 = body(postAs(core1, "/api/qnr/questions/" + id + "/publish", null).andReturnStatus(200));
        assertThat(v2.get("id").asString()).isEqualTo(id);
        assertThat(v2.get("key").asString()).isEqualTo(q.get("key").asString());
        assertThat(v2.get("versions").size()).isEqualTo(2);
        assertThat(v2.get("versions").get(0).get("text").get("de").asString()).isEqualTo("Erste Fassung korrigiert");
        assertThat(v2.get("versions").get(1).get("text").get("de").asString()).isEqualTo("Zweite Fassung");
        // Mehrsprachigkeit im Modell
        assertThat(v2.get("versions").get(1).get("text").get("fr").asString()).isEqualTo("Texte Zweite Fassung");
    }

    @Test
    void veroeffentlichteVersionenAufDatenbankebeneUnveraenderlich() throws Exception {
        String cat = category(core1, null, "DB", 10);
        JsonNode q = publishedQuestion(core1, null, "Unveränderlich", cat);
        String vid = latestVersion(q);
        publishQuestionnaire(core1, null, List.of(m("questionVersionId", vid, "bindingForDescendants", false)));
        String pw = UUID.randomUUID().toString();
        jdbc.sql("alter role tp_app password '" + pw + "'").update();
        try (Connection c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), "tp_app", pw); var s = c.createStatement()) {
            assertThatThrownBy(() -> s.execute("update question_version set text_de = 'x' where id = '" + vid + "'"))
                    .hasMessageContaining("unveraenderlich");
            assertThatThrownBy(() -> s.execute("delete from question_version where id = '" + vid + "'"))
                    .hasMessageContaining("unveraenderlich");
            assertThatThrownBy(() -> s.execute("update questionnaire_item set position = 99 where question_version_id = '" + vid + "'"))
                    .hasMessageContaining("unveraenderlich");
            assertThatThrownBy(() -> s.execute("delete from questionnaire_item where question_version_id = '" + vid + "'"))
                    .hasMessageContaining("unveraenderlich");
            assertThatThrownBy(() -> s.execute("update questionnaire_version set content_hash = 'x' where status = 'PUBLISHED'"))
                    .hasMessageContaining("unveraenderlich");
        }
    }

    @Test
    void fragebogenNurMitVeroeffentlichtenFragenVeroeffentlichbar() throws Exception {
        String cat = category(core1, null, "PUB", 10);
        JsonNode draftOnly = createQuestion(core1, null, "Nur Entwurf", cat);
        String qid = coreQuestionnaireWithDraft();
        putAs(core1, "/api/qnr/questionnaires/" + qid + "/draft",
                m("items", List.of(m("questionVersionId", latestVersion(draftOnly))))).andReturnStatus(200);
        var c = postAs(core1, "/api/qnr/questionnaires/" + qid + "/publish", null);
        assertThat(c.status()).isEqualTo(409);
        assertThat(code(c)).isEqualTo("QUESTION_NOT_PUBLISHED");
    }

    @Test
    void archivierteFragenNichtMehrVerwendbar() throws Exception {
        String cat = category(core1, null, "ARC", 10);
        JsonNode q = publishedQuestion(core1, null, "Archivieren", cat);
        String id = q.get("id").asString();
        postAs(core1, "/api/qnr/questions/" + id + "/archive", null).andReturnStatus(200);
        assertThat(code(postAs(core1, "/api/qnr/questions/" + id + "/new-version", null))).isEqualTo("QUESTION_ARCHIVED");
        String qid = coreQuestionnaireWithDraft();
        var c = putAs(core1, "/api/qnr/questionnaires/" + qid + "/draft", m("items", List.of(m("questionVersionId", latestVersion(q)))));
        assertThat(code(c)).isEqualTo("QUESTION_ARCHIVED");
        // Historie bleibt lesbar
        assertThat(body(getAs(core1, "/api/qnr/questions/" + id).andReturnStatus(200)).get("versions").size()).isEqualTo(1);
    }

    // ---------------- Vererbung ----------------

    @Test
    void vererbungUeberMehrereEbenenInDerVorschau() throws Exception {
        String bereichAdmin = newUserWith("LEADER", bereich, true);
        String coreCat = category(core1, null, "KERN", 10);
        String kern1 = latestVersion(publishedQuestion(core1, null, "Kernfrage A", coreCat));
        String kern2 = latestVersion(publishedQuestion(core1, null, "Kernfrage B", coreCat));
        publishQuestionnaire(core1, null, List.of(m("questionVersionId", kern1), m("questionVersionId", kern2)));

        String bCat = category(bereichAdmin, bereich, "BER", 40);
        String b1 = latestVersion(publishedQuestion(bereichAdmin, bereich, "Bereich verbindlich", bCat));
        String b2 = latestVersion(publishedQuestion(bereichAdmin, bereich, "Bereich nur selbst", bCat));
        publishQuestionnaire(bereichAdmin, bereich, List.of(m("questionVersionId", b1, "bindingForDescendants", true),
                m("questionVersionId", b2, "bindingForDescendants", false)));

        String vCat = category(leaderVs, vs, "VS", 50);
        String v1 = latestVersion(publishedQuestion(leaderVs, vs, "VS verbindlich", vCat));
        publishQuestionnaire(leaderVs, vs, List.of(m("questionVersionId", v1, "bindingForDescendants", true)));

        String tCat = category(teamLead, team, "TEAM", 60);
        String t1 = latestVersion(publishedQuestion(teamLead, team, "Teamfrage", tCat));
        publishQuestionnaire(teamLead, team, List.of(m("questionVersionId", t1)));

        JsonNode p = body(getAs(teamLead, "/api/qnr/preview?unitId=" + team).andReturnStatus(200));
        List<String> texts = new ArrayList<>();
        List<String> origins = new ArrayList<>();
        for (JsonNode e : p.get("entries")) {
            texts.add(e.get("text").get("de").asString());
            origins.add(e.get("origin").asString());
        }
        assertThat(texts).containsExactly("Kernfrage A", "Kernfrage B", "Bereich verbindlich", "VS verbindlich", "Teamfrage");
        assertThat(origins).containsExactly("CORE", "CORE", "INHERITED", "INHERITED", "OWN");
        // Nicht verbindliche Bereichsfrage nur auf Bereichsebene
        JsonNode pb = body(getAs(bereichAdmin, "/api/qnr/preview?unitId=" + bereich).andReturnStatus(200));
        List<String> bt = new ArrayList<>();
        pb.get("entries").forEach(e -> bt.add(e.get("text").get("de").asString()));
        assertThat(bt).containsExactly("Kernfrage A", "Kernfrage B", "Bereich verbindlich", "Bereich nur selbst");
        // Skala gemäss E-12
        assertThat(p.get("scale").get("values").size()).isEqualTo(5);
        assertThat(p.get("scale").get("unansweredAllowed").asBoolean()).isTrue();
    }

    @Test
    void kernfragenDurchUntereinheitenWederVeraendertNochEntfernt() throws Exception {
        String coreCat = category(core1, null, "KERN2", 10);
        JsonNode core = publishedQuestion(core1, null, "Kernfrage geschützt", coreCat);
        String coreId = core.get("id").asString();
        // Keine Bearbeitung von Kernfragen durch Bereichsführung
        assertThat(putAs(leaderVs, "/api/qnr/questions/" + coreId + "/draft", content("x", coreCat)).status()).isEqualTo(403);
        assertThat(postAs(leaderVs, "/api/qnr/questions/" + coreId + "/new-version", null).status()).isEqualTo(403);
        assertThat(postAs(leaderVs, "/api/qnr/questions/" + coreId + "/archive", null).status()).isEqualTo(403);
        // Kernfrage nicht in einen Zusatzfragebogen aufnehmbar (kann dort nicht «überschrieben» werden)
        String qid = body(postAs(leaderVs, "/api/qnr/questionnaires", m("owner", vs.toString())).andReturnStatus(201)).get("id").asString();
        var c = putAs(leaderVs, "/api/qnr/questionnaires/" + qid + "/draft", m("items", List.of(m("questionVersionId", latestVersion(core)))));
        assertThat(code(c)).isEqualTo("QUESTION_SCOPE");
        // Zusatzfragen nicht in Kernkategorien
        assertThat(code(postAs(leaderVs, "/api/qnr/questions", m("owner", vs.toString(), "key", "T." + uniqueKey(),
                "content", content("x", coreCat))))).isEqualTo("CATEGORY_SCOPE");
    }

    // ---------------- Berechtigungen ----------------

    @Test
    void berechtigungenEntlangDerHierarchie() throws Exception {
        String coreCat = category(core1, null, "KERN3", 10);
        // Kern nur mit mandantenweitem QNR_EDIT_CORE
        assertThat(postAs(leaderVs, "/api/qnr/categories", m("owner", "core", "key", "X_" + uniqueKey(), "labels", m("de", "x"))).status()).isEqualTo(403);
        assertThat(postAs(leaderVs, "/api/qnr/questions", m("owner", "core", "key", "T." + uniqueKey(), "content", content("x", coreCat))).status()).isEqualTo(403);
        String scopedCore = newUserWith("QNR_CORE", vs, true);
        assertThat(postAs(scopedCore, "/api/qnr/questions", m("owner", "core", "key", "T." + uniqueKey(), "content", content("x", coreCat))).status()).isEqualTo(403);
        // Zusatz: eigener Bereich inkl. Untereinheiten ja, fremder Bereich nein
        String vsCat = category(leaderVs, vs, "VSB", 10);
        createQuestion(leaderVs, team, "Für das Team durch VS-Führung", category(leaderVs, team, "TB", 10));
        assertThat(postAs(otherLeader, "/api/qnr/questions", m("owner", vs.toString(), "key", "T." + uniqueKey(), "content", content("x", vsCat))).status()).isEqualTo(403);
        assertThat(postAs(teamLead, "/api/qnr/questions", m("owner", vs.toString(), "key", "T." + uniqueKey(), "content", content("x", vsCat))).status()).isEqualTo(403);
        JsonNode vsQ = createQuestion(leaderVs, vs, "VS-Frage", vsCat);
        assertThat(postAs(teamLead, "/api/qnr/questions/" + vsQ.get("id").asString() + "/publish", null).status()).isEqualTo(403);
        assertThat(postAs(otherLeader, "/api/qnr/questions/" + vsQ.get("id").asString() + "/publish", null).status()).isEqualTo(403);
        // Lesen fremder Zusatzfragen und Vorschau fremder Einheiten verweigert
        assertThat(getAs(otherLeader, "/api/qnr/questions?owner=" + vs).status()).isEqualTo(403);
        assertThat(getAs(otherLeader, "/api/qnr/preview?unitId=" + team).status()).isEqualTo(403);
        assertThat(getAs(otherLeader, "/api/qnr/questions/" + vsQ.get("id").asString()).status()).isEqualTo(403);
        // Technik/Revision ohne Fragebogenrechte
        String auditor = newUserWith("AUDITOR", null, false);
        assertThat(getAs(auditor, "/api/qnr/questions?owner=core").status()).isEqualTo(403);
        // Kernverantwortung liest Zusatzfragen, bearbeitet sie aber nicht
        assertThat(getAs(core1, "/api/qnr/questions?owner=" + vs).status()).isEqualTo(200);
        assertThat(postAs(core1, "/api/qnr/questions/" + vsQ.get("id").asString() + "/publish", null).status()).isEqualTo(403);
        // Unbekannte Objekte ohne Existenzauskunft
        assertThat(getAs(leaderVs, "/api/qnr/questions/" + UUID.randomUUID()).status()).isEqualTo(403);
    }

    // ---------------- Vergleichbarkeit (E-11) ----------------

    @Test
    void vierAugenPrinzipFuerVergleichbarkeit() throws Exception {
        String cat = category(core1, null, "VGL", 10);
        JsonNode q = publishedQuestion(core1, null, "Ich bin zufrieden mit der Zusamenarbeit.", cat);
        String id = q.get("id").asString();
        String v1 = latestVersion(q);
        postAs(core1, "/api/qnr/questions/" + id + "/new-version", null).andReturnStatus(200);
        putAs(core1, "/api/qnr/questions/" + id + "/draft", content("Ich bin zufrieden mit der Zusammenarbeit.", cat)).andReturnStatus(200);
        String v2 = latestVersion(body(postAs(core1, "/api/qnr/questions/" + id + "/publish", null).andReturnStatus(200)));
        // Ohne Erklärung nicht vergleichbar
        assertThat(body(getAs(core1, "/api/qnr/questions/" + id + "/comparability-families").andReturnStatus(200)).size()).isZero();
        JsonNode d = body(postAs(core1, "/api/qnr/comparability", m("fromVersionId", v1, "toVersionId", v2,
                "reason", "Nur Tippfehler korrigiert")).andReturnStatus(201));
        String did = d.get("id").asString();
        // Dieselbe Person darf nicht entscheiden
        var self = postAs(core1, "/api/qnr/comparability/" + did + "/approve", m("note", "selbst"));
        assertThat(self.status()).isEqualTo(409);
        assertThat(code(self)).isEqualTo("FOUR_EYES");
        // Unberechtigte Person darf nicht entscheiden
        assertThat(postAs(leaderVs, "/api/qnr/comparability/" + did + "/approve", m("note", "x")).status()).isEqualTo(403);
        // Andere berechtigte Person genehmigt
        postAs(core2, "/api/qnr/comparability/" + did + "/approve", m("note", "einverstanden")).andReturnStatus(200);
        assertThat(code(postAs(core2, "/api/qnr/comparability/" + did + "/reject", null))).isEqualTo("ALREADY_DECIDED");
        JsonNode fam = body(getAs(core1, "/api/qnr/questions/" + id + "/comparability-families").andReturnStatus(200));
        assertThat(fam.get(0).toString()).contains("1").contains("2");
        // DB-Ebene: Vier-Augen-Check und Unveränderlichkeit entschiedener Erklärungen
        UUID requester = userId(core1);
        assertThatThrownBy(() -> jdbc.sql("""
                insert into comparability_declaration (id, tenant_id, question_id, from_version_id, to_version_id, reason,
                    status, requested_by, decided_by, decided_at) values (gen_random_uuid(), :t, :q, :f, :to, 'Begruendung',
                    'REJECTED', :u, :u, now())
                """).param("t", tenant.tenantId()).param("q", UUID.fromString(id)).param("f", UUID.fromString(v1))
                .param("to", UUID.fromString(v2)).param("u", requester).update()).hasMessageContaining("check");
        assertThatThrownBy(() -> jdbc.sql("update comparability_declaration set reason = 'x' where id = :id")
                .param("id", UUID.fromString(did)).update()).hasMessageContaining("unveraenderlich");
        // Audit
        long n = jdbc.sql("select count(*) from audit_event where object_id = :id and action like 'QNR_COMPARABILITY_%'")
                .param("id", did).query(Long.class).single();
        assertThat(n).isEqualTo(2);
    }

    @Test
    void skalenOderPolaritaetswechselNieErklaerbar() throws Exception {
        String cat = category(core1, null, "POL", 10);
        JsonNode q = publishedQuestion(core1, null, "Ich fühle mich wohl.", cat);
        String id = q.get("id").asString();
        String v1 = latestVersion(q);
        postAs(core1, "/api/qnr/questions/" + id + "/new-version", null).andReturnStatus(200);
        Map<String, Object> neg = content("Ich fühle mich unwohl.", cat);
        neg.put("polarity", "NEGATIVE");
        putAs(core1, "/api/qnr/questions/" + id + "/draft", neg).andReturnStatus(200);
        String v2 = latestVersion(body(postAs(core1, "/api/qnr/questions/" + id + "/publish", null).andReturnStatus(200)));
        assertThat(code(postAs(core1, "/api/qnr/comparability", m("fromVersionId", v1, "toVersionId", v2, "reason", "Umformuliert"))))
                .isEqualTo("NOT_DECLARABLE");
        // Entwürfe nicht vergleichbar
        postAs(core1, "/api/qnr/questions/" + id + "/new-version", null).andReturnStatus(200);
        String draft = latestVersion(body(getAs(core1, "/api/qnr/questions/" + id).andReturnStatus(200)));
        assertThat(code(postAs(core1, "/api/qnr/comparability", m("fromVersionId", v2, "toVersionId", draft, "reason", "Entwurf"))))
                .isEqualTo("NOT_PUBLISHED");
    }

    @Test
    void reihenfolgeKonfigurierbarUndAuditiert() throws Exception {
        String catA = category(core1, null, "REIHE_A", 20);
        String catB = category(core1, null, "REIHE_B", 10);
        String a1 = latestVersion(publishedQuestion(core1, null, "A1", catA));
        String a2 = latestVersion(publishedQuestion(core1, null, "A2", catA));
        String b1 = latestVersion(publishedQuestion(core1, null, "B1", catB));
        publishQuestionnaire(core1, null, List.of(m("questionVersionId", a2), m("questionVersionId", a1), m("questionVersionId", b1)));
        JsonNode p = body(getAs(teamLead, "/api/qnr/preview?unitId=" + team).andReturnStatus(200));
        List<String> t = new ArrayList<>();
        p.get("entries").forEach(e -> t.add(e.get("text").get("de").asString()));
        // Kategorie B (Reihenfolge 10) vor A (20); innerhalb A gilt die gewählte Position (A2 vor A1)
        assertThat(t).containsSubsequence("B1", "A2", "A1");
        long published = jdbc.sql("select count(*) from audit_event where action = 'QNR_QUESTIONNAIRE_PUBLISHED'")
                .query(Long.class).single();
        assertThat(published).isGreaterThanOrEqualTo(1);
    }
}
