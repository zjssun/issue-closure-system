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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IssueCreatedMailListenerTest {
    @Mock private ProjectMemberMapper members;
    @Mock private UserMapper users;
    @Mock private NotificationService notifications;
    @Mock private MailSenderService mail;

    @Test
    void eachEligibleManagerReceivesAtMostOneNotificationWithStableEventKey() {
        when(members.selectList(any())).thenReturn(List.of(manager(16L), manager(16L), manager(17L)));
        when(users.selectById(16L)).thenReturn(verifiedUser(16L, "manager1@example.test"));
        when(users.selectById(17L)).thenReturn(verifiedUser(17L, "manager2@example.test"));

        new IssueCreatedMailListener(members, users, notifications, mail).send(event());

        verify(notifications, times(1)).sendBusinessNotification(eq("issue-created:88"), eq("ISSUE_CREATED"),
            eq(16L), eq("manager1@example.test"), eq("ISSUE_CREATED"), any(Runnable.class));
        verify(notifications, times(1)).sendBusinessNotification(eq("issue-created:88"), eq("ISSUE_CREATED"),
            eq(17L), eq("manager2@example.test"), eq("ISSUE_CREATED"), any(Runnable.class));
    }

    @Test
    void notificationFailureDoesNotEscapeTheAfterCommitListener() {
        when(members.selectList(any())).thenReturn(List.of(manager(16L)));
        when(users.selectById(16L)).thenReturn(verifiedUser(16L, "manager1@example.test"));
        doThrow(new IllegalStateException("notification database unavailable"))
            .when(notifications).sendBusinessNotification(any(), any(), any(), any(), any(), any(Runnable.class));

        assertThatCode(() -> new IssueCreatedMailListener(members, users, notifications, mail).send(event()))
            .doesNotThrowAnyException();
    }

    private static IssueCreatedMailEvent event() {
        return new IssueCreatedMailEvent(88L, 41L, "房屋漏水排查", "ISS-20260817-0001", "地下室墙面渗水",
            "待分配", "登记人", LocalDateTime.of(2026, 8, 17, 10, 30));
    }

    private static ProjectMember manager(Long userId) {
        ProjectMember member = new ProjectMember();
        member.setProjectId(41L);
        member.setUserId(userId);
        member.setProjectRole(ProjectRole.MANAGER);
        return member;
    }

    private static User verifiedUser(Long id, String email) {
        User user = new User();
        user.setId(id);
        user.setUsername("manager" + id);
        user.setDisplayName("负责人" + id);
        user.setEmail(email);
        user.setEmailVerifiedAt(LocalDateTime.of(2026, 8, 1, 9, 0));
        user.setEnabled(true);
        return user;
    }
}