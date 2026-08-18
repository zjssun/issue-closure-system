package issue_rectification_server.dashboard.dto;

public record DashboardAssigneeItem(Long userId, String name, long pending,
                                    long pendingAcceptance, long closed, long overdue) { }
