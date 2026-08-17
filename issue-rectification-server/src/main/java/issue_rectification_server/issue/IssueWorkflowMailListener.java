package issue_rectification_server.issue;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import issue_rectification_server.mail.MailSenderService;
import issue_rectification_server.notification.NotificationService;
import issue_rectification_server.project.ProjectMemberMapper;
import issue_rectification_server.project.entity.ProjectMember;
import issue_rectification_server.project.entity.ProjectRole;
import issue_rectification_server.user.UserMapper;
import issue_rectification_server.user.entity.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Set;

@Component
public class IssueWorkflowMailListener {
    private static final Logger LOG = LoggerFactory.getLogger(IssueWorkflowMailListener.class);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ProjectMemberMapper members;
    private final UserMapper users;
    private final NotificationService notifications;
    private final MailSenderService mail;

    public IssueWorkflowMailListener(ProjectMemberMapper members, UserMapper users,
                                     NotificationService notifications, MailSenderService mail) {
        this.members = members;
        this.users = users;
        this.notifications = notifications;
        this.mail = mail;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void send(IssueWorkflowMailEvent event) {
        if (event.type() == IssueWorkflowMailEvent.Type.ASSIGNED) sendAssigned(event);
        else sendSubmitted(event);
    }

    private void sendAssigned(IssueWorkflowMailEvent event) {
        User user = users.selectById(event.assigneeId());
        if (!canReceive(user)) return;
        String content = "您好：\n\n您收到一个新的整改任务。\n项目：" + event.projectName()
            + "\n问题编号：" + event.issueNo() + "\n标题：" + event.title()
            + "\n整改开始日期：" + (event.rectificationStartDate() == null ? "未设置" : event.rectificationStartDate())
            + "\n整改结束日期：" + (event.dueDate() == null ? "未设置" : event.dueDate())
            + "\n分配人：" + event.operatorName() + "\n\n请打开问题整改系统微信小程序查看详情。\n\n问题整改系统";
        try {
            notifications.sendBusinessNotification("issue-action:" + event.actionRecordId() + ":assigned",
                "ISSUE_ASSIGNED", user.getId(), user.getEmail(), "ISSUE_ASSIGNED",
                () -> mail.sendBusinessNotification(user.getEmail(), "问题整改系统 - 新整改任务", content));
        } catch (RuntimeException exception) {
            LOG.error("整改分配邮件处理失败，动作记录ID={}，责任人ID={}", event.actionRecordId(), user.getId(), exception);
        }
    }

    private void sendSubmitted(IssueWorkflowMailEvent event) {
        Set<Long> sentUsers = new HashSet<>();
        Set<String> sentEmails = new HashSet<>();
        for (ProjectMember member : members.selectList(new LambdaQueryWrapper<ProjectMember>()
            .eq(ProjectMember::getProjectId, event.projectId()).eq(ProjectMember::getProjectRole, ProjectRole.MANAGER))) {
            if (!sentUsers.add(member.getUserId())) continue;
            User user = users.selectById(member.getUserId());
            if (!canReceive(user) || !sentEmails.add(user.getEmail().trim().toLowerCase())) continue;
            String content = "您好：\n\n项目“" + event.projectName() + "”有整改任务已提交，等待验收。\n问题编号："
                + event.issueNo() + "\n标题：" + event.title() + "\n提交人：" + event.operatorName()
                + "\n提交时间：" + event.occurredAt().format(TIME)
                + "\n\n请打开问题整改系统微信小程序查看详情。\n\n问题整改系统";
            try {
                notifications.sendBusinessNotification("issue-action:" + event.actionRecordId() + ":submitted",
                    "ISSUE_SUBMITTED", user.getId(), user.getEmail(), "ISSUE_SUBMITTED",
                    () -> mail.sendBusinessNotification(user.getEmail(), "问题整改系统 - 整改待验收", content));
            } catch (RuntimeException exception) {
                LOG.error("整改提交邮件处理失败，动作记录ID={}，负责人ID={}", event.actionRecordId(), user.getId(), exception);
            }
        }
    }

    private static boolean canReceive(User user) {
        return user != null && Boolean.TRUE.equals(user.getEnabled()) && user.getEmailVerifiedAt() != null
            && user.getEmail() != null && !user.getEmail().isBlank();
    }
}