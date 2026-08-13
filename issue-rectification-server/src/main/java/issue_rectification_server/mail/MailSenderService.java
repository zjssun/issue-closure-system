package issue_rectification_server.mail;

import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import java.time.Duration;

@Service
public class MailSenderService {
    private final JavaMailSender sender; private final String fromAddress;
    public MailSenderService(JavaMailSender sender, @org.springframework.beans.factory.annotation.Value("${spring.mail.username:}") String fromAddress) { this.sender = sender; this.fromAddress = fromAddress; }
    public void sendRegistrationCode(String recipient, String code, Duration ttl) { SimpleMailMessage message = new SimpleMailMessage(); if (StringUtils.hasText(fromAddress)) message.setFrom(fromAddress); message.setTo(recipient); message.setSubject("问题整改系统 - 注册验证码"); message.setText("您正在注册问题整改系统。验证码为：" + code + "，" + ttl.toMinutes() + " 分钟内有效。若非本人操作，请忽略此邮件。"); try { sender.send(message); } catch (MailException exception) { throw new BusinessException(ErrorCode.EMAIL_SEND_FAILED, "验证码邮件发送失败，请稍后重试", HttpStatus.BAD_GATEWAY); } }
    public void sendBusinessNotification(String recipient, String subject, String content) { SimpleMailMessage message = new SimpleMailMessage(); if (StringUtils.hasText(fromAddress)) message.setFrom(fromAddress); message.setTo(recipient); message.setSubject(subject); message.setText(content); sender.send(message); }
}
