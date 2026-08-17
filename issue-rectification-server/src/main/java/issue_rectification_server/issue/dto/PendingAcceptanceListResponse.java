package issue_rectification_server.issue.dto;

import java.util.List;

public record PendingAcceptanceListResponse(
    List<PendingAcceptanceItemResponse> items,
    long page,
    long pageSize,
    long total) { }
