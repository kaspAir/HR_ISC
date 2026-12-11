package org.teampulse.questionnaire;

import java.time.Instant;
import java.util.UUID;

/** Datensätze des Fragebogenmanagements (Dok. 04). {@code ownerOrgUnitId == null} bedeutet «Kern». */
public final class QnrModel {

    private QnrModel() {
    }

    public enum Status { ACTIVE, ARCHIVED }

    public enum VersionStatus { DRAFT, PUBLISHED }

    public enum Polarity { POSITIVE, NEGATIVE }

    /** E-12: einzige Skala im MVP; das Modell erlaubt weitere. */
    public static final String SCALE_AGREEMENT_1_5 = "AGREEMENT_1_5";

    public record Labels(String de, String fr, String it, String en) {
    }

    public record Category(UUID id, UUID ownerOrgUnitId, String key, Labels labels, int sortOrder, Status status) {
        public boolean core() {
            return ownerOrgUnitId == null;
        }
    }

    public record Question(UUID id, String key, UUID ownerOrgUnitId, Status status, Instant createdAt) {
        public boolean core() {
            return ownerOrgUnitId == null;
        }
    }

    /** Inhalt einer Frageversion – jede Änderung erzeugt eine neue Version (FB-04/05). */
    public record QuestionContent(Labels text, Labels help, UUID categoryId, Polarity polarity, boolean allowNotApplicable) {
    }

    public record QuestionVersion(UUID id, UUID questionId, int versionNo, VersionStatus status, QuestionContent content,
                                  String scale, String contentHash, Instant createdAt, UUID createdBy,
                                  Instant publishedAt, UUID publishedBy) {
        public boolean published() {
            return status == VersionStatus.PUBLISHED;
        }
    }

    public record Questionnaire(UUID id, UUID ownerOrgUnitId, String kind, String name, Status status) {
        public boolean core() {
            return ownerOrgUnitId == null;
        }
    }

    public record QuestionnaireVersion(UUID id, UUID questionnaireId, int versionNo, VersionStatus status,
                                       String contentHash, Instant createdAt, UUID createdBy, Instant publishedAt,
                                       UUID publishedBy) {
        public boolean published() {
            return status == VersionStatus.PUBLISHED;
        }
    }

    public record Item(UUID questionVersionId, UUID questionId, int position, boolean bindingForDescendants) {
    }

    public record Declaration(UUID id, UUID questionId, UUID fromVersionId, UUID toVersionId, String reason,
                              String status, UUID requestedBy, Instant requestedAt, UUID decidedBy, Instant decidedAt,
                              String decisionNote) {
    }
}
