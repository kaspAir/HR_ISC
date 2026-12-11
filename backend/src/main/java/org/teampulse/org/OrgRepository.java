package org.teampulse.org;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.teampulse.common.StructureNode;
import org.teampulse.common.StructureSnapshot;
import org.teampulse.common.StructureSnapshotProvider;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Datenzugriff für Organisationstypen, -einheiten und deren Versionen (mandantenbezogen). */
@Repository
public class OrgRepository implements StructureSnapshotProvider {

    private final JdbcClient jdbc;

    public OrgRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---------- Typen ----------

    public record TypeRow(UUID id, String key, String labelDe, String labelFr, String labelIt, String labelEn,
                          boolean maySurveyUnit, int sortOrder, boolean active) {
    }

    private static TypeRow mapType(ResultSet rs, int i) throws SQLException {
        return new TypeRow(rs.getObject("id", UUID.class), rs.getString("key"), rs.getString("label_de"),
                rs.getString("label_fr"), rs.getString("label_it"), rs.getString("label_en"),
                rs.getBoolean("may_be_survey_unit"), rs.getInt("sort_order"), rs.getBoolean("active"));
    }

    public List<TypeRow> listTypes(UUID tenant) {
        return jdbc.sql("select * from org_unit_type where tenant_id = :t order by sort_order, label_de")
                .param("t", tenant).query(OrgRepository::mapType).list();
    }

    public Optional<TypeRow> findType(UUID tenant, UUID id) {
        return jdbc.sql("select * from org_unit_type where tenant_id = :t and id = :id")
                .param("t", tenant).param("id", id).query(OrgRepository::mapType).optional();
    }

    public Optional<TypeRow> findTypeByKey(UUID tenant, String key) {
        return jdbc.sql("select * from org_unit_type where tenant_id = :t and key = :k")
                .param("t", tenant).param("k", key).query(OrgRepository::mapType).optional();
    }

    public void insertType(UUID tenant, TypeRow t) {
        jdbc.sql("""
                insert into org_unit_type (id, tenant_id, key, label_de, label_fr, label_it, label_en,
                                           may_be_survey_unit, sort_order, active)
                values (:id, :t, :k, :de, :fr, :it, :en, :su, :so, :a)
                """).param("id", t.id()).param("t", tenant).param("k", t.key()).param("de", t.labelDe())
                .param("fr", t.labelFr()).param("it", t.labelIt()).param("en", t.labelEn())
                .param("su", t.maySurveyUnit()).param("so", t.sortOrder()).param("a", t.active()).update();
    }

    public void updateType(UUID tenant, TypeRow t) {
        jdbc.sql("""
                update org_unit_type set label_de = :de, label_fr = :fr, label_it = :it, label_en = :en,
                    may_be_survey_unit = :su, sort_order = :so, active = :a
                where tenant_id = :t and id = :id
                """).param("de", t.labelDe()).param("fr", t.labelFr()).param("it", t.labelIt())
                .param("en", t.labelEn()).param("su", t.maySurveyUnit()).param("so", t.sortOrder())
                .param("a", t.active()).param("t", tenant).param("id", t.id()).update();
    }

    // ---------- Hierarchie ----------

    public UUID defaultHierarchy(UUID tenant) {
        return jdbc.sql("select id from hierarchy where tenant_id = :t and is_default")
                .param("t", tenant).query(UUID.class).single();
    }

    // ---------- Einheiten / Versionen ----------

    public record VersionRow(UUID versionId, UUID orgUnitId, UUID hierarchyId, LocalDate validFrom, LocalDate validTo,
                             UUID parentId, UUID typeId, String name, String externalRef, String sizeBand,
                             String status, String changeKind, String changeReason, UUID changedBy,
                             Instant createdAt) {
        public boolean active() {
            return "ACTIVE".equals(status);
        }
    }

    private static VersionRow mapVersion(ResultSet rs, int i) throws SQLException {
        return new VersionRow(rs.getObject("id", UUID.class), rs.getObject("org_unit_id", UUID.class),
                rs.getObject("hierarchy_id", UUID.class), rs.getObject("valid_from", LocalDate.class),
                rs.getObject("valid_to", LocalDate.class), rs.getObject("parent_id", UUID.class),
                rs.getObject("type_id", UUID.class), rs.getString("name"), rs.getString("external_ref"),
                rs.getString("size_band"), rs.getString("status"), rs.getString("change_kind"),
                rs.getString("change_reason"), rs.getObject("changed_by", UUID.class),
                rs.getTimestamp("created_at").toInstant());
    }

    public List<VersionRow> versionsAt(UUID tenant, LocalDate date) {
        return jdbc.sql("""
                select * from org_unit_version
                where tenant_id = :t and valid_from <= :d and (valid_to is null or valid_to > :d)
                """).param("t", tenant).param("d", date).query(OrgRepository::mapVersion).list();
    }

    public List<VersionRow> history(UUID tenant, UUID unitId) {
        return jdbc.sql("select * from org_unit_version where tenant_id = :t and org_unit_id = :u order by valid_from")
                .param("t", tenant).param("u", unitId).query(OrgRepository::mapVersion).list();
    }

    public Optional<VersionRow> openVersion(UUID tenant, UUID unitId) {
        return jdbc.sql("select * from org_unit_version where tenant_id = :t and org_unit_id = :u and valid_to is null")
                .param("t", tenant).param("u", unitId).query(OrgRepository::mapVersion).optional();
    }

    public boolean unitExists(UUID tenant, UUID unitId) {
        return jdbc.sql("select count(*) from org_unit where tenant_id = :t and id = :u")
                .param("t", tenant).param("u", unitId).query(Long.class).single() > 0;
    }

    /** Alle Stichtage ≥ d, an denen sich die Struktur des Mandanten ändert (inkl. d). */
    public List<LocalDate> changeDatesFrom(UUID tenant, LocalDate d) {
        return jdbc.sql("""
                select distinct valid_from as x from org_unit_version where tenant_id = :t and valid_from >= :d
                union
                select distinct valid_to as x from org_unit_version where tenant_id = :t and valid_to >= :d
                order by 1
                """).param("t", tenant).param("d", d).query(LocalDate.class).list();
    }

    public void insertUnit(UUID tenant, UUID id, UUID hierarchyId) {
        jdbc.sql("insert into org_unit (id, tenant_id, hierarchy_id) values (:id, :t, :h)")
                .param("id", id).param("t", tenant).param("h", hierarchyId).update();
    }

    public void insertVersion(UUID tenant, VersionRow v) {
        jdbc.sql("""
                insert into org_unit_version (id, tenant_id, org_unit_id, hierarchy_id, valid_from, valid_to,
                    parent_id, type_id, name, external_ref, size_band, status, change_kind, change_reason, changed_by)
                values (:id, :t, :u, :h, :vf, :vt, :p, :ty, :n, :ext, :sb, :st, :ck, :cr, :cb)
                """).param("id", v.versionId()).param("t", tenant).param("u", v.orgUnitId())
                .param("h", v.hierarchyId()).param("vf", v.validFrom()).param("vt", v.validTo())
                .param("p", v.parentId()).param("ty", v.typeId()).param("n", v.name())
                .param("ext", v.externalRef()).param("sb", v.sizeBand()).param("st", v.status())
                .param("ck", v.changeKind()).param("cr", v.changeReason()).param("cb", v.changedBy()).update();
    }

    public void closeVersion(UUID tenant, UUID versionId, LocalDate validTo) {
        jdbc.sql("update org_unit_version set valid_to = :vt where tenant_id = :t and id = :id")
                .param("vt", validTo).param("t", tenant).param("id", versionId).update();
    }

    /** Ersetzt die Version des gleichen Stichtags (E-29); der Vorher-Zustand steht im Audit-Protokoll. */
    public void replaceVersionContent(UUID tenant, VersionRow v) {
        jdbc.sql("""
                update org_unit_version set parent_id = :p, type_id = :ty, name = :n, external_ref = :ext,
                    size_band = :sb, status = :st, change_kind = :ck, change_reason = :cr, changed_by = :cb
                where tenant_id = :t and id = :id
                """).param("p", v.parentId()).param("ty", v.typeId()).param("n", v.name())
                .param("ext", v.externalRef()).param("sb", v.sizeBand()).param("st", v.status())
                .param("ck", v.changeKind()).param("cr", v.changeReason()).param("cb", v.changedBy())
                .param("t", tenant).param("id", v.versionId()).update();
    }

    public void lockTenantStructure(UUID tenant) {
        jdbc.sql("select pg_advisory_xact_lock(hashtext(:k))").param("k", "org:" + tenant).query().singleRow();
    }

    @Override
    public StructureSnapshot snapshot(UUID tenantId, LocalDate date) {
        return StructureSnapshot.of(date, versionsAt(tenantId, date).stream()
                .map(v -> new StructureNode(v.orgUnitId(), v.parentId(), v.hierarchyId(), v.active()))
                .toList());
    }
}
