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
    Long creatorId,
    Long assigneeId,
    LocalDate rectificationStartDate,
    LocalDate dueDate,
    String operatorName,
    LocalDateTime occurredAt) {

    public IssueWorkflowMailEvent(Type type, Long actionRecordId, Long issueId, Long projectId,
                                  String projectName, String issueNo, String title, Long assigneeId,
                                  LocalDate rectificationStartDate, LocalDate dueDate,
                                  String operatorName, LocalDateTime occurredAt) {
        this(type, actionRecordId, issueId, projectId, projectName, issueNo, title, null, assigneeId,
            rectificationStartDate, dueDate, operatorName, occurredAt);
    }

    public enum Type { ASSIGNED, SUBMITTED, APPROVED, REJECTED }
}
