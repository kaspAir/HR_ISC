package org.teampulse.arch;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.teampulse.web.PublicEndpoint;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

/** Architekturregeln (Dok. 13, AK-IAM-4, AK-ORG-1, AK-ARC-7). */
class ArchitectureTest {

    static JavaClasses classes;

    @BeforeAll
    static void load() {
        classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("org.teampulse");
    }

    @Test
    void controllerGreifenNichtDirektAufDatenbankZu() {
        noClasses().that().areAnnotatedWith(RestController.class)
                .should().dependOnClassesThat().haveSimpleNameEndingWith("Repository")
                .orShould().dependOnClassesThat().areAssignableTo(JdbcClient.class)
                .check(classes);
    }

    @Test
    void sqlNurInRepositoriesUndAudit() {
        noClasses().that().haveSimpleNameNotEndingWith("Repository").and().doNotHaveSimpleName("AuditService")
                .should().dependOnClassesThat().areAssignableTo(JdbcClient.class)
                .check(classes);
    }

    @Test
    void reineDomaenenlogikOhneSpringUndDatenbank() {
        noClasses().that().haveSimpleNameStartingWith("Structure").or().haveSimpleName("GrantEvaluator")
                .or().haveSimpleName("CanonicalJson").or().haveSimpleName("EffectiveQuestionnaire")
                .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "java.sql..")
                .check(classes);
    }

    @Test
    void keineZyklenZwischenFachmodulen() {
        slices().matching("org.teampulse.(*)..")
                .should().beFreeOfCycles()
                .ignoreDependency(com.tngtech.archunit.base.DescribedPredicate.describe("Controller",
                                (com.tngtech.archunit.core.domain.JavaClass c) -> c.isAnnotatedWith(RestController.class)),
                        com.tngtech.archunit.base.DescribedPredicate.alwaysTrue())
                .check(classes);
    }

    /** B-003: Nur @RestController-Klassen werden vom Default-Deny-Aspekt erfasst. */
    @Test
    void requestMappingsNurInRestControllern() {
        com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods()
                .that().areAnnotatedWith(org.springframework.web.bind.annotation.GetMapping.class)
                .or().areAnnotatedWith(org.springframework.web.bind.annotation.PostMapping.class)
                .or().areAnnotatedWith(org.springframework.web.bind.annotation.PutMapping.class)
                .or().areAnnotatedWith(org.springframework.web.bind.annotation.DeleteMapping.class)
                .or().areAnnotatedWith(org.springframework.web.bind.annotation.PatchMapping.class)
                .or().areAnnotatedWith(org.springframework.web.bind.annotation.RequestMapping.class)
                .should().beDeclaredInClassesThat().areAnnotatedWith(RestController.class)
                .check(classes);
    }

    /**
     * B-001/B-003: Prüfungen ohne konkreten Zielbereich (requireAnywhere, coveredUnits, authenticatedOnly) sind
     * nur dort zulässig, wo das Ergebnis anschliessend bereichsbezogen gefiltert wird oder es sich um
     * mandantenweite Konfiguration ohne Bereichsbezug handelt. Jede neue Verwendung muss hier begründet werden.
     */
    @Test
    void bereichsunabhaengigePruefungenNurAnFreigegebenenStellen() {
        java.util.Set<String> allowed = java.util.Set.of(
                "OrgService.listTypes",          // Typen = Mandantenkonfiguration
                "QuestionnaireService.scope",    // Bereichsliste für die Oberfläche (gefiltert per coveredUnits)
                "IamService.requireAssignOrUserAdmin", // Einstieg Kontoverwaltung; danach Prüfung je Konto/Feld (E-30)
                "OrgService.structureAt",        // Ergebnis wird per coveredUnits gefiltert
                "IamController.permissions",     // statischer Rechtekatalog
                "IamService.listRoles",          // Rollen = Mandantenkonfiguration
                "IamService.listUsers",          // gefiltert nach Sichtbarkeit (B-001)
                "IamService.lookupUser",         // exakte Suche, Minimalangaben
                "IamService.createUser",         // Neuanlage; verwaltet anschliessend nur die erfassende Person
                "IamService.updateUser",         // danach Verwaltungsprüfung je Konto (B-001)
                "IamService.listAssignments",    // gefiltert nach IAM_ASSIGN-Bereich
                "MeController.me");              // nur eigene Angaben
        java.util.Set<String> found = new java.util.TreeSet<>();
        for (var c : classes) {
            for (var call : c.getMethodCallsFromSelf()) {
                String target = call.getTarget().getOwner().getSimpleName() + "." + call.getTarget().getName();
                if (target.equals("AuthorizationService.requireAnywhere") || target.equals("AuthorizationService.coveredUnits")
                        || target.equals("AuthorizationService.authenticatedOnly")) {
                    found.add(call.getOrigin().getOwner().getSimpleName() + "." + call.getOrigin().getName());
                }
            }
        }
        assertThat(allowed).containsAll(found);
    }

    @Test
    void auditKernHaengtNichtVonIamAb() {
        noClasses().that().resideInAPackage("org.teampulse.audit").and().areNotAnnotatedWith(RestController.class)
                .should().dependOnClassesThat().resideInAPackage("org.teampulse.iam..")
                .check(classes);
    }

    @Test
    void oeffentlicheEndpunkteNurUnterApiPublic() {
        List<String> violations = new ArrayList<>();
        for (var c : classes) {
            for (JavaMethod m : c.getMethods()) {
                if (m.isAnnotatedWith(PublicEndpoint.class)) {
                    String[] paths = m.isAnnotatedWith(GetMapping.class)
                            ? m.getAnnotationOfType(GetMapping.class).value() : new String[0];
                    if (paths.length == 0 || !paths[0].startsWith("/api/public/")) {
                        violations.add(m.getFullName());
                    }
                }
            }
        }
        assertThat(violations).isEmpty();
    }

    /**
     * AK-ORG-1 / ARC-01: Der Programmcode enthält keine organisationsspezifischen Bezeichnungen.
     * Organisationsspezifisches gehört in Konfiguration oder (synthetische) Daten.
     */
    @Test
    void keineOrganisationsspezifischenBegriffeImCode() throws IOException {
        Pattern forbidden = Pattern.compile("(?i)(EJPD|\\bISC\\b|Value[ _]?Stream|Bundesamt|Departement|Abteilung|Geschäftsbereich)");
        List<String> hits = new ArrayList<>();
        for (Path root : List.of(Path.of("src/main/java"), Path.of("src/main/resources"))) {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path p : files.filter(Files::isRegularFile).toList()) {
                    List<String> lines = Files.readAllLines(p);
                    for (int i = 0; i < lines.size(); i++) {
                        if (forbidden.matcher(lines.get(i)).find()) {
                            hits.add(p + ":" + (i + 1) + ": " + lines.get(i).trim());
                        }
                    }
                }
            }
        }
        assertThat(hits).isEmpty();
    }

    @Test
    void jedeSqlAbfrageIstMandantenbezogen() throws IOException {
        // Heuristik für AK-ARC-7: Jede Abfrage auf fachliche Tabellen nennt tenant_id oder läuft über eine
        // Rollen-/Rechte-ID, die bereits mandantenbezogen geladen wurde.
        Pattern sqlBlock = Pattern.compile("\"\"\"(.*?)\"\"\"|\"((?:select|insert|update|delete)[^\"]*)\"",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        List<String> hits = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path p : files.filter(f -> f.toString().endsWith("Repository.java") || f.toString().endsWith("AuditService.java")).toList()) {
                var m = sqlBlock.matcher(Files.readString(p));
                while (m.find()) {
                    String sql = (m.group(1) != null ? m.group(1) : m.group(2)).toLowerCase();
                    boolean isSql = sql.matches("(?s)\\s*(select|insert|update|delete).*");
                    boolean exempt = sql.contains("pg_advisory_xact_lock") || sql.contains("role_permission");
                    if (isSql && !exempt && !sql.contains("tenant_id")) {
                        hits.add(p.getFileName() + ": " + sql.strip().replaceAll("\\s+", " "));
                    }
                }
            }
        }
        assertThat(hits).isEmpty();
    }
}
