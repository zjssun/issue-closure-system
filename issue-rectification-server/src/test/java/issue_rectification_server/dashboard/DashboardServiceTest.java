package issue_rectification_server.dashboard;

import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.BusinessTime;
import issue_rectification_server.dashboard.dto.*;
import issue_rectification_server.project.ProjectAccessService;
import issue_rectification_server.project.ProjectMapper;
import issue_rectification_server.project.ProjectMemberMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {
    @Mock private DashboardMapper dashboard;
    @Mock private ProjectMemberMapper members;
    @Mock private ProjectMapper projects;
    @Mock private ProjectAccessService access;

    private DashboardService service;

    @BeforeEach
    void setUp() {
        BusinessTime time = new BusinessTime(ZoneId.of("Asia/Shanghai"),
            Clock.fixed(Instant.parse("2026-08-18T02:00:00Z"), ZoneId.of("Asia/Shanghai")));
        service = new DashboardService(dashboard, members, projects, access, time);
    }

    @Test
    void defaultsToCurrentBusinessMonthAndReturnsCompleteEmptyShape() {
        when(dashboard.aggregate(eq(7L), isNull(), any(), any(), eq(LocalDate.of(2026, 8, 18))))
            .thenReturn(new DashboardAggregateRow());
        when(dashboard.createdTrend(eq(7L), isNull(), any(), any())).thenReturn(List.of());
        when(dashboard.closedTrend(eq(7L), isNull(), any(), any())).thenReturn(List.of());
        when(dashboard.byStatus(eq(7L), isNull(), any(), any())).thenReturn(List.of());
        when(dashboard.byType(eq(7L), isNull(), any(), any())).thenReturn(List.of());
        when(dashboard.byPriority(eq(7L), isNull(), any(), any())).thenReturn(List.of());
        when(dashboard.byAssignee(eq(7L), isNull(), any(), any(), any())).thenReturn(List.of());
        when(dashboard.overdueTop(eq(7L), isNull(), any(), any(), any())).thenReturn(List.of());

        DashboardSummaryResponse response = service.summary(7L, null, null, null);

        assertThat(response.startDate()).isEqualTo(LocalDate.of(2026, 8, 1));
        assertThat(response.endDate()).isEqualTo(LocalDate.of(2026, 8, 18));
        assertThat(response.total()).isZero();
        assertThat(response.onTimeClosureRate()).isNull();
        assertThat(response.byStatus()).hasSize(5).allMatch(item -> item.count() == 0);
        assertThat(response.byType()).hasSize(4).allMatch(item -> item.count() == 0);
        assertThat(response.byPriority()).hasSize(3).allMatch(item -> item.count() == 0);
        assertThat(response.trend()).hasSize(18);
        assertThat(response.trend()).allMatch(item -> item.created() == 0 && item.closed() == 0);
        assertThat(response.generatedAt().getOffset().getTotalSeconds()).isEqualTo(8 * 3600);
    }

    @Test
    void calculatesRateFillsTrendAndOverdueDays() {
        DashboardAggregateRow aggregate = new DashboardAggregateRow();
        aggregate.setTotal(6); aggregate.setPending(3); aggregate.setPendingAcceptance(1); aggregate.setClosed(2);
        aggregate.setOverdue(1); aggregate.setOnTimeClosed(1); aggregate.setClosedWithDue(2);
        when(dashboard.aggregate(eq(7L), isNull(), any(), any(), any())).thenReturn(aggregate);
        DashboardEventCountRow created = new DashboardEventCountRow();
        created.setEventDate(LocalDate.of(2026, 8, 17)); created.setCount(2);
        when(dashboard.createdTrend(eq(7L), isNull(), any(), any())).thenReturn(List.of(created));
        when(dashboard.closedTrend(eq(7L), isNull(), any(), any())).thenReturn(List.of());
        when(dashboard.byStatus(eq(7L), isNull(), any(), any())).thenReturn(List.of());
        when(dashboard.byType(eq(7L), isNull(), any(), any())).thenReturn(List.of());
        when(dashboard.byPriority(eq(7L), isNull(), any(), any())).thenReturn(List.of());
        when(dashboard.byAssignee(eq(7L), isNull(), any(), any(), any())).thenReturn(List.of());
        DashboardOverdueRow overdue = new DashboardOverdueRow();
        overdue.setIssueId(88L); overdue.setIssueNo("ISS-1"); overdue.setTitle("超期问题");
        overdue.setProjectId(41L); overdue.setProjectName("项目"); overdue.setProjectCode("P1");
        overdue.setDueDate(LocalDate.of(2026, 8, 17));
        when(dashboard.overdueTop(eq(7L), isNull(), any(), any(), any())).thenReturn(List.of(overdue));

        DashboardSummaryResponse response = service.summary(7L, null,
            LocalDate.of(2026, 8, 16), LocalDate.of(2026, 8, 18));

        assertThat(response.onTimeClosureRate()).isEqualByComparingTo(new BigDecimal("0.5000"));
        assertThat(response.trend()).extracting(DashboardTrendItem::created).containsExactly(0L, 2L, 0L);
        assertThat(response.overdueTop().getFirst().overdueDays()).isEqualTo(1);
    }

    @Test
    void rejectsIncompleteReversedAndOversizedRanges() {
        assertThatThrownBy(() -> service.resolveRange(LocalDate.of(2026, 8, 1), null))
            .isInstanceOf(BusinessException.class).extracting("code").isEqualTo("DASHBOARD_DATE_RANGE_INVALID");
        assertThatThrownBy(() -> service.resolveRange(LocalDate.of(2026, 8, 2), LocalDate.of(2026, 8, 1)))
            .isInstanceOf(BusinessException.class).extracting("code").isEqualTo("DASHBOARD_DATE_RANGE_INVALID");
        assertThatThrownBy(() -> service.resolveRange(LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 2)))
            .isInstanceOf(BusinessException.class).extracting("code").isEqualTo("DASHBOARD_DATE_RANGE_TOO_LARGE");
    }

    @Test
    void checksManagerPermissionForSpecifiedProjectBeforeQuerying() {
        when(projects.selectById(41L)).thenReturn(project(41L));
        when(dashboard.aggregate(eq(7L), eq(41L), any(), any(), any())).thenReturn(new DashboardAggregateRow());
        when(dashboard.createdTrend(eq(7L), eq(41L), any(), any())).thenReturn(List.of());
        when(dashboard.closedTrend(eq(7L), eq(41L), any(), any())).thenReturn(List.of());
        when(dashboard.byStatus(eq(7L), eq(41L), any(), any())).thenReturn(List.of());
        when(dashboard.byType(eq(7L), eq(41L), any(), any())).thenReturn(List.of());
        when(dashboard.byPriority(eq(7L), eq(41L), any(), any())).thenReturn(List.of());
        when(dashboard.byAssignee(eq(7L), eq(41L), any(), any(), any())).thenReturn(List.of());
        when(dashboard.overdueTop(eq(7L), eq(41L), any(), any(), any())).thenReturn(List.of());

        service.summary(7L, 41L, LocalDate.of(2026, 8, 18), LocalDate.of(2026, 8, 18));

        verify(access).requireManager(41L, 7L);
    }

    private static issue_rectification_server.project.entity.Project project(long id) {
        var project = new issue_rectification_server.project.entity.Project();
        project.setId(id); project.setName("项目"); project.setCode("P1");
        return project;
    }
}