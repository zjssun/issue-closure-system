package issue_rectification_server.user;

import issue_rectification_server.auth.dto.CurrentUserResponse;
import issue_rectification_server.common.ApiResponse;
import issue_rectification_server.security.SessionPrincipal;
import issue_rectification_server.user.dto.ChangeMyPasswordRequest;
import issue_rectification_server.user.dto.UpdateMyProfileRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @PutMapping("/me/profile")
    public ApiResponse<CurrentUserResponse> updateMyProfile(
        @AuthenticationPrincipal SessionPrincipal principal,
        @Valid @RequestBody UpdateMyProfileRequest request) {
        return ApiResponse.ok(CurrentUserResponse.from(users.updateMyProfile(principal.userId(), request)));
    }

    @PostMapping("/me/change-password")
    public ApiResponse<Void> changeMyPassword(
        @AuthenticationPrincipal SessionPrincipal principal,
        @Valid @RequestBody ChangeMyPasswordRequest request) {
        users.changeMyPassword(principal.userId(), principal.sessionId(), request);
        return ApiResponse.ok(null);
    }
}
