package issue_rectification_server.auth.dto;

import jakarta.validation.constraints.*;

public record RegisterRequest(
    @NotBlank @Pattern(regexp = "^[A-Za-z0-9_]{4,50}$", message = "账号必须为4至50位字母、数字或下划线") String username,
    @NotBlank @Size(min = 2, max = 50) String displayName,
    @NotBlank @Email @Size(max = 254) String email,
    @NotBlank @Pattern(regexp = "^[0-9]{6}$", message = "验证码必须为6位数字") String emailCode,
    @NotBlank @Size(min = 8, max = 64) String password,
    @NotBlank @Size(min = 8, max = 64) String confirmPassword) { }
