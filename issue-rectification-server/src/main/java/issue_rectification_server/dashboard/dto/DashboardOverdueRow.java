package issue_rectification_server.dashboard.dto;

import issue_rectification_server.issue.entity.IssuePriority;
import issue_rectification_server.issue.entity.IssueStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class DashboardOverdueRow {
    private Long issueId;
    private String issueNo;
    private String title;
    private Long projectId;
    private String projectName;
    private String projectCode;
    private IssueStatus status;
    private IssuePriority priority;
    private Long assigneeId;
    private String assigneeName;
    private LocalDate dueDate;
}
