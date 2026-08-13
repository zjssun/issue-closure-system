package issue_rectification_server.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProjectMemberRoleRequest(
    @NotBlank(message = "项目角色不能为空") @Size(max = 30, message = "项目角色不正确") String projectRole) { }
