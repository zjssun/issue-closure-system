package issue_rectification_server.issue.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("issue_record")
public class IssueRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String issueNo;
    private String clientRequestId;
    private Long projectId;
    private String title;
    private String description;
    private IssueType issueType;
    private String location;
    private IssuePriority priority;
    private IssueStatus status;
    private Long suggestedAssigneeId;
    private Long assigneeId;
    private LocalDate rectificationStartDate;
    private LocalDate dueDate;
    private LocalDateTime closedAt;
    private Long createdBy;
    private Long updatedBy;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
    @Version
    private Integer version;
    @TableLogic
    private Integer deleted;
}
