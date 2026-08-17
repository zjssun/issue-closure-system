package issue_rectification_server.issue.dto;

import issue_rectification_server.issue.entity.IssuePriority;
import issue_rectification_server.issue.entity.IssueStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record MyRectificationItemResponse(
    Long id,
    String issueNo,
    String title,
    ProjectSummaryResponse project,
    IssueStatus status,
    IssuePriority priority,
    UserSummaryResponse assignee,
    LocalDate rectificationStartDate,
    LocalDate dueDate,
    boolean overdue,
    LocalDateTime updatedAt,
    List<String> availableActions) { }