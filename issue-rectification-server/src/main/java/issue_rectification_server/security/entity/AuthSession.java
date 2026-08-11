package issue_rectification_server.security.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter @Setter
@TableName("auth_session")
public class AuthSession {
    @TableId(type = IdType.INPUT) private String id;
    private Long userId;
    private LocalDateTime expiresAt;
    private LocalDateTime revokedAt;
    @TableField(fill = FieldFill.INSERT) private LocalDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE) private LocalDateTime updatedAt;
}
