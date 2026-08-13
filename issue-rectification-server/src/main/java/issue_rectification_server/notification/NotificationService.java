package issue_rectification_server.notification;

import issue_rectification_server.notification.entity.NotificationRecord;
import issue_rectification_server.notification.entity.NotificationStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class NotificationService {
    private final NotificationRecordMapper records;

    public NotificationService(NotificationRecordMapper records) {
        this.records = records;
    }

    /** Shared synchronous delivery base for security-critical messages. Content and codes are never stored. */
    public void sendRegistrationCode(String eventKey, String recipientEmail, Runnable sender) {
        send(eventKey, "REGISTRATION_EMAIL_CODE", null, recipientEmail, "REGISTER_EMAIL_CODE", sender, true);
    }

    /** Records a business email delivery. Failure is traceable but must not roll back the completed business action. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendBusinessNotification(String eventKey, String eventType, Long recipientUserId,
                                         String recipientEmail, String templateCode, Runnable sender) {
        send(eventKey, eventType, recipientUserId, recipientEmail, templateCode, sender, false);
    }

    private void send(String eventKey, String eventType, Long recipientUserId, String recipientEmail,
                      String templateCode, Runnable sender, boolean rethrowFailure) {
        NotificationRecord record = new NotificationRecord();
        record.setBusinessEventKey(eventKey);
        record.setEventType(eventType);
        record.setRecipientUserId(recipientUserId);
        record.setRecipientEmail(recipientEmail);
        record.setTemplateCode(templateCode);
        record.setSendStatus(NotificationStatus.PENDING);
        record.setAttemptCount(1);
        records.insert(record);
        try {
            sender.run();
            record.setSendStatus(NotificationStatus.SENT);
            record.setSentAt(LocalDateTime.now());
            record.setNextRetryAt(null);
            record.setLastFailureSummary(null);
            records.updateById(record);
        } catch (RuntimeException exception) {
            record.setSendStatus(NotificationStatus.FAILED);
            record.setNextRetryAt(null);
            record.setLastFailureSummary("邮件发送失败");
            records.updateById(record);
            if (rethrowFailure) throw exception;
        }
    }
}
