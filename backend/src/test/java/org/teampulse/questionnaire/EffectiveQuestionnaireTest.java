package org.teampulse.questionnaire;

import org.junit.jupiter.api.Test;
import org.teampulse.questionnaire.EffectiveQuestionnaire.Origin;
import org.teampulse.questionnaire.EffectiveQuestionnaire.Source;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class EffectiveQuestionnaireTest {

    final UUID root = UUID.randomUUID(), bereich = UUID.randomUUID(), vs = UUID.randomUUID(), team = UUID.randomUUID();

    static Source src(UUID q, int pos, boolean binding, int catOrder) {
        return new Source(UUID.randomUUID(), q, pos, binding, catOrder);
    }

    @Test
    void vererbungUeberVierEbenen() {
        UUID k1 = UUID.randomUUID(), k2 = UUID.randomUUID(), b1 = UUID.randomUUID(), v1 = UUID.randomUUID(),
                v2 = UUID.randomUUID(), t1 = UUID.randomUUID();
        var core = List.of(src(k2, 1, false, 10), src(k1, 0, false, 10));
        var supplements = Map.of(
                bereich, List.of(src(b1, 0, true, 40)),
                vs, List.of(src(v1, 0, true, 50), src(v2, 1, false, 50)),
                team, List.of(src(t1, 0, false, 60)));
        var forTeam = EffectiveQuestionnaire.compose(core, List.of(root, bereich, vs, team), supplements);
        assertThat(forTeam).extracting(EffectiveQuestionnaire.Entry::questionId).containsExactly(k1, k2, b1, v1, t1);
        assertThat(forTeam).extracting(EffectiveQuestionnaire.Entry::origin)
                .containsExactly(Origin.CORE, Origin.CORE, Origin.INHERITED, Origin.INHERITED, Origin.OWN);
        assertThat(forTeam.get(2).originOrgUnitId()).isEqualTo(bereich);
        assertThat(forTeam.get(3).originOrgUnitId()).isEqualTo(vs);
        // Nicht verbindliche Frage v2 gilt nur für den Value Stream selbst
        var forVs = EffectiveQuestionnaire.compose(core, List.of(root, bereich, vs), supplements);
        assertThat(forVs).extracting(EffectiveQuestionnaire.Entry::questionId).containsExactly(k1, k2, b1, v1, v2);
        assertThat(forVs.get(4).origin()).isEqualTo(Origin.OWN);
    }

    @Test
    void kernfragenImmerZuerstUndNichtUeberschreibbar() {
        UUID k1 = UUID.randomUUID();
        var coreSource = src(k1, 0, false, 10);
        // Eine Untereinheit führt dieselbe Frage (anderer Versionsstand) – das erste Vorkommen (Kern) gilt
        var supplements = Map.of(team, List.of(new Source(UUID.randomUUID(), k1, 0, false, 0)));
        var r = EffectiveQuestionnaire.compose(List.of(coreSource), List.of(root, team), supplements);
        assertThat(r).hasSize(1);
        assertThat(r.get(0).questionVersionId()).isEqualTo(coreSource.questionVersionId());
        assertThat(r.get(0).origin()).isEqualTo(Origin.CORE);
    }

    @Test
    void sortierungNachKategorieUndPosition() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        var core = List.of(src(a, 0, false, 30), src(b, 5, false, 10), src(c, 1, false, 10));
        assertThat(EffectiveQuestionnaire.compose(core, List.of(root), Map.of()))
                .extracting(EffectiveQuestionnaire.Entry::questionId).containsExactly(c, b, a);
    }

    @Test
    void ohneKernUndOhneZusatzLeer() {
        assertThat(EffectiveQuestionnaire.compose(List.of(), List.of(root, team), Map.of())).isEmpty();
    }
}
