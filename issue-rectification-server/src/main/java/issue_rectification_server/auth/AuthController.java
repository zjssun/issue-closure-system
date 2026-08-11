package issue_rectification_server.auth;

import issue_rectification_server.auth.dto.*;
import issue_rectification_server.common.ApiResponse;
import issue_rectification_server.security.SessionPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class AuthController {
    private final AuthService auth;
    public AuthController(AuthService auth) { this.auth = auth; }
    @GetMapping("/api/public/config") public ApiResponse<PublicConfigResponse> publicConfig() { return ApiResponse.ok(auth.publicConfig()); }
    @PostMapping("/api/auth/email-codes") public ApiResponse<Void> sendEmailCode(@Valid @RequestBody EmailCodeRequest request, HttpServletRequest httpRequest) { auth.sendEmailCode(request, httpRequest.getRemoteAddr()); return ApiResponse.ok(null); }
    @PostMapping("/api/auth/register") public ApiResponse<Void> register(@Valid @RequestBody RegisterRequest request, HttpServletRequest httpRequest) { auth.register(request, httpRequest.getRemoteAddr()); return ApiResponse.ok(null); }
    @PostMapping("/api/auth/login") public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) { return ApiResponse.ok(auth.login(request)); }
    @PostMapping("/api/auth/logout") public ApiResponse<Void> logout(@AuthenticationPrincipal SessionPrincipal principal) { auth.logout(principal); return ApiResponse.ok(null); }
    @GetMapping("/api/auth/me") public ApiResponse<CurrentUserResponse> me(@AuthenticationPrincipal SessionPrincipal principal) { return ApiResponse.ok(auth.currentUser(principal)); }
}
