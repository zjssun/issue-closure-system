package issue_rectification_server.issue.dto;
import issue_rectification_server.issue.entity.*;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;
public record CreateIssueRequest(
 @NotBlank(message="请求标识不能为空") @Pattern(regexp="^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$",message="请求标识格式不正确") String clientRequestId,
 @NotNull(message="请选择项目") @Positive(message="项目参数不正确") Long projectId,
 @NotBlank(message="请输入问题标题") @Size(min=2,max=100,message="问题标题长度应为 2 到 100 个字符") String title,
 @NotBlank(message="请输入问题描述") @Size(min=5,max=2000,message="问题描述长度应为 5 到 2000 个字符") String description,
 @NotNull(message="请选择问题类型") IssueType issueType,
 @Size(max=100,message="问题位置不能超过 100 个字符") String location,
 @NotNull(message="请选择紧急程度") IssuePriority priority,
 @Positive(message="建议责任人参数不正确") Long suggestedAssigneeId,
 LocalDate dueDate,
 @Size(max=6,message="每个问题最多上传 6 个附件") List<@Positive(message="附件参数不正确") Long> attachmentIds) { }
