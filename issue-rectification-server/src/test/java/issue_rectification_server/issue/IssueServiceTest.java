package issue_rectification_server.issue;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.issue.dto.CreateIssueRequest;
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
import issue_rectification_server.project.entity.ProjectStatus;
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
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IssueServiceTest {
    @Mock private IssueRecordMapper issues;
    @Mock private IssueActionRecordMapper actions;
    @Mock private IssueActionAttachmentMapper actionAttachments;
    @Mock private ProjectMapper projects;
    @Mock private ProjectMemberMapper members;
    @Mock private UserMapper users;
    @Mock private ProjectAccessService access;
    @Mock private AttachmentService attachmentService;
    @Mock private IssueNumberService numbers;
    @Mock private ApplicationEventPublisher events;

    @Test
    void createFixesInitialStatusBindsAttachmentsAndWritesCreateTimeline() {
        Project project = activeProject();
        when(projects.selectById(41L)).thenReturn(project);
        when(numbers.next(any(LocalDate.class))).thenReturn("ISS-20260817-0001");
        when(attachmentService.validateForBinding(eq(7L), eq(41L), eq(List.of(21L)))).thenReturn(List.of());
        when(issues.insert(any(IssueRecord.class))).thenAnswer(invocation -> {
            IssueRecord issue = invocation.getArgument(0);
            issue.setId(88L);
            issue.setCreatedAt(LocalDateTime.of(2026, 8, 17, 10, 30));
            return 1;
        });
        when(users.selectById(7L)).thenReturn(user(7L, "creator", "登记人"));

        var response = service().create(7L, request("  地下室墙面渗水  ", "  雨后渗水情况明显，需要安排检查。\n请尽快处理。  ", LocalDate.now(ZoneId.of("Asia/Shanghai")), List.of(21L)));

        assertThat(response.id()).isEqualTo(88L);
        assertThat(response.status()).isEqualTo(IssueStatus.PENDING_ASSIGNMENT);
        ArgumentCaptor<IssueRecord> issueCaptor = ArgumentCaptor.forClass(IssueRecord.class);
        verify(issues).insert(issueCaptor.capture());
        IssueRecord inserted = issueCaptor.getValue();
        assertThat(inserted.getIssueNo()).isEqualTo("ISS-20260817-0001");
        assertThat(inserted.getTitle()).isEqualTo("地下室墙面渗水");
        assertThat(inserted.getDescription()).startsWith("雨后渗水情况明显").endsWith("请尽快处理。");
        assertThat(inserted.getStatus()).isEqualTo(IssueStatus.PENDING_ASSIGNMENT);
        assertThat(inserted.getAssigneeId()).isNull();
        verify(attachmentService).bind(List.of(), 88L);

        ArgumentCaptor<IssueActionRecord> actionCaptor = ArgumentCaptor.forClass(IssueActionRecord.class);
        verify(actions).insert(actionCaptor.capture());
        assertThat(actionCaptor.getValue().getActionType()).isEqualTo(IssueActionType.CREATE);
        assertThat(actionCaptor.getValue().getFromStatus()).isNull();
        assertThat(actionCaptor.getValue().getToStatus()).isEqualTo(IssueStatus.PENDING_ASSIGNMENT);

        ArgumentCaptor<IssueCreatedMailEvent> eventCaptor = ArgumentCaptor.forClass(IssueCreatedMailEvent.class);
        verify(events).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().issueId()).isEqualTo(88L);
        assertThat(eventCaptor.getValue().creatorName()).isEqualTo("登记人");
    }

    @Test
    void repeatedClientRequestReturnsTheExistingIssueWithoutCreatingAnotherOne() {
        when(projects.selectById(41L)).thenReturn(activeProject());
        IssueRecord existing = new IssueRecord();
        existing.setId(88L);
        existing.setIssueNo("ISS-20260817-0001");
        existing.setStatus(IssueStatus.PENDING_ASSIGNMENT);
        when(issues.selectOne(any())).thenReturn(existing);

        var response = service().create(7L, request("合法标题", "合法的问题描述内容", null, List.of()));

        assertThat(response.id()).isEqualTo(88L);
        verify(numbers, never()).next(any());
        verify(issues, never()).insert(any(IssueRecord.class));
        verify(actions, never()).insert(any(IssueActionRecord.class));
        verify(events, never()).publishEvent(any());
    }

    @Test
    void titleLengthIsCheckedAfterTrimming() {
        when(projects.selectById(41L)).thenReturn(activeProject());

        assertThatThrownBy(() -> service().create(7L, request(" a ", "合法的问题描述内容", null, List.of())))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.VALIDATION_ERROR);
        verify(issues, never()).insert(any(IssueRecord.class));
    }

    @Test
    void pastDueDateIsRejectedUsingTheShanghaiBusinessDate() {
        when(projects.selectById(41L)).thenReturn(activeProject());
        LocalDate yesterday = LocalDate.now(ZoneId.of("Asia/Shanghai")).minusDays(1);

        assertThatThrownBy(() -> service().create(7L, request("合法标题", "合法的问题描述内容", yesterday, List.of())))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.INVALID_DUE_DATE);
        verify(issues, never()).insert(any(IssueRecord.class));
    }

    @Test
    void overdueListUsesDatabaseFilterAndReturnsBackendCalculatedFlag() {
        Project project = activeProject();
        when(projects.selectById(41L)).thenReturn(project);
        IssueRecord overdue = issue(88L, IssueStatus.PENDING_ASSIGNMENT, LocalDate.now(ZoneId.of("Asia/Shanghai")).minusDays(1));
        IssueRecord closed = issue(89L, IssueStatus.CLOSED, LocalDate.now(ZoneId.of("Asia/Shanghai")).minusDays(2));
        Page<IssueRecord> result = new Page<>(1, 20);
        result.setTotal(2);
        result.setRecords(List.of(overdue, closed));
        when(issues.selectPage(any(Page.class), any(QueryWrapper.class))).thenReturn(result);

        var response = service().list(7L, 1, 20, "", null, null, null, null, null, true, null, null);

        assertThat(response.items()).extracting(item -> item.overdue()).containsExactly(true, false);
        ArgumentCaptor<QueryWrapper<IssueRecord>> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(issues).selectPage(any(Page.class), queryCaptor.capture());
        String sql = queryCaptor.getValue().getCustomSqlSegment().toLowerCase();
        assertThat(sql).contains("project_member", "due_date", "status", "created_at", "id");
    }

    private IssueService service() {
        return new IssueService(issues, actions, actionAttachments, projects, members, users, access, attachmentService, numbers, events);
    }

    private static CreateIssueRequest request(String title, String description, LocalDate dueDate, List<Long> attachmentIds) {
        return new CreateIssueRequest("7af12e78-62ad-4eca-90e7-3ba96dd3188e", 41L, title, description,
            IssueType.QUALITY, "地下室 A 区", IssuePriority.HIGH, null, dueDate, attachmentIds);
    }

    private static Project activeProject() {
        Project project = new Project();
        project.setId(41L);
        project.setName("房屋漏水排查");
        project.setCode("WATER-041");
        project.setStatus(ProjectStatus.ACTIVE);
        return project;
    }

    private static User user(Long id, String username, String displayName) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setDisplayName(displayName);
        user.setEnabled(true);
        return user;
    }

    private static IssueRecord issue(Long id, IssueStatus status, LocalDate dueDate) {
        IssueRecord issue = new IssueRecord();
        issue.setId(id);
        issue.setIssueNo("ISS-20260817-" + id);
        issue.setProjectId(41L);
        issue.setTitle("测试问题 " + id);
        issue.setIssueType(IssueType.QUALITY);
        issue.setPriority(IssuePriority.HIGH);
        issue.setStatus(status);
        issue.setDueDate(dueDate);
        issue.setCreatedAt(LocalDateTime.of(2026, 8, 17, 10, 30));
        return issue;
    }
}