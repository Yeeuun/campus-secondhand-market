package com.campusmarket.m10audit;

import java.util.List;

/** Internal handoff for M02, M07 and M05. No user-facing submit endpoint. */
public interface AiAuditIntake {
    enum Target { item, report, conversation }
    /** Published after a high-risk conversation result is stored. M05 owns any chat warning. */
    record ConversationRiskDetected(long conversationId, String sourceKey) {}

    /**
     * Called inside the source write transaction. sourceKey identifies one committed revision or
     * risk event, and must be stable on retry. Supply only necessary, already de-identified data.
     * Image references must be safe internal references, never signed URLs or credentials.
     */
    void submit(Target target, long targetId, String sourceKey, String redactedText, List<String> imageRefs);
}
