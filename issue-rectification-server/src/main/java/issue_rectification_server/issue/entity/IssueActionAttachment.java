package issue_rectification_server.issue.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("issue_action_attachment")
public class IssueActionAttachment {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long actionRecordId;
    private Long attachmentId;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}