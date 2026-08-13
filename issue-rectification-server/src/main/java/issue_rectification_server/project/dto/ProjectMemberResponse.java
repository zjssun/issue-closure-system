package issue_rectification_server.project.dto;

import issue_rectification_server.project.entity.ProjectRole;

import java.time.LocalDateTime;

public record ProjectMemberResponse(
    Long userId,
    String username,
    String displayName,
    ProjectRole projectRole,
    LocalDateTime joinedAt) { }
