package issue_rectification_server.issue.entity;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;
@Getter @Setter @TableName("issue_action_record")
public class IssueActionRecord {
 @TableId(type=IdType.AUTO) private Long id; private Long issueId; private Long projectId; private IssueActionType actionType;
 private Long operatorId; private IssueStatus fromStatus; private IssueStatus toStatus; private String detail;
 @TableField(fill=FieldFill.INSERT) private LocalDateTime createdAt;
}
