package issue_rectification_server.issue.dto;
import java.util.List;
public record IssueOptionsResponse(List<IssueProjectOptionResponse> accessibleProjects,List<IssueProjectOptionResponse> creatableProjects,List<EnumOptionResponse> issueTypes,List<EnumOptionResponse> priorities,List<EnumOptionResponse> statuses) { }
