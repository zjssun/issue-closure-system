package issue_rectification_server.issue;

import issue_rectification_server.mail.MailSenderService;
import issue_rectification_server.notification.NotificationService;
import issue_rectification_server.project.ProjectMemberMapper;
import issue_rectification_server.project.entity.ProjectMember;
import issue_rectification_server.project.entity.ProjectRole;
import issue_rectification_server.user.UserMapper;
import issue_rectification_server.user.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IssueWorkflowMailListenerTest {
    @Mock private ProjectMemberMapper members;
    @Mock private UserMapper users;
    @Mock private NotificationService notifications;
    @Mock private MailSenderService mail;

    @Test
    void assignmentNotifiesOnlyTheNewAssigneeWithStableActionKey() {
        User assignee = verifiedUser(16L, "rectifier@example.test");
        when(users.selectById(16L)).thenReturn(assignee);
        IssueWorkflowMailListener listener = listener();

        listener.send(event(IssueWorkflowMailEvent.Type.ASSIGNED, 16L));

        ArgumentCaptor<Runnable> sender = ArgumentCaptor.forClass(Runnable.class);
        verify(notifications).sendBusinessNotification(eq("issue-action:501:assigned"), eq("ISSUE_ASSIGNED"),
            eq(16L), eq("rectifier@example.test"), eq("ISSUE_ASSIGNED"), sender.capture());
        sender.getValue().run();
        ArgumentCaptor<String> content = ArgumentCaptor.forClass(String.class);
        verify(mail).sendBusinessNotification(eq("rectifier@example.test"), eq("问题整改系统 - 新整改任务"), content.capture());
        assertThat(content.getValue())
            .contains("项目：房屋漏水排查")
            .contains("问题编号：ISS-20260817-0001")
            .contains("整改开始日期：2026-08-18")
            .contains("整改结束日期：2026-08-24")
            .contains("分配人：项目负责人");
        verify(members, never()).selectList(any());
    }

    @Test
    void submissionNotifiesEnabledVerifiedManagersAndDeduplicatesUserAndEmail() {
        when(members.selectList(any())).thenReturn(List.of(
            managerMember(7L), managerMember(7L), managerMember(8L), managerMember(9L), managerMember(10L)));
        when(users.selectById(7L)).thenReturn(verifiedUser(7L, "manager@example.test"));
        when(users.selectById(8L)).thenReturn(verifiedUser(8L, "MANAGER@example.test"));
        when(users.selectById(9L)).thenReturn(verifiedUser(9L, "second@example.test"));
        when(users.selectById(10L)).thenReturn(unverifiedUser(10L, "disabled@example.test"));
        IssueWorkflowMailListener listener = listener();

        listener.send(event(IssueWorkflowMailEvent.Type.SUBMITTED, 16L));

        ArgumentCaptor<Long> recipients = ArgumentCaptor.forClass(Long.class);
        ArgumentCaptor<String> emails = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Runnable> senders = ArgumentCaptor.forClass(Runnable.class);
        verify(notifications, times(2)).sendBusinessNotification(eq("issue-action:501:submitted"),
            eq("ISSUE_SUBMITTED"), recipients.capture(), emails.capture(), eq("ISSUE_SUBMITTED"), senders.capture());
        assertThat(recipients.getAllValues()).containsExactly(7L, 9L);
        assertThat(emails.getAllValues()).containsExactly("manager@example.test", "second@example.test");
        senders.getAllValues().forEach(Runnable::run);
        ArgumentCaptor<String> content = ArgumentCaptor.forClass(String.class);
        verify(mail, times(2)).sendBusinessNotification(anyString(), eq("问题整改系统 - 整改待验收"), content.capture());
        assertThat(content.getAllValues()).allSatisfy(value -> assertThat(value)
            .contains("有整改任务已提交，等待验收")
            .contains("提交人：整改成员")
            .contains("提交时间：2026-08-17 11:30:00"));
    }

    @Test
    void rejectionNotifiesOnlyCurrentAssignee() {
        when(users.selectById(16L)).thenReturn(verifiedUser(16L, "rectifier@example.test"));

        listener().send(acceptanceEvent(IssueWorkflowMailEvent.Type.REJECTED, 9L, 16L));

        verify(notifications).sendBusinessNotification(eq("issue-action:501:rejected"), eq("ISSUE_REJECTED"),
            eq(16L), eq("rectifier@example.test"), eq("ISSUE_REJECTED"), any(Runnable.class));
        verify(members, never()).selectList(any());
        verify(users, never()).selectById(9L);
    }

    @Test
    void approvalDeduplicatesCreatorAndAssigneeByNormalizedEmail() {
        when(users.selectById(9L)).thenReturn(verifiedUser(9L, "owner@example.test"));
        when(users.selectById(16L)).thenReturn(verifiedUser(16L, "OWNER@example.test"));

        listener().send(acceptanceEvent(IssueWorkflowMailEvent.Type.APPROVED, 9L, 16L));

        verify(notifications).sendBusinessNotification(eq("issue-action:501:approved"), eq("ISSUE_APPROVED"),
            eq(9L), eq("owner@example.test"), eq("ISSUE_APPROVED"), any(Runnable.class));
        verify(notifications, times(1)).sendBusinessNotification(anyString(), eq("ISSUE_APPROVED"), any(), anyString(),
            eq("ISSUE_APPROVED"), any(Runnable.class));
    }

    @Test
    void approvalContinuesWhenOneRecipientNotificationFailsAndAllowsNullCreator() {
        when(users.selectById(9L)).thenReturn(verifiedUser(9L, "creator@example.test"));
        when(users.selectById(16L)).thenReturn(verifiedUser(16L, "rectifier@example.test"));
        doThrow(new IllegalStateException("first recipient failed")).doNothing().when(notifications)
            .sendBusinessNotification(anyString(), eq("ISSUE_APPROVED"), any(), anyString(),
                eq("ISSUE_APPROVED"), any(Runnable.class));

        assertThatCode(() -> listener().send(acceptanceEvent(IssueWorkflowMailEvent.Type.APPROVED, 9L, 16L)))
            .doesNotThrowAnyException();
        verify(notifications, times(2)).sendBusinessNotification(anyString(), eq("ISSUE_APPROVED"), any(), anyString(),
            eq("ISSUE_APPROVED"), any(Runnable.class));

        assertThatCode(() -> listener().send(acceptanceEvent(IssueWorkflowMailEvent.Type.APPROVED, null, 16L)))
            .doesNotThrowAnyException();
    }
    @Test
    void notificationFailureDoesNotEscapeAfterCommitListener() {
        when(users.selectById(16L)).thenReturn(verifiedUser(16L, "rectifier@example.test"));
        doThrow(new IllegalStateException("notification database unavailable"))
            .when(notifications).sendBusinessNotification(anyString(), eq("ISSUE_ASSIGNED"), eq(16L),
                eq("rectifier@example.test"), eq("ISSUE_ASSIGNED"), any(Runnable.class));

        assertThatCode(() -> listener().send(event(IssueWorkflowMailEvent.Type.ASSIGNED, 16L)))
            .doesNotThrowAnyException();
    }

    private IssueWorkflowMailListener listener() {
        return new IssueWorkflowMailListener(members, users, notifications, mail);
    }

    private static IssueWorkflowMailEvent event(IssueWorkflowMailEvent.Type type, Long assigneeId) {
        return new IssueWorkflowMailEvent(type, 501L, 88L, 41L, "房屋漏水排查",
            "ISS-20260817-0001", "地下室墙面渗水", assigneeId, LocalDate.of(2026, 8, 18),
            LocalDate.of(2026, 8, 24),
            type == IssueWorkflowMailEvent.Type.ASSIGNED ? "项目负责人" : "整改成员",
            LocalDateTime.of(2026, 8, 17, 11, 30));
    }

    private static IssueWorkflowMailEvent acceptanceEvent(IssueWorkflowMailEvent.Type type, Long creatorId,
                                                           Long assigneeId) {
        return new IssueWorkflowMailEvent(type, 501L, 88L, 41L, "房屋漏水排查",
            "ISS-20260817-0001", "地下室墙面渗水", creatorId, assigneeId,
            LocalDate.of(2026, 8, 18), LocalDate.of(2026, 8, 24), "项目负责人",
            LocalDateTime.of(2026, 8, 17, 11, 30));
    }
    private static ProjectMember managerMember(Long userId) {
        ProjectMember member = new ProjectMember();
        member.setProjectId(41L);
        member.setUserId(userId);
        member.setProjectRole(ProjectRole.MANAGER);
        return member;
    }

    private static User verifiedUser(Long id, String email) {
        User user = new User();
        user.setId(id);
        user.setUsername("user" + id);
        user.setDisplayName("用户" + id);
        user.setEmail(email);
        user.setEmailVerifiedAt(LocalDateTime.of(2026, 8, 1, 9, 0));
        user.setEnabled(true);
        return user;
    }

    private static User unverifiedUser(Long id, String email) {
        User user = verifiedUser(id, email);
        user.setEmailVerifiedAt(null);
        return user;
    }
}
