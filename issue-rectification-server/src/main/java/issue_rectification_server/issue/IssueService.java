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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

@Service
public class IssueService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final IssueRecordMapper issues;
    private final IssueActionRecordMapper actions;
    private final IssueActionAttachmentMapper actionAttachments;
    private final ProjectMapper projects;
    private final ProjectMemberMapper members;
    private final UserMapper users;
    private final ProjectAccessService access;
    private final AttachmentService attachmentService;
    private final IssueNumberService numbers;
    private final ApplicationEventPublisher events;

    public IssueService(IssueRecordMapper issues, IssueActionRecordMapper actions,
                        IssueActionAttachmentMapper actionAttachments, ProjectMapper projects,
                        ProjectMemberMapper members, UserMapper users, ProjectAccessService access,
                        AttachmentService attachmentService, IssueNumberService numbers,
                        ApplicationEventPublisher events) {
        this.issues = issues;
        this.actions = actions;
        this.actionAttachments = actionAttachments;
        this.projects = projects;
        this.members = members;
        this.users = users;
        this.access = access;
        this.attachmentService = attachmentService;
        this.numbers = numbers;
        this.events = events;
    }

    public IssueOptionsResponse options(Long userId) {
        List<IssueProjectOptionResponse> accessible = new ArrayList<>();
        List<IssueProjectOptionResponse> creatable = new ArrayList<>();
        for (ProjectMember member : members.selectList(new LambdaQueryWrapper<ProjectMember>().eq(ProjectMember::getUserId, userId))) {
            Project project = projects.selectById(member.getProjectId());
            if (project == null) continue;
            IssueProjectOptionResponse item = new IssueProjectOptionResponse(project.getId(), project.getName(), project.getCode(), project.getStatus(), member.getProjectRole());
            accessible.add(item);
            if (project.getStatus() == ProjectStatus.ACTIVE
                && (member.getProjectRole() == ProjectRole.MEMBER || member.getProjectRole() == ProjectRole.MANAGER)) {
                creatable.add(item);
            }
        }
        Comparator<IssueProjectOptionResponse> byName = Comparator.comparing(IssueProjectOptionResponse::name)
            .thenComparing(IssueProjectOptionResponse::id);
        accessible.sort(byName);
        creatable.sort(byName);
        return new IssueOptionsResponse(accessible, creatable,
            List.of(new EnumOptionResponse("QUALITY", "质量"), new EnumOptionResponse("SAFETY", "安全"),
                new EnumOptionResponse("SCHEDULE", "进度"), new EnumOptionResponse("OTHER", "其他")),
            List.of(new EnumOptionResponse("LOW", "低"), new EnumOptionResponse("MEDIUM", "中"),
                new EnumOptionResponse("HIGH", "高")),
            List.of(new EnumOptionResponse("PENDING_ASSIGNMENT", "待分配"),
                new EnumOptionResponse("PENDING_RECTIFICATION", "待整改"),
                new EnumOptionResponse("RECTIFYING", "整改中"),
                new EnumOptionResponse("PENDING_ACCEPTANCE", "待验收"),
                new EnumOptionResponse("CLOSED", "已关闭")));
    }

    @Transactional
    public CreateIssueResponse create(Long userId, CreateIssueRequest request) {
        access.requireRole(request.projectId(), userId, ProjectRole.MEMBER, ProjectRole.MANAGER);
        Project project = projects.selectById(request.projectId());
        if (project == null) throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND, "项目不存在", HttpStatus.NOT_FOUND);
        if (project.getStatus() != ProjectStatus.ACTIVE) throw new BusinessException(ErrorCode.PROJECT_INACTIVE, "停用项目不能登记问题", HttpStatus.CONFLICT);

        String title = request.title().trim();
        String description = request.description().trim();
        if (title.length() < 2 || title.length() > 100) throw new BusinessException(ErrorCode.VALIDATION_ERROR, "问题标题长度应为 2 到 100 个字符", HttpStatus.BAD_REQUEST);
        if (description.length() < 5 || description.length() > 2000) throw new BusinessException(ErrorCode.VALIDATION_ERROR, "问题描述长度应为 5 到 2000 个字符", HttpStatus.BAD_REQUEST);
        LocalDate today = today();
        if (request.dueDate() != null && request.dueDate().isBefore(today)) throw new BusinessException(ErrorCode.INVALID_DUE_DATE, "期限不能早于今天", HttpStatus.BAD_REQUEST);

        String requestId = request.clientRequestId().toLowerCase(Locale.ROOT);
        IssueRecord existing = issues.selectOne(new LambdaQueryWrapper<IssueRecord>()
            .eq(IssueRecord::getCreatedBy, userId).eq(IssueRecord::getClientRequestId, requestId));
        if (existing != null) return createdResponse(existing);

        if (request.suggestedAssigneeId() != null) {
            ProjectMember suggested = members.selectOne(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getProjectId, request.projectId())
                .eq(ProjectMember::getUserId, request.suggestedAssigneeId())
                .eq(ProjectMember::getProjectRole, ProjectRole.RECTIFIER));
            User suggestedUser = users.selectById(request.suggestedAssigneeId());
            if (suggested == null || suggestedUser == null || !Boolean.TRUE.equals(suggestedUser.getEnabled())) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "建议责任人必须是该项目可用的整改成员", HttpStatus.BAD_REQUEST);
            }
        }

        List<IssueAttachment> attachmentList = attachmentService.validateForBinding(userId, request.projectId(), request.attachmentIds());
        IssueRecord issue = new IssueRecord();
        issue.setIssueNo(numbers.next(today));
        issue.setClientRequestId(requestId);
        issue.setProjectId(request.projectId());
        issue.setTitle(title);
        issue.setDescription(description);
        issue.setIssueType(request.issueType());
        issue.setLocation(trimToNull(request.location()));
        issue.setPriority(request.priority());
        issue.setStatus(IssueStatus.PENDING_ASSIGNMENT);
        issue.setSuggestedAssigneeId(request.suggestedAssigneeId());
        issue.setDueDate(request.dueDate());
        issue.setCreatedBy(userId);
        issue.setUpdatedBy(userId);
        issue.setVersion(0);
        issues.insert(issue);
        attachmentService.bind(attachmentList, issue.getId());

        IssueActionRecord action = new IssueActionRecord();
        action.setIssueId(issue.getId());
        action.setProjectId(issue.getProjectId());
        action.setActionType(IssueActionType.CREATE);
        action.setOperatorId(userId);
        action.setToStatus(IssueStatus.PENDING_ASSIGNMENT);
        action.setDetail("登记问题");
        action.setResultVersion(0);
        actions.insert(action);

        User creator = users.selectById(userId);
        events.publishEvent(new IssueCreatedMailEvent(issue.getId(), project.getId(), project.getName(), issue.getIssueNo(),
            issue.getTitle(), "待分配", displayName(creator), LocalDateTime.now(BUSINESS_ZONE)));
        return createdResponse(issue);
    }

    public IssueListResponse list(Long userId, long page, long pageSize, String keyword, Long projectId,
                                  IssueType issueType, IssuePriority priority, IssueStatus status, Long assigneeId,
                                  Boolean overdue, LocalDate createdFrom, LocalDate createdTo) {
        if (projectId != null) access.requireMember(projectId, userId);
        if (createdFrom != null && createdTo != null && createdFrom.isAfter(createdTo)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "创建日期范围不正确", HttpStatus.BAD_REQUEST);
        }
        QueryWrapper<IssueRecord> query = new QueryWrapper<>();
        query.exists("SELECT 1 FROM project_member pm WHERE pm.project_id = issue_record.project_id AND pm.user_id = {0}", userId);
        String value = keyword == null ? "" : keyword.trim();
        if (!value.isEmpty()) query.and(item -> item.like("issue_no", value).or().like("title", value));
        if (projectId != null) query.eq("project_id", projectId);
        if (issueType != null) query.eq("issue_type", issueType);
        if (priority != null) query.eq("priority", priority);
        if (status != null) query.eq("status", status);
        if (assigneeId != null) query.eq("assignee_id", assigneeId);
        if (createdFrom != null) query.ge("created_at", createdFrom.atStartOfDay());
        if (createdTo != null) query.lt("created_at", createdTo.plusDays(1).atStartOfDay());
        LocalDate today = today();
        if (Boolean.TRUE.equals(overdue)) query.isNotNull("due_date").lt("due_date", today).ne("status", IssueStatus.CLOSED);
        else if (Boolean.FALSE.equals(overdue)) query.and(item -> item.isNull("due_date").or().ge("due_date", today).or().eq("status", IssueStatus.CLOSED));
        query.orderByDesc("created_at").orderByDesc("id");
        Page<IssueRecord> result = issues.selectPage(new Page<>(page, pageSize), query);
        return new IssueListResponse(result.getRecords().stream().map(this::listItem).toList(), result.getCurrent(), result.getSize(), result.getTotal());
    }

    public IssueDetailResponse detail(Long userId, Long issueId) {
        IssueRecord issue = required(issueId);
        access.requireMember(issue.getProjectId(), userId);
        Project project = projects.selectById(issue.getProjectId());
        return new IssueDetailResponse(issue.getId(), issue.getIssueNo(), issue.getTitle(), issue.getDescription(),
            issue.getIssueType(), issue.getLocation(), issue.getPriority(), issue.getStatus(),
            new ProjectSummaryResponse(project.getId(), project.getName(), project.getCode()),
            safeSummary(issue.getCreatedBy()), safeSummary(issue.getSuggestedAssigneeId()), safeSummary(issue.getAssigneeId()),
            issue.getRectificationStartDate(), issue.getDueDate(), isOverdue(issue), issue.getClosedAt(), issue.getCreatedAt(),
            issue.getUpdatedAt(), issue.getVersion(),
            attachmentService.listBound(issueId), timelineForIssue(issueId), availableActions(issue, userId));
    }

    public List<ActionRecordResponse> timeline(Long userId, Long issueId) {
        IssueRecord issue = required(issueId);
        access.requireMember(issue.getProjectId(), userId);
        return timelineForIssue(issueId);
    }

    public List<ActionRecordResponse> timelineForIssue(Long issueId) {
        List<IssueActionRecord> records = actions.selectList(new LambdaQueryWrapper<IssueActionRecord>()
            .eq(IssueActionRecord::getIssueId, issueId)
            .orderByAsc(IssueActionRecord::getCreatedAt).orderByAsc(IssueActionRecord::getId));
        List<ActionRecordResponse> result = new ArrayList<>();
        int roundNo = 0;
        for (IssueActionRecord action : records) {
            if (action.getActionType() == IssueActionType.SUBMIT) roundNo++;
            Integer actionRound = switch (action.getActionType()) {
                case SUBMIT, REJECT, APPROVE -> roundNo == 0 ? null : roundNo;
                default -> null;
            };
            result.add(actionResponse(action, actionRound));
        }
        return List.copyOf(result);
    }

    public ActionRecordResponse actionResponse(IssueActionRecord action) {
        return timelineForIssue(action.getIssueId()).stream()
            .filter(item -> Objects.equals(item.id(), action.getId()))
            .findFirst()
            .orElseGet(() -> actionResponse(action, null));
    }

    private ActionRecordResponse actionResponse(IssueActionRecord action, Integer roundNo) {
        List<Long> attachmentIds = actionAttachments.selectList(new LambdaQueryWrapper<IssueActionAttachment>()
                .eq(IssueActionAttachment::getActionRecordId, action.getId())
                .orderByAsc(IssueActionAttachment::getId))
            .stream().map(IssueActionAttachment::getAttachmentId).toList();
        return new ActionRecordResponse(action.getId(), action.getActionType(), safeSummary(action.getOperatorId()),
            action.getFromStatus(), action.getToStatus(), action.getDetail(), safeSummary(action.getOldAssigneeId()),
            safeSummary(action.getNewAssigneeId()), action.getOldRectificationStartDate(),
            action.getNewRectificationStartDate(), action.getOldDueDate(), action.getNewDueDate(), roundNo,
            attachmentService.listByIds(attachmentIds), action.getCreatedAt());
    }

    public List<String> availableActions(IssueRecord issue, Long userId) {
        if (issue.getStatus() == IssueStatus.CLOSED) return List.of();
        LinkedHashSet<String> result = new LinkedHashSet<>();
        ProjectRole role = access.currentRole(issue.getProjectId(), userId);
        if (role == ProjectRole.MANAGER && EnumSet.of(IssueStatus.PENDING_ASSIGNMENT,
            IssueStatus.PENDING_RECTIFICATION, IssueStatus.RECTIFYING).contains(issue.getStatus())) result.add("ASSIGN");
        if (role == ProjectRole.MANAGER && issue.getStatus() == IssueStatus.PENDING_ACCEPTANCE) {
            result.add("APPROVE");
            result.add("REJECT");
        }
        if (role == ProjectRole.RECTIFIER && userId.equals(issue.getAssigneeId())) {
            if (issue.getStatus() == IssueStatus.PENDING_RECTIFICATION) result.add("START");
            if (issue.getStatus() == IssueStatus.PENDING_RECTIFICATION || issue.getStatus() == IssueStatus.RECTIFYING) result.add("SUBMIT");
        }
        return List.copyOf(result);
    }

    private IssueRecord required(Long issueId) {
        IssueRecord issue = issues.selectById(issueId);
        if (issue == null) throw new BusinessException(ErrorCode.ISSUE_NOT_FOUND, "问题不存在", HttpStatus.NOT_FOUND);
        return issue;
    }

    private IssueListItemResponse listItem(IssueRecord issue) {
        Project project = projects.selectById(issue.getProjectId());
        User assignee = users.selectById(issue.getAssigneeId());
        return new IssueListItemResponse(issue.getId(), issue.getIssueNo(), issue.getTitle(), project.getId(), project.getName(),
            project.getCode(), issue.getIssueType(), issue.getPriority(), issue.getStatus(), issue.getAssigneeId(),
            displayName(assignee), issue.getDueDate(), isOverdue(issue), issue.getCreatedAt());
    }

    private boolean isOverdue(IssueRecord issue) {
        return issue.getDueDate() != null && issue.getDueDate().isBefore(today()) && issue.getStatus() != IssueStatus.CLOSED;
    }

    private UserSummaryResponse safeSummary(Long userId) {
        if (userId == null) return null;
        User user = users.selectById(userId);
        return user == null ? new UserSummaryResponse(userId, "unknown", "已停用用户")
            : new UserSummaryResponse(user.getId(), user.getUsername(), displayName(user));
    }

    private static LocalDate today() { return LocalDate.now(BUSINESS_ZONE); }
    private static String trimToNull(String value) { if (value == null) return null; String result = value.trim(); return result.isEmpty() ? null : result; }
    private static String displayName(User user) { if (user == null) return null; return user.getDisplayName() == null || user.getDisplayName().isBlank() ? user.getUsername() : user.getDisplayName(); }
    private static CreateIssueResponse createdResponse(IssueRecord issue) { return new CreateIssueResponse(issue.getId(), issue.getIssueNo(), issue.getStatus()); }
}
