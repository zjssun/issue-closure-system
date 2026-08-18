package issue_rectification_server.issue;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.BusinessTime;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.issue.dto.IssueQueryCriteria;
import issue_rectification_server.issue.dto.IssueStatusGroup;
import issue_rectification_server.issue.entity.IssueRecord;
import issue_rectification_server.issue.entity.IssueStatus;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public class IssueQuerySupport {
    public enum Scope { MEMBER, MANAGER }

    private static final List<IssueStatus> PENDING_STATUSES = List.of(
        IssueStatus.PENDING_ASSIGNMENT, IssueStatus.PENDING_RECTIFICATION, IssueStatus.RECTIFYING);

    private final BusinessTime businessTime;

    public IssueQuerySupport(BusinessTime businessTime) {
        this.businessTime = businessTime;
    }

    public void validate(IssueQueryCriteria criteria) {
        if (criteria.getStatus() != null && criteria.getStatusGroup() != null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "状态和状态组不能同时设置", HttpStatus.BAD_REQUEST);
        }
        if (criteria.getCreatedFrom() != null && criteria.getCreatedTo() != null
            && criteria.getCreatedFrom().isAfter(criteria.getCreatedTo())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "创建日期范围不正确", HttpStatus.BAD_REQUEST);
        }
    }

    public QueryWrapper<IssueRecord> build(Long userId, IssueQueryCriteria criteria, Scope scope) {
        validate(criteria);
        QueryWrapper<IssueRecord> query = new QueryWrapper<>();
        if (scope == Scope.MANAGER) {
            query.exists("SELECT 1 FROM project_member pm WHERE pm.project_id = issue_record.project_id "
                + "AND pm.user_id = {0} AND pm.project_role = 'MANAGER'", userId);
        } else {
            query.exists("SELECT 1 FROM project_member pm WHERE pm.project_id = issue_record.project_id AND pm.user_id = {0}", userId);
        }
        String keyword = trimToNull(criteria.getKeyword());
        if (keyword != null) query.and(item -> item.like("issue_no", keyword).or().like("title", keyword));
        if (criteria.getProjectId() != null) query.eq("project_id", criteria.getProjectId());
        if (criteria.getIssueType() != null) query.eq("issue_type", criteria.getIssueType());
        if (criteria.getPriority() != null) query.eq("priority", criteria.getPriority());
        if (criteria.getStatus() != null) query.eq("status", criteria.getStatus());
        if (criteria.getStatusGroup() == IssueStatusGroup.PENDING) query.in("status", PENDING_STATUSES);
        if (criteria.getAssigneeId() != null) query.eq("assignee_id", criteria.getAssigneeId());
        if (criteria.getCreatedFrom() != null) query.ge("created_at", criteria.getCreatedFrom().atStartOfDay());
        if (criteria.getCreatedTo() != null) query.lt("created_at", criteria.getCreatedTo().plusDays(1).atStartOfDay());
        LocalDate today = businessTime.today();
        if (Boolean.TRUE.equals(criteria.getOverdue())) {
            query.isNotNull("due_date").lt("due_date", today).ne("status", IssueStatus.CLOSED);
        } else if (Boolean.FALSE.equals(criteria.getOverdue())) {
            query.and(item -> item.isNull("due_date").or().ge("due_date", today).or().eq("status", IssueStatus.CLOSED));
        }
        return query;
    }

    public static String trimToNull(String value) {
        if (value == null) return null;
        String result = value.trim();
        return result.isEmpty() ? null : result;
    }
}
