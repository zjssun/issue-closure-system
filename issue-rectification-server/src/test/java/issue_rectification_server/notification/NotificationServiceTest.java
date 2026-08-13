package issue_rectification_server.notification;

import issue_rectification_server.notification.entity.NotificationRecord;
import issue_rectification_server.notification.entity.NotificationStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {
    @Mock private NotificationRecordMapper records;

    @Test
    void successfulBusinessNotificationIsRecordedAsSent() {
        NotificationService service = serviceWithGeneratedId();

        service.sendBusinessNotification("event-1", "PROJECT_MEMBER_ADDED", 16L,
            "lisi@example.test", "PROJECT_MEMBER_ADDED", () -> { });

        ArgumentCaptor<NotificationRecord> inserted = ArgumentCaptor.forClass(NotificationRecord.class);
        verify(records).insert(inserted.capture());
        assertThat(inserted.getValue().getBusinessEventKey()).isEqualTo("event-1");
        assertThat(inserted.getValue().getRecipientUserId()).isEqualTo(16L);
        assertThat(inserted.getValue().getAttemptCount()).isEqualTo(1);

        ArgumentCaptor<NotificationRecord> updated = ArgumentCaptor.forClass(NotificationRecord.class);
        verify(records).updateById(updated.capture());
        assertThat(updated.getValue().getSendStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(updated.getValue().getSentAt()).isNotNull();
        assertThat(updated.getValue().getLastFailureSummary()).isNull();
    }

    @Test
    void businessMailFailureIsRecordedAndNotRethrown() {
        NotificationService service = serviceWithGeneratedId();

        assertThatCode(() -> service.sendBusinessNotification("event-2", "PROJECT_MEMBER_REMOVED", 16L,
            "lisi@example.test", "PROJECT_MEMBER_REMOVED", () -> {
                throw new IllegalStateException("smtp unavailable");
            })).doesNotThrowAnyException();

        ArgumentCaptor<NotificationRecord> updated = ArgumentCaptor.forClass(NotificationRecord.class);
        verify(records).updateById(updated.capture());
        assertThat(updated.getValue().getSendStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(updated.getValue().getSentAt()).isNull();
        assertThat(updated.getValue().getLastFailureSummary()).isEqualTo("邮件发送失败");
    }

    @Test
    void registrationMailFailureKeepsExistingRethrowBehavior() {
        NotificationService service = serviceWithGeneratedId();

        assertThatThrownBy(() -> service.sendRegistrationCode("event-3", "user@example.test", () -> {
            throw new IllegalStateException("smtp unavailable");
        })).isInstanceOf(IllegalStateException.class);

        ArgumentCaptor<NotificationRecord> updated = ArgumentCaptor.forClass(NotificationRecord.class);
        verify(records).updateById(updated.capture());
        assertThat(updated.getValue().getSendStatus()).isEqualTo(NotificationStatus.FAILED);
    }

    private NotificationService serviceWithGeneratedId() {
        doAnswer(invocation -> {
            NotificationRecord record = invocation.getArgument(0);
            record.setId(100L);
            return 1;
        }).when(records).insert(any(NotificationRecord.class));
        return new NotificationService(records);
    }
}
