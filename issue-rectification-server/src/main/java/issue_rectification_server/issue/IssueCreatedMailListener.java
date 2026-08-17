package issue_rectification_server.issue;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import issue_rectification_server.mail.MailSenderService;
import issue_rectification_server.notification.NotificationService;
import issue_rectification_server.project.*;
import issue_rectification_server.project.entity.*;
import issue_rectification_server.user.*;
import issue_rectification_server.user.entity.User;
import org.slf4j.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
@Component
public class IssueCreatedMailListener {
 private static final Logger LOG=LoggerFactory.getLogger(IssueCreatedMailListener.class); private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
 private final ProjectMemberMapper members; private final UserMapper users; private final NotificationService notifications; private final MailSenderService mail;
 public IssueCreatedMailListener(ProjectMemberMapper members,UserMapper users,NotificationService notifications,MailSenderService mail){this.members=members;this.users=users;this.notifications=notifications;this.mail=mail;}
 @TransactionalEventListener(phase=TransactionPhase.AFTER_COMMIT)
 public void send(IssueCreatedMailEvent event){
  Set<Long> sent=new HashSet<>();
  for(ProjectMember member:members.selectList(new LambdaQueryWrapper<ProjectMember>().eq(ProjectMember::getProjectId,event.projectId()).eq(ProjectMember::getProjectRole,ProjectRole.MANAGER))){
   if(!sent.add(member.getUserId())) continue; User user=users.selectById(member.getUserId()); if(!canReceive(user)) continue;
   String content="您好：\n\n项目“"+event.projectName()+"”登记了新问题。\n问题编号："+event.issueNo()+"\n标题："+event.title()+"\n状态："+event.statusLabel()+"\n登记人："+event.creatorName()+"\n登记时间："+event.occurredAt().format(TIME)+"\n\n请打开问题整改系统微信小程序查看详情。\n\n问题整改系统";
   try { notifications.sendBusinessNotification("issue-created:"+event.issueId(),"ISSUE_CREATED",user.getId(),user.getEmail(),"ISSUE_CREATED",()->mail.sendBusinessNotification(user.getEmail(),"问题整改系统 - 新问题登记通知",content)); }
   catch(RuntimeException ex){ LOG.error("新问题邮件处理失败，问题ID={}，负责人ID={}",event.issueId(),user.getId(),ex); }
  }
 }
 private static boolean canReceive(User u){return u!=null&&Boolean.TRUE.equals(u.getEnabled())&&u.getEmailVerifiedAt()!=null&&u.getEmail()!=null&&!u.getEmail().isBlank();}
}
