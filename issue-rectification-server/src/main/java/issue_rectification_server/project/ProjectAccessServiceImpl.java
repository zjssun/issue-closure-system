package issue_rectification_server.project;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.project.entity.Project;
import issue_rectification_server.project.entity.ProjectMember;
import issue_rectification_server.project.entity.ProjectRole;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Arrays;

@Service
class ProjectAccessServiceImpl implements ProjectAccessService {
    private final ProjectMapper projects;
    private final ProjectMemberMapper members;

    ProjectAccessServiceImpl(ProjectMapper projects, ProjectMemberMapper members) {
        this.projects = projects;
        this.members = members;
    }

    @Override
    public void requireMember(Long projectId, Long userId) {
        requireRole(projectId, userId, ProjectRole.values());
    }

    @Override
    public void requireManager(Long projectId, Long userId) {
        requireRole(projectId, userId, ProjectRole.MANAGER);
    }

    @Override
    public void requireRole(Long projectId, Long userId, ProjectRole... roles) {
        if (projects.selectById(projectId) == null) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND, "项目不存在", HttpStatus.NOT_FOUND);
        }
        ProjectRole currentRole = currentRole(projectId, userId);
        if (currentRole == null || Arrays.stream(roles).noneMatch(role -> role == currentRole)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权访问该项目", HttpStatus.FORBIDDEN);
        }
    }

    @Override
    public ProjectRole currentRole(Long projectId, Long userId) {
        ProjectMember member = members.selectOne(new LambdaQueryWrapper<ProjectMember>()
            .eq(ProjectMember::getProjectId, projectId)
            .eq(ProjectMember::getUserId, userId));
        return member == null ? null : member.getProjectRole();
    }
}
