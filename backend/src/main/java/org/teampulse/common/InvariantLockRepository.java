package org.teampulse.common;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Sperrkonzept N-1 (ADR-0009): Alle Änderungen, welche Berechtigungs- oder SoD-Invarianten beeinflussen können
 * (Rollenzuweisungen und -widerrufe, Rollendefinitionen, Strukturänderungen, Kontoverwaltung, sicherheitsrelevante
 * Mandanteneinstellungen per DB-Trigger), nehmen als ERSTE Sperre der Transaktion dieselbe transaktionsgebundene
 * Advisory-Sperre je Mandant. Prüfung und Änderung erfolgen danach in derselben Transaktion.
 * Sperrreihenfolge: (1) Invarianten-Sperre, (2) Zeilensperren, (3) Audit-Sperre – nie umgekehrt. Deadlock-Freiheit gilt
 * für die kontrollierten Pfade gemäss ADR-0009 §1 (Geltungsbereich dort).
 */
@Repository
public class InvariantLockRepository {

    /** Schlüssel muss mit dem Trigger auf tenant_setting übereinstimmen (Migration V4). */
    public static String key(UUID tenantId) {
        return "invariants:" + tenantId;
    }

    private final JdbcClient jdbc;

    public InvariantLockRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void acquire(UUID tenantId) {
        jdbc.sql("select pg_advisory_xact_lock(hashtext(:k))").param("k", key(tenantId)).query().singleRow();
    }
}
