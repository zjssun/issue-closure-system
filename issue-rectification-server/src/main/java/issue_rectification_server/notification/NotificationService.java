package issue_rectification_server.notification;

import issue_rectification_server.notification.entity.NotificationRecord;
import issue_rectification_server.notification.entity.NotificationStatus;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;

@Service
public class NotificationService {
    private final NotificationRecordMapper records;
    public NotificationService(NotificationRecordMapper records) { this.records = records; }
    /** Shared synchronous delivery base for security-critical messages. Content and codes are never stored. */
    public void sendRegistrationCode(String eventKey, String recipientEmail, Runnable sender) { NotificationRecord record = new NotificationRecord(); record.setBusinessEventKey(eventKey); record.setEventType("REGISTRATION_EMAIL_CODE"); record.setRecipientEmail(recipientEmail); record.setTemplateCode("REGISTER_EMAIL_CODE"); record.setSendStatus(NotificationStatus.PENDING); record.setAttemptCount(1); records.insert(record); try { sender.run(); record.setSendStatus(NotificationStatus.SENT); record.setSentAt(LocalDateTime.now()); record.setNextRetryAt(null); record.setLastFailureSummary(null); records.updateById(record); } catch (RuntimeException exception) { record.setSendStatus(NotificationStatus.FAILED); record.setNextRetryAt(null); record.setLastFailureSummary("邮件发送失败"); records.updateById(record); throw exception; } }
}
