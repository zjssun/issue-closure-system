package issue_rectification_server.project.dto;

import issue_rectification_server.project.entity.ProjectRole;
import issue_rectification_server.project.entity.ProjectStatus;

import java.time.LocalDateTime;
import java.util.List;

public record ProjectDetailResponse(
    Long id,
    String name,
    String code,
    String description,
    ProjectStatus status,
    Long createdBy,
    LocalDateTime createdAt,
    LocalDateTime updatedAt,
    List<String> managerNames,
    long memberCount,
    ProjectRole currentUserRole,
    boolean canEdit,
    boolean canManageMembers) { }
