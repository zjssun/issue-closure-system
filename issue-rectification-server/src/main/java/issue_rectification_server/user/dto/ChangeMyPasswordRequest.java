package issue_rectification_server.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangeMyPasswordRequest(
    @NotBlank(message = "原密码不能为空")
    String currentPassword,
    @NotBlank(message = "新密码不能为空")
    @Size(min = 8, max = 64, message = "新密码长度必须为8至64位")
    String newPassword,
    @NotBlank(message = "确认密码不能为空")
    @Size(min = 8, max = 64, message = "确认密码长度必须为8至64位")
    String confirmPassword) { }
