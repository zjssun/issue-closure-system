package issue_rectification_server.issue;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import issue_rectification_server.issue.entity.IssueAttachment;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface IssueAttachmentMapper extends BaseMapper<IssueAttachment> {
    @Update("""
        UPDATE issue_attachment
        SET issue_id = #{issueId}, status = 'BOUND', bound_at = #{boundAt}
        WHERE id = #{attachmentId}
          AND project_id = #{projectId}
          AND uploader_id = #{uploaderId}
          AND business_purpose = #{businessPurpose}
          AND status = 'TEMP'
          AND issue_id IS NULL
          AND (target_issue_id <=> #{targetIssueId})
        """)
    int bindTemp(@Param("attachmentId") Long attachmentId,
                 @Param("projectId") Long projectId,
                 @Param("uploaderId") Long uploaderId,
                 @Param("businessPurpose") String businessPurpose,
                 @Param("targetIssueId") Long targetIssueId,
                 @Param("issueId") Long issueId,
                 @Param("boundAt") LocalDateTime boundAt);
}
