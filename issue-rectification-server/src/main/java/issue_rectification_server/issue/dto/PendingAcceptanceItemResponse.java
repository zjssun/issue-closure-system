package issue_rectification_server.issue.dto;

import issue_rectification_server.issue.entity.IssuePriority;
import issue_rectification_server.issue.entity.IssueStatus;
import issue_rectification_server.issue.entity.IssueType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record PendingAcceptanceItemResponse(
    Long issueId,
    String issueNo,
    String title,
    ProjectSummaryResponse project,
    IssueType issueType,
    IssuePriority priority,
    IssueStatus status,
    UserSummaryResponse assignee,
    LocalDate rectificationStartDate,
    LocalDate dueDate,
    boolean overdue,
    LocalDateTime latestSubmitAt,
    long submissionCount,
    Integer version,
    List<String> availableActions) { }
