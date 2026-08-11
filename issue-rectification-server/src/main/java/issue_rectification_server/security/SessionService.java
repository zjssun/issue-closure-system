package issue_rectification_server.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import issue_rectification_server.security.entity.AuthSession;
import issue_rectification_server.user.UserService;
import issue_rectification_server.user.entity.User;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

@Service
public class SessionService {
    private final AuthSessionMapper sessions;
    private final UserService users;
    private final SessionProperties properties;

    public SessionService(AuthSessionMapper sessions, UserService users, SessionProperties properties) {
        this.sessions = sessions;
        this.users = users;
        this.properties = properties;
    }

    public String create(User user) {
        String id = UUID.randomUUID().toString();
        AuthSession session = new AuthSession();
        session.setId(id);
        session.setUserId(user.getId());
        session.setExpiresAt(LocalDateTime.now().plus(properties.getTtl()));
        sessions.insert(session);
        return id + "." + signature(id);
    }

    public Optional<SessionPrincipal> resolve(String token) {
        String sessionId = verifiedSessionId(token);
        if (sessionId == null) {
            return Optional.empty();
        }
        AuthSession session = sessions.selectOne(new LambdaQueryWrapper<AuthSession>()
            .eq(AuthSession::getId, sessionId)
            .isNull(AuthSession::getRevokedAt)
            .gt(AuthSession::getExpiresAt, LocalDateTime.now()));
        if (session == null) {
            return Optional.empty();
        }
        User user = users.findRequired(session.getUserId());
        if (!Boolean.TRUE.equals(user.getEnabled())) {
            return Optional.empty();
        }
        return Optional.of(new SessionPrincipal(user.getId(), user.getUsername(), user.getDisplayName(), sessionId));
    }

    public void revoke(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            return;
        }
        AuthSession session = sessions.selectById(sessionId);
        if (session != null && session.getRevokedAt() == null) {
            session.setRevokedAt(LocalDateTime.now());
            sessions.updateById(session);
        }
    }

    private String verifiedSessionId(String token) {
        if (!StringUtils.hasText(token)) {
            return null;
        }
        String[] segments = token.split("\\.", -1);
        if (segments.length != 2 || segments[0].length() != 36) {
            return null;
        }
        try {
            UUID.fromString(segments[0]);
            return MessageDigest.isEqual(
                signature(segments[0]).getBytes(StandardCharsets.US_ASCII),
                segments[1].getBytes(StandardCharsets.US_ASCII)) ? segments[0] : null;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private String signature(String sessionId) {
        String secret = properties.getHmacSecret();
        if (!StringUtils.hasText(secret)) {
            throw new IllegalStateException("Session HMAC secret is not configured");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(sessionId.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to sign session", exception);
        }
    }
}
