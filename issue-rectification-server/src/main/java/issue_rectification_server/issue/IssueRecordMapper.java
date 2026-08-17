package issue_rectification_server.issue;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import issue_rectification_server.issue.dto.PendingAcceptanceRow;
import issue_rectification_server.issue.entity.IssuePriority;
import issue_rectification_server.issue.entity.IssueRecord;
import issue_rectification_server.issue.entity.IssueType;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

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
            due_date = #{dueDate}, status = 'PENDING_RECTIFICATION', closed_at = NULL,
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
        SET status = 'RECTIFYING', closed_at = NULL,
            updated_by = #{operatorId}, updated_at = #{updatedAt}, version = version + 1
        WHERE id = #{issueId} AND deleted = 0 AND version = #{version}
          AND status = 'PENDING_RECTIFICATION' AND assignee_id = #{assigneeId}
        """)
    int start(@Param("issueId") Long issueId, @Param("version") Integer version,
              @Param("assigneeId") Long assigneeId, @Param("operatorId") Long operatorId,
              @Param("updatedAt") LocalDateTime updatedAt);

    @Update("""
        UPDATE issue_record
        SET status = 'PENDING_ACCEPTANCE', closed_at = NULL,
            updated_by = #{operatorId}, updated_at = #{updatedAt}, version = version + 1
        WHERE id = #{issueId} AND deleted = 0 AND version = #{version}
          AND status IN ('PENDING_RECTIFICATION','RECTIFYING') AND assignee_id = #{assigneeId}
        """)
    int submit(@Param("issueId") Long issueId, @Param("version") Integer version,
               @Param("assigneeId") Long assigneeId, @Param("operatorId") Long operatorId,
               @Param("updatedAt") LocalDateTime updatedAt);

    @Update("""
        UPDATE issue_record
        SET status = 'CLOSED', closed_at = #{closedAt},
            updated_by = #{operatorId}, updated_at = #{updatedAt}, version = version + 1
        WHERE id = #{issueId} AND deleted = 0 AND version = #{version}
          AND status = 'PENDING_ACCEPTANCE'
        """)
    int approve(@Param("issueId") Long issueId, @Param("version") Integer version,
                @Param("operatorId") Long operatorId, @Param("closedAt") LocalDateTime closedAt,
                @Param("updatedAt") LocalDateTime updatedAt);

    @Update("""
        UPDATE issue_record
        SET status = 'PENDING_RECTIFICATION', closed_at = NULL,
            updated_by = #{operatorId}, updated_at = #{updatedAt}, version = version + 1
        WHERE id = #{issueId} AND deleted = 0 AND version = #{version}
          AND status = 'PENDING_ACCEPTANCE' AND assignee_id IS NOT NULL
        """)
    int reject(@Param("issueId") Long issueId, @Param("version") Integer version,
               @Param("operatorId") Long operatorId, @Param("updatedAt") LocalDateTime updatedAt);

    @Select("""
        <script>
        SELECT ir.id AS issue_id, ir.issue_no, ir.title,
               p.id AS project_id, p.name AS project_name, p.code AS project_code,
               ir.issue_type, ir.priority, ir.status,
               u.id AS assignee_id, u.username AS assignee_username, u.display_name AS assignee_display_name,
               ir.rectification_start_date, ir.due_date,
               submit_summary.latest_submit_at, submit_summary.submission_count,
               ir.version
        FROM issue_record ir
        INNER JOIN project_member manager_membership
          ON manager_membership.project_id = ir.project_id
         AND manager_membership.user_id = #{userId}
         AND manager_membership.project_role = 'MANAGER'
        INNER JOIN project p ON p.id = ir.project_id AND p.deleted = 0
        LEFT JOIN sys_user u ON u.id = ir.assignee_id AND u.deleted = 0
        LEFT JOIN (
          SELECT issue_id, MAX(created_at) AS latest_submit_at, COUNT(*) AS submission_count
          FROM issue_action_record
          WHERE action_type = 'SUBMIT'
          GROUP BY issue_id
        ) submit_summary ON submit_summary.issue_id = ir.id
        WHERE ir.deleted = 0 AND ir.status = 'PENDING_ACCEPTANCE'
        <if test="keyword != null and keyword != ''">
          AND (ir.issue_no LIKE CONCAT('%', #{keyword}, '%') OR ir.title LIKE CONCAT('%', #{keyword}, '%'))
        </if>
        <if test="projectId != null">AND ir.project_id = #{projectId}</if>
        <if test="issueType != null">AND ir.issue_type = #{issueType}</if>
        <if test="priority != null">AND ir.priority = #{priority}</if>
        ORDER BY submit_summary.latest_submit_at DESC, ir.id DESC
        LIMIT #{offset}, #{pageSize}
        </script>
        """)
    List<PendingAcceptanceRow> selectPendingAcceptances(@Param("userId") Long userId,
                                                        @Param("keyword") String keyword,
                                                        @Param("projectId") Long projectId,
                                                        @Param("issueType") IssueType issueType,
                                                        @Param("priority") IssuePriority priority,
                                                        @Param("offset") long offset,
                                                        @Param("pageSize") long pageSize);

    @Select("""
        <script>
        SELECT COUNT(*)
        FROM issue_record ir
        INNER JOIN project_member manager_membership
          ON manager_membership.project_id = ir.project_id
         AND manager_membership.user_id = #{userId}
         AND manager_membership.project_role = 'MANAGER'
        INNER JOIN project p ON p.id = ir.project_id AND p.deleted = 0
        WHERE ir.deleted = 0 AND ir.status = 'PENDING_ACCEPTANCE'
        <if test="keyword != null and keyword != ''">
          AND (ir.issue_no LIKE CONCAT('%', #{keyword}, '%') OR ir.title LIKE CONCAT('%', #{keyword}, '%'))
        </if>
        <if test="projectId != null">AND ir.project_id = #{projectId}</if>
        <if test="issueType != null">AND ir.issue_type = #{issueType}</if>
        <if test="priority != null">AND ir.priority = #{priority}</if>
        </script>
        """)
    long countPendingAcceptances(@Param("userId") Long userId,
                                 @Param("keyword") String keyword,
                                 @Param("projectId") Long projectId,
                                 @Param("issueType") IssueType issueType,
                                 @Param("priority") IssuePriority priority);
}
