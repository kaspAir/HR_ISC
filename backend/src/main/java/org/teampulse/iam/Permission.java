package org.teampulse.iam;

/**
 * Rechtekatalog (Dok. 02 §2). Stabil und im Code fixiert; Rollen sind konfigurierbare Bündel daraus.
 */
public enum Permission {
    SYS_OPERATE("Technik", "Systembetrieb und technische Konfiguration (ohne Ergebnisse)"),
    ORG_READ("Struktur", "Organisationsstruktur lesen"),
    ORG_EDIT("Struktur", "Organisationseinheiten anlegen, ändern, verschieben, archivieren"),
    IAM_ASSIGN("Berechtigung", "Rollen im eigenen Geltungsbereich zuweisen"),
    IAM_ROLE_EDIT("Berechtigung", "Rollen definieren und ändern"),
    IAM_USER_ADMIN("Berechtigung", "Globale Kontoverwaltung: Deaktivierung, Reaktivierung, bindungsrelevante Merkmale (E-30a)"),
    QNR_EDIT_CORE("Fragebogen", "Kernfragebogen bearbeiten"),
    QNR_EDIT_SUPPLEMENT("Fragebogen", "Zusatzfragen bearbeiten"),
    CAMPAIGN_MANAGE("Umfrage", "Kampagnen planen und durchführen"),
    TOKEN_ISSUE("Umfrage", "Zugangscodes erzeugen und ausgeben"),
    RESULT_READ("Ergebnis", "Freigegebene Ergebnisse ansehen"),
    RESULT_EXPORT("Ergebnis", "Freigegebene Ergebnisse exportieren"),
    RESULT_PUBLISH("Ergebnis", "Ergebnisse und Massnahmen für Mitarbeitende freigeben"),
    GROUP_REQUEST("Ergebnis", "Freie Auswertungsgruppe beantragen"),
    GROUP_APPROVE("Datenschutz", "Auswertungsgruppen genehmigen"),
    PRIVACY_CONFIG("Datenschutz", "Datenschutzparameter konfigurieren"),
    MEASURE_READ("Massnahmen", "Massnahmen einsehen"),
    MEASURE_EDIT("Massnahmen", "Massnahmen bearbeiten"),
    AUDIT_READ("Revision", "Audit-Protokoll einsehen");

    private final String domain;
    private final String description;

    Permission(String domain, String description) {
        this.domain = domain;
        this.description = description;
    }

    public String domain() {
        return domain;
    }

    public String description() {
        return description;
    }

    public boolean isResultAccess() {
        return this == RESULT_READ || this == RESULT_EXPORT || this == RESULT_PUBLISH;
    }
}
