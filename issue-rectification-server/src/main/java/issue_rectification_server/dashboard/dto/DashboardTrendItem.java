package issue_rectification_server.dashboard.dto;

import java.time.LocalDate;

public record DashboardTrendItem(LocalDate date, long created, long closed) { }
