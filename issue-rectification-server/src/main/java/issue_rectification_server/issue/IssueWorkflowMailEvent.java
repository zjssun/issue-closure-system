package issue_rectification_server.issue;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record IssueWorkflowMailEvent(
    Type type,
    Long actionRecordId,
    Long issueId,
    Long projectId,
    String projectName,
    String issueNo,
    String title,
    Long assigneeId,
    LocalDate rectificationStartDate,
    LocalDate dueDate,
    String operatorName,
    LocalDateTime occurredAt) {
    public enum Type { ASSIGNED, SUBMITTED }
}