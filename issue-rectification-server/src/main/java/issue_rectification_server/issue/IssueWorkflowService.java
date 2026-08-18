package issue_rectification_server.issue;

import com.baomidou.mybatisplus.core.conditions.query.*;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import issue_rectification_server.common.*;
import issue_rectification_server.issue.dto.*;
import issue_rectification_server.issue.entity.*;
import issue_rectification_server.project.*;
import issue_rectification_server.project.entity.*;
import issue_rectification_server.user.UserMapper;
import issue_rectification_server.user.entity.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

@Service
public class IssueWorkflowService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final Set<IssueStatus> ASSIGNABLE = EnumSet.of(IssueStatus.PENDING_ASSIGNMENT, IssueStatus.PENDING_RECTIFICATION, IssueStatus.RECTIFYING);
    private static final Set<IssueStatus> RECTIFICATION_STATUSES = EnumSet.of(IssueStatus.PENDING_RECTIFICATION, IssueStatus.RECTIFYING, IssueStatus.PENDING_ACCEPTANCE);

    private final IssueRecordMapper issues;
    private final IssueActionRecordMapper actions;
    private final IssueActionAttachmentMapper actionAttachments;
    private final ProjectMapper projects;
    private final ProjectMemberMapper members;
    private final UserMapper users;
    private final ProjectAccessService access;
    private final AttachmentService attachmentService;
    private final IssueService issueService;
    private final ApplicationEventPublisher events;
    private BusinessTime businessTime = new BusinessTime(ZoneId.of("Asia/Shanghai"), null);

    public IssueWorkflowService(IssueRecordMapper issues, IssueActionRecordMapper actions,
                                IssueActionAttachmentMapper actionAttachments, ProjectMapper projects,
                                ProjectMemberMapper members, UserMapper users, ProjectAccessService access,
                                AttachmentService attachmentService, IssueService issueService,
                                ApplicationEventPublisher events) {
        this.issues = issues;
        this.actions = actions;
        this.actionAttachments = actionAttachments;
        this.projects = projects;
        this.members = members;
        this.users = users;
        this.access = access;
        this.attachmentService = attachmentService;
        this.issueService = issueService;
        this.events = events;
    }

    public List<AssigneeOptionResponse> assigneeOptions(Long operatorId, Long issueId) {
        IssueRecord issue = required(issueId);
        access.requireManager(issue.getProjectId(), operatorId);
        List<AssigneeOptionResponse> result = new ArrayList<>();
        for (ProjectMember member : members.selectList(new LambdaQueryWrapper<ProjectMember>()
            .eq(ProjectMember::getProjectId, issue.getProjectId()).eq(ProjectMember::getProjectRole, ProjectRole.RECTIFIER))) {
            User user = users.selectById(member.getUserId());
            if (user == null || !Boolean.TRUE.equals(user.getEnabled())) continue;
            result.add(new AssigneeOptionResponse(user.getId(), user.getUsername(), displayName(user), maskEmail(user.getEmail())));
        }
        result.sort(Comparator.comparing(AssigneeOptionResponse::displayName).thenComparing(AssigneeOptionResponse::userId));
        return result;
    }

    @Transactional
    public IssueActionResponse assign(Long operatorId, Long issueId, AssignIssueRequest request) {
        IssueRecord issue = required(issueId);
        access.requireManager(issue.getProjectId(), operatorId);
        String clientActionId = normalize(request.clientActionId());
        IssueActionRecord repeated = repeated(operatorId, clientActionId, issueId, IssueActionType.ASSIGN, IssueActionType.REASSIGN);
        if (repeated != null) return resultFromAction(repeated);
        if (!ASSIGNABLE.contains(issue.getStatus())) actionNotAllowed();
        LocalDate today = today();
        if (request.rectificationStartDate().isBefore(today)
            && !Objects.equals(request.rectificationStartDate(), issue.getRectificationStartDate())) {
            throw new BusinessException(ErrorCode.INVALID_RECTIFICATION_DATE_RANGE, "整改开始日期不能早于今天", HttpStatus.BAD_REQUEST);
        }
        if (request.dueDate().isBefore(today)) {
            throw new BusinessException(ErrorCode.INVALID_RECTIFICATION_DUE_DATE, "整改结束日期不能早于今天", HttpStatus.BAD_REQUEST);
        }
        if (request.dueDate().isBefore(request.rectificationStartDate())) {
            throw new BusinessException(ErrorCode.INVALID_RECTIFICATION_DATE_RANGE, "整改结束日期不能早于开始日期", HttpStatus.BAD_REQUEST);
        }
        requireRectifier(issue.getProjectId(), request.assigneeId());

        LocalDateTime now = businessTime.now();
        IssueActionType type = issue.getAssigneeId() == null ? IssueActionType.ASSIGN : IssueActionType.REASSIGN;
        int affected = issues.assign(issueId, request.version(), issue.getAssigneeId(), request.assigneeId(),
            request.rectificationStartDate(), request.dueDate(), operatorId, now);
        if (affected != 1) return failedOrRepeated(operatorId, clientActionId, issueId, request.version(), type);

        IssueActionRecord action = baseAction(issue, operatorId, clientActionId, type, IssueStatus.PENDING_RECTIFICATION, now);
        action.setOldAssigneeId(issue.getAssigneeId());
        action.setNewAssigneeId(request.assigneeId());
        action.setOldRectificationStartDate(issue.getRectificationStartDate());
        action.setNewRectificationStartDate(request.rectificationStartDate());
        action.setOldDueDate(issue.getDueDate());
        action.setNewDueDate(request.dueDate());
        action.setDetail(trimToNull(request.comment()));
        action.setResultVersion(request.version() + 1);
        action.setResultAssigneeId(request.assigneeId());
        action.setResultRectificationStartDate(request.rectificationStartDate());
        action.setResultDueDate(request.dueDate());
        actions.insert(action);

        Project project = projects.selectById(issue.getProjectId());
        events.publishEvent(new IssueWorkflowMailEvent(IssueWorkflowMailEvent.Type.ASSIGNED, action.getId(), issueId,
            issue.getProjectId(), project.getName(), issue.getIssueNo(), issue.getTitle(), request.assigneeId(),
            request.rectificationStartDate(), request.dueDate(), displayName(users.selectById(operatorId)), now));
        return resultFromAction(action);
    }

    @Transactional
    public IssueActionResponse start(Long operatorId, Long issueId, StartRectificationRequest request) {
        IssueRecord issue = required(issueId);
        access.requireRole(issue.getProjectId(), operatorId, ProjectRole.RECTIFIER);
        String clientActionId = normalize(request.clientActionId());
        IssueActionRecord repeated = repeated(operatorId, clientActionId, issueId, IssueActionType.START);
        if (repeated != null) return resultFromAction(repeated);
        requireCurrentAssignee(issue, operatorId);
        if (issue.getStatus() != IssueStatus.PENDING_RECTIFICATION) actionNotAllowed();

        LocalDateTime now = businessTime.now();
        int affected = issues.start(issueId, request.version(), operatorId, operatorId, now);
        if (affected != 1) return failedOrRepeated(operatorId, clientActionId, issueId, request.version(), IssueActionType.START);
        IssueActionRecord action = baseAction(issue, operatorId, clientActionId, IssueActionType.START, IssueStatus.RECTIFYING, now);
        action.setDetail("开始整改");
        action.setResultVersion(request.version() + 1);
        action.setResultAssigneeId(issue.getAssigneeId());
        action.setResultRectificationStartDate(issue.getRectificationStartDate());
        action.setResultDueDate(issue.getDueDate());
        actions.insert(action);
        return resultFromAction(action);
    }

    @Transactional
    public IssueActionResponse submit(Long operatorId, Long issueId, SubmitRectificationRequest request) {
        IssueRecord issue = required(issueId);
        access.requireRole(issue.getProjectId(), operatorId, ProjectRole.RECTIFIER);
        String clientActionId = normalize(request.clientActionId());
        IssueActionRecord repeated = repeated(operatorId, clientActionId, issueId, IssueActionType.SUBMIT);
        if (repeated != null) return resultFromAction(repeated);
        requireCurrentAssignee(issue, operatorId);
        if (issue.getStatus() != IssueStatus.PENDING_RECTIFICATION && issue.getStatus() != IssueStatus.RECTIFYING) actionNotAllowed();
        String description = request.description() == null ? "" : request.description().trim();
        if (description.isEmpty()) {
            throw new BusinessException(ErrorCode.RECTIFICATION_DESCRIPTION_REQUIRED, "请输入整改说明", HttpStatus.BAD_REQUEST);
        }
        List<IssueAttachment> attachmentList = attachmentService.validateRectificationForBinding(operatorId, issue, request.attachmentIds());

        LocalDateTime now = businessTime.now();
        int affected = issues.submit(issueId, request.version(), operatorId, operatorId, now);
        if (affected != 1) return failedOrRepeated(operatorId, clientActionId, issueId, request.version(), IssueActionType.SUBMIT);
        IssueActionRecord action = baseAction(issue, operatorId, clientActionId, IssueActionType.SUBMIT, IssueStatus.PENDING_ACCEPTANCE, now);
        action.setDetail(description);
        action.setResultVersion(request.version() + 1);
        action.setResultAssigneeId(issue.getAssigneeId());
        action.setResultRectificationStartDate(issue.getRectificationStartDate());
        action.setResultDueDate(issue.getDueDate());
        actions.insert(action);
        attachmentService.bindRectification(attachmentList, issueId);
        for (IssueAttachment attachment : attachmentList) {
            IssueActionAttachment link = new IssueActionAttachment();
            link.setActionRecordId(action.getId());
            link.setAttachmentId(attachment.getId());
            actionAttachments.insert(link);
        }

        Project project = projects.selectById(issue.getProjectId());
        events.publishEvent(new IssueWorkflowMailEvent(IssueWorkflowMailEvent.Type.SUBMITTED, action.getId(), issueId,
            issue.getProjectId(), project.getName(), issue.getIssueNo(), issue.getTitle(), issue.getAssigneeId(),
            issue.getRectificationStartDate(), issue.getDueDate(), displayName(users.selectById(operatorId)), now));
        return resultFromAction(action);
    }

    public MyRectificationListResponse mine(Long userId, long page, long pageSize, String keyword,
                                             Long projectId, IssueStatus status, Boolean overdue) {
        if (projectId != null) access.requireRole(projectId, userId, ProjectRole.RECTIFIER);
        if (status != null && !RECTIFICATION_STATUSES.contains(status)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "整改状态筛选不正确", HttpStatus.BAD_REQUEST);
        }
        QueryWrapper<IssueRecord> query = new QueryWrapper<>();
        query.eq("assignee_id", userId)
            .in("status", RECTIFICATION_STATUSES)
            .exists("SELECT 1 FROM project_member pm WHERE pm.project_id = issue_record.project_id AND pm.user_id = {0} AND pm.project_role = 'RECTIFIER'", userId);
        String value = keyword == null ? "" : keyword.trim();
        if (!value.isEmpty()) query.and(item -> item.like("issue_no", value).or().like("title", value));
        if (projectId != null) query.eq("project_id", projectId);
        if (status != null) query.eq("status", status);
        LocalDate today = today();
        if (Boolean.TRUE.equals(overdue)) query.isNotNull("due_date").lt("due_date", today);
        else if (Boolean.FALSE.equals(overdue)) query.and(item -> item.isNull("due_date").or().ge("due_date", today));
        query.last("ORDER BY CASE WHEN due_date IS NOT NULL AND due_date < '" + today + "' THEN 1 ELSE 0 END DESC, "
            + "due_date IS NULL ASC, due_date ASC, updated_at DESC, id DESC");
        Page<IssueRecord> result = issues.selectPage(new Page<>(page, pageSize), query);
        List<MyRectificationItemResponse> items = result.getRecords().stream().map(issue -> {
            Project project = projects.selectById(issue.getProjectId());
            return new MyRectificationItemResponse(issue.getId(), issue.getIssueNo(), issue.getTitle(),
                new ProjectSummaryResponse(project.getId(), project.getName(), project.getCode()), issue.getStatus(),
                issue.getPriority(), userSummary(users.selectById(issue.getAssigneeId())), issue.getRectificationStartDate(),
                issue.getDueDate(), isOverdue(issue), issue.getUpdatedAt(), issueService.availableActions(issue, userId));
        }).toList();
        return new MyRectificationListResponse(items, result.getCurrent(), result.getSize(), result.getTotal());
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
        return new IssueActionResponse(action.getIssueId(), action.getToStatus(), userSummary(users.selectById(action.getResultAssigneeId())),
            action.getResultRectificationStartDate(), action.getResultDueDate(), action.getResultClosedAt(), action.getResultVersion(), action.getCreatedAt(),
            issueService.actionResponse(action));
    }

    private IssueActionResponse failedOrRepeated(Long operatorId, String clientActionId, Long issueId,
                                                  Integer expectedVersion, IssueActionType... expectedTypes) {
        // Locking reads bypass MySQL/MariaDB repeatable-read snapshots after a concurrent update waited on the row.
        IssueActionRecord repeated = validateRepeated(
            actions.selectByClientActionForUpdate(operatorId, clientActionId), issueId, expectedTypes);
        if (repeated != null) return resultFromAction(repeated);
        IssueRecord current = issues.selectCurrentForUpdate(issueId);
        if (current == null) throw new BusinessException(ErrorCode.ISSUE_NOT_FOUND, "问题不存在", HttpStatus.NOT_FOUND);
        if (!Objects.equals(current.getVersion(), expectedVersion)) versionConflict();
        actionNotAllowed();
        return null;
    }

    private IssueActionRecord repeated(Long operatorId, String clientActionId, Long issueId, IssueActionType... expectedTypes) {
        IssueActionRecord action = actions.selectOne(new LambdaQueryWrapper<IssueActionRecord>()
            .eq(IssueActionRecord::getOperatorId, operatorId).eq(IssueActionRecord::getClientActionId, clientActionId));
        return validateRepeated(action, issueId, expectedTypes);
    }

    private IssueActionRecord validateRepeated(IssueActionRecord action, Long issueId, IssueActionType... expectedTypes) {
        if (action == null) return null;
        boolean typeMatches = Arrays.stream(expectedTypes).anyMatch(type -> type == action.getActionType());
        if (!issueId.equals(action.getIssueId()) || !typeMatches) {
            throw new BusinessException(ErrorCode.DUPLICATE_ISSUE_ACTION, "动作标识已用于其他操作", HttpStatus.CONFLICT);
        }
        return action;
    }

    private void requireRectifier(Long projectId, Long userId) {
        ProjectMember member = members.selectOne(new LambdaQueryWrapper<ProjectMember>()
            .eq(ProjectMember::getProjectId, projectId).eq(ProjectMember::getUserId, userId)
            .eq(ProjectMember::getProjectRole, ProjectRole.RECTIFIER));
        User user = users.selectById(userId);
        if (member == null || user == null || !Boolean.TRUE.equals(user.getEnabled())) {
            throw new BusinessException(ErrorCode.ISSUE_ASSIGNEE_NOT_RECTIFIER, "责任人必须是当前项目可用的整改成员", HttpStatus.BAD_REQUEST);
        }
    }

    private static void requireCurrentAssignee(IssueRecord issue, Long userId) {
        if (issue.getAssigneeId() == null) throw new BusinessException(ErrorCode.ISSUE_ASSIGNEE_REQUIRED, "问题尚未分配责任人", HttpStatus.CONFLICT);
        if (!userId.equals(issue.getAssigneeId())) throw new BusinessException(ErrorCode.ISSUE_NOT_CURRENT_ASSIGNEE, "只有当前责任人可以执行此操作", HttpStatus.FORBIDDEN);
    }

    private IssueRecord required(Long issueId) {
        IssueRecord issue = issues.selectById(issueId);
        if (issue == null) throw new BusinessException(ErrorCode.ISSUE_NOT_FOUND, "问题不存在", HttpStatus.NOT_FOUND);
        return issue;
    }

    private static void actionNotAllowed() { throw new BusinessException(ErrorCode.ISSUE_ACTION_NOT_ALLOWED, "当前状态不能执行此操作", HttpStatus.CONFLICT); }
    private static void versionConflict() { throw new BusinessException(ErrorCode.ISSUE_VERSION_CONFLICT, "问题已被其他人更新，请重新加载", HttpStatus.CONFLICT); }
    private LocalDate today() { return businessTime.today(); }
    private boolean isOverdue(IssueRecord issue) { return issue.getDueDate() != null && issue.getDueDate().isBefore(today()) && issue.getStatus() != IssueStatus.CLOSED; }
    private static String normalize(String value) { return value.toLowerCase(Locale.ROOT); }
    private static String trimToNull(String value) { if (value == null) return null; String result = value.trim(); return result.isEmpty() ? null : result; }
    private static String displayName(User user) { return user == null ? "系统用户" : (user.getDisplayName() == null || user.getDisplayName().isBlank() ? user.getUsername() : user.getDisplayName()); }
    private static UserSummaryResponse userSummary(User user) { return user == null ? null : new UserSummaryResponse(user.getId(), user.getUsername(), displayName(user)); }
    private static String maskEmail(String email) {
        if (email == null || email.isBlank() || !email.contains("@")) return "";
        String[] parts = email.split("@", 2);
        String local = parts[0];
        String visible = local.length() <= 2 ? local.substring(0, 1) : local.substring(0, 2);
        return visible + "***@" + parts[1];
    }
}
