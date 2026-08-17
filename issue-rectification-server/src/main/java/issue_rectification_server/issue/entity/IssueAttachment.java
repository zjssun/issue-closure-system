package issue_rectification_server.issue.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("issue_attachment")
public class IssueAttachment {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private Long issueId;
    private Long uploaderId;
    private AttachmentBusinessPurpose businessPurpose;
    private Long targetIssueId;
    private String originalName;
    private String storageName;
    private String storageRelativePath;
    private Long fileSize;
    private String extension;
    private String detectedContentType;
    private AttachmentStatus status;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
    private LocalDateTime boundAt;
}