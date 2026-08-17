package issue_rectification_server.issue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IssueAssignmentCheckerTest {
    @Mock private IssueRecordMapper issues;

    @Test
    void reportsOpenAssignmentsAndAnyProjectIssuesFromRealIssueQueries() {
        IssueAssignmentChecker checker = new IssueAssignmentChecker(issues);
        when(issues.selectCount(any())).thenReturn(2L, 0L);

        assertThat(checker.hasOpenAssignedIssues(41L, 16L)).isTrue();
        assertThat(checker.hasAnyIssues(99L)).isFalse();
    }
}