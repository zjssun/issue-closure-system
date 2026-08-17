package issue_rectification_server.issue.dto;

import issue_rectification_server.issue.entity.*;

import java.time.*;
import java.util.List;

public record IssueDetailResponse(
    Long id,
    String issueNo,
    String title,
    String description,
    IssueType issueType,
    String location,
    IssuePriority priority,
    IssueStatus status,
    ProjectSummaryResponse project,
    UserSummaryResponse creator,
    UserSummaryResponse suggestedAssignee,
    UserSummaryResponse assignee,
    LocalDate rectificationStartDate,
    LocalDate dueDate,
    boolean overdue,
    LocalDateTime closedAt,
    LocalDateTime createdAt,
    LocalDateTime updatedAt,
    Integer version,
    List<AttachmentResponse> attachments,
    List<ActionRecordResponse> timeline,
    List<String> availableActions) { }
