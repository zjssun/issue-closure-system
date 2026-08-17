package issue_rectification_server.issue.dto;

import java.util.List;

public record MyRectificationListResponse(List<MyRectificationItemResponse> items, long page, long pageSize, long total) { }