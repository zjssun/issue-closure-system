package issue_rectification_server.project.dto;

import java.util.List;

public record ProjectListResponse(
    List<ProjectListItemResponse> items,
    long page,
    long pageSize,
    long total) { }
