package org.teampulse.common;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StructureSnapshotTest {

    static final UUID H = UUID.randomUUID();
    static final LocalDate D = LocalDate.of(2026, 12, 11);

    static StructureNode n(UUID id, UUID parent) {
        return new StructureNode(id, parent, H, true);
    }

    @Test
    void vorfahrenUndNachfahren() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID(), d = UUID.randomUUID();
        var s = StructureSnapshot.of(D, List.of(n(a, null), n(b, a), n(c, b), n(d, a)));
        assertThat(s.ancestorsOrSelf(c)).containsExactly(c, b, a);
        assertThat(s.descendantsOrSelf(a)).containsExactlyInAnyOrder(a, b, c, d);
        assertThat(s.descendantsOrSelf(b)).containsExactlyInAnyOrder(b, c);
        assertThat(s.isAncestorOrSelf(a, c)).isTrue();
        assertThat(s.isAncestorOrSelf(d, c)).isFalse();
        assertThat(s.violations()).isEmpty();
    }

    @Test
    void zyklusWirdErkannt() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        var s = StructureSnapshot.of(D, List.of(n(a, c), n(b, a), n(c, b)));
        assertThat(s.violations()).anyMatch(v -> v.startsWith("CYCLE"));
        // Vorfahrenberechnung terminiert trotzdem
        assertThat(s.ancestorsOrSelf(a)).hasSize(3);
    }

    @Test
    void fehlendeElternUndAktivUnterArchiviert() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), x = UUID.randomUUID();
        var s = StructureSnapshot.of(D, List.of(new StructureNode(a, null, H, false), n(b, a), n(x, UUID.randomUUID())));
        assertThat(s.violations()).anyMatch(v -> v.startsWith("ACTIVE_UNDER_ARCHIVED:" + b));
        assertThat(s.violations()).anyMatch(v -> v.startsWith("PARENT_MISSING:" + x));
    }

    @Test
    void verschiedeneHierarchienNichtVerbindbar() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        var s = StructureSnapshot.of(D, List.of(n(a, null), new StructureNode(b, a, UUID.randomUUID(), true)));
        assertThat(s.violations()).anyMatch(v -> v.startsWith("HIERARCHY_MISMATCH"));
    }

    @Test
    void doppelteVersionAmStichtagUnzulaessig() {
        UUID a = UUID.randomUUID();
        assertThatThrownBy(() -> StructureSnapshot.of(D, List.of(n(a, null), n(a, null))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sehrTiefeHierarchie_1000Ebenen() {
        List<StructureNode> nodes = new ArrayList<>();
        UUID parent = null;
        UUID last = null;
        for (int i = 0; i < 1000; i++) {
            last = UUID.randomUUID();
            nodes.add(n(last, parent));
            parent = last;
        }
        var s = StructureSnapshot.of(D, nodes);
        assertThat(s.violations()).isEmpty();
        assertThat(s.ancestorsOrSelf(last)).hasSize(1000);
    }

    /** Eigenschaftstest: Zufällige Wälder sind gültig; ein zusätzlicher Rückwärtszeiger erzeugt immer einen Zyklus. */
    @Test
    void zufaelligeWaelderUndZyklen() {
        Random r = new Random(42);
        for (int run = 0; run < 500; run++) {
            int size = 2 + r.nextInt(40);
            List<UUID> ids = new ArrayList<>();
            List<StructureNode> nodes = new ArrayList<>();
            for (int i = 0; i < size; i++) {
                UUID id = UUID.randomUUID();
                UUID parent = i == 0 || r.nextInt(5) == 0 ? null : ids.get(r.nextInt(i));
                ids.add(id);
                nodes.add(n(id, parent));
            }
            var s = StructureSnapshot.of(D, nodes);
            assertThat(s.violations()).isEmpty();
            // Einen Vorfahren unter einen seiner Nachfahren hängen ⇒ Zyklus
            UUID leaf = ids.get(size - 1);
            List<UUID> anc = s.ancestorsOrSelf(leaf);
            if (anc.size() >= 2) {
                UUID top = anc.get(anc.size() - 1);
                List<StructureNode> mutated = new ArrayList<>();
                for (StructureNode x : nodes) mutated.add(x.id().equals(top) ? n(top, leaf) : x);
                assertThat(StructureSnapshot.of(D, mutated).violations()).anyMatch(v -> v.startsWith("CYCLE"));
            }
        }
    }
}
