package issue_rectification_server.auth;

import issue_rectification_server.auth.dto.*;
import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.security.SessionPrincipal;
import issue_rectification_server.security.SessionService;
import issue_rectification_server.user.UserService;
import issue_rectification_server.user.entity.User;
import issue_rectification_server.verification.EmailCodeService;
import issue_rectification_server.verification.RegistrationProperties;
import issue_rectification_server.verification.RegistrationRateLimiter;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final RegistrationProperties registration;
    private final RegistrationRateLimiter limiter;
    private final EmailCodeService codes;
    private final UserService users;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessions;

    public AuthService(RegistrationProperties registration, RegistrationRateLimiter limiter, EmailCodeService codes,
                       UserService users, PasswordEncoder passwordEncoder, SessionService sessions) {
        this.registration = registration;
        this.limiter = limiter;
        this.codes = codes;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.sessions = sessions;
    }

    public PublicConfigResponse publicConfig() {
        return new PublicConfigResponse(registration.isEnabled());
    }

    public void sendEmailCode(EmailCodeRequest request, String sourceIp) {
        requireRegistrationEnabled();
        String normalizedEmail = UserService.email(request.email());
        users.ensureAvailableForEmail(normalizedEmail);
        limiter.checkEmailCodeRequest(normalizedEmail, sourceIp);
        codes.issueAndSend(normalizedEmail);
    }

    @Transactional
    public void register(RegisterRequest request, String sourceIp) {
        requireRegistrationEnabled();
        String username = request.username().trim();
        String displayName = request.displayName().trim();
        String normalizedEmail = UserService.email(request.email());
        if (!request.password().equals(request.confirmPassword())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "两次输入的密码不一致", HttpStatus.BAD_REQUEST);
        }
        users.validatePassword(username, request.password());
        users.ensureAvailable(username, normalizedEmail);
        limiter.checkRegistrationRequest(sourceIp);
        codes.consume(normalizedEmail, request.emailCode());
        users.createRegisteredUser(username, displayName, normalizedEmail, request.password());
    }

    public LoginResponse login(LoginRequest request) {
        User user = users.findByIdentifier(request.identifier());
        if (user == null
            || !Boolean.TRUE.equals(user.getEnabled())
            || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "账号、邮箱或密码不正确", HttpStatus.UNAUTHORIZED);
        }
        return new LoginResponse(sessions.create(user), CurrentUserResponse.from(user));
    }

    public void logout(SessionPrincipal principal) {
        sessions.revoke(principal.sessionId());
    }

    public CurrentUserResponse currentUser(SessionPrincipal principal) {
        User user = users.findRequired(principal.userId());
        if (!Boolean.TRUE.equals(user.getEnabled())) {
            throw new BusinessException(ErrorCode.USER_DISABLED, "账号已被禁用", HttpStatus.FORBIDDEN);
        }
        return CurrentUserResponse.from(user);
    }

    private void requireRegistrationEnabled() {
        if (!registration.isEnabled()) {
            throw new BusinessException(ErrorCode.REGISTRATION_DISABLED, "当前未开放用户注册", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }
}
