package issue_rectification_server.project;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.project.dto.AddProjectMemberRequest;
import issue_rectification_server.project.dto.CreateProjectRequest;
import issue_rectification_server.project.dto.ProjectDetailResponse;
import issue_rectification_server.project.dto.ProjectListItemResponse;
import issue_rectification_server.project.dto.ProjectListResponse;
import issue_rectification_server.project.dto.ProjectMemberCandidateResponse;
import issue_rectification_server.project.dto.ProjectMemberResponse;
import issue_rectification_server.project.dto.UpdateProjectMemberRoleRequest;
import issue_rectification_server.project.dto.UpdateProjectRequest;
import issue_rectification_server.project.entity.Project;
import issue_rectification_server.project.entity.ProjectMember;
import issue_rectification_server.project.entity.ProjectRole;
import issue_rectification_server.project.entity.ProjectStatus;
import issue_rectification_server.user.UserMapper;
import issue_rectification_server.user.entity.User;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class ProjectService {
    private final ProjectMapper projects;
    private final ProjectMemberMapper members;
    private final UserMapper users;
    private final ProjectAccessService access;
    private final OpenIssueAssignmentChecker openIssueAssignments;
    private final ApplicationEventPublisher events;

    public ProjectService(ProjectMapper projects, ProjectMemberMapper members, UserMapper users,
                          ProjectAccessService access, OpenIssueAssignmentChecker openIssueAssignments,
                          ApplicationEventPublisher events) {
        this.projects = projects;
        this.members = members;
        this.users = users;
        this.access = access;
        this.openIssueAssignments = openIssueAssignments;
        this.events = events;
    }

    public ProjectListResponse listProjects(Long userId, String keyword, long page, long pageSize) {
        List<Long> projectIds = members.selectList(new QueryWrapper<ProjectMember>()
                .select("project_id")
                .eq("user_id", userId))
            .stream().map(ProjectMember::getProjectId).toList();
        if (projectIds.isEmpty()) {
            return new ProjectListResponse(List.of(), page, pageSize, 0);
        }

        QueryWrapper<Project> query = new QueryWrapper<Project>()
            .in("id", projectIds)
            .orderByDesc("updated_at")
            .orderByDesc("id");
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        if (!normalizedKeyword.isEmpty()) {
            query.and(wrapper -> wrapper.like("name", normalizedKeyword).or().like("code", normalizedKeyword));
        }
        Page<Project> result = projects.selectPage(new Page<>(page, pageSize), query);
        List<ProjectListItemResponse> items = result.getRecords().stream().map(project -> toListItem(project, userId)).toList();
        return new ProjectListResponse(items, result.getCurrent(), result.getSize(), result.getTotal());
    }

    @Transactional
    public ProjectDetailResponse createProject(Long userId, CreateProjectRequest request) {
        Project project = new Project();
        project.setName(request.name().trim());
        project.setCode(normalizeCode(request.code()));
        project.setDescription(trimToNull(request.description()));
        project.setStatus(ProjectStatus.ACTIVE);
        project.setCreatedBy(userId);
        try {
            projects.insert(project);
        } catch (DataIntegrityViolationException exception) {
            throw projectCodeConflict();
        }

        ProjectMember creator = new ProjectMember();
        creator.setProjectId(project.getId());
        creator.setUserId(userId);
        creator.setProjectRole(ProjectRole.MANAGER);
        members.insert(creator);
        return detail(project.getId(), userId);
    }

    public ProjectDetailResponse getProject(Long projectId, Long userId) {
        access.requireMember(projectId, userId);
        return detail(projectId, userId);
    }

    @Transactional
    public ProjectDetailResponse updateProject(Long projectId, Long userId, UpdateProjectRequest request) {
        access.requireManager(projectId, userId);
        Project project = requiredProject(projectId);
        project.setName(request.name().trim());
        project.setDescription(trimToNull(request.description()));
        project.setStatus(request.status());
        projects.updateById(project);
        return detail(projectId, userId);
    }

    @Transactional
    public void deleteProject(Long projectId, Long userId) {
        Project project = lockProject(projectId);
        access.requireManager(projectId, userId);
        if (openIssueAssignments.hasAnyIssues(projectId)) {
            throw new BusinessException(ErrorCode.PROJECT_HAS_ISSUES, "项目已存在问题，不能删除", HttpStatus.CONFLICT);
        }
        projects.deleteById(project.getId());
    }

    public List<ProjectMemberResponse> listMembers(Long projectId, Long userId) {
        access.requireMember(projectId, userId);
        return memberEntities(projectId).stream().map(this::toMemberResponse).toList();
    }

    public List<ProjectMemberCandidateResponse> findMemberCandidates(Long projectId, Long userId, String identifier) {
        access.requireManager(projectId, userId);
        String value = identifier == null ? "" : identifier.trim();
        if (value.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "请输入完整账号或邮箱", HttpStatus.BAD_REQUEST);
        }
        String normalizedEmail = value.toLowerCase(Locale.ROOT);
        List<User> candidates = users.selectList(new LambdaQueryWrapper<User>()
            .eq(User::getEnabled, true)
            .and(query -> query.eq(User::getUsername, value).or().eq(User::getEmail, normalizedEmail)));
        if (candidates.size() != 1 || findMember(projectId, candidates.getFirst().getId()) != null) {
            return List.of();
        }
        User candidate = candidates.getFirst();
        return List.of(new ProjectMemberCandidateResponse(candidate.getId(), candidate.getUsername(), candidate.getDisplayName()));
    }

    @Transactional
    public ProjectMemberResponse addMember(Long projectId, Long currentUserId, AddProjectMemberRequest request) {
        Project project = lockProject(projectId);
        access.requireManager(projectId, currentUserId);
        User operator = requiredUser(currentUserId);
        User user = users.selectById(request.userId());
        if (user == null || !Boolean.TRUE.equals(user.getEnabled())) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND, "可添加账号不存在", HttpStatus.NOT_FOUND);
        }
        if (findMember(projectId, user.getId()) != null) {
            throw new BusinessException(ErrorCode.PROJECT_MEMBER_ALREADY_EXISTS, "该账号已加入项目", HttpStatus.CONFLICT);
        }
        ProjectMember member = new ProjectMember();
        member.setProjectId(projectId);
        member.setUserId(user.getId());
        member.setProjectRole(ProjectRole.MEMBER);
        try {
            members.insert(member);
        } catch (DataIntegrityViolationException exception) {
            throw new BusinessException(ErrorCode.PROJECT_MEMBER_ALREADY_EXISTS, "该账号已加入项目", HttpStatus.CONFLICT);
        }
        publishMemberMailEvent(ProjectMemberMailEvent.Type.ADDED, project, operator, user);
        return new ProjectMemberResponse(user.getId(), user.getUsername(), user.getDisplayName(), ProjectRole.MEMBER, member.getJoinedAt());
    }

    @Transactional
    public ProjectMemberResponse updateMemberRole(Long projectId, Long currentUserId, Long targetUserId,
                                                   UpdateProjectMemberRoleRequest request) {
        lockProject(projectId);
        access.requireManager(projectId, currentUserId);
        ProjectMember member = requiredMember(projectId, targetUserId);
        ProjectRole nextRole = parseRole(request.projectRole());
        if (member.getProjectRole() == nextRole) return toMemberResponse(member);
        if (member.getProjectRole() == ProjectRole.MANAGER && nextRole != ProjectRole.MANAGER && managerCount(projectId) <= 1) {
            throw new BusinessException(ErrorCode.LAST_PROJECT_MANAGER_REQUIRED, "项目至少需要保留一名负责人", HttpStatus.CONFLICT);
        }
        if (member.getProjectRole() == ProjectRole.RECTIFIER && nextRole != ProjectRole.RECTIFIER
            && openIssueAssignments.hasOpenAssignedIssues(projectId, targetUserId)) {
            throw new BusinessException(ErrorCode.MEMBER_HAS_OPEN_ISSUES, "该成员仍负责未关闭问题，不能调整角色", HttpStatus.CONFLICT);
        }
        member.setProjectRole(nextRole);
        members.updateById(member);
        return toMemberResponse(member);
    }

    @Transactional
    public void removeMember(Long projectId, Long currentUserId, Long targetUserId) {
        Project project = lockProject(projectId);
        access.requireManager(projectId, currentUserId);
        User operator = requiredUser(currentUserId);
        User targetUser = users.selectById(targetUserId);
        ProjectMember member = requiredMember(projectId, targetUserId);
        if (member.getProjectRole() == ProjectRole.MANAGER && managerCount(projectId) <= 1) {
            throw new BusinessException(ErrorCode.LAST_PROJECT_MANAGER_REQUIRED, "项目至少需要保留一名负责人", HttpStatus.CONFLICT);
        }
        if (openIssueAssignments.hasOpenAssignedIssues(projectId, targetUserId)) {
            throw new BusinessException(ErrorCode.MEMBER_HAS_OPEN_ISSUES, "该成员仍负责未关闭问题，不能移除", HttpStatus.CONFLICT);
        }
        members.deleteById(member.getId());
        publishMemberMailEvent(ProjectMemberMailEvent.Type.REMOVED, project, operator, targetUser);
    }

    private ProjectDetailResponse detail(Long projectId, Long userId) {
        Project project = requiredProject(projectId);
        ProjectRole currentRole = access.currentRole(projectId, userId);
        boolean manager = currentRole == ProjectRole.MANAGER;
        List<ProjectMember> memberList = memberEntities(projectId);
        return new ProjectDetailResponse(project.getId(), project.getName(), project.getCode(), project.getDescription(),
            project.getStatus(), project.getCreatedBy(), project.getCreatedAt(), project.getUpdatedAt(),
            managerNames(memberList), memberList.size(), currentRole, manager, manager);
    }

    private ProjectListItemResponse toListItem(Project project, Long userId) {
        List<ProjectMember> memberList = memberEntities(project.getId());
        ProjectRole currentRole = access.currentRole(project.getId(), userId);
        boolean manager = currentRole == ProjectRole.MANAGER;
        return new ProjectListItemResponse(project.getId(), project.getName(), project.getCode(), project.getDescription(),
            project.getStatus(), currentRole, managerNames(memberList), memberList.size(), manager);
    }

    private List<ProjectMember> memberEntities(Long projectId) {
        List<ProjectMember> result = new ArrayList<>(members.selectList(new LambdaQueryWrapper<ProjectMember>()
            .eq(ProjectMember::getProjectId, projectId)));
        result.sort(Comparator.comparingInt((ProjectMember member) -> roleOrder(member.getProjectRole()))
            .thenComparing(ProjectMember::getJoinedAt, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(ProjectMember::getId));
        return result;
    }

    private List<String> managerNames(List<ProjectMember> memberList) {
        return memberList.stream().filter(member -> member.getProjectRole() == ProjectRole.MANAGER)
            .map(member -> users.selectById(member.getUserId()))
            .filter(user -> user != null)
            .map(User::getDisplayName)
            .toList();
    }

    private ProjectMemberResponse toMemberResponse(ProjectMember member) {
        User user = users.selectById(member.getUserId());
        if (user == null) {
            throw new BusinessException(ErrorCode.PROJECT_MEMBER_NOT_FOUND, "项目成员不存在", HttpStatus.NOT_FOUND);
        }
        return new ProjectMemberResponse(user.getId(), user.getUsername(), user.getDisplayName(), member.getProjectRole(), member.getJoinedAt());
    }

    private void publishMemberMailEvent(ProjectMemberMailEvent.Type type, Project project, User operator, User recipient) {
        if (recipient == null || !canReceiveBusinessMail(recipient)) return;
        events.publishEvent(new ProjectMemberMailEvent(type, project.getId(), project.getName(),
            operator.getId(), displayName(operator), recipient.getId(), recipient.getEmail(), LocalDateTime.now()));
    }

    private User requiredUser(Long userId) {
        User user = users.selectById(userId);
        if (user == null) throw new BusinessException(ErrorCode.USER_NOT_FOUND, "用户不存在", HttpStatus.NOT_FOUND);
        return user;
    }

    private static boolean canReceiveBusinessMail(User user) {
        return Boolean.TRUE.equals(user.getEnabled()) && user.getEmailVerifiedAt() != null
            && user.getEmail() != null && !user.getEmail().isBlank();
    }

    private static String displayName(User user) {
        String name = trimToNull(user.getDisplayName());
        return name == null ? user.getUsername() : name;
    }

    private Project requiredProject(Long projectId) {
        Project project = projects.selectById(projectId);
        if (project == null) throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND, "项目不存在", HttpStatus.NOT_FOUND);
        return project;
    }

    private Project lockProject(Long projectId) {
        Project project = projects.lockById(projectId);
        if (project == null) throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND, "项目不存在", HttpStatus.NOT_FOUND);
        return project;
    }

    private ProjectMember findMember(Long projectId, Long userId) {
        return members.selectOne(new LambdaQueryWrapper<ProjectMember>()
            .eq(ProjectMember::getProjectId, projectId)
            .eq(ProjectMember::getUserId, userId));
    }

    private ProjectMember requiredMember(Long projectId, Long userId) {
        ProjectMember member = findMember(projectId, userId);
        if (member == null) throw new BusinessException(ErrorCode.PROJECT_MEMBER_NOT_FOUND, "项目成员不存在", HttpStatus.NOT_FOUND);
        return member;
    }

    private long managerCount(Long projectId) {
        return members.selectCount(new LambdaQueryWrapper<ProjectMember>()
            .eq(ProjectMember::getProjectId, projectId)
            .eq(ProjectMember::getProjectRole, ProjectRole.MANAGER));
    }

    private static int roleOrder(ProjectRole role) {
        return switch (role) {
            case MANAGER -> 0;
            case RECTIFIER -> 1;
            case MEMBER -> 2;
        };
    }

    private static String normalizeCode(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static ProjectRole parseRole(String value) {
        try {
            return ProjectRole.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(ErrorCode.INVALID_PROJECT_ROLE, "项目角色不正确", HttpStatus.BAD_REQUEST);
        }
    }

    private static BusinessException projectCodeConflict() {
        return new BusinessException(ErrorCode.PROJECT_CODE_ALREADY_EXISTS, "项目编码已存在", HttpStatus.CONFLICT);
    }
}
