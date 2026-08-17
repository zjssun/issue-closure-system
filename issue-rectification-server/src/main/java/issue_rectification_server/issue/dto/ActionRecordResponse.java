package issue_rectification_server.issue.dto;

import issue_rectification_server.issue.entity.IssueActionType;
import issue_rectification_server.issue.entity.IssueStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record ActionRecordResponse(
    Long id,
    IssueActionType actionType,
    UserSummaryResponse operator,
    IssueStatus fromStatus,
    IssueStatus toStatus,
    String detail,
    UserSummaryResponse oldAssignee,
    UserSummaryResponse newAssignee,
    LocalDate oldRectificationStartDate,
    LocalDate newRectificationStartDate,
    LocalDate oldDueDate,
    LocalDate newDueDate,
    Integer roundNo,
    List<AttachmentResponse> attachments,
    LocalDateTime createdAt) { }
