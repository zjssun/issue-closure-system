package issue_rectification_server.issue.dto;
import issue_rectification_server.issue.entity.*;
import java.time.*;
public record IssueListItemResponse(Long id,String issueNo,String title,Long projectId,String projectName,String projectCode,IssueType issueType,IssuePriority priority,IssueStatus status,Long assigneeId,String assigneeName,LocalDate dueDate,boolean overdue,LocalDateTime createdAt) { }
