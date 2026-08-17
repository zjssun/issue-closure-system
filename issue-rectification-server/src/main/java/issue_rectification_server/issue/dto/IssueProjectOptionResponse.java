package issue_rectification_server.issue.dto;
import issue_rectification_server.project.entity.*;
public record IssueProjectOptionResponse(Long id,String name,String code,ProjectStatus status,ProjectRole currentUserRole) { }
