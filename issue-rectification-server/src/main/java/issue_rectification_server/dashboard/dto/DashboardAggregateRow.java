package issue_rectification_server.dashboard.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DashboardAggregateRow {
    private long total;
    private long pending;
    private long pendingAcceptance;
    private long closed;
    private long overdue;
    private long onTimeClosed;
    private long closedWithDue;
}
