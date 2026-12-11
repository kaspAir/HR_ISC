package org.teampulse.questionnaire;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.teampulse.questionnaire.QnrModel.*;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Datenzugriff Fragebogenmanagement. Jede Abfrage ist mandantenbezogen. */
@Repository
public class QuestionnaireRepository {

    private final JdbcClient jdbc;

    public QuestionnaireRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Instant ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }

    private static Labels labels(ResultSet rs, String prefix) throws SQLException {
        return new Labels(rs.getString(prefix + "_de"), rs.getString(prefix + "_fr"), rs.getString(prefix + "_it"),
                rs.getString(prefix + "_en"));
    }

    // ---------------- Kategorien ----------------

    private static Category mapCategory(ResultSet rs, int i) throws SQLException {
        return new Category(rs.getObject("id", UUID.class), rs.getObject("owner_org_unit_id", UUID.class),
                rs.getString("key"), labels(rs, "label"), rs.getInt("sort_order"), Status.valueOf(rs.getString("status")));
    }

    public List<Category> categories(UUID tenant) {
        return jdbc.sql("select * from question_category where tenant_id = :t order by sort_order, label_de")
                .param("t", tenant).query(QuestionnaireRepository::mapCategory).list();
    }

    public Optional<Category> category(UUID tenant, UUID id) {
        return jdbc.sql("select * from question_category where tenant_id = :t and id = :id")
                .param("t", tenant).param("id", id).query(QuestionnaireRepository::mapCategory).optional();
    }

    public void insertCategory(UUID tenant, Category c, UUID by) {
        jdbc.sql("""
                insert into question_category (id, tenant_id, owner_org_unit_id, key, label_de, label_fr, label_it,
                    label_en, sort_order, status, created_by)
                values (:id, :t, :o, :k, :de, :fr, :it, :en, :so, :st, :by)
                """).param("id", c.id()).param("t", tenant).param("o", c.ownerOrgUnitId()).param("k", c.key())
                .param("de", c.labels().de()).param("fr", c.labels().fr()).param("it", c.labels().it())
                .param("en", c.labels().en()).param("so", c.sortOrder()).param("st", c.status().name())
                .param("by", by).update();
    }

    public void updateCategory(UUID tenant, Category c) {
        jdbc.sql("""
                update question_category set label_de = :de, label_fr = :fr, label_it = :it, label_en = :en,
                    sort_order = :so, status = :st
                where tenant_id = :t and id = :id
                """).param("de", c.labels().de()).param("fr", c.labels().fr()).param("it", c.labels().it())
                .param("en", c.labels().en()).param("so", c.sortOrder()).param("st", c.status().name())
                .param("t", tenant).param("id", c.id()).update();
    }

    // ---------------- Fragen ----------------

    private static Question mapQuestion(ResultSet rs, int i) throws SQLException {
        return new Question(rs.getObject("id", UUID.class), rs.getString("key"),
                rs.getObject("owner_org_unit_id", UUID.class), Status.valueOf(rs.getString("status")),
                ts(rs, "created_at"));
    }

    public List<Question> questions(UUID tenant) {
        return jdbc.sql("select * from question where tenant_id = :t order by key")
                .param("t", tenant).query(QuestionnaireRepository::mapQuestion).list();
    }

    public Optional<Question> question(UUID tenant, UUID id) {
        return jdbc.sql("select * from question where tenant_id = :t and id = :id")
                .param("t", tenant).param("id", id).query(QuestionnaireRepository::mapQuestion).optional();
    }

    public boolean questionKeyExists(UUID tenant, String key) {
        return jdbc.sql("select count(*) from question where tenant_id = :t and key = :k")
                .param("t", tenant).param("k", key).query(Long.class).single() > 0;
    }

    public void insertQuestion(UUID tenant, Question q, UUID by) {
        jdbc.sql("""
                insert into question (id, tenant_id, key, owner_org_unit_id, status, created_by)
                values (:id, :t, :k, :o, :st, :by)
                """).param("id", q.id()).param("t", tenant).param("k", q.key()).param("o", q.ownerOrgUnitId())
                .param("st", q.status().name()).param("by", by).update();
    }

    public void setQuestionStatus(UUID tenant, UUID id, Status status) {
        jdbc.sql("update question set status = :st where tenant_id = :t and id = :id")
                .param("st", status.name()).param("t", tenant).param("id", id).update();
    }

    /** Sperrt die Frage für die Dauer der Transaktion (Versionswechsel serialisieren). */
    public void lockQuestion(UUID tenant, UUID id) {
        jdbc.sql("select id from question where tenant_id = :t and id = :id for update")
                .param("t", tenant).param("id", id).query().listOfRows();
    }

    // ---------------- Frageversionen ----------------

    private static QuestionVersion mapVersion(ResultSet rs, int i) throws SQLException {
        var content = new QuestionContent(labels(rs, "text"), labels(rs, "help"), rs.getObject("category_id", UUID.class),
                Polarity.valueOf(rs.getString("polarity")), rs.getBoolean("allow_not_applicable"));
        return new QuestionVersion(rs.getObject("id", UUID.class), rs.getObject("question_id", UUID.class),
                rs.getInt("version_no"), VersionStatus.valueOf(rs.getString("status")), content, rs.getString("scale"),
                rs.getString("content_hash"), ts(rs, "created_at"), rs.getObject("created_by", UUID.class),
                ts(rs, "published_at"), rs.getObject("published_by", UUID.class));
    }

    public List<QuestionVersion> versionsOf(UUID tenant, UUID questionId) {
        return jdbc.sql("select * from question_version where tenant_id = :t and question_id = :q order by version_no")
                .param("t", tenant).param("q", questionId).query(QuestionnaireRepository::mapVersion).list();
    }

    public List<QuestionVersion> allVersions(UUID tenant) {
        return jdbc.sql("select * from question_version where tenant_id = :t order by question_id, version_no")
                .param("t", tenant).query(QuestionnaireRepository::mapVersion).list();
    }

    public Optional<QuestionVersion> version(UUID tenant, UUID id) {
        return jdbc.sql("select * from question_version where tenant_id = :t and id = :id")
                .param("t", tenant).param("id", id).query(QuestionnaireRepository::mapVersion).optional();
    }

    public void insertVersion(UUID tenant, QuestionVersion v) {
        var c = v.content();
        jdbc.sql("""
                insert into question_version (id, tenant_id, question_id, version_no, status, text_de, text_fr, text_it,
                    text_en, help_de, help_fr, help_it, help_en, category_id, scale, allow_not_applicable, polarity,
                    content_hash, created_by, published_at, published_by)
                values (:id, :t, :q, :no, :st, :tde, :tfr, :tit, :ten, :hde, :hfr, :hit, :hen, :cat, :scale, :na, :pol,
                    :hash, :by, :pat, :pby)
                """).param("id", v.id()).param("t", tenant).param("q", v.questionId()).param("no", v.versionNo())
                .param("st", v.status().name()).param("tde", c.text().de()).param("tfr", c.text().fr())
                .param("tit", c.text().it()).param("ten", c.text().en()).param("hde", c.help().de())
                .param("hfr", c.help().fr()).param("hit", c.help().it()).param("hen", c.help().en())
                .param("cat", c.categoryId()).param("scale", v.scale()).param("na", c.allowNotApplicable())
                .param("pol", c.polarity().name()).param("hash", v.contentHash()).param("by", v.createdBy())
                .param("pat", v.publishedAt() == null ? null : Timestamp.from(v.publishedAt()))
                .param("pby", v.publishedBy()).update();
    }

    public int updateDraftContent(UUID tenant, UUID versionId, QuestionContent c) {
        return jdbc.sql("""
                update question_version set text_de = :tde, text_fr = :tfr, text_it = :tit, text_en = :ten,
                    help_de = :hde, help_fr = :hfr, help_it = :hit, help_en = :hen, category_id = :cat,
                    allow_not_applicable = :na, polarity = :pol
                where tenant_id = :t and id = :id and status = 'DRAFT'
                """).param("tde", c.text().de()).param("tfr", c.text().fr()).param("tit", c.text().it())
                .param("ten", c.text().en()).param("hde", c.help().de()).param("hfr", c.help().fr())
                .param("hit", c.help().it()).param("hen", c.help().en()).param("cat", c.categoryId())
                .param("na", c.allowNotApplicable()).param("pol", c.polarity().name())
                .param("t", tenant).param("id", versionId).update();
    }

    public int publishVersion(UUID tenant, UUID versionId, String hash, UUID by) {
        return jdbc.sql("""
                update question_version set status = 'PUBLISHED', content_hash = :h, published_at = now(), published_by = :by
                where tenant_id = :t and id = :id and status = 'DRAFT'
                """).param("h", hash).param("by", by).param("t", tenant).param("id", versionId).update();
    }

    public int deleteDraftVersion(UUID tenant, UUID versionId) {
        return jdbc.sql("delete from question_version where tenant_id = :t and id = :id and status = 'DRAFT'")
                .param("t", tenant).param("id", versionId).update();
    }

    public boolean versionUsedInQuestionnaire(UUID tenant, UUID versionId) {
        return jdbc.sql("select count(*) from questionnaire_item where tenant_id = :t and question_version_id = :v")
                .param("t", tenant).param("v", versionId).query(Long.class).single() > 0;
    }

    // ---------------- Fragebogen ----------------

    private static Questionnaire mapQuestionnaire(ResultSet rs, int i) throws SQLException {
        return new Questionnaire(rs.getObject("id", UUID.class), rs.getObject("owner_org_unit_id", UUID.class),
                rs.getString("kind"), rs.getString("name"), Status.valueOf(rs.getString("status")));
    }

    public List<Questionnaire> questionnaires(UUID tenant) {
        return jdbc.sql("select * from questionnaire where tenant_id = :t order by kind, name")
                .param("t", tenant).query(QuestionnaireRepository::mapQuestionnaire).list();
    }

    public Optional<Questionnaire> questionnaire(UUID tenant, UUID id) {
        return jdbc.sql("select * from questionnaire where tenant_id = :t and id = :id")
                .param("t", tenant).param("id", id).query(QuestionnaireRepository::mapQuestionnaire).optional();
    }

    public Optional<Questionnaire> questionnaireOf(UUID tenant, UUID ownerOrgUnitId) {
        return jdbc.sql("""
                select * from questionnaire where tenant_id = :t
                  and ((:o::uuid is null and owner_org_unit_id is null) or owner_org_unit_id = :o::uuid)
                """).param("t", tenant).param("o", ownerOrgUnitId).query(QuestionnaireRepository::mapQuestionnaire).optional();
    }

    public void insertQuestionnaire(UUID tenant, Questionnaire q, UUID by) {
        jdbc.sql("""
                insert into questionnaire (id, tenant_id, owner_org_unit_id, kind, name, status, created_by)
                values (:id, :t, :o, :k, :n, :st, :by)
                """).param("id", q.id()).param("t", tenant).param("o", q.ownerOrgUnitId()).param("k", q.kind())
                .param("n", q.name()).param("st", q.status().name()).param("by", by).update();
    }

    public void lockQuestionnaire(UUID tenant, UUID id) {
        jdbc.sql("select id from questionnaire where tenant_id = :t and id = :id for update")
                .param("t", tenant).param("id", id).query().listOfRows();
    }

    private static QuestionnaireVersion mapQnrVersion(ResultSet rs, int i) throws SQLException {
        return new QuestionnaireVersion(rs.getObject("id", UUID.class), rs.getObject("questionnaire_id", UUID.class),
                rs.getInt("version_no"), VersionStatus.valueOf(rs.getString("status")), rs.getString("content_hash"),
                ts(rs, "created_at"), rs.getObject("created_by", UUID.class), ts(rs, "published_at"),
                rs.getObject("published_by", UUID.class));
    }

    public List<QuestionnaireVersion> questionnaireVersions(UUID tenant, UUID questionnaireId) {
        return jdbc.sql("select * from questionnaire_version where tenant_id = :t and questionnaire_id = :q order by version_no")
                .param("t", tenant).param("q", questionnaireId).query(QuestionnaireRepository::mapQnrVersion).list();
    }

    public void insertQuestionnaireVersion(UUID tenant, QuestionnaireVersion v) {
        jdbc.sql("""
                insert into questionnaire_version (id, tenant_id, questionnaire_id, version_no, status, content_hash,
                    created_by, published_at, published_by)
                values (:id, :t, :q, :no, :st, :h, :by, :pat, :pby)
                """).param("id", v.id()).param("t", tenant).param("q", v.questionnaireId()).param("no", v.versionNo())
                .param("st", v.status().name()).param("h", v.contentHash()).param("by", v.createdBy())
                .param("pat", v.publishedAt() == null ? null : Timestamp.from(v.publishedAt()))
                .param("pby", v.publishedBy()).update();
    }

    public int publishQuestionnaireVersion(UUID tenant, UUID versionId, String hash, UUID by) {
        return jdbc.sql("""
                update questionnaire_version set status = 'PUBLISHED', content_hash = :h, published_at = now(), published_by = :by
                where tenant_id = :t and id = :id and status = 'DRAFT'
                """).param("h", hash).param("by", by).param("t", tenant).param("id", versionId).update();
    }

    public List<Item> items(UUID tenant, UUID questionnaireVersionId) {
        return jdbc.sql("""
                select question_version_id, question_id, position, binding_for_descendants from questionnaire_item
                where tenant_id = :t and questionnaire_version_id = :v order by position
                """).param("t", tenant).param("v", questionnaireVersionId)
                .query((rs, i) -> new Item(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getInt(3),
                        rs.getBoolean(4))).list();
    }

    public void replaceItems(UUID tenant, UUID questionnaireVersionId, List<Item> items) {
        jdbc.sql("delete from questionnaire_item where tenant_id = :t and questionnaire_version_id = :v")
                .param("t", tenant).param("v", questionnaireVersionId).update();
        for (Item it : items) {
            jdbc.sql("""
                    insert into questionnaire_item (tenant_id, questionnaire_version_id, question_version_id, question_id,
                        position, binding_for_descendants)
                    values (:t, :v, :qv, :q, :p, :b)
                    """).param("t", tenant).param("v", questionnaireVersionId).param("qv", it.questionVersionId())
                    .param("q", it.questionId()).param("p", it.position()).param("b", it.bindingForDescendants()).update();
        }
    }

    // ---------------- Vergleichbarkeit ----------------

    private static Declaration mapDeclaration(ResultSet rs, int i) throws SQLException {
        return new Declaration(rs.getObject("id", UUID.class), rs.getObject("question_id", UUID.class),
                rs.getObject("from_version_id", UUID.class), rs.getObject("to_version_id", UUID.class),
                rs.getString("reason"), rs.getString("status"), rs.getObject("requested_by", UUID.class),
                ts(rs, "requested_at"), rs.getObject("decided_by", UUID.class), ts(rs, "decided_at"),
                rs.getString("decision_note"));
    }

    public List<Declaration> declarations(UUID tenant, UUID questionId) {
        return jdbc.sql("""
                select * from comparability_declaration where tenant_id = :t
                  and (:q::uuid is null or question_id = :q::uuid) order by requested_at
                """).param("t", tenant).param("q", questionId).query(QuestionnaireRepository::mapDeclaration).list();
    }

    public Optional<Declaration> declarationForUpdate(UUID tenant, UUID id) {
        return jdbc.sql("select * from comparability_declaration where tenant_id = :t and id = :id for update")
                .param("t", tenant).param("id", id).query(QuestionnaireRepository::mapDeclaration).optional();
    }

    public void insertDeclaration(UUID tenant, Declaration d) {
        jdbc.sql("""
                insert into comparability_declaration (id, tenant_id, question_id, from_version_id, to_version_id,
                    reason, status, requested_by)
                values (:id, :t, :q, :f, :to, :r, 'REQUESTED', :by)
                """).param("id", d.id()).param("t", tenant).param("q", d.questionId()).param("f", d.fromVersionId())
                .param("to", d.toVersionId()).param("r", d.reason()).param("by", d.requestedBy()).update();
    }

    public int decide(UUID tenant, UUID id, String status, UUID by, String note) {
        return jdbc.sql("""
                update comparability_declaration set status = :s, decided_by = :by, decided_at = now(), decision_note = :n
                where tenant_id = :t and id = :id and status = 'REQUESTED'
                """).param("s", status).param("by", by).param("n", note).param("t", tenant).param("id", id).update();
    }
}
