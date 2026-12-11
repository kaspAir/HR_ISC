package org.teampulse.it;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import org.teampulse.common.StructureSnapshot;
import org.teampulse.devdata.SyntheticDataLoader;
import org.teampulse.iam.GrantEvaluator;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Default-Deny der Web-Schicht (IAM-05) und synthetischer Testdatensatz (AK-ARC-9, O-04).
 */
class EnforcementAndSeedIT extends AbstractIT {

    @Autowired
    SyntheticDataLoader loader;
    @Autowired
    TransactionTemplate tx;
    @Autowired
    tools.jackson.databind.ObjectMapper mapper;

    @Test
    void endpunktOhneBerechtigungspruefungWirdBlockiert() throws Exception {
        String admin = newAdmin();
        var c = getAs(admin, "/api/test-only/unchecked");
        assertThat(c.status()).isEqualTo(500);
        assertThat(c.content()).doesNotContain("geheim").contains("AUTHZ_CHECK_MISSING");
    }

    @Test
    void synthetischerDatensatzErfuelltVorgaben() {
        File f = new File("../testdaten/synthetische-organisation.json");
        assertThat(f).exists();
        var seed = mapper.readValue(f, SyntheticDataLoader.SeedFile.class);
        tx.executeWithoutResult(s -> loader.load(seed));

        var versions = org.versionsAt(tenant.tenantId(), today());
        var refs = versions.stream().filter(v -> v.externalRef() != null && v.changeReason() != null
                        && v.changeReason().equals("Synthetische Testdaten"))
                .collect(Collectors.toMap(v -> v.externalRef(), v -> v, (a, b) -> a));
        var types = org.listTypes(tenant.tenantId()).stream()
                .collect(Collectors.toMap(t -> t.id(), t -> t.key()));
        long valueStreams = refs.values().stream().filter(v -> "VALUE_STREAM".equals(types.get(v.typeId()))).count();
        var teams = refs.values().stream().filter(v -> "TEAM".equals(types.get(v.typeId()))).toList();
        assertThat(valueStreams).isGreaterThanOrEqualTo(3);
        assertThat(teams.size()).isGreaterThanOrEqualTo(10);
        Set<String> bands = teams.stream().map(v -> v.sizeBand()).collect(Collectors.toSet());
        assertThat(bands).contains("1-4", "5-9", "10-14", "15-19", "20+");

        StructureSnapshot snap = org.snapshot(tenant.tenantId(), today());
        assertThat(snap.violations()).isEmpty();
        // Keine SoD-Verletzung im Datensatz
        for (var u : seed.users()) {
            var row = iam.findUserByUsername(tenant.tenantId(), u.username()).orElseThrow();
            assertThat(GrantEvaluator.sodViolations(iam.grantsOfUser(tenant.tenantId(), row.id()), snap, true))
                    .as(u.username()).isEmpty();
        }
        // Keine realen Personendaten: nur Funktionsbezeichnungen, als synthetisch gekennzeichnet
        assertThat(seed.users()).allSatisfy(u -> assertThat(u.displayName()).contains("synthetisch"));
        assertThat(List.of(seed.description())).allSatisfy(d -> assertThat(d).contains("keine realen Personen"));
    }
}
