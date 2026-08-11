package issue_rectification_server.verification;

import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.mail.MailSenderService;
import issue_rectification_server.notification.NotificationService;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;

@Service
public class EmailCodeService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DefaultRedisScript<Long> CONSUME_SCRIPT = new DefaultRedisScript<>("""
        local stored = redis.call('GET', KEYS[1])
        if not stored then return 0 end
        if stored ~= ARGV[1] then
          local attempts = redis.call('INCR', KEYS[2])
          local ttl = redis.call('PTTL', KEYS[1])
          if ttl > 0 then redis.call('PEXPIRE', KEYS[2], ttl) end
          if attempts >= tonumber(ARGV[2]) then redis.call('DEL', KEYS[1]) end
          return 2
        end
        redis.call('DEL', KEYS[1])
        redis.call('DEL', KEYS[2])
        return 1
        """, Long.class);
    private final StringRedisTemplate redis; private final RegistrationProperties properties; private final RegistrationRateLimiter limiter; private final MailSenderService mailSender; private final NotificationService notifications;
    public EmailCodeService(StringRedisTemplate redis, RegistrationProperties properties, RegistrationRateLimiter limiter, MailSenderService mailSender, NotificationService notifications) { this.redis = redis; this.properties = properties; this.limiter = limiter; this.mailSender = mailSender; this.notifications = notifications; }
    public void issueAndSend(String normalizedEmail) { String emailHash = limiter.emailHash(normalizedEmail); String code = generateCode(); String key = codeKey(emailHash); try { redis.opsForValue().set(key, hmac(normalizedEmail, code), properties.getEmailCodeTtl()); } catch (DataAccessException exception) { throw unavailable(); } try { notifications.sendRegistrationCode("register-code:" + emailHash + ":" + System.nanoTime(), normalizedEmail, () -> mailSender.sendRegistrationCode(normalizedEmail, code, properties.getEmailCodeTtl())); } catch (BusinessException exception) { deleteCode(key); throw exception; } catch (RuntimeException exception) { deleteCode(key); throw new BusinessException(ErrorCode.EMAIL_SEND_FAILED, "验证码邮件发送失败，请稍后重试", HttpStatus.BAD_GATEWAY); } }
    public void consume(String normalizedEmail, String code) { String emailHash = limiter.emailHash(normalizedEmail); try { Long result = redis.execute(CONSUME_SCRIPT, List.of(codeKey(emailHash), attemptKey(emailHash)), hmac(normalizedEmail, code), String.valueOf(properties.getMaxVerifyAttempts())); if (result == null || result == 0) throw new BusinessException(ErrorCode.EMAIL_CODE_EXPIRED, "验证码已过期或不存在", HttpStatus.GONE); if (result == 2) throw new BusinessException(ErrorCode.EMAIL_CODE_INVALID, "验证码不正确", HttpStatus.BAD_REQUEST); } catch (BusinessException exception) { throw exception; } catch (DataAccessException exception) { throw unavailable(); } }
    private void deleteCode(String key) { try { redis.delete(key); } catch (DataAccessException ignored) { } }
    private String generateCode() { int upperBound = (int) Math.pow(10, properties.getEmailCodeLength()); return String.format("%0" + properties.getEmailCodeLength() + "d", RANDOM.nextInt(upperBound)); }
    private String hmac(String email, String code) { String secret = properties.getCodeHmacSecret(); if (!StringUtils.hasText(secret)) throw new IllegalStateException("Email code HMAC secret is not configured"); try { Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256")); byte[] bytes = mac.doFinal((email + ":" + code).getBytes(StandardCharsets.UTF_8)); StringBuilder value = new StringBuilder(64); for (byte item : bytes) value.append(String.format("%02x", item)); return value.toString(); } catch (Exception exception) { throw new IllegalStateException("Unable to protect email code", exception); } }
    private static String codeKey(String emailHash) { return "issue:register:code:" + emailHash; } private static String attemptKey(String emailHash) { return "issue:register:attempt:" + emailHash; } private static BusinessException unavailable() { return new BusinessException(ErrorCode.VERIFICATION_SERVICE_UNAVAILABLE, "验证码服务暂时不可用，请稍后重试", HttpStatus.SERVICE_UNAVAILABLE); }
}
