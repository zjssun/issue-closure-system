package issue_rectification_server.project.dto;

import issue_rectification_server.project.entity.ProjectRole;
import issue_rectification_server.project.entity.ProjectStatus;

import java.util.List;

public record ProjectListItemResponse(
    Long id,
    String name,
    String code,
    String description,
    ProjectStatus status,
    ProjectRole currentUserRole,
    List<String> managerNames,
    long memberCount,
    boolean canEdit) { }
