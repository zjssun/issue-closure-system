package issue_rectification_server.issue.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("issue_action_record")
public class IssueActionRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long issueId;
    private Long projectId;
    private IssueActionType actionType;
    private Long operatorId;
    private String clientActionId;
    private IssueStatus fromStatus;
    private IssueStatus toStatus;
    private Long oldAssigneeId;
    private Long newAssigneeId;
    private LocalDate oldRectificationStartDate;
    private LocalDate newRectificationStartDate;
    private LocalDate oldDueDate;
    private LocalDate newDueDate;
    private String detail;
    private Integer resultVersion;
    private Long resultAssigneeId;
    private LocalDate resultRectificationStartDate;
    private LocalDate resultDueDate;
    private LocalDateTime resultClosedAt;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
