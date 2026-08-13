package issue_rectification_server.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateProjectRequest(
    @NotBlank(message = "项目名称不能为空") @Size(max = 100, message = "项目名称不能超过 100 个字符") String name,
    @NotBlank(message = "项目编码不能为空") @Size(max = 30, message = "项目编码不能超过 30 个字符") String code,
    @Size(max = 500, message = "项目说明不能超过 500 个字符") String description) { }
