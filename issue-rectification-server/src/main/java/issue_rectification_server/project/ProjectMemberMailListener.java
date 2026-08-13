package issue_rectification_server.project;

import issue_rectification_server.mail.MailSenderService;
import issue_rectification_server.notification.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.format.DateTimeFormatter;

@Component
public class ProjectMemberMailListener {
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Logger LOGGER = LoggerFactory.getLogger(ProjectMemberMailListener.class);

    private final NotificationService notifications;
    private final MailSenderService mailSender;

    public ProjectMemberMailListener(NotificationService notifications, MailSenderService mailSender) {
        this.notifications = notifications;
        this.mailSender = mailSender;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void send(ProjectMemberMailEvent event) {
        String eventType = event.type() == ProjectMemberMailEvent.Type.ADDED
            ? "PROJECT_MEMBER_ADDED" : "PROJECT_MEMBER_REMOVED";
        String templateCode = event.type() == ProjectMemberMailEvent.Type.ADDED
            ? "PROJECT_MEMBER_ADDED" : "PROJECT_MEMBER_REMOVED";
        String action = event.type() == ProjectMemberMailEvent.Type.ADDED ? "添加到" : "移出";
        String subject = event.type() == ProjectMemberMailEvent.Type.ADDED
            ? "问题整改系统 - 您已被添加到项目"
            : "问题整改系统 - 您已被移出项目";
        String eventKey = "project-member:" + event.type().name().toLowerCase() + ":"
            + event.projectId() + ":" + event.recipientUserId() + ":" + System.nanoTime();
        String content = "您好：\n\n"
            + "您已被“" + event.operatorName() + "”" + action + "项目“" + event.projectName() + "”。\n"
            + "操作时间：" + event.occurredAt().format(TIME_FORMATTER) + "\n\n"
            + "请打开问题整改系统微信小程序查看相关项目。\n\n"
            + "问题整改系统";

        try {
            notifications.sendBusinessNotification(eventKey, eventType, event.recipientUserId(),
                event.recipientEmail(), templateCode,
                () -> mailSender.sendBusinessNotification(event.recipientEmail(), subject, content));
        } catch (RuntimeException exception) {
            LOGGER.error("项目成员变更邮件处理失败，项目ID={}，目标用户ID={}，事件类型={}",
                event.projectId(), event.recipientUserId(), event.type(), exception);
        }
    }
}
