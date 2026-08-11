package issue_rectification_server.notification.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter @Setter @TableName("notification_record")
public class NotificationRecord {
    @TableId(type = IdType.AUTO) private Long id;
    private String businessEventKey; private String eventType; private Long recipientUserId; private String recipientEmail; private String templateCode; private NotificationStatus sendStatus; private Integer attemptCount; private LocalDateTime nextRetryAt; private LocalDateTime sentAt; private String lastFailureSummary;
    @TableField(fill = FieldFill.INSERT) private LocalDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE) private LocalDateTime updatedAt;
}
