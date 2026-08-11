package issue_rectification_server.user;

import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.security.AuthSessionMapper;
import issue_rectification_server.user.dto.ChangeMyPasswordRequest;
import issue_rectification_server.user.dto.UpdateMyProfileRequest;
import issue_rectification_server.user.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.lang.reflect.Field;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock private UserMapper users;
    @Mock private AuthSessionMapper sessions;
    @Mock private PasswordEncoder passwordEncoder;

    @Test
    void registeredUserHasNoGlobalRoleField() {
        UserService service = new UserService(users, sessions, passwordEncoder);
        when(users.selectCount(any())).thenReturn(0L);
        when(passwordEncoder.encode("Password@2026")).thenReturn("bcrypt-hash");

        service.createRegisteredUser("zhangsan", "张三", "zhangsan@example.test", "Password@2026");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(users).insert(captor.capture());
        assertThat(captor.getValue().getUsername()).isEqualTo("zhangsan");
        assertThat(captor.getValue().getEnabled()).isTrue();
        assertThat(Arrays.stream(User.class.getDeclaredFields()).map(Field::getName).toList()).doesNotContain("role");
    }

    @Test
    void updateMyProfileUsesOnlyTheAuthenticatedUserId() {
        UserService service = new UserService(users, sessions, passwordEncoder);
        User user = user();
        when(users.selectById(7L)).thenReturn(user);

        User updated = service.updateMyProfile(7L, new UpdateMyProfileRequest("新姓名"));

        assertThat(updated.getId()).isEqualTo(7L);
        assertThat(updated.getDisplayName()).isEqualTo("新姓名");
        verify(users).updateById(user);
        verify(users, never()).selectById(99L);
    }

    @Test
    void changePasswordRejectsAnIncorrectCurrentPassword() {
        UserService service = new UserService(users, sessions, passwordEncoder);
        User user = user();
        when(users.selectById(7L)).thenReturn(user);
        when(passwordEncoder.matches("wrong-password", user.getPasswordHash())).thenReturn(false);

        assertThatThrownBy(() -> service.changeMyPassword(7L, "current-session",
            new ChangeMyPasswordRequest("wrong-password", "NewPassword@2026", "NewPassword@2026")))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.CURRENT_PASSWORD_INCORRECT);

        verify(users, never()).updateById(any(User.class));
        verify(sessions, never()).update(any(), any());
    }

    @Test
    void changePasswordUpdatesTheHashAndRevokesOtherSessions() {
        UserService service = new UserService(users, sessions, passwordEncoder);
        User user = user();
        when(users.selectById(7L)).thenReturn(user);
        when(passwordEncoder.matches("OldPassword@2026", user.getPasswordHash())).thenReturn(true);
        when(passwordEncoder.encode("NewPassword@2026")).thenReturn("new-bcrypt-hash");

        service.changeMyPassword(7L, "current-session",
            new ChangeMyPasswordRequest("OldPassword@2026", "NewPassword@2026", "NewPassword@2026"));

        assertThat(user.getPasswordHash()).isEqualTo("new-bcrypt-hash");
        verify(users).updateById(user);
        verify(sessions).revokeOtherActiveSessions(eq(7L), eq("current-session"), any());
    }

    private static User user() {
        User user = new User();
        user.setId(7L);
        user.setUsername("zhangsan");
        user.setEmail("zhangsan@example.test");
        user.setDisplayName("张三");
        user.setPasswordHash("old-bcrypt-hash");
        user.setEnabled(true);
        return user;
    }
}
