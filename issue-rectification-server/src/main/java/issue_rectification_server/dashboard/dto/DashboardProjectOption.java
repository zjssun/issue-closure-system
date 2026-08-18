package issue_rectification_server.dashboard.dto;

import issue_rectification_server.project.entity.ProjectStatus;

public record DashboardProjectOption(Long id, String name, String code, ProjectStatus status) { }
