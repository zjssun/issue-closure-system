package issue_rectification_server.issue;

import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.issue.dto.ApproveIssueRequest;
import issue_rectification_server.issue.dto.PendingAcceptanceRow;
import issue_rectification_server.issue.dto.RejectIssueRequest;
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
import issue_rectification_server.user.UserMapper;
import issue_rectification_server.user.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AcceptanceServiceTest {
    private static final Long ISSUE_ID = 88L;
    private static final Long PROJECT_ID = 41L;
    private static final Long MANAGER_ID = 7L;
    private static final Long CREATOR_ID = 9L;
    private static final Long ASSIGNEE_ID = 16L;

    @Mock private IssueRecordMapper issues;
    @Mock private IssueActionRecordMapper actions;
    @Mock private ProjectMapper projects;
    @Mock private ProjectMemberMapper members;
    @Mock private UserMapper users;
    @Mock private ProjectAccessService access;
    @Mock private IssueService issueService;
    @Mock private ApplicationEventPublisher events;

    @Test
    void approveClosesIssueSetsClosedAtAndWritesTimeline() {
        IssueRecord issue = issue(IssueStatus.PENDING_ACCEPTANCE, 2);
        when(issues.selectById(ISSUE_ID)).thenReturn(issue);
        when(issues.approve(eq(ISSUE_ID), eq(2), eq(MANAGER_ID), any(LocalDateTime.class), any(LocalDateTime.class))).thenReturn(1);
        when(actions.insert(any(IssueActionRecord.class))).thenAnswer(invocation -> setActionId(invocation.getArgument(0)));
        when(projects.selectById(PROJECT_ID)).thenReturn(project());
        when(users.selectById(MANAGER_ID)).thenReturn(user(MANAGER_ID, "项目负责人"));
        when(users.selectById(ASSIGNEE_ID)).thenReturn(user(ASSIGNEE_ID, "整改成员"));

        var response = service().approve(MANAGER_ID, ISSUE_ID, new ApproveIssueRequest(uuid(), " 验收合格 ", 2));

        assertThat(response.status()).isEqualTo(IssueStatus.CLOSED);
        assertThat(response.version()).isEqualTo(3);
        assertThat(response.closedAt()).isNotNull();
        assertThat(response.assignee().id()).isEqualTo(ASSIGNEE_ID);
        ArgumentCaptor<IssueActionRecord> actionCaptor = ArgumentCaptor.forClass(IssueActionRecord.class);
        verify(actions).insert(actionCaptor.capture());
        IssueActionRecord action = actionCaptor.getValue();
        assertThat(action.getActionType()).isEqualTo(IssueActionType.APPROVE);
        assertThat(action.getFromStatus()).isEqualTo(IssueStatus.PENDING_ACCEPTANCE);
        assertThat(action.getToStatus()).isEqualTo(IssueStatus.CLOSED);
        assertThat(action.getDetail()).isEqualTo("验收合格");
        assertThat(action.getResultClosedAt()).isEqualTo(response.closedAt());
        ArgumentCaptor<IssueWorkflowMailEvent> eventCaptor = ArgumentCaptor.forClass(IssueWorkflowMailEvent.class);
        verify(events).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().type()).isEqualTo(IssueWorkflowMailEvent.Type.APPROVED);
        assertThat(eventCaptor.getValue().creatorId()).isEqualTo(CREATOR_ID);
    }

    @Test
    void rejectKeepsAssigneeAndRectificationPeriod() {
        IssueRecord issue = issue(IssueStatus.PENDING_ACCEPTANCE, 4);
        when(issues.selectById(ISSUE_ID)).thenReturn(issue);
        when(issues.reject(eq(ISSUE_ID), eq(4), eq(MANAGER_ID), any(LocalDateTime.class))).thenReturn(1);
        when(actions.insert(any(IssueActionRecord.class))).thenAnswer(invocation -> setActionId(invocation.getArgument(0)));
        when(projects.selectById(PROJECT_ID)).thenReturn(project());
        when(users.selectById(MANAGER_ID)).thenReturn(user(MANAGER_ID, "项目负责人"));
        when(users.selectById(ASSIGNEE_ID)).thenReturn(user(ASSIGNEE_ID, "整改成员"));

        var response = service().reject(MANAGER_ID, ISSUE_ID, new RejectIssueRequest(uuid(), " 请补充近景照片 ", 4));

        assertThat(response.status()).isEqualTo(IssueStatus.PENDING_RECTIFICATION);
        assertThat(response.version()).isEqualTo(5);
        assertThat(response.assignee().id()).isEqualTo(ASSIGNEE_ID);
        assertThat(response.rectificationStartDate()).isEqualTo(issue.getRectificationStartDate());
        assertThat(response.dueDate()).isEqualTo(issue.getDueDate());
        assertThat(response.closedAt()).isNull();
        ArgumentCaptor<IssueActionRecord> actionCaptor = ArgumentCaptor.forClass(IssueActionRecord.class);
        verify(actions).insert(actionCaptor.capture());
        assertThat(actionCaptor.getValue().getActionType()).isEqualTo(IssueActionType.REJECT);
        assertThat(actionCaptor.getValue().getDetail()).isEqualTo("请补充近景照片");
        assertThat(actionCaptor.getValue().getResultAssigneeId()).isEqualTo(ASSIGNEE_ID);
        assertThat(actionCaptor.getValue().getResultDueDate()).isEqualTo(issue.getDueDate());
    }

    @Test
    void rejectRequiresNonBlankComment() {
        when(issues.selectById(ISSUE_ID)).thenReturn(issue(IssueStatus.PENDING_ACCEPTANCE, 2));

        assertCode(() -> service().reject(MANAGER_ID, ISSUE_ID, new RejectIssueRequest(uuid(), "  ", 2)),
            ErrorCode.ACCEPTANCE_COMMENT_REQUIRED);

        verify(issues, never()).reject(anyLong(), any(), anyLong(), any());
        verify(actions, never()).insert(any(IssueActionRecord.class));
    }

    @Test
    void nonPendingIssueCannotBeAccepted() {
        when(issues.selectById(ISSUE_ID)).thenReturn(issue(IssueStatus.RECTIFYING, 2));

        assertCode(() -> service().approve(MANAGER_ID, ISSUE_ID, new ApproveIssueRequest(uuid(), null, 2)),
            ErrorCode.ACCEPTANCE_NOT_ALLOWED);

        verify(issues, never()).approve(anyLong(), any(), anyLong(), any(), any());
    }

    @Test
    void closedIssueReturnsStableErrorCode() {
        when(issues.selectById(ISSUE_ID)).thenReturn(issue(IssueStatus.CLOSED, 3));

        assertCode(() -> service().reject(MANAGER_ID, ISSUE_ID, new RejectIssueRequest(uuid(), "再次整改", 3)),
            ErrorCode.ISSUE_ALREADY_CLOSED);
    }

    @Test
    void zeroAffectedRowsWithChangedVersionReturnsConflict() {
        IssueRecord issue = issue(IssueStatus.PENDING_ACCEPTANCE, 2);
        IssueRecord current = issue(IssueStatus.PENDING_ACCEPTANCE, 3);
        when(issues.selectById(ISSUE_ID)).thenReturn(issue);
        when(issues.approve(eq(ISSUE_ID), eq(2), eq(MANAGER_ID), any(), any())).thenReturn(0);
        when(issues.selectCurrentForUpdate(ISSUE_ID)).thenReturn(current);

        assertCode(() -> service().approve(MANAGER_ID, ISSUE_ID, new ApproveIssueRequest(uuid(), null, 2)),
            ErrorCode.ISSUE_VERSION_CONFLICT);

        verify(actions, never()).insert(any(IssueActionRecord.class));
    }

    @Test
    void repeatedClientActionReturnsOriginalSnapshotWithoutUpdatingAgain() {
        String clientActionId = uuid();
        IssueActionRecord existing = action(IssueActionType.APPROVE, clientActionId);
        when(issues.selectById(ISSUE_ID)).thenReturn(issue(IssueStatus.CLOSED, 3));
        when(actions.selectOne(any())).thenReturn(existing);
        when(users.selectById(ASSIGNEE_ID)).thenReturn(user(ASSIGNEE_ID, "整改成员"));

        var response = service().approve(MANAGER_ID, ISSUE_ID, new ApproveIssueRequest(clientActionId, null, 2));

        assertThat(response.status()).isEqualTo(IssueStatus.CLOSED);
        assertThat(response.version()).isEqualTo(3);
        assertThat(response.closedAt()).isEqualTo(existing.getResultClosedAt());
        verify(issues, never()).approve(anyLong(), any(), anyLong(), any(), any());
        verify(actions, never()).insert(any(IssueActionRecord.class));
    }

    @Test
    void reusedClientActionForAnotherActionIsRejected() {
        String clientActionId = uuid();
        IssueActionRecord existing = action(IssueActionType.REJECT, clientActionId);
        when(issues.selectById(ISSUE_ID)).thenReturn(issue(IssueStatus.PENDING_ACCEPTANCE, 2));
        when(actions.selectOne(any())).thenReturn(existing);

        assertCode(() -> service().approve(MANAGER_ID, ISSUE_ID, new ApproveIssueRequest(clientActionId, null, 2)),
            ErrorCode.DUPLICATE_ISSUE_ACTION);
    }

    @Test
    void pendingListUsesCurrentManagerAndReturnsAcceptanceActions() {
        PendingAcceptanceRow row = new PendingAcceptanceRow();
        row.setIssueId(ISSUE_ID); row.setIssueNo("ISS-20260817-0001"); row.setTitle("地下室墙面渗水");
        row.setProjectId(PROJECT_ID); row.setProjectName("房屋漏水排查"); row.setProjectCode("WATER-041");
        row.setIssueType(IssueType.QUALITY); row.setPriority(IssuePriority.HIGH); row.setStatus(IssueStatus.PENDING_ACCEPTANCE);
        row.setAssigneeId(ASSIGNEE_ID); row.setAssigneeUsername("rectifier"); row.setAssigneeDisplayName("整改成员");
        row.setRectificationStartDate(LocalDate.of(2026, 8, 10)); row.setDueDate(LocalDate.of(2026, 8, 16));
        row.setLatestSubmitAt(LocalDateTime.of(2026, 8, 17, 10, 0)); row.setSubmissionCount(2L); row.setVersion(5);
        when(issues.selectPendingAcceptances(MANAGER_ID, "渗水", PROJECT_ID, IssueType.QUALITY,
            IssuePriority.HIGH, 20, 20)).thenReturn(List.of(row));
        when(issues.countPendingAcceptances(MANAGER_ID, "渗水", PROJECT_ID, IssueType.QUALITY,
            IssuePriority.HIGH)).thenReturn(1L);

        var response = service().pending(MANAGER_ID, 2, 20, "  渗水  ", PROJECT_ID,
            IssueType.QUALITY, IssuePriority.HIGH);

        verify(access).requireManager(PROJECT_ID, MANAGER_ID);
        assertThat(response.total()).isEqualTo(1);
        assertThat(response.items()).hasSize(1);
        assertThat(response.items().getFirst().submissionCount()).isEqualTo(2);
        assertThat(response.items().getFirst().availableActions()).containsExactly("APPROVE", "REJECT");
    }

    private AcceptanceService service() {
        return new AcceptanceService(issues, actions, projects, members, users, access, issueService, events);
    }

    private static IssueRecord issue(IssueStatus status, int version) {
        IssueRecord issue = new IssueRecord();
        issue.setId(ISSUE_ID);
        issue.setIssueNo("ISS-20260817-0001");
        issue.setProjectId(PROJECT_ID);
        issue.setTitle("地下室墙面渗水");
        issue.setStatus(status);
        issue.setCreatedBy(CREATOR_ID);
        issue.setAssigneeId(ASSIGNEE_ID);
        issue.setRectificationStartDate(LocalDate.of(2026, 8, 10));
        issue.setDueDate(LocalDate.of(2026, 8, 20));
        issue.setVersion(version);
        return issue;
    }

    private static IssueActionRecord action(IssueActionType type, String clientActionId) {
        IssueActionRecord action = new IssueActionRecord();
        action.setId(501L);
        action.setIssueId(ISSUE_ID);
        action.setProjectId(PROJECT_ID);
        action.setActionType(type);
        action.setOperatorId(MANAGER_ID);
        action.setClientActionId(clientActionId);
        action.setFromStatus(IssueStatus.PENDING_ACCEPTANCE);
        action.setToStatus(type == IssueActionType.APPROVE ? IssueStatus.CLOSED : IssueStatus.PENDING_RECTIFICATION);
        action.setResultVersion(3);
        action.setResultAssigneeId(ASSIGNEE_ID);
        action.setResultRectificationStartDate(LocalDate.of(2026, 8, 10));
        action.setResultDueDate(LocalDate.of(2026, 8, 20));
        action.setResultClosedAt(type == IssueActionType.APPROVE ? LocalDateTime.of(2026, 8, 17, 12, 0) : null);
        action.setCreatedAt(LocalDateTime.of(2026, 8, 17, 12, 0));
        return action;
    }

    private static Project project() {
        Project project = new Project();
        project.setId(PROJECT_ID);
        project.setName("房屋漏水排查");
        project.setCode("WATER-041");
        return project;
    }

    private static User user(Long id, String displayName) {
        User user = new User();
        user.setId(id);
        user.setUsername("user" + id);
        user.setDisplayName(displayName);
        user.setEnabled(true);
        return user;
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

    private static String uuid() { return UUID.randomUUID().toString(); }
}
