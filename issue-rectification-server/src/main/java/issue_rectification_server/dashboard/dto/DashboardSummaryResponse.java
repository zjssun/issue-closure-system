package issue_rectification_server.dashboard.dto;

import issue_rectification_server.issue.dto.ProjectSummaryResponse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record DashboardSummaryResponse(OffsetDateTime generatedAt,
                                       LocalDate startDate,
                                       LocalDate endDate,
                                       ProjectSummaryResponse project,
                                       long total,
                                       long pending,
                                       long pendingAcceptance,
                                       long closed,
                                       long overdue,
                                       BigDecimal onTimeClosureRate,
                                       List<DashboardCountItem> byStatus,
                                       List<DashboardCountItem> byType,
                                       List<DashboardCountItem> byPriority,
                                       List<DashboardAssigneeItem> byAssignee,
                                       List<DashboardTrendItem> trend,
                                       List<DashboardOverdueItem> overdueTop) { }
