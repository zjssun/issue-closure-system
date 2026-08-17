package issue_rectification_server.issue.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.List;

public record SubmitRectificationRequest(
    @NotBlank(message = "动作标识不能为空")
    @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$", message = "动作标识格式不正确")
    String clientActionId,
    String description,
    List<@Positive(message = "附件参数不正确") Long> attachmentIds,
    @NotNull(message = "问题版本不能为空") @PositiveOrZero(message = "问题版本不正确") Integer version) { }