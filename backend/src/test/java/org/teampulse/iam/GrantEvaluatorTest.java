package org.teampulse.iam;

import org.junit.jupiter.api.Test;
import org.teampulse.common.StructureNode;
import org.teampulse.common.StructureSnapshot;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.teampulse.iam.Permission.*;

class GrantEvaluatorTest {

    static final LocalDate D = LocalDate.of(2026, 12, 11);
    static final UUID H = UUID.randomUUID();
    final UUID root = UUID.randomUUID(), vs1 = UUID.randomUUID(), vs2 = UUID.randomUUID(),
            t1 = UUID.randomUUID(), t3 = UUID.randomUUID();
    final StructureSnapshot s = StructureSnapshot.of(D, List.of(
            new StructureNode(root, null, H, true), new StructureNode(vs1, root, H, true),
            new StructureNode(vs2, root, H, true), new StructureNode(t1, vs1, H, true),
            new StructureNode(t3, vs2, H, true)));

    static Grant g(Set<Permission> p, UUID unit, boolean inherit) {
        return new Grant(UUID.randomUUID(), UUID.randomUUID(), "R", p, unit, inherit, D.minusDays(1), null);
    }

    @Test
    void abdeckungMitUndOhneVererbung() {
        assertThat(GrantEvaluator.covers(g(Set.of(ORG_READ), vs1, true), t1, s)).isTrue();
        assertThat(GrantEvaluator.covers(g(Set.of(ORG_READ), vs1, false), t1, s)).isFalse();
        assertThat(GrantEvaluator.covers(g(Set.of(ORG_READ), vs1, false), vs1, s)).isTrue();
        assertThat(GrantEvaluator.covers(g(Set.of(ORG_READ), vs1, true), t3, s)).isFalse();
        assertThat(GrantEvaluator.covers(g(Set.of(ORG_READ), null, false), t3, s)).isTrue();
        assertThat(GrantEvaluator.covers(g(Set.of(ORG_READ), vs1, true), null, s)).isFalse();
        assertThat(GrantEvaluator.covers(g(Set.of(ORG_READ), vs1, true), UUID.randomUUID(), s)).isFalse();
    }

    @Test
    void gueltigkeitWirdBeachtet() {
        var future = new Grant(UUID.randomUUID(), UUID.randomUUID(), "R", Set.of(ORG_READ), null, false, D.plusDays(1), null);
        var expired = new Grant(UUID.randomUUID(), UUID.randomUUID(), "R", Set.of(ORG_READ), null, false, D.minusDays(9), D);
        assertThat(GrantEvaluator.allows(List.of(future), ORG_READ, t1, s)).isFalse();
        assertThat(GrantEvaluator.allows(List.of(expired), ORG_READ, t1, s)).isFalse();
    }

    @Test
    void ueberschneidung() {
        assertThat(GrantEvaluator.overlaps(g(Set.of(), vs1, true), g(Set.of(), t1, false), s)).isTrue();
        assertThat(GrantEvaluator.overlaps(g(Set.of(), vs1, false), g(Set.of(), t1, false), s)).isFalse();
        assertThat(GrantEvaluator.overlaps(g(Set.of(), t1, true), g(Set.of(), vs1, false), s)).isFalse();
        assertThat(GrantEvaluator.overlaps(g(Set.of(), vs1, true), g(Set.of(), vs2, true), s)).isFalse();
        assertThat(GrantEvaluator.overlaps(g(Set.of(), null, false), g(Set.of(), t3, false), s)).isTrue();
        assertThat(GrantEvaluator.overlaps(g(Set.of(), root, true), g(Set.of(), t3, false), s)).isTrue();
    }

    @Test
    void sodRegeln() {
        assertThat(GrantEvaluator.sodViolations(List.of(g(Set.of(SYS_OPERATE), null, false),
                g(Set.of(RESULT_READ), t3, false)), s, true)).extracting(GrantEvaluator.SodViolation::rule)
                .containsExactly("SOD-1");
        assertThat(GrantEvaluator.sodViolations(List.of(g(Set.of(PRIVACY_CONFIG), vs1, true),
                g(Set.of(RESULT_READ), t1, false)), s, true)).extracting(GrantEvaluator.SodViolation::rule)
                .containsExactly("SOD-2");
        assertThat(GrantEvaluator.sodViolations(List.of(g(Set.of(PRIVACY_CONFIG), vs2, true),
                g(Set.of(RESULT_READ), t1, false)), s, true)).isEmpty();
        assertThat(GrantEvaluator.sodViolations(List.of(g(Set.of(TOKEN_ISSUE), vs1, true),
                g(Set.of(RESULT_EXPORT), t1, false)), s, true)).extracting(GrantEvaluator.SodViolation::rule)
                .containsExactly("SOD-5");
        assertThat(GrantEvaluator.sodViolations(List.of(g(Set.of(TOKEN_ISSUE), vs1, true),
                g(Set.of(RESULT_EXPORT), t1, false)), s, false)).isEmpty();
        // Eine Rolle, die beides bündelt, verletzt die Regel ebenfalls
        assertThat(GrantEvaluator.sodViolations(List.of(g(EnumSet.of(TOKEN_ISSUE, RESULT_READ), t1, false)), s, true))
                .isNotEmpty();
        // Abgelaufene Zuweisungen zählen nicht
        var expired = new Grant(UUID.randomUUID(), UUID.randomUUID(), "R", Set.of(SYS_OPERATE), null, false,
                D.minusDays(9), D);
        assertThat(GrantEvaluator.sodViolations(List.of(expired, g(Set.of(RESULT_READ), t1, false)), s, true)).isEmpty();
    }

    @Test
    void teilbaumAbdeckung() {
        assertThat(GrantEvaluator.coversSubtree(g(Set.of(IAM_ASSIGN), vs1, true), t1, s)).isTrue();
        assertThat(GrantEvaluator.coversSubtree(g(Set.of(IAM_ASSIGN), vs1, false), vs1, s)).isFalse();
        assertThat(GrantEvaluator.coversSubtree(g(Set.of(IAM_ASSIGN), null, false), vs1, s)).isTrue();
    }
}
