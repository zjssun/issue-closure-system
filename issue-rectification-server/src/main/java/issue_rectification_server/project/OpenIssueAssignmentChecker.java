package issue_rectification_server.project;
public interface OpenIssueAssignmentChecker {
 boolean hasOpenAssignedIssues(Long projectId, Long userId);
 boolean hasAnyIssues(Long projectId);
}
