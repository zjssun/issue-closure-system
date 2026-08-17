package issue_rectification_server.issue.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.LocalDate;

public record AssignIssueRequest(
    @NotBlank(message = "动作标识不能为空")
    @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$", message = "动作标识格式不正确")
    String clientActionId,
    @NotNull(message = "请选择整改责任人") @Positive(message = "责任人参数不正确") Long assigneeId,
    @NotNull(message = "请选择整改开始日期") LocalDate rectificationStartDate,
    @NotNull(message = "请选择整改结束日期") LocalDate dueDate,
    String comment,
    @NotNull(message = "问题版本不能为空") @PositiveOrZero(message = "问题版本不正确") Integer version) { }