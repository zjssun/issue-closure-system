package issue_rectification_server.issue;

import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.issue.dto.AssignIssueRequest;
import issue_rectification_server.issue.dto.StartRectificationRequest;
import issue_rectification_server.issue.dto.SubmitRectificationRequest;
import issue_rectification_server.issue.entity.IssueActionRecord;
import issue_rectification_server.issue.entity.IssueActionType;
import issue_rectification_server.issue.entity.IssueAttachment;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IssueWorkflowServiceTest {
    private static final Long ISSUE_ID = 88L;
    private static final Long PROJECT_ID = 41L;
    private static final Long MANAGER_ID = 7L;
    private static final Long RECTIFIER_ID = 16L;

    @Mock private IssueRecordMapper issues;
    @Mock private IssueActionRecordMapper actions;
    @Mock private IssueActionAttachmentMapper actionAttachments;
    @Mock private ProjectMapper projects;
    @Mock private ProjectMemberMapper members;
    @Mock private UserMapper users;
    @Mock private ProjectAccessService access;
    @Mock private AttachmentService attachmentService;
    @Mock private IssueService issueService;
    @Mock private ApplicationEventPublisher events;

    @Test
    void firstAssignmentUsesNullSafeOldAssigneeGuardAndWritesAssignAction() {
        IssueRecord issue = issue(IssueStatus.PENDING_ASSIGNMENT, null, LocalDate.now(businessZone()).plusDays(2), 3);
        prepareAssignment(issue, RECTIFIER_ID);
        when(issues.assign(eq(ISSUE_ID), eq(3), isNull(), eq(RECTIFIER_ID), any(LocalDate.class),
            any(LocalDate.class), eq(MANAGER_ID), any(LocalDateTime.class)))
            .thenReturn(1);

        var response = service().assign(MANAGER_ID, ISSUE_ID,
            new AssignIssueRequest(uuid(), RECTIFIER_ID, LocalDate.now(businessZone()),
                LocalDate.now(businessZone()).plusDays(7), " 请在本周完成 ", 3));

        assertThat(response.status()).isEqualTo(IssueStatus.PENDING_RECTIFICATION);
        assertThat(response.version()).isEqualTo(4);
        ArgumentCaptor<IssueActionRecord> actionCaptor = ArgumentCaptor.forClass(IssueActionRecord.class);
        verify(actions).insert(actionCaptor.capture());
        IssueActionRecord action = actionCaptor.getValue();
        assertThat(action.getActionType()).isEqualTo(IssueActionType.ASSIGN);
        assertThat(action.getOldAssigneeId()).isNull();
        assertThat(action.getNewAssigneeId()).isEqualTo(RECTIFIER_ID);
        assertThat(action.getNewRectificationStartDate()).isEqualTo(LocalDate.now(businessZone()));
        assertThat(action.getNewDueDate()).isEqualTo(LocalDate.now(businessZone()).plusDays(7));
        assertThat(action.getDetail()).isEqualTo("请在本周完成");
        verify(events).publishEvent(any(IssueWorkflowMailEvent.class));
    }

    @Test
    void reassignmentIncludesPreviousAssigneeAndDueDateInGuardAndTimeline() {
        LocalDate oldDueDate = LocalDate.now(businessZone()).plusDays(2);
        LocalDate newDueDate = LocalDate.now(businessZone()).plusDays(9);
        LocalDate oldStartDate = LocalDate.now(businessZone()).minusDays(1);
        LocalDate newStartDate = LocalDate.now(businessZone());
        IssueRecord issue = issue(IssueStatus.RECTIFYING, 15L, oldDueDate, 5);
        issue.setRectificationStartDate(oldStartDate);
        prepareAssignment(issue, RECTIFIER_ID);
        when(issues.assign(eq(ISSUE_ID), eq(5), eq(15L), eq(RECTIFIER_ID), eq(newStartDate),
            eq(newDueDate), eq(MANAGER_ID), any(LocalDateTime.class)))
            .thenReturn(1);

        service().assign(MANAGER_ID, ISSUE_ID,
            new AssignIssueRequest(uuid(), RECTIFIER_ID, newStartDate, newDueDate, null, 5));

        ArgumentCaptor<IssueActionRecord> actionCaptor = ArgumentCaptor.forClass(IssueActionRecord.class);
        verify(actions).insert(actionCaptor.capture());
        IssueActionRecord action = actionCaptor.getValue();
        assertThat(action.getActionType()).isEqualTo(IssueActionType.REASSIGN);
        assertThat(action.getFromStatus()).isEqualTo(IssueStatus.RECTIFYING);
        assertThat(action.getToStatus()).isEqualTo(IssueStatus.PENDING_RECTIFICATION);
        assertThat(action.getOldAssigneeId()).isEqualTo(15L);
        assertThat(action.getNewAssigneeId()).isEqualTo(RECTIFIER_ID);
        assertThat(action.getOldRectificationStartDate()).isEqualTo(oldStartDate);
        assertThat(action.getNewRectificationStartDate()).isEqualTo(newStartDate);
        assertThat(action.getOldDueDate()).isEqualTo(oldDueDate);
        assertThat(action.getNewDueDate()).isEqualTo(newDueDate);
    }

    @Test
    void assignmentRejectsPastDueDateWithoutUpdatingIssue() {
        IssueRecord issue = issue(IssueStatus.PENDING_ASSIGNMENT, null, null, 0);
        when(issues.selectById(ISSUE_ID)).thenReturn(issue);

        assertCode(() -> service().assign(MANAGER_ID, ISSUE_ID,
            new AssignIssueRequest(uuid(), RECTIFIER_ID, LocalDate.now(businessZone()),
                LocalDate.now(businessZone()).minusDays(1), null, 0)),
            ErrorCode.INVALID_RECTIFICATION_DUE_DATE);

        verify(issues, never()).assign(anyLong(), anyInt(), any(), anyLong(), any(), any(), anyLong(), any());
        verify(actions, never()).insert(any(IssueActionRecord.class));
    }

    @Test
    void assignmentRejectsEndDateBeforeStartDate() {
        IssueRecord issue = issue(IssueStatus.PENDING_ASSIGNMENT, null, null, 0);
        when(issues.selectById(ISSUE_ID)).thenReturn(issue);
        LocalDate startDate = LocalDate.now(businessZone()).plusDays(3);

        assertCode(() -> service().assign(MANAGER_ID, ISSUE_ID,
            new AssignIssueRequest(uuid(), RECTIFIER_ID, startDate, startDate.minusDays(1), null, 0)),
            ErrorCode.INVALID_RECTIFICATION_DATE_RANGE);

        verify(issues, never()).assign(anyLong(), anyInt(), any(), anyLong(), any(), any(), anyLong(), any());
        verify(actions, never()).insert(any(IssueActionRecord.class));
    }

    @Test
    void assignmentRejectsUserWhoIsNotAnEnabledProjectRectifier() {
        IssueRecord issue = issue(IssueStatus.PENDING_ASSIGNMENT, null, null, 0);
        when(issues.selectById(ISSUE_ID)).thenReturn(issue);
        when(members.selectOne(any())).thenReturn(null);
        when(users.selectById(RECTIFIER_ID)).thenReturn(user(RECTIFIER_ID, false));

        assertCode(() -> service().assign(MANAGER_ID, ISSUE_ID,
            new AssignIssueRequest(uuid(), RECTIFIER_ID, LocalDate.now(businessZone()),
                LocalDate.now(businessZone()), null, 0)),
            ErrorCode.ISSUE_ASSIGNEE_NOT_RECTIFIER);

        verify(issues, never()).assign(anyLong(), anyInt(), any(), anyLong(), any(), any(), anyLong(), any());
    }

    @Test
    void nonManagerCannotAssignEvenWhenRequestLooksValid() {
        IssueRecord issue = issue(IssueStatus.PENDING_ASSIGNMENT, null, null, 0);
        when(issues.selectById(ISSUE_ID)).thenReturn(issue);
        doThrow(new BusinessException(ErrorCode.FORBIDDEN, "无权操作", HttpStatus.FORBIDDEN))
            .when(access).requireManager(PROJECT_ID, MANAGER_ID);

        assertCode(() -> service().assign(MANAGER_ID, ISSUE_ID,
            new AssignIssueRequest(uuid(), RECTIFIER_ID, LocalDate.now(businessZone()),
                LocalDate.now(businessZone()), null, 0)),
            ErrorCode.FORBIDDEN);

        verify(actions, never()).selectOne(any());
        verify(issues, never()).assign(anyLong(), anyInt(), any(), anyLong(), any(), any(), anyLong(), any());
    }

    @Test
    void currentRectifierCanStartAndActionIsPersisted() {
        IssueRecord issue = issue(IssueStatus.PENDING_RECTIFICATION, RECTIFIER_ID, LocalDate.now(businessZone()).plusDays(1), 2);
        when(issues.selectById(ISSUE_ID)).thenReturn(issue);
        when(issues.start(eq(ISSUE_ID), eq(2), eq(RECTIFIER_ID), eq(RECTIFIER_ID), any(LocalDateTime.class))).thenReturn(1);
        when(actions.insert(any(IssueActionRecord.class))).thenAnswer(invocation -> setActionId(invocation.getArgument(0)));
        when(users.selectById(RECTIFIER_ID)).thenReturn(user(RECTIFIER_ID, true));

        var response = service().start(RECTIFIER_ID, ISSUE_ID, new StartRectificationRequest(uuid(), 2));

        assertThat(response.status()).isEqualTo(IssueStatus.RECTIFYING);
        ArgumentCaptor<IssueActionRecord> actionCaptor = ArgumentCaptor.forClass(IssueActionRecord.class);
        verify(actions).insert(actionCaptor.capture());
        assertThat(actionCaptor.getValue().getActionType()).isEqualTo(IssueActionType.START);
    }

    @Test
    void userWhoIsNotCurrentAssigneeCannotStartOrSubmit() {
        IssueRecord issue = issue(IssueStatus.PENDING_RECTIFICATION, 99L, LocalDate.now(businessZone()).plusDays(1), 2);
        when(issues.selectById(ISSUE_ID)).thenReturn(issue);

        assertCode(() -> service().start(RECTIFIER_ID, ISSUE_ID, new StartRectificationRequest(uuid(), 2)),
            ErrorCode.ISSUE_NOT_CURRENT_ASSIGNEE);
        assertCode(() -> service().submit(RECTIFIER_ID, ISSUE_ID,
            new SubmitRectificationRequest(uuid(), "已完成", List.of(), 2)),
            ErrorCode.ISSUE_NOT_CURRENT_ASSIGNEE);

        verify(issues, never()).start(anyLong(), anyInt(), anyLong(), anyLong(), any());
        verify(issues, never()).submit(anyLong(), anyInt(), anyLong(), anyLong(), any());
    }

    @Test
    void pendingRectificationCanBeSubmittedDirectlyAndAttachmentsAreLinked() {
        IssueRecord issue = issue(IssueStatus.PENDING_RECTIFICATION, RECTIFIER_ID, LocalDate.now(businessZone()).plusDays(1), 4);
        IssueAttachment first = attachment(31L);
        IssueAttachment second = attachment(32L);
        when(issues.selectById(ISSUE_ID)).thenReturn(issue);
        when(attachmentService.validateRectificationForBinding(RECTIFIER_ID, issue, List.of(31L, 32L)))
            .thenReturn(List.of(first, second));
        when(issues.submit(eq(ISSUE_ID), eq(4), eq(RECTIFIER_ID), eq(RECTIFIER_ID), any(LocalDateTime.class))).thenReturn(1);
        when(actions.insert(any(IssueActionRecord.class))).thenAnswer(invocation -> setActionId(invocation.getArgument(0)));
        when(projects.selectById(PROJECT_ID)).thenReturn(project());
        when(users.selectById(RECTIFIER_ID)).thenReturn(user(RECTIFIER_ID, true));

        var response = service().submit(RECTIFIER_ID, ISSUE_ID,
            new SubmitRectificationRequest(uuid(), "  已完成修复\n并清理现场  ", List.of(31L, 32L), 4));

        assertThat(response.status()).isEqualTo(IssueStatus.PENDING_ACCEPTANCE);
        ArgumentCaptor<IssueActionRecord> actionCaptor = ArgumentCaptor.forClass(IssueActionRecord.class);
        verify(actions).insert(actionCaptor.capture());
        assertThat(actionCaptor.getValue().getDetail()).isEqualTo("已完成修复\n并清理现场");
        verify(attachmentService).bindRectification(List.of(first, second), ISSUE_ID);
        verify(actionAttachments, org.mockito.Mockito.times(2)).insert(any(issue_rectification_server.issue.entity.IssueActionAttachment.class));
        verify(events).publishEvent(any(IssueWorkflowMailEvent.class));
    }

    @Test
    void staleVersionReturnsConflictWithoutWritingTimeline() {
        IssueRecord stale = issue(IssueStatus.PENDING_RECTIFICATION, RECTIFIER_ID, LocalDate.now(businessZone()).plusDays(1), 3);
        IssueRecord current = issue(IssueStatus.RECTIFYING, RECTIFIER_ID, stale.getDueDate(), 4);
        when(issues.selectById(ISSUE_ID)).thenReturn(stale);
        when(issues.selectCurrentForUpdate(ISSUE_ID)).thenReturn(current);
        when(issues.start(eq(ISSUE_ID), eq(3), eq(RECTIFIER_ID), eq(RECTIFIER_ID), any(LocalDateTime.class))).thenReturn(0);

        assertCode(() -> service().start(RECTIFIER_ID, ISSUE_ID, new StartRectificationRequest(uuid(), 3)),
            ErrorCode.ISSUE_VERSION_CONFLICT);

        verify(actions, never()).insert(any(IssueActionRecord.class));
    }

    @Test
    void repeatedClientActionReturnsOriginalResultWithoutUpdatingAgain() {
        String clientActionId = uuid();
        IssueRecord issue = issue(IssueStatus.PENDING_RECTIFICATION, RECTIFIER_ID, LocalDate.now(businessZone()).plusDays(1), 2);
        IssueActionRecord existing = new IssueActionRecord();
        existing.setId(501L);
        existing.setIssueId(ISSUE_ID);
        existing.setActionType(IssueActionType.START);
        existing.setToStatus(IssueStatus.RECTIFYING);
        existing.setResultVersion(3);
        existing.setResultAssigneeId(RECTIFIER_ID);
        existing.setResultDueDate(issue.getDueDate());
        existing.setCreatedAt(LocalDateTime.of(2026, 8, 17, 11, 0));
        when(issues.selectById(ISSUE_ID)).thenReturn(issue);
        when(actions.selectOne(any())).thenReturn(existing);
        when(users.selectById(RECTIFIER_ID)).thenReturn(user(RECTIFIER_ID, true));

        var response = service().start(RECTIFIER_ID, ISSUE_ID, new StartRectificationRequest(clientActionId, 2));

        assertThat(response.version()).isEqualTo(3);
        assertThat(response.status()).isEqualTo(IssueStatus.RECTIFYING);
        verify(issues, never()).start(anyLong(), anyInt(), anyLong(), anyLong(), any());
        verify(actions, never()).insert(any(IssueActionRecord.class));
    }

    private void prepareAssignment(IssueRecord issue, Long assigneeId) {
        when(issues.selectById(ISSUE_ID)).thenReturn(issue);
        when(members.selectOne(any())).thenReturn(rectifierMember(assigneeId));
        when(users.selectById(assigneeId)).thenReturn(user(assigneeId, true));
        when(users.selectById(MANAGER_ID)).thenReturn(manager());
        when(projects.selectById(PROJECT_ID)).thenReturn(project());
        when(actions.insert(any(IssueActionRecord.class))).thenAnswer(invocation -> setActionId(invocation.getArgument(0)));
    }

    private IssueWorkflowService service() {
        return new IssueWorkflowService(issues, actions, actionAttachments, projects, members, users,
            access, attachmentService, issueService, events);
    }

    private static IssueRecord issue(IssueStatus status, Long assigneeId, LocalDate dueDate, int version) {
        IssueRecord issue = new IssueRecord();
        issue.setId(ISSUE_ID);
        issue.setIssueNo("ISS-20260817-0001");
        issue.setProjectId(PROJECT_ID);
        issue.setTitle("地下室墙面渗水");
        issue.setIssueType(IssueType.QUALITY);
        issue.setPriority(IssuePriority.HIGH);
        issue.setStatus(status);
        issue.setAssigneeId(assigneeId);
        issue.setDueDate(dueDate);
        issue.setVersion(version);
        issue.setUpdatedAt(LocalDateTime.of(2026, 8, 17, 10, 30));
        return issue;
    }

    private static Project project() {
        Project project = new Project();
        project.setId(PROJECT_ID);
        project.setName("房屋漏水排查");
        project.setCode("WATER-041");
        return project;
    }

    private static ProjectMember rectifierMember(Long userId) {
        ProjectMember member = new ProjectMember();
        member.setProjectId(PROJECT_ID);
        member.setUserId(userId);
        member.setProjectRole(ProjectRole.RECTIFIER);
        return member;
    }

    private static User manager() {
        User user = user(MANAGER_ID, true);
        user.setUsername("manager");
        user.setDisplayName("项目负责人");
        return user;
    }

    private static User user(Long id, boolean enabled) {
        User user = new User();
        user.setId(id);
        user.setUsername("user" + id);
        user.setDisplayName("用户" + id);
        user.setEmail("user" + id + "@example.test");
        user.setEnabled(enabled);
        return user;
    }

    private static IssueAttachment attachment(Long id) {
        IssueAttachment attachment = new IssueAttachment();
        attachment.setId(id);
        return attachment;
    }

    private static int setActionId(IssueActionRecord action) {
        action.setId(501L);
        return 1;
    }

    private static void assertCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable callable, String code) {
        assertThatThrownBy(callable)
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(code);
    }

    private static ZoneId businessZone() {
        return ZoneId.of("Asia/Shanghai");
    }

    private static String uuid() {
        return UUID.randomUUID().toString();
    }
}


