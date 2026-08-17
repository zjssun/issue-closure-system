package issue_rectification_server.issue.dto;

import issue_rectification_server.issue.entity.IssueStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record IssueActionResponse(
    Long issueId,
    IssueStatus status,
    UserSummaryResponse assignee,
    LocalDate rectificationStartDate,
    LocalDate dueDate,
    LocalDateTime closedAt,
    Integer version,
    LocalDateTime updatedAt,
    ActionRecordResponse timelineItem) { }
