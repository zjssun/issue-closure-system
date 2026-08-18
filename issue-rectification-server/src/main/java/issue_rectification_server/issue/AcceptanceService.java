package issue_rectification_server.issue;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.BusinessTime;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.issue.dto.*;
import issue_rectification_server.issue.entity.IssueActionRecord;
import issue_rectification_server.issue.entity.IssueActionType;
import issue_rectification_server.issue.entity.IssuePriority;
import issue_rectification_server.issue.entity.IssueRecord;
import issue_rectification_server.issue.entity.IssueStatus;
import issue_rectification_server.issue.entity.IssueType;
import issue_rectification_server.project.ProjectAccessService;
import issue_rectification_server.project.ProjectMapper;
import issue_rectification_server.project.ProjectMemberMapper;
import issue_rectification_server.project.entity.Project;
import issue_rectification_server.project.entity.ProjectMember;
import issue_rectification_server.project.entity.ProjectRole;
import issue_rectification_server.user.UserMapper;
import issue_rectification_server.user.entity.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
public class AcceptanceService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final IssueRecordMapper issues;
    private final IssueActionRecordMapper actions;
    private final ProjectMapper projects;
    private final ProjectMemberMapper members;
    private final UserMapper users;
    private final ProjectAccessService access;
    private final IssueService issueService;
    private final ApplicationEventPublisher events;
    private BusinessTime businessTime = new BusinessTime(java.time.ZoneId.of("Asia/Shanghai"), null);

    public AcceptanceService(IssueRecordMapper issues, IssueActionRecordMapper actions,
                             ProjectMapper projects, ProjectMemberMapper members, UserMapper users,
                             ProjectAccessService access, IssueService issueService,
                             ApplicationEventPublisher events) {
        this.issues = issues;
        this.actions = actions;
        this.projects = projects;
        this.members = members;
        this.users = users;
        this.access = access;
        this.issueService = issueService;
        this.events = events;
    }

    public AcceptanceOptionsResponse options(Long userId) {
        List<IssueProjectOptionResponse> managerProjects = new ArrayList<>();
        for (ProjectMember membership : members.selectList(new LambdaQueryWrapper<ProjectMember>()
            .eq(ProjectMember::getUserId, userId).eq(ProjectMember::getProjectRole, ProjectRole.MANAGER))) {
            Project project = projects.selectById(membership.getProjectId());
            if (project == null) continue;
            managerProjects.add(new IssueProjectOptionResponse(project.getId(), project.getName(), project.getCode(),
                project.getStatus(), ProjectRole.MANAGER));
        }
        managerProjects.sort(Comparator.comparing(IssueProjectOptionResponse::name)
            .thenComparing(IssueProjectOptionResponse::id));
        return new AcceptanceOptionsResponse(managerProjects,
            List.of(new EnumOptionResponse("QUALITY", "质量"), new EnumOptionResponse("SAFETY", "安全"),
                new EnumOptionResponse("SCHEDULE", "进度"), new EnumOptionResponse("OTHER", "其他")),
            List.of(new EnumOptionResponse("LOW", "低"), new EnumOptionResponse("MEDIUM", "中"),
                new EnumOptionResponse("HIGH", "高")));
    }

    public PendingAcceptanceListResponse pending(Long userId, long page, long pageSize, String keyword,
                                                  Long projectId, IssueType issueType, IssuePriority priority) {
        if (projectId != null) access.requireManager(projectId, userId);
        String normalizedKeyword = trimToNull(keyword);
        long offset = (page - 1) * pageSize;
        List<PendingAcceptanceRow> rows = issues.selectPendingAcceptances(userId, normalizedKeyword, projectId,
            issueType, priority, offset, pageSize);
        long total = issues.countPendingAcceptances(userId, normalizedKeyword, projectId, issueType, priority);
        List<PendingAcceptanceItemResponse> items = rows.stream().map(row -> new PendingAcceptanceItemResponse(
            row.getIssueId(), row.getIssueNo(), row.getTitle(),
            new ProjectSummaryResponse(row.getProjectId(), row.getProjectName(), row.getProjectCode()),
            row.getIssueType(), row.getPriority(), row.getStatus(), userSummary(row),
            row.getRectificationStartDate(), row.getDueDate(), isOverdue(row.getDueDate()),
            row.getLatestSubmitAt(), row.getSubmissionCount() == null ? 0 : row.getSubmissionCount(),
            row.getVersion(), List.of("APPROVE", "REJECT"))).toList();
        return new PendingAcceptanceListResponse(items, page, pageSize, total);
    }

    @Transactional
    public IssueActionResponse approve(Long operatorId, Long issueId, ApproveIssueRequest request) {
        IssueRecord issue = required(issueId);
        access.requireManager(issue.getProjectId(), operatorId);
        String clientActionId = normalize(request.clientActionId());
        IssueActionRecord repeated = repeated(operatorId, clientActionId, issueId, IssueActionType.APPROVE);
        if (repeated != null) return resultFromAction(repeated);
        requirePendingAcceptance(issue);

        LocalDateTime now = businessTime.now();
        int affected = issues.approve(issueId, request.version(), operatorId, now, now);
        if (affected != 1) return failedOrRepeated(operatorId, clientActionId, issueId, request.version(), IssueActionType.APPROVE);

        IssueActionRecord action = baseAction(issue, operatorId, clientActionId, IssueActionType.APPROVE,
            IssueStatus.CLOSED, now);
        action.setDetail(trimToNull(request.comment()));
        action.setResultVersion(request.version() + 1);
        action.setResultAssigneeId(issue.getAssigneeId());
        action.setResultRectificationStartDate(issue.getRectificationStartDate());
        action.setResultDueDate(issue.getDueDate());
        action.setResultClosedAt(now);
        actions.insert(action);
        publishMailEvent(IssueWorkflowMailEvent.Type.APPROVED, action, issue, operatorId, now);
        return resultFromAction(action);
    }

    @Transactional
    public IssueActionResponse reject(Long operatorId, Long issueId, RejectIssueRequest request) {
        IssueRecord issue = required(issueId);
        access.requireManager(issue.getProjectId(), operatorId);
        String clientActionId = normalize(request.clientActionId());
        IssueActionRecord repeated = repeated(operatorId, clientActionId, issueId, IssueActionType.REJECT);
        if (repeated != null) return resultFromAction(repeated);
        requirePendingAcceptance(issue);
        if (issue.getAssigneeId() == null) {
            throw new BusinessException(ErrorCode.ISSUE_ASSIGNEE_REQUIRED, "问题尚未分配责任人", HttpStatus.CONFLICT);
        }
        String comment = trimToNull(request.comment());
        if (comment == null) {
            throw new BusinessException(ErrorCode.ACCEPTANCE_COMMENT_REQUIRED, "请输入退回原因", HttpStatus.BAD_REQUEST);
        }

        LocalDateTime now = businessTime.now();
        int affected = issues.reject(issueId, request.version(), operatorId, now);
        if (affected != 1) return failedOrRepeated(operatorId, clientActionId, issueId, request.version(), IssueActionType.REJECT);

        IssueActionRecord action = baseAction(issue, operatorId, clientActionId, IssueActionType.REJECT,
            IssueStatus.PENDING_RECTIFICATION, now);
        action.setDetail(comment);
        action.setResultVersion(request.version() + 1);
        action.setResultAssigneeId(issue.getAssigneeId());
        action.setResultRectificationStartDate(issue.getRectificationStartDate());
        action.setResultDueDate(issue.getDueDate());
        action.setResultClosedAt(null);
        actions.insert(action);
        publishMailEvent(IssueWorkflowMailEvent.Type.REJECTED, action, issue, operatorId, now);
        return resultFromAction(action);
    }

    private void publishMailEvent(IssueWorkflowMailEvent.Type type, IssueActionRecord action,
                                  IssueRecord issue, Long operatorId, LocalDateTime now) {
        Project project = projects.selectById(issue.getProjectId());
        events.publishEvent(new IssueWorkflowMailEvent(type, action.getId(), issue.getId(), issue.getProjectId(),
            project == null ? "未知项目" : project.getName(), issue.getIssueNo(), issue.getTitle(), issue.getCreatedBy(),
            issue.getAssigneeId(), issue.getRectificationStartDate(), issue.getDueDate(),
            displayName(users.selectById(operatorId)), now));
    }

    private IssueActionRecord baseAction(IssueRecord issue, Long operatorId, String clientActionId,
                                          IssueActionType type, IssueStatus target, LocalDateTime now) {
        IssueActionRecord action = new IssueActionRecord();
        action.setIssueId(issue.getId());
        action.setProjectId(issue.getProjectId());
        action.setActionType(type);
        action.setOperatorId(operatorId);
        action.setClientActionId(clientActionId);
        action.setFromStatus(issue.getStatus());
        action.setToStatus(target);
        action.setCreatedAt(now);
        return action;
    }

    private IssueActionResponse resultFromAction(IssueActionRecord action) {
        return new IssueActionResponse(action.getIssueId(), action.getToStatus(),
            userSummary(users.selectById(action.getResultAssigneeId())), action.getResultRectificationStartDate(),
            action.getResultDueDate(), action.getResultClosedAt(), action.getResultVersion(), action.getCreatedAt(),
            issueService.actionResponse(action));
    }

    private IssueActionResponse failedOrRepeated(Long operatorId, String clientActionId, Long issueId,
                                                  Integer expectedVersion, IssueActionType expectedType) {
        IssueActionRecord repeated = validateRepeated(
            actions.selectByClientActionForUpdate(operatorId, clientActionId), issueId, expectedType);
        if (repeated != null) return resultFromAction(repeated);
        IssueRecord current = issues.selectCurrentForUpdate(issueId);
        if (current == null) throw new BusinessException(ErrorCode.ISSUE_NOT_FOUND, "问题不存在", HttpStatus.NOT_FOUND);
        if (!Objects.equals(current.getVersion(), expectedVersion)) {
            throw new BusinessException(ErrorCode.ISSUE_VERSION_CONFLICT, "问题已被其他负责人处理或更新，请重新加载", HttpStatus.CONFLICT);
        }
        requirePendingAcceptance(current);
        throw new BusinessException(ErrorCode.ACCEPTANCE_NOT_ALLOWED, "当前状态不能执行验收操作", HttpStatus.CONFLICT);
    }

    private IssueActionRecord repeated(Long operatorId, String clientActionId, Long issueId,
                                       IssueActionType expectedType) {
        IssueActionRecord action = actions.selectOne(new LambdaQueryWrapper<IssueActionRecord>()
            .eq(IssueActionRecord::getOperatorId, operatorId)
            .eq(IssueActionRecord::getClientActionId, clientActionId));
        return validateRepeated(action, issueId, expectedType);
    }

    private IssueActionRecord validateRepeated(IssueActionRecord action, Long issueId,
                                               IssueActionType... expectedTypes) {
        if (action == null) return null;
        boolean typeMatches = Arrays.stream(expectedTypes).anyMatch(type -> type == action.getActionType());
        if (!issueId.equals(action.getIssueId()) || !typeMatches) {
            throw new BusinessException(ErrorCode.DUPLICATE_ISSUE_ACTION, "动作标识已用于其他操作", HttpStatus.CONFLICT);
        }
        return action;
    }

    private IssueRecord required(Long issueId) {
        IssueRecord issue = issues.selectById(issueId);
        if (issue == null) throw new BusinessException(ErrorCode.ISSUE_NOT_FOUND, "问题不存在", HttpStatus.NOT_FOUND);
        return issue;
    }

    private static void requirePendingAcceptance(IssueRecord issue) {
        if (issue.getStatus() == IssueStatus.CLOSED) {
            throw new BusinessException(ErrorCode.ISSUE_ALREADY_CLOSED, "问题已经关闭", HttpStatus.CONFLICT);
        }
        if (issue.getStatus() != IssueStatus.PENDING_ACCEPTANCE) {
            throw new BusinessException(ErrorCode.ACCEPTANCE_NOT_ALLOWED, "只有待验收问题可以执行验收操作", HttpStatus.CONFLICT);
        }
    }

    private static UserSummaryResponse userSummary(PendingAcceptanceRow row) {
        if (row.getAssigneeId() == null) return null;
        String displayName = row.getAssigneeDisplayName() == null || row.getAssigneeDisplayName().isBlank()
            ? row.getAssigneeUsername() : row.getAssigneeDisplayName();
        return new UserSummaryResponse(row.getAssigneeId(), row.getAssigneeUsername(), displayName);
    }

    private static UserSummaryResponse userSummary(User user) {
        return user == null ? null : new UserSummaryResponse(user.getId(), user.getUsername(), displayName(user));
    }

    private static boolean isOverdue(LocalDate dueDate) {
        return dueDate != null && dueDate.isBefore(LocalDate.now(BUSINESS_ZONE));
    }

    private static String normalize(String value) { return value.toLowerCase(Locale.ROOT); }
    private static String trimToNull(String value) {
        if (value == null) return null;
        String result = value.trim();
        return result.isEmpty() ? null : result;
    }
    private static String displayName(User user) {
        return user == null ? "系统用户" : (user.getDisplayName() == null || user.getDisplayName().isBlank()
            ? user.getUsername() : user.getDisplayName());
    }
}
