package issue_rectification_server.project;

import issue_rectification_server.project.entity.ProjectRole;

public interface ProjectAccessService {
    void requireMember(Long projectId, Long userId);
    void requireManager(Long projectId, Long userId);
    void requireRole(Long projectId, Long userId, ProjectRole... roles);
    ProjectRole currentRole(Long projectId, Long userId);
}
