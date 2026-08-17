package issue_rectification_server.project;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.project.dto.AddProjectMemberRequest;
import issue_rectification_server.project.dto.CreateProjectRequest;
import issue_rectification_server.project.dto.UpdateProjectMemberRoleRequest;
import issue_rectification_server.project.dto.UpdateProjectRequest;
import issue_rectification_server.project.entity.Project;
import issue_rectification_server.project.entity.ProjectMember;
import issue_rectification_server.project.entity.ProjectRole;
import issue_rectification_server.project.entity.ProjectStatus;
import issue_rectification_server.user.UserMapper;
import issue_rectification_server.user.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {
    @Mock private ProjectMapper projects;
    @Mock private ProjectMemberMapper members;
    @Mock private UserMapper users;
    @Mock private ProjectAccessService access;
    @Mock private OpenIssueAssignmentChecker openIssueAssignments;
    @Mock private ApplicationEventPublisher events;

    @Test
    void userWithoutAnyProjectMembershipCreatesProjectAndAutomaticallyBecomesManager() {
        ProjectService service = service();
        User creator = user(7L, "creator", "创建人", true);
        Project project = project(101L, "质量整改", "QUALITY-001");
        when(projects.insert(any(Project.class))).thenAnswer(invocation -> {
            Project inserted = invocation.getArgument(0);
            inserted.setId(101L);
            return 1;
        });
        when(projects.selectById(101L)).thenReturn(project);
        when(access.currentRole(101L, 7L)).thenReturn(ProjectRole.MANAGER);
        when(members.selectList(any())).thenReturn(List.of(member(101L, 7L, ProjectRole.MANAGER)));
        when(users.selectById(7L)).thenReturn(creator);

        var response = service.createProject(7L, new CreateProjectRequest("质量整改", "quality-001", "说明"));

        ArgumentCaptor<ProjectMember> memberCaptor = ArgumentCaptor.forClass(ProjectMember.class);
        verify(members).insert(memberCaptor.capture());
        verify(members, never()).selectCount(any());
        assertThat(memberCaptor.getValue().getProjectId()).isEqualTo(101L);
        assertThat(memberCaptor.getValue().getUserId()).isEqualTo(7L);
        assertThat(memberCaptor.getValue().getProjectRole()).isEqualTo(ProjectRole.MANAGER);
        assertThat(response.currentUserRole()).isEqualTo(ProjectRole.MANAGER);
        assertThat(response.code()).isEqualTo("QUALITY-001");
    }

    @Test
    void projectListUsesOnlyCurrentUsersMemberships() {
        ProjectService service = service();
        ProjectMember currentUsersMembership = member(21L, 9L, ProjectRole.MEMBER);
        Project visibleProject = project(21L, "可访问项目", "VISIBLE-001");
        Page<Project> page = new Page<>(1, 10);
        page.setTotal(1);
        page.setRecords(List.of(visibleProject));
        when(members.selectList(any())).thenReturn(List.of(currentUsersMembership));
        when(projects.selectPage(any(Page.class), any(QueryWrapper.class))).thenReturn(page);
        when(access.currentRole(21L, 9L)).thenReturn(ProjectRole.MEMBER);
        var response = service.listProjects(9L, null, 1, 10);

        assertThat(response.total()).isEqualTo(1);
        assertThat(response.items()).extracting(item -> item.id()).containsExactly(21L);
        verify(projects).selectPage(any(Page.class), any(QueryWrapper.class));
    }

    @Test
    void crossProjectDetailAccessIsRejectedByProjectAccessService() {
        ProjectService service = service();
        doThrow(new BusinessException(ErrorCode.FORBIDDEN, "无权访问该项目", org.springframework.http.HttpStatus.FORBIDDEN))
            .when(access).requireMember(31L, 12L);

        assertThatThrownBy(() -> service.getProject(31L, 12L))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.FORBIDDEN);
        verify(projects, never()).selectById(31L);
    }

    @Test
    void addingMemberAlwaysUsesMemberRoleAndPublishesEmailEvent() {
        ProjectService service = service();
        User operator = user(7L, "manager", "项目负责人", true);
        User candidate = user(15L, "zhangsan", "张三", true);
        when(projects.lockById(41L)).thenReturn(project(41L, "项目", "P-041"));
        when(users.selectById(7L)).thenReturn(operator);
        when(users.selectById(15L)).thenReturn(candidate);
        when(members.selectOne(any())).thenReturn(null);

        var response = service.addMember(41L, 7L, new AddProjectMemberRequest(15L));

        ArgumentCaptor<ProjectMember> memberCaptor = ArgumentCaptor.forClass(ProjectMember.class);
        verify(members).insert(memberCaptor.capture());
        assertThat(memberCaptor.getValue().getProjectRole()).isEqualTo(ProjectRole.MEMBER);
        assertThat(response.projectRole()).isEqualTo(ProjectRole.MEMBER);
        verify(access).requireManager(41L, 7L);

        ArgumentCaptor<ProjectMemberMailEvent> eventCaptor = ArgumentCaptor.forClass(ProjectMemberMailEvent.class);
        verify(events).publishEvent(eventCaptor.capture());
        ProjectMemberMailEvent event = eventCaptor.getValue();
        assertThat(event.type()).isEqualTo(ProjectMemberMailEvent.Type.ADDED);
        assertThat(event.projectId()).isEqualTo(41L);
        assertThat(event.projectName()).isEqualTo("项目");
        assertThat(event.operatorUserId()).isEqualTo(7L);
        assertThat(event.operatorName()).isEqualTo("项目负责人");
        assertThat(event.recipientUserId()).isEqualTo(15L);
        assertThat(event.recipientEmail()).isEqualTo("zhangsan@example.test");
    }

    @Test
    void duplicateMemberProducesConflictCode() {
        ProjectService service = service();
        when(projects.lockById(41L)).thenReturn(project(41L, "项目", "P-041"));
        when(users.selectById(7L)).thenReturn(user(7L, "manager", "项目负责人", true));
        when(users.selectById(15L)).thenReturn(user(15L, "zhangsan", "张三", true));
        when(members.selectOne(any())).thenReturn(member(41L, 15L, ProjectRole.MEMBER));

        assertThatThrownBy(() -> service.addMember(41L, 7L, new AddProjectMemberRequest(15L)))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.PROJECT_MEMBER_ALREADY_EXISTS);
        verify(members, never()).insert(any(ProjectMember.class));
    }

    @Test
    void removingMemberPublishesEmailEvent() {
        ProjectService service = service();
        User operator = user(7L, "manager", "项目负责人", true);
        User target = user(16L, "lisi", "李四", true);
        ProjectMember membership = member(41L, 16L, ProjectRole.MEMBER);
        when(projects.lockById(41L)).thenReturn(project(41L, "房屋漏水排查", "P-041"));
        when(users.selectById(7L)).thenReturn(operator);
        when(users.selectById(16L)).thenReturn(target);
        when(members.selectOne(any())).thenReturn(membership);
        when(openIssueAssignments.hasOpenAssignedIssues(41L, 16L)).thenReturn(false);

        service.removeMember(41L, 7L, 16L);

        verify(members).deleteById(membership.getId());
        ArgumentCaptor<ProjectMemberMailEvent> eventCaptor = ArgumentCaptor.forClass(ProjectMemberMailEvent.class);
        verify(events).publishEvent(eventCaptor.capture());
        ProjectMemberMailEvent event = eventCaptor.getValue();
        assertThat(event.type()).isEqualTo(ProjectMemberMailEvent.Type.REMOVED);
        assertThat(event.projectId()).isEqualTo(41L);
        assertThat(event.projectName()).isEqualTo("房屋漏水排查");
        assertThat(event.operatorName()).isEqualTo("项目负责人");
        assertThat(event.recipientUserId()).isEqualTo(16L);
        assertThat(event.recipientEmail()).isEqualTo("lisi@example.test");
    }

    @Test
    void memberWithoutVerifiedEmailDoesNotPublishEmailEvent() {
        ProjectService service = service();
        User operator = user(7L, "manager", "项目负责人", true);
        User candidate = user(15L, "zhangsan", "张三", true);
        candidate.setEmailVerifiedAt(null);
        when(projects.lockById(41L)).thenReturn(project(41L, "项目", "P-041"));
        when(users.selectById(7L)).thenReturn(operator);
        when(users.selectById(15L)).thenReturn(candidate);
        when(members.selectOne(any())).thenReturn(null);

        service.addMember(41L, 7L, new AddProjectMemberRequest(15L));

        verify(members).insert(any(ProjectMember.class));
        verify(events, never()).publishEvent(any());
    }
    @Test
    void ordinaryMemberCannotEditProject() {
        ProjectService service = service();
        doThrow(new BusinessException(ErrorCode.FORBIDDEN, "无权访问该项目", org.springframework.http.HttpStatus.FORBIDDEN))
            .when(access).requireManager(41L, 15L);

        assertThatThrownBy(() -> service.updateProject(41L, 15L,
            new UpdateProjectRequest("项目", null, ProjectStatus.ACTIVE)))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.FORBIDDEN);
        verify(projects, never()).selectById(41L);
    }

    @Test
    void ordinaryMemberCannotInviteProjectMembers() {
        ProjectService service = service();
        when(projects.lockById(41L)).thenReturn(project(41L, "项目", "P-041"));
        doThrow(new BusinessException(ErrorCode.FORBIDDEN, "无权访问该项目", org.springframework.http.HttpStatus.FORBIDDEN))
            .when(access).requireManager(41L, 15L);

        assertThatThrownBy(() -> service.addMember(41L, 15L, new AddProjectMemberRequest(16L)))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.FORBIDDEN);
        verify(users, never()).selectById(16L);
    }

    @Test
    void ordinaryMemberCannotConfigureProjectMemberRoles() {
        ProjectService service = service();
        when(projects.lockById(41L)).thenReturn(project(41L, "项目", "P-041"));
        doThrow(new BusinessException(ErrorCode.FORBIDDEN, "无权访问该项目", org.springframework.http.HttpStatus.FORBIDDEN))
            .when(access).requireManager(41L, 15L);

        assertThatThrownBy(() -> service.updateMemberRole(41L, 15L, 16L,
            new UpdateProjectMemberRoleRequest("RECTIFIER")))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.FORBIDDEN);
        verify(members, never()).updateById(any(ProjectMember.class));
    }

    @Test
    void ordinaryMemberCannotManageProjectMembers() {
        ProjectService service = service();
        when(projects.lockById(41L)).thenReturn(project(41L, "项目", "P-041"));
        doThrow(new BusinessException(ErrorCode.FORBIDDEN, "无权访问该项目", org.springframework.http.HttpStatus.FORBIDDEN))
            .when(access).requireManager(41L, 15L);

        assertThatThrownBy(() -> service.removeMember(41L, 15L, 16L))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.FORBIDDEN);
        verify(members, never()).deleteById(org.mockito.ArgumentMatchers.<java.io.Serializable>any());
    }

    @Test
    void managerCanSoftDeleteProject() {
        ProjectService service = service();
        when(projects.lockById(41L)).thenReturn(project(41L, "项目", "P-041"));

        service.deleteProject(41L, 7L);

        verify(access).requireManager(41L, 7L);
        verify(projects).deleteById(41L);
        verify(members, never()).delete(any());
    }

    @Test
    void nonManagerCannotDeleteProject() {
        ProjectService service = service();
        when(projects.lockById(41L)).thenReturn(project(41L, "项目", "P-041"));
        doThrow(new BusinessException(ErrorCode.FORBIDDEN, "无权访问该项目", org.springframework.http.HttpStatus.FORBIDDEN))
            .when(access).requireManager(41L, 15L);

        assertThatThrownBy(() -> service.deleteProject(41L, 15L))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.FORBIDDEN);
        verify(projects, never()).deleteById(org.mockito.ArgumentMatchers.<java.io.Serializable>any());
    }

    @Test
    void changingRoleUpdatesOnlyTheTargetProjectMembership() {
        ProjectService service = service();
        ProjectMember targetMembership = member(41L, 15L, ProjectRole.MEMBER);
        targetMembership.setId(901L);
        when(projects.lockById(41L)).thenReturn(project(41L, "项目", "P-041"));
        when(members.selectOne(any())).thenReturn(targetMembership);
        when(users.selectById(15L)).thenReturn(user(15L, "zhangsan", "张三", true));

        service.updateMemberRole(41L, 7L, 15L, new UpdateProjectMemberRoleRequest("RECTIFIER"));

        assertThat(targetMembership.getProjectId()).isEqualTo(41L);
        assertThat(targetMembership.getProjectRole()).isEqualTo(ProjectRole.RECTIFIER);
        verify(members).updateById(targetMembership);
        verify(users, never()).updateById(any(User.class));
    }

    @Test
    void cannotDowngradeLastManager() {
        ProjectService service = service();
        when(projects.lockById(41L)).thenReturn(project(41L, "项目", "P-041"));
        when(members.selectOne(any())).thenReturn(member(41L, 7L, ProjectRole.MANAGER));
        when(members.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.updateMemberRole(41L, 7L, 7L, new UpdateProjectMemberRoleRequest("MEMBER")))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.LAST_PROJECT_MANAGER_REQUIRED);
        verify(members, never()).updateById(any(ProjectMember.class));
    }

    @Test
    void managerCanFindInvitationCandidateByExactUsername() {
        ProjectService service = service();
        User candidate = user(16L, "lisi", "李四", true);
        when(users.selectList(any())).thenReturn(List.of(candidate));
        when(members.selectOne(any())).thenReturn(null);

        var response = service.findMemberCandidates(41L, 7L, "lisi");

        assertThat(response).extracting(item -> item.userId()).containsExactly(16L);
        verify(access).requireManager(41L, 7L);
    }

    @Test
    void managerCanFindInvitationCandidateByExactEmailIgnoringEmailCase() {
        ProjectService service = service();
        User candidate = user(16L, "lisi", "李四", true);
        when(users.selectList(any())).thenReturn(List.of(candidate));
        when(members.selectOne(any())).thenReturn(null);

        var response = service.findMemberCandidates(41L, 7L, "LISI@EXAMPLE.TEST");

        assertThat(response).extracting(item -> item.userId()).containsExactly(16L);
        verify(access).requireManager(41L, 7L);
    }

    @Test
    void candidatesExcludeDisabledAndAlreadyJoinedAccounts() {
        ProjectService service = service();
        when(users.selectList(any())).thenReturn(List.of());

        var disabled = service.findMemberCandidates(41L, 7L, "zhangsan");

        assertThat(disabled).isEmpty();
        when(users.selectList(any())).thenReturn(List.of(user(16L, "lisi", "李四", true)));
        when(members.selectOne(any())).thenReturn(member(41L, 16L, ProjectRole.MEMBER));

        var joined = service.findMemberCandidates(41L, 7L, "lisi");

        assertThat(joined).isEmpty();
        verify(access, org.mockito.Mockito.times(2)).requireManager(41L, 7L);
    }

    @Test
    void projectContainingAnyIssueCannotBeDeleted() {
        ProjectService service = service();
        when(projects.lockById(41L)).thenReturn(project(41L, "项目", "P-041"));
        when(openIssueAssignments.hasAnyIssues(41L)).thenReturn(true);

        assertThatThrownBy(() -> service.deleteProject(41L, 7L))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.PROJECT_HAS_ISSUES);

        verify(projects, never()).deleteById(org.mockito.ArgumentMatchers.<java.io.Serializable>any());
    }
    private ProjectService service() {
        return new ProjectService(projects, members, users, access, openIssueAssignments, events);
    }

    private static Project project(Long id, String name, String code) {
        Project project = new Project();
        project.setId(id);
        project.setName(name);
        project.setCode(code);
        project.setStatus(ProjectStatus.ACTIVE);
        project.setCreatedBy(7L);
        return project;
    }

    private static ProjectMember member(Long projectId, Long userId, ProjectRole role) {
        ProjectMember member = new ProjectMember();
        member.setId(projectId * 100 + userId);
        member.setProjectId(projectId);
        member.setUserId(userId);
        member.setProjectRole(role);
        member.setJoinedAt(LocalDateTime.of(2026, 8, 12, 10, 0));
        return member;
    }

    private static User user(Long id, String username, String displayName, boolean enabled) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setEmail(username + "@example.test");
        user.setDisplayName(displayName);
        user.setEmailVerifiedAt(LocalDateTime.of(2026, 8, 1, 10, 0));
        user.setEnabled(enabled);
        return user;
    }
}
