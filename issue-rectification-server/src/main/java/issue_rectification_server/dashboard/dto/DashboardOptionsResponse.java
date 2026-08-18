package issue_rectification_server.dashboard.dto;

import java.time.LocalDate;
import java.util.List;

public record DashboardOptionsResponse(List<DashboardProjectOption> managerProjects,
                                       LocalDate defaultStartDate,
                                       LocalDate defaultEndDate,
                                       int maxRangeDays) { }
