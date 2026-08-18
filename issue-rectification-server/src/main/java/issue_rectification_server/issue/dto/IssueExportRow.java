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
public class IssueExportRow {
    private String issueNo;
    private String title;
    private String projectName;
    private IssueType issueType;
    private IssuePriority priority;
    private IssueStatus status;
    private String location;
    private String creatorName;
    private String assigneeName;
    private LocalDate dueDate;
    private LocalDateTime createdAt;
    private LocalDateTime closedAt;
}
