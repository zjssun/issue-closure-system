package issue_rectification_server.issue.dto;
import issue_rectification_server.issue.entity.IssueStatus;
public record CreateIssueResponse(Long id,String issueNo,IssueStatus status) { }
