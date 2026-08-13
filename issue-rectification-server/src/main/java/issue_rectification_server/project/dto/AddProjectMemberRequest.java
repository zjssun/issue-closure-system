package issue_rectification_server.project.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AddProjectMemberRequest(@NotNull(message = "成员不能为空") @Positive(message = "成员参数不正确") Long userId) { }
