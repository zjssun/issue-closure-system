package issue_rectification_server.auth;

import issue_rectification_server.auth.dto.CurrentUserResponse;
import issue_rectification_server.auth.dto.LoginRequest;
import issue_rectification_server.auth.dto.RegisterRequest;
import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.security.SessionService;
import issue_rectification_server.user.UserService;
import issue_rectification_server.user.entity.User;
import issue_rectification_server.verification.EmailCodeService;
import issue_rectification_server.verification.RegistrationProperties;
import issue_rectification_server.verification.RegistrationRateLimiter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private RegistrationRateLimiter limiter;
    @Mock private EmailCodeService codes;
    @Mock private UserService users;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private SessionService sessions;

    private final RegistrationProperties registration = new RegistrationProperties();

    @Test
    void loginAcceptsAnEmailIdentifierAndReturnsOnlyAccountFields() {
        AuthService auth = new AuthService(registration, limiter, codes, users, passwordEncoder, sessions);
        User user = user(true);
        when(users.findByIdentifier("manager@example.test")).thenReturn(user);
        when(passwordEncoder.matches("Manager@2026", user.getPasswordHash())).thenReturn(true);
        when(sessions.create(user)).thenReturn("opaque-signed-token");

        var response = auth.login(new LoginRequest("manager@example.test", "Manager@2026"));

        assertThat(response.accessToken()).isEqualTo("opaque-signed-token");
        assertThat(response.user().email()).isEqualTo("manager@example.test");
        assertThat(response.user().enabled()).isTrue();
        assertThat(Arrays.stream(CurrentUserResponse.class.getRecordComponents()).map(component -> component.getName()).toList())
            .containsExactly("id", "username", "email", "displayName", "enabled");
    }

    @Test
    void loginDoesNotRevealWhetherTheAccountExistsOrIsDisabled() {
        AuthService auth = new AuthService(registration, limiter, codes, users, passwordEncoder, sessions);
        User disabledUser = user(false);
        when(users.findByIdentifier("manager")).thenReturn(disabledUser);

        assertThatThrownBy(() -> auth.login(new LoginRequest("manager", "Manager@2026")))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.UNAUTHORIZED);

        verify(passwordEncoder, never()).matches(any(), any());
        verify(sessions, never()).create(any());
    }

    @Test
    void registrationWithMismatchedPasswordsDoesNotConsumeTheEmailCode() {
        AuthService auth = new AuthService(registration, limiter, codes, users, passwordEncoder, sessions);
        RegisterRequest request = new RegisterRequest(
            "zhangsan", "张三", "zhangsan@example.test", "123456", "Password@2026", "Different@2026");

        assertThatThrownBy(() -> auth.register(request, "127.0.0.1"))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.VALIDATION_ERROR);

        verify(codes, never()).consume(any(), any());
        verify(users, never()).createRegisteredUser(any(), any(), any(), any());
    }

    private static User user(boolean enabled) {
        User user = new User();
        user.setId(1L);
        user.setUsername("manager");
        user.setEmail("manager@example.test");
        user.setDisplayName("本地演示账号");
        user.setPasswordHash("bcrypt-hash");
        user.setEnabled(enabled);
        return user;
    }
}
