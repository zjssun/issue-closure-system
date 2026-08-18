package issue_rectification_server.issue;

import issue_rectification_server.issue.dto.IssueExportRow;
import issue_rectification_server.issue.dto.IssueQueryCriteria;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface IssueExportMapper {
    @Select("""
        <script>
        SELECT COUNT(*)
        FROM issue_record ir
        INNER JOIN project_member pm ON pm.project_id = ir.project_id
          AND pm.user_id = #{userId} AND pm.project_role = 'MANAGER'
        WHERE ir.deleted = 0 AND ir.project_id = #{criteria.projectId}
        <if test="criteria.keyword != null and criteria.keyword != ''">
          AND (ir.issue_no LIKE CONCAT('%', #{criteria.keyword}, '%') OR ir.title LIKE CONCAT('%', #{criteria.keyword}, '%'))
        </if>
        <if test="criteria.issueType != null">AND ir.issue_type = #{criteria.issueType}</if>
        <if test="criteria.priority != null">AND ir.priority = #{criteria.priority}</if>
        <if test="criteria.status != null">AND ir.status = #{criteria.status}</if>
        <if test="criteria.statusGroup != null">AND ir.status IN ('PENDING_ASSIGNMENT','PENDING_RECTIFICATION','RECTIFYING')</if>
        <if test="criteria.assigneeId != null">AND ir.assignee_id = #{criteria.assigneeId}</if>
        <if test="criteria.createdFrom != null">AND ir.created_at &gt;= CONCAT(#{criteria.createdFrom}, ' 00:00:00')</if>
        <if test="criteria.createdTo != null">AND ir.created_at &lt; CONCAT(DATE_ADD(#{criteria.createdTo}, INTERVAL 1 DAY), ' 00:00:00')</if>
        <if test="criteria.overdue != null and criteria.overdue">
          AND ir.due_date IS NOT NULL AND ir.due_date &lt; #{today} AND ir.status &lt;&gt; 'CLOSED'
        </if>
        <if test="criteria.overdue != null and criteria.overdue == false">
          AND (ir.due_date IS NULL OR ir.due_date &gt;= #{today} OR ir.status = 'CLOSED')
        </if>
        </script>
        """)
    long count(@Param("userId") Long userId, @Param("criteria") IssueQueryCriteria criteria,
               @Param("today") LocalDate today);

    @Select("""
        <script>
        SELECT ir.issue_no, ir.title, p.name AS project_name, ir.issue_type, ir.priority, ir.status,
               ir.location,
               COALESCE(NULLIF(TRIM(creator.display_name), ''), NULLIF(TRIM(creator.username), ''), '已停用用户') AS creator_name,
               CASE WHEN ir.assignee_id IS NULL THEN '未分配'
                    ELSE COALESCE(NULLIF(TRIM(assignee.display_name), ''), NULLIF(TRIM(assignee.username), ''), '已停用用户') END AS assignee_name,
               ir.due_date, ir.created_at, ir.closed_at
        FROM issue_record ir
        INNER JOIN project_member pm ON pm.project_id = ir.project_id
          AND pm.user_id = #{userId} AND pm.project_role = 'MANAGER'
        INNER JOIN project p ON p.id = ir.project_id AND p.deleted = 0
        LEFT JOIN sys_user creator ON creator.id = ir.created_by
        LEFT JOIN sys_user assignee ON assignee.id = ir.assignee_id
        WHERE ir.deleted = 0 AND ir.project_id = #{criteria.projectId}
        <if test="criteria.keyword != null and criteria.keyword != ''">
          AND (ir.issue_no LIKE CONCAT('%', #{criteria.keyword}, '%') OR ir.title LIKE CONCAT('%', #{criteria.keyword}, '%'))
        </if>
        <if test="criteria.issueType != null">AND ir.issue_type = #{criteria.issueType}</if>
        <if test="criteria.priority != null">AND ir.priority = #{criteria.priority}</if>
        <if test="criteria.status != null">AND ir.status = #{criteria.status}</if>
        <if test="criteria.statusGroup != null">AND ir.status IN ('PENDING_ASSIGNMENT','PENDING_RECTIFICATION','RECTIFYING')</if>
        <if test="criteria.assigneeId != null">AND ir.assignee_id = #{criteria.assigneeId}</if>
        <if test="criteria.createdFrom != null">AND ir.created_at &gt;= CONCAT(#{criteria.createdFrom}, ' 00:00:00')</if>
        <if test="criteria.createdTo != null">AND ir.created_at &lt; CONCAT(DATE_ADD(#{criteria.createdTo}, INTERVAL 1 DAY), ' 00:00:00')</if>
        <if test="criteria.overdue != null and criteria.overdue">
          AND ir.due_date IS NOT NULL AND ir.due_date &lt; #{today} AND ir.status &lt;&gt; 'CLOSED'
        </if>
        <if test="criteria.overdue != null and criteria.overdue == false">
          AND (ir.due_date IS NULL OR ir.due_date &gt;= #{today} OR ir.status = 'CLOSED')
        </if>
        ORDER BY ir.created_at DESC, ir.id DESC
        LIMIT #{limit} OFFSET #{offset}
        </script>
        """)
    List<IssueExportRow> rows(@Param("userId") Long userId, @Param("criteria") IssueQueryCriteria criteria,
                              @Param("today") LocalDate today, @Param("offset") long offset,
                              @Param("limit") int limit);
}
