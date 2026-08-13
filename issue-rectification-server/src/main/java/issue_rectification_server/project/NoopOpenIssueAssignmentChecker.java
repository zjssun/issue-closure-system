package issue_rectification_server.project;

import org.springframework.stereotype.Component;

@Component
class NoopOpenIssueAssignmentChecker implements OpenIssueAssignmentChecker {
    @Override
    public boolean hasOpenAssignedIssues(Long projectId, Long userId) {
        return false;
    }
}
