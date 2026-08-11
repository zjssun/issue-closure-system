package issue_rectification_server.user;

import issue_rectification_server.security.SessionPrincipal;
import issue_rectification_server.user.dto.UpdateMyProfileRequest;
import issue_rectification_server.user.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.bind.annotation.GetMapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserControllerTest {

    @Mock private UserService users;

    @Test
    void profileUpdateUsesTheSessionPrincipalInsteadOfAnIdFromTheRequest() {
        UserController controller = new UserController(users);
        UpdateMyProfileRequest request = new UpdateMyProfileRequest("张三");
        User user = new User();
        user.setId(7L);
        user.setUsername("zhangsan");
        user.setEmail("zhangsan@example.test");
        user.setDisplayName("张三");
        user.setEnabled(true);
        when(users.updateMyProfile(7L, request)).thenReturn(user);

        var response = controller.updateMyProfile(new SessionPrincipal(7L, "zhangsan", "张三", "current-session"), request);

        assertThat(response.data().id()).isEqualTo(7L);
        verify(users).updateMyProfile(eq(7L), eq(request));
    }

    @Test
    void controllerDoesNotExposeTheFormerGlobalUserListEndpoint() {
        assertThat(UserController.class.getDeclaredMethods())
            .noneMatch(method -> method.isAnnotationPresent(GetMapping.class));
    }
}
