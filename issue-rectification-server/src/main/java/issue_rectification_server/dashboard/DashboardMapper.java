package issue_rectification_server.dashboard;

import issue_rectification_server.dashboard.dto.*;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface DashboardMapper {
    @Select("""
        <script>
        SELECT COUNT(*) AS total,
               SUM(CASE WHEN ir.status IN ('PENDING_ASSIGNMENT','PENDING_RECTIFICATION','RECTIFYING') THEN 1 ELSE 0 END) AS pending,
               SUM(CASE WHEN ir.status = 'PENDING_ACCEPTANCE' THEN 1 ELSE 0 END) AS pending_acceptance,
               SUM(CASE WHEN ir.status = 'CLOSED' THEN 1 ELSE 0 END) AS closed,
               SUM(CASE WHEN ir.due_date IS NOT NULL AND ir.due_date &lt; #{today} AND ir.status &lt;&gt; 'CLOSED' THEN 1 ELSE 0 END) AS overdue,
               SUM(CASE WHEN ir.status = 'CLOSED' AND ir.due_date IS NOT NULL AND ir.closed_at IS NOT NULL
                         AND DATE(ir.closed_at) &lt;= ir.due_date THEN 1 ELSE 0 END) AS on_time_closed,
               SUM(CASE WHEN ir.status = 'CLOSED' AND ir.due_date IS NOT NULL THEN 1 ELSE 0 END) AS closed_with_due
        FROM issue_record ir
        INNER JOIN project_member pm ON pm.project_id = ir.project_id
          AND pm.user_id = #{userId} AND pm.project_role = 'MANAGER'
        WHERE ir.deleted = 0 AND ir.created_at &gt;= #{startAt} AND ir.created_at &lt; #{endExclusive}
        <if test="projectId != null">AND ir.project_id = #{projectId}</if>
        </script>
        """)
    DashboardAggregateRow aggregate(@Param("userId") Long userId, @Param("projectId") Long projectId,
                                    @Param("startAt") LocalDateTime startAt,
                                    @Param("endExclusive") LocalDateTime endExclusive,
                                    @Param("today") LocalDate today);

    @Select("""
        <script>
        SELECT ir.status AS code, COUNT(*) AS count
        FROM issue_record ir
        INNER JOIN project_member pm ON pm.project_id = ir.project_id
          AND pm.user_id = #{userId} AND pm.project_role = 'MANAGER'
        WHERE ir.deleted = 0 AND ir.created_at &gt;= #{startAt} AND ir.created_at &lt; #{endExclusive}
        <if test="projectId != null">AND ir.project_id = #{projectId}</if>
        GROUP BY ir.status
        </script>
        """)
    List<DashboardCountRow> byStatus(@Param("userId") Long userId, @Param("projectId") Long projectId,
                                     @Param("startAt") LocalDateTime startAt,
                                     @Param("endExclusive") LocalDateTime endExclusive);

    @Select("""
        <script>
        SELECT ir.issue_type AS code, COUNT(*) AS count
        FROM issue_record ir
        INNER JOIN project_member pm ON pm.project_id = ir.project_id
          AND pm.user_id = #{userId} AND pm.project_role = 'MANAGER'
        WHERE ir.deleted = 0 AND ir.created_at &gt;= #{startAt} AND ir.created_at &lt; #{endExclusive}
        <if test="projectId != null">AND ir.project_id = #{projectId}</if>
        GROUP BY ir.issue_type
        </script>
        """)
    List<DashboardCountRow> byType(@Param("userId") Long userId, @Param("projectId") Long projectId,
                                   @Param("startAt") LocalDateTime startAt,
                                   @Param("endExclusive") LocalDateTime endExclusive);

    @Select("""
        <script>
        SELECT ir.priority AS code, COUNT(*) AS count
        FROM issue_record ir
        INNER JOIN project_member pm ON pm.project_id = ir.project_id
          AND pm.user_id = #{userId} AND pm.project_role = 'MANAGER'
        WHERE ir.deleted = 0 AND ir.created_at &gt;= #{startAt} AND ir.created_at &lt; #{endExclusive}
        <if test="projectId != null">AND ir.project_id = #{projectId}</if>
        GROUP BY ir.priority
        </script>
        """)
    List<DashboardCountRow> byPriority(@Param("userId") Long userId, @Param("projectId") Long projectId,
                                       @Param("startAt") LocalDateTime startAt,
                                       @Param("endExclusive") LocalDateTime endExclusive);

    @Select("""
        <script>
        SELECT ir.assignee_id AS user_id,
               CASE WHEN ir.assignee_id IS NULL THEN '未分配'
                    ELSE COALESCE(NULLIF(TRIM(u.display_name), ''), NULLIF(TRIM(u.username), ''), '已停用用户') END AS name,
               SUM(CASE WHEN ir.status IN ('PENDING_ASSIGNMENT','PENDING_RECTIFICATION','RECTIFYING') THEN 1 ELSE 0 END) AS pending,
               SUM(CASE WHEN ir.status = 'PENDING_ACCEPTANCE' THEN 1 ELSE 0 END) AS pending_acceptance,
               SUM(CASE WHEN ir.status = 'CLOSED' THEN 1 ELSE 0 END) AS closed,
               SUM(CASE WHEN ir.due_date IS NOT NULL AND ir.due_date &lt; #{today} AND ir.status &lt;&gt; 'CLOSED' THEN 1 ELSE 0 END) AS overdue
        FROM issue_record ir
        INNER JOIN project_member pm ON pm.project_id = ir.project_id
          AND pm.user_id = #{userId} AND pm.project_role = 'MANAGER'
        LEFT JOIN sys_user u ON u.id = ir.assignee_id
        WHERE ir.deleted = 0 AND ir.created_at &gt;= #{startAt} AND ir.created_at &lt; #{endExclusive}
        <if test="projectId != null">AND ir.project_id = #{projectId}</if>
        GROUP BY ir.assignee_id, u.display_name, u.username
        ORDER BY overdue DESC, pending DESC, pending_acceptance DESC, name ASC
        </script>
        """)
    List<DashboardAssigneeRow> byAssignee(@Param("userId") Long userId, @Param("projectId") Long projectId,
                                          @Param("startAt") LocalDateTime startAt,
                                          @Param("endExclusive") LocalDateTime endExclusive,
                                          @Param("today") LocalDate today);

    @Select("""
        <script>
        SELECT DATE(ir.created_at) AS event_date, COUNT(*) AS count
        FROM issue_record ir
        INNER JOIN project_member pm ON pm.project_id = ir.project_id
          AND pm.user_id = #{userId} AND pm.project_role = 'MANAGER'
        WHERE ir.deleted = 0 AND ir.created_at &gt;= #{startAt} AND ir.created_at &lt; #{endExclusive}
        <if test="projectId != null">AND ir.project_id = #{projectId}</if>
        GROUP BY DATE(ir.created_at)
        </script>
        """)
    List<DashboardEventCountRow> createdTrend(@Param("userId") Long userId, @Param("projectId") Long projectId,
                                               @Param("startAt") LocalDateTime startAt,
                                               @Param("endExclusive") LocalDateTime endExclusive);

    @Select("""
        <script>
        SELECT DATE(ir.closed_at) AS event_date, COUNT(*) AS count
        FROM issue_record ir
        INNER JOIN project_member pm ON pm.project_id = ir.project_id
          AND pm.user_id = #{userId} AND pm.project_role = 'MANAGER'
        WHERE ir.deleted = 0 AND ir.closed_at IS NOT NULL
          AND ir.closed_at &gt;= #{startAt} AND ir.closed_at &lt; #{endExclusive}
        <if test="projectId != null">AND ir.project_id = #{projectId}</if>
        GROUP BY DATE(ir.closed_at)
        </script>
        """)
    List<DashboardEventCountRow> closedTrend(@Param("userId") Long userId, @Param("projectId") Long projectId,
                                              @Param("startAt") LocalDateTime startAt,
                                              @Param("endExclusive") LocalDateTime endExclusive);

    @Select("""
        <script>
        SELECT ir.id AS issue_id, ir.issue_no, ir.title,
               p.id AS project_id, p.name AS project_name, p.code AS project_code,
               ir.status, ir.priority, ir.assignee_id,
               CASE WHEN ir.assignee_id IS NULL THEN '未分配'
                    ELSE COALESCE(NULLIF(TRIM(u.display_name), ''), NULLIF(TRIM(u.username), ''), '已停用用户') END AS assignee_name,
               ir.due_date
        FROM issue_record ir
        INNER JOIN project_member pm ON pm.project_id = ir.project_id
          AND pm.user_id = #{userId} AND pm.project_role = 'MANAGER'
        INNER JOIN project p ON p.id = ir.project_id AND p.deleted = 0
        LEFT JOIN sys_user u ON u.id = ir.assignee_id
        WHERE ir.deleted = 0 AND ir.created_at &gt;= #{startAt} AND ir.created_at &lt; #{endExclusive}
          AND ir.due_date IS NOT NULL AND ir.due_date &lt; #{today} AND ir.status &lt;&gt; 'CLOSED'
        <if test="projectId != null">AND ir.project_id = #{projectId}</if>
        ORDER BY ir.due_date ASC,
          CASE ir.priority WHEN 'HIGH' THEN 1 WHEN 'MEDIUM' THEN 2 ELSE 3 END ASC,
          ir.id ASC
        LIMIT 10
        </script>
        """)
    List<DashboardOverdueRow> overdueTop(@Param("userId") Long userId, @Param("projectId") Long projectId,
                                         @Param("startAt") LocalDateTime startAt,
                                         @Param("endExclusive") LocalDateTime endExclusive,
                                         @Param("today") LocalDate today);
}
