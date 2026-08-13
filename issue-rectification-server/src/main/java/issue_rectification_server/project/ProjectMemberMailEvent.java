package issue_rectification_server.project;

import java.time.LocalDateTime;

public record ProjectMemberMailEvent(
    Type type,
    Long projectId,
    String projectName,
    Long operatorUserId,
    String operatorName,
    Long recipientUserId,
    String recipientEmail,
    LocalDateTime occurredAt) {

    public enum Type {
        ADDED,
        REMOVED
    }
}
