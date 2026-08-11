package issue_rectification_server.verification;

import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;

@Service
public class RegistrationRateLimiter {
    private final StringRedisTemplate redis; private final RegistrationProperties properties;
    public RegistrationRateLimiter(StringRedisTemplate redis, RegistrationProperties properties) { this.redis = redis; this.properties = properties; }
    public void checkEmailCodeRequest(String normalizedEmail, String sourceIp) { try { String emailHash = digest(normalizedEmail); if (!incrementWithinLimit("issue:register:rate:email:" + emailHash, properties.getMaxEmailRequestsPerWindow(), properties.getRateLimitWindow()) || !incrementWithinLimit("issue:register:rate:ip:" + digest(sourceIp), properties.getMaxIpRequestsPerWindow(), properties.getRateLimitWindow())) throw new BusinessException(ErrorCode.EMAIL_CODE_RATE_LIMITED, "操作过于频繁，请稍后重试", HttpStatus.TOO_MANY_REQUESTS); Boolean cooldown = redis.opsForValue().setIfAbsent("issue:register:cooldown:" + emailHash, "1", properties.getResendInterval()); if (!Boolean.TRUE.equals(cooldown)) throw new BusinessException(ErrorCode.EMAIL_CODE_RATE_LIMITED, "验证码已发送，请稍后再试", HttpStatus.TOO_MANY_REQUESTS); } catch (BusinessException exception) { throw exception; } catch (DataAccessException exception) { throw unavailable(); } }
    public void checkRegistrationRequest(String sourceIp) { try { if (!incrementWithinLimit("issue:register:submit:ip:" + digest(sourceIp), properties.getMaxRegistrationRequestsPerWindow(), properties.getRateLimitWindow())) throw new BusinessException(ErrorCode.REGISTRATION_RATE_LIMITED, "注册操作过于频繁，请稍后重试", HttpStatus.TOO_MANY_REQUESTS); } catch (BusinessException exception) { throw exception; } catch (DataAccessException exception) { throw unavailable(); } }
    public String emailHash(String normalizedEmail) { return digest(normalizedEmail); }
    private boolean incrementWithinLimit(String key, int max, Duration ttl) { Long count = redis.opsForValue().increment(key); if (count != null && count == 1) redis.expire(key, ttl); return count != null && count <= max; }
    private static String digest(String value) { try { byte[] bytes = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)); StringBuilder result = new StringBuilder(64); for (byte item : bytes) result.append(String.format("%02x", item)); return result.toString(); } catch (Exception exception) { throw new IllegalStateException("SHA-256 unavailable", exception); } }
    private static BusinessException unavailable() { return new BusinessException(ErrorCode.VERIFICATION_SERVICE_UNAVAILABLE, "验证码服务暂时不可用，请稍后重试", HttpStatus.SERVICE_UNAVAILABLE); }
}
