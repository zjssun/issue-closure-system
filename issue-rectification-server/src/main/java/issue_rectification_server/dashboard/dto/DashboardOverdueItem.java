package issue_rectification_server.dashboard.dto;

import issue_rectification_server.issue.entity.IssuePriority;
import issue_rectification_server.issue.entity.IssueStatus;

import java.time.LocalDate;

public record DashboardOverdueItem(Long issueId, String issueNo, String title,
                                   Long projectId, String projectName, String projectCode,
                                   IssueStatus status, IssuePriority priority,
                                   Long assigneeId, String assigneeName,
                                   LocalDate dueDate, long overdueDays) { }
