package issue_rectification_server.dashboard.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DashboardAssigneeRow {
    private Long userId;
    private String name;
    private long pending;
    private long pendingAcceptance;
    private long closed;
    private long overdue;
}
