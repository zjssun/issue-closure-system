package issue_rectification_server.dashboard;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.BusinessTime;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.dashboard.dto.*;
import issue_rectification_server.issue.dto.ProjectSummaryResponse;
import issue_rectification_server.project.ProjectAccessService;
import issue_rectification_server.project.ProjectMapper;
import issue_rectification_server.project.ProjectMemberMapper;
import issue_rectification_server.project.entity.Project;
import issue_rectification_server.project.entity.ProjectMember;
import issue_rectification_server.project.entity.ProjectRole;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DashboardService {
    public static final int MAX_RANGE_DAYS = 366;

    private static final LinkedHashMap<String, String> STATUS_NAMES = linkedMap(
        "PENDING_ASSIGNMENT", "待分配", "PENDING_RECTIFICATION", "待整改", "RECTIFYING", "整改中",
        "PENDING_ACCEPTANCE", "待验收", "CLOSED", "已关闭");
    private static final LinkedHashMap<String, String> TYPE_NAMES = linkedMap(
        "QUALITY", "质量", "SAFETY", "安全", "SCHEDULE", "进度", "OTHER", "其他");
    private static final LinkedHashMap<String, String> PRIORITY_NAMES = linkedMap(
        "LOW", "低", "MEDIUM", "中", "HIGH", "高");

    private final DashboardMapper dashboard;
    private final ProjectMemberMapper members;
    private final ProjectMapper projects;
    private final ProjectAccessService access;
    private final BusinessTime businessTime;

    public DashboardService(DashboardMapper dashboard, ProjectMemberMapper members, ProjectMapper projects,
                            ProjectAccessService access, BusinessTime businessTime) {
        this.dashboard = dashboard;
        this.members = members;
        this.projects = projects;
        this.access = access;
        this.businessTime = businessTime;
    }

    public DashboardOptionsResponse options(Long userId) {
        LocalDate today = businessTime.today();
        List<DashboardProjectOption> managerProjects = new ArrayList<>();
        for (ProjectMember member : members.selectList(new LambdaQueryWrapper<ProjectMember>()
            .eq(ProjectMember::getUserId, userId).eq(ProjectMember::getProjectRole, ProjectRole.MANAGER))) {
            Project project = projects.selectById(member.getProjectId());
            if (project != null) managerProjects.add(new DashboardProjectOption(
                project.getId(), project.getName(), project.getCode(), project.getStatus()));
        }
        managerProjects.sort(Comparator.comparing(DashboardProjectOption::name).thenComparing(DashboardProjectOption::id));
        return new DashboardOptionsResponse(List.copyOf(managerProjects), today.withDayOfMonth(1), today, MAX_RANGE_DAYS);
    }

    @Transactional(readOnly = true)
    public DashboardSummaryResponse summary(Long userId, Long projectId, LocalDate startDate, LocalDate endDate) {
        DateRange range = resolveRange(startDate, endDate);
        ProjectSummaryResponse projectSummary = null;
        if (projectId != null) {
            access.requireManager(projectId, userId);
            Project project = projects.selectById(projectId);
            projectSummary = new ProjectSummaryResponse(project.getId(), project.getName(), project.getCode());
        }
        LocalDateTime startAt = range.start().atStartOfDay();
        LocalDateTime endExclusive = range.end().plusDays(1).atStartOfDay();
        LocalDate today = businessTime.today();
        DashboardAggregateRow aggregate = dashboard.aggregate(userId, projectId, startAt, endExclusive, today);
        if (aggregate == null) aggregate = new DashboardAggregateRow();
        BigDecimal onTimeRate = aggregate.getClosedWithDue() == 0 ? null
            : BigDecimal.valueOf(aggregate.getOnTimeClosed())
                .divide(BigDecimal.valueOf(aggregate.getClosedWithDue()), 4, RoundingMode.HALF_UP);

        Map<LocalDate, Long> created = eventMap(dashboard.createdTrend(userId, projectId, startAt, endExclusive));
        Map<LocalDate, Long> closed = eventMap(dashboard.closedTrend(userId, projectId, startAt, endExclusive));
        List<DashboardTrendItem> trend = new ArrayList<>();
        for (LocalDate date = range.start(); !date.isAfter(range.end()); date = date.plusDays(1)) {
            trend.add(new DashboardTrendItem(date, created.getOrDefault(date, 0L), closed.getOrDefault(date, 0L)));
        }

        List<DashboardAssigneeItem> assignees = dashboard.byAssignee(userId, projectId, startAt, endExclusive, today)
            .stream().map(row -> new DashboardAssigneeItem(row.getUserId(), safeName(row.getName()), row.getPending(),
                row.getPendingAcceptance(), row.getClosed(), row.getOverdue())).toList();
        List<DashboardOverdueItem> overdueTop = dashboard.overdueTop(userId, projectId, startAt, endExclusive, today)
            .stream().map(row -> new DashboardOverdueItem(row.getIssueId(), row.getIssueNo(), row.getTitle(),
                row.getProjectId(), row.getProjectName(), row.getProjectCode(), row.getStatus(), row.getPriority(),
                row.getAssigneeId(), safeName(row.getAssigneeName()), row.getDueDate(),
                ChronoUnit.DAYS.between(row.getDueDate(), today))).toList();

        return new DashboardSummaryResponse(businessTime.offsetNow(), range.start(), range.end(), projectSummary,
            aggregate.getTotal(), aggregate.getPending(), aggregate.getPendingAcceptance(), aggregate.getClosed(),
            aggregate.getOverdue(), onTimeRate,
            fixedCounts(STATUS_NAMES, dashboard.byStatus(userId, projectId, startAt, endExclusive)),
            fixedCounts(TYPE_NAMES, dashboard.byType(userId, projectId, startAt, endExclusive)),
            fixedCounts(PRIORITY_NAMES, dashboard.byPriority(userId, projectId, startAt, endExclusive)),
            assignees, List.copyOf(trend), overdueTop);
    }

    DateRange resolveRange(LocalDate startDate, LocalDate endDate) {
        LocalDate today = businessTime.today();
        if (startDate == null && endDate == null) return new DateRange(today.withDayOfMonth(1), today);
        if (startDate == null || endDate == null) {
            throw new BusinessException(ErrorCode.DASHBOARD_DATE_RANGE_INVALID, "开始日期和结束日期必须同时设置", HttpStatus.BAD_REQUEST);
        }
        if (startDate.isAfter(endDate)) {
            throw new BusinessException(ErrorCode.DASHBOARD_DATE_RANGE_INVALID, "统计日期范围不正确", HttpStatus.BAD_REQUEST);
        }
        long days = ChronoUnit.DAYS.between(startDate, endDate) + 1;
        if (days > MAX_RANGE_DAYS) {
            throw new BusinessException(ErrorCode.DASHBOARD_DATE_RANGE_TOO_LARGE, "统计范围不能超过 366 天", HttpStatus.BAD_REQUEST);
        }
        return new DateRange(startDate, endDate);
    }

    private static List<DashboardCountItem> fixedCounts(LinkedHashMap<String, String> names,
                                                         List<DashboardCountRow> rows) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (DashboardCountRow row : rows) counts.put(row.getCode(), row.getCount());
        return names.entrySet().stream()
            .map(entry -> new DashboardCountItem(entry.getKey(), entry.getValue(), counts.getOrDefault(entry.getKey(), 0L)))
            .toList();
    }

    private static Map<LocalDate, Long> eventMap(List<DashboardEventCountRow> rows) {
        Map<LocalDate, Long> result = new LinkedHashMap<>();
        for (DashboardEventCountRow row : rows) result.put(row.getEventDate(), row.getCount());
        return result;
    }

    private static String safeName(String value) { return value == null || value.isBlank() ? "已停用用户" : value; }

    private static LinkedHashMap<String, String> linkedMap(String... values) {
        LinkedHashMap<String, String> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) result.put(values[i], values[i + 1]);
        return result;
    }

    record DateRange(LocalDate start, LocalDate end) { }
}
