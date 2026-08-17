package issue_rectification_server.issue;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import issue_rectification_server.issue.entity.*;
import issue_rectification_server.project.OpenIssueAssignmentChecker;
import org.springframework.stereotype.Component;
@Component
public class IssueAssignmentChecker implements OpenIssueAssignmentChecker {
 private final IssueRecordMapper issues; public IssueAssignmentChecker(IssueRecordMapper issues){this.issues=issues;}
 public boolean hasOpenAssignedIssues(Long projectId,Long userId){return issues.selectCount(new LambdaQueryWrapper<IssueRecord>().eq(IssueRecord::getProjectId,projectId).eq(IssueRecord::getAssigneeId,userId).ne(IssueRecord::getStatus,IssueStatus.CLOSED))>0;}
 public boolean hasAnyIssues(Long projectId){return issues.selectCount(new LambdaQueryWrapper<IssueRecord>().eq(IssueRecord::getProjectId,projectId))>0;}
}
