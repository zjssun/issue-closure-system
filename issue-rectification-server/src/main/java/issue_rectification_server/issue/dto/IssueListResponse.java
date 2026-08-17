package issue_rectification_server.issue.dto;
import java.util.List;
public record IssueListResponse(List<IssueListItemResponse> items,long page,long pageSize,long total) { }
