package issue_rectification_server.project;

import issue_rectification_server.mail.MailSenderService;
import issue_rectification_server.notification.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ProjectMemberMailListenerTest {
    @Mock private NotificationService notifications;
    @Mock private MailSenderService mailSender;

    @Test
    void addedEventSendsEmailWithOperatorAndProjectName() {
        ProjectMemberMailListener listener = new ProjectMemberMailListener(notifications, mailSender);
        ProjectMemberMailEvent event = event(ProjectMemberMailEvent.Type.ADDED);

        listener.send(event);

        ArgumentCaptor<String> eventKey = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Runnable> sender = ArgumentCaptor.forClass(Runnable.class);
        verify(notifications).sendBusinessNotification(eventKey.capture(), eq("PROJECT_MEMBER_ADDED"), eq(16L),
            eq("lisi@example.test"), eq("PROJECT_MEMBER_ADDED"), sender.capture());
        assertThat(eventKey.getValue()).startsWith("project-member:added:41:16:");

        sender.getValue().run();
        ArgumentCaptor<String> content = ArgumentCaptor.forClass(String.class);
        verify(mailSender).sendBusinessNotification(eq("lisi@example.test"),
            eq("问题整改系统 - 您已被添加到项目"), content.capture());
        assertThat(content.getValue())
            .contains("您已被“项目负责人”添加到项目“房屋漏水排查”")
            .contains("操作时间：2026-08-13 10:30:00")
            .contains("微信小程序");
    }

    @Test
    void removedEventSendsRemovalEmail() {
        ProjectMemberMailListener listener = new ProjectMemberMailListener(notifications, mailSender);
        ProjectMemberMailEvent event = event(ProjectMemberMailEvent.Type.REMOVED);

        listener.send(event);

        ArgumentCaptor<Runnable> sender = ArgumentCaptor.forClass(Runnable.class);
        verify(notifications).sendBusinessNotification(org.mockito.ArgumentMatchers.anyString(),
            eq("PROJECT_MEMBER_REMOVED"), eq(16L), eq("lisi@example.test"),
            eq("PROJECT_MEMBER_REMOVED"), sender.capture());

        sender.getValue().run();
        ArgumentCaptor<String> content = ArgumentCaptor.forClass(String.class);
        verify(mailSender).sendBusinessNotification(eq("lisi@example.test"),
            eq("问题整改系统 - 您已被移出项目"), content.capture());
        assertThat(content.getValue()).contains("您已被“项目负责人”移出项目“房屋漏水排查”");
    }

    @Test
    void notificationInfrastructureFailureDoesNotEscapeAfterCommitListener() {
        ProjectMemberMailListener listener = new ProjectMemberMailListener(notifications, mailSender);
        ProjectMemberMailEvent event = event(ProjectMemberMailEvent.Type.ADDED);
        doThrow(new IllegalStateException("notification database unavailable"))
            .when(notifications).sendBusinessNotification(org.mockito.ArgumentMatchers.anyString(),
                eq("PROJECT_MEMBER_ADDED"), eq(16L), eq("lisi@example.test"),
                eq("PROJECT_MEMBER_ADDED"), org.mockito.ArgumentMatchers.any(Runnable.class));

        assertThatCode(() -> listener.send(event)).doesNotThrowAnyException();
    }
    private static ProjectMemberMailEvent event(ProjectMemberMailEvent.Type type) {
        return new ProjectMemberMailEvent(type, 41L, "房屋漏水排查", 7L, "项目负责人",
            16L, "lisi@example.test", LocalDateTime.of(2026, 8, 13, 10, 30));
    }
}
