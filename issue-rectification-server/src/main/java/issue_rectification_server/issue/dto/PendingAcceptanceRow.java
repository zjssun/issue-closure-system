package issue_rectification_server.issue.dto;

import issue_rectification_server.issue.entity.IssuePriority;
import issue_rectification_server.issue.entity.IssueStatus;
import issue_rectification_server.issue.entity.IssueType;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
public class PendingAcceptanceRow {
    private Long issueId;
    private String issueNo;
    private String title;
    private Long projectId;
    private String projectName;
    private String projectCode;
    private IssueType issueType;
    private IssuePriority priority;
    private IssueStatus status;
    private Long assigneeId;
    private String assigneeUsername;
    private String assigneeDisplayName;
    private LocalDate rectificationStartDate;
    private LocalDate dueDate;
    private LocalDateTime latestSubmitAt;
    private Long submissionCount;
    private Integer version;
}
