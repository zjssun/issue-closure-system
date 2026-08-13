package issue_rectification_server.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import issue_rectification_server.project.entity.ProjectStatus;

public record UpdateProjectRequest(
    @NotBlank(message = "项目名称不能为空") @Size(max = 100, message = "项目名称不能超过 100 个字符") String name,
    @Size(max = 500, message = "项目说明不能超过 500 个字符") String description,
    @NotNull(message = "项目状态不能为空") ProjectStatus status) { }
