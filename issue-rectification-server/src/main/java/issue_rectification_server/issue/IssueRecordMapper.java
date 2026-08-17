package issue_rectification_server.issue;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import issue_rectification_server.issue.entity.IssueRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Mapper
public interface IssueRecordMapper extends BaseMapper<IssueRecord> {
    @Select("""
        SELECT *
        FROM issue_record
        WHERE id = #{issueId} AND deleted = 0
        FOR UPDATE
        """)
    IssueRecord selectCurrentForUpdate(@Param("issueId") Long issueId);
    @Update("""
        UPDATE issue_record
        SET assignee_id = #{assigneeId}, rectification_start_date = #{rectificationStartDate},
            due_date = #{dueDate}, status = 'PENDING_RECTIFICATION',
            updated_by = #{operatorId}, updated_at = #{updatedAt}, version = version + 1
        WHERE id = #{issueId} AND deleted = 0 AND version = #{version}
          AND assignee_id <=> #{oldAssigneeId}
          AND status IN ('PENDING_ASSIGNMENT','PENDING_RECTIFICATION','RECTIFYING')
        """)
    int assign(@Param("issueId") Long issueId, @Param("version") Integer version,
               @Param("oldAssigneeId") Long oldAssigneeId, @Param("assigneeId") Long assigneeId,
               @Param("rectificationStartDate") LocalDate rectificationStartDate,
               @Param("dueDate") LocalDate dueDate, @Param("operatorId") Long operatorId,
               @Param("updatedAt") LocalDateTime updatedAt);

    @Update("""
        UPDATE issue_record
        SET status = 'RECTIFYING', updated_by = #{operatorId}, updated_at = #{updatedAt}, version = version + 1
        WHERE id = #{issueId} AND deleted = 0 AND version = #{version}
          AND status = 'PENDING_RECTIFICATION' AND assignee_id = #{assigneeId}
        """)
    int start(@Param("issueId") Long issueId, @Param("version") Integer version,
              @Param("assigneeId") Long assigneeId, @Param("operatorId") Long operatorId,
              @Param("updatedAt") LocalDateTime updatedAt);

    @Update("""
        UPDATE issue_record
        SET status = 'PENDING_ACCEPTANCE', updated_by = #{operatorId}, updated_at = #{updatedAt}, version = version + 1
        WHERE id = #{issueId} AND deleted = 0 AND version = #{version}
          AND status IN ('PENDING_RECTIFICATION','RECTIFYING') AND assignee_id = #{assigneeId}
        """)
    int submit(@Param("issueId") Long issueId, @Param("version") Integer version,
               @Param("assigneeId") Long assigneeId, @Param("operatorId") Long operatorId,
               @Param("updatedAt") LocalDateTime updatedAt);
}
