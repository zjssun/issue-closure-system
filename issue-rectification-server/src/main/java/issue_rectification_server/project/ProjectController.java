package issue_rectification_server.project;

import issue_rectification_server.common.ApiResponse;
import issue_rectification_server.project.dto.AddProjectMemberRequest;
import issue_rectification_server.project.dto.CreateProjectRequest;
import issue_rectification_server.project.dto.ProjectDetailResponse;
import issue_rectification_server.project.dto.ProjectListResponse;
import issue_rectification_server.project.dto.ProjectMemberCandidateResponse;
import issue_rectification_server.project.dto.ProjectMemberResponse;
import issue_rectification_server.project.dto.UpdateProjectMemberRoleRequest;
import issue_rectification_server.project.dto.UpdateProjectRequest;
import issue_rectification_server.security.SessionPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/projects")
public class ProjectController {
    private final ProjectService projects;

    public ProjectController(ProjectService projects) {
        this.projects = projects;
    }

    @GetMapping
    public ApiResponse<ProjectListResponse> list(
        @AuthenticationPrincipal SessionPrincipal principal,
        @RequestParam(required = false) String keyword,
        @RequestParam(defaultValue = "1") @Min(value = 1, message = "页码必须从 1 开始") long page,
        @RequestParam(defaultValue = "10") @Min(value = 1, message = "每页数量必须大于 0") @Max(value = 100, message = "每页数量不能超过 100") long pageSize) {
        return ApiResponse.ok(projects.listProjects(principal.userId(), keyword, page, pageSize));
    }

    @PostMapping
    public ApiResponse<ProjectDetailResponse> create(@AuthenticationPrincipal SessionPrincipal principal,
                                                      @Valid @RequestBody CreateProjectRequest request) {
        return ApiResponse.ok(projects.createProject(principal.userId(), request));
    }

    @GetMapping("/{projectId}")
    public ApiResponse<ProjectDetailResponse> detail(@AuthenticationPrincipal SessionPrincipal principal,
                                                      @PathVariable Long projectId) {
        return ApiResponse.ok(projects.getProject(projectId, principal.userId()));
    }

    @PutMapping("/{projectId}")
    public ApiResponse<ProjectDetailResponse> update(@AuthenticationPrincipal SessionPrincipal principal,
                                                      @PathVariable Long projectId,
                                                      @Valid @RequestBody UpdateProjectRequest request) {
        return ApiResponse.ok(projects.updateProject(projectId, principal.userId(), request));
    }

    @DeleteMapping("/{projectId}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal SessionPrincipal principal,
                                    @PathVariable Long projectId) {
        projects.deleteProject(projectId, principal.userId());
        return ApiResponse.ok(null);
    }

    @GetMapping("/{projectId}/members")
    public ApiResponse<List<ProjectMemberResponse>> members(@AuthenticationPrincipal SessionPrincipal principal,
                                                            @PathVariable Long projectId) {
        return ApiResponse.ok(projects.listMembers(projectId, principal.userId()));
    }

    @GetMapping("/{projectId}/member-candidates")
    public ApiResponse<List<ProjectMemberCandidateResponse>> candidates(@AuthenticationPrincipal SessionPrincipal principal,
                                                                         @PathVariable Long projectId,
                                                                         @RequestParam String identifier) {
        return ApiResponse.ok(projects.findMemberCandidates(projectId, principal.userId(), identifier));
    }

    @PostMapping("/{projectId}/members")
    public ApiResponse<ProjectMemberResponse> addMember(@AuthenticationPrincipal SessionPrincipal principal,
                                                        @PathVariable Long projectId,
                                                        @Valid @RequestBody AddProjectMemberRequest request) {
        return ApiResponse.ok(projects.addMember(projectId, principal.userId(), request));
    }

    @PutMapping("/{projectId}/members/{userId}/role")
    public ApiResponse<ProjectMemberResponse> updateMemberRole(@AuthenticationPrincipal SessionPrincipal principal,
                                                                @PathVariable Long projectId,
                                                                @PathVariable Long userId,
                                                                @Valid @RequestBody UpdateProjectMemberRoleRequest request) {
        return ApiResponse.ok(projects.updateMemberRole(projectId, principal.userId(), userId, request));
    }

    @DeleteMapping("/{projectId}/members/{userId}")
    public ApiResponse<Void> removeMember(@AuthenticationPrincipal SessionPrincipal principal,
                                          @PathVariable Long projectId,
                                          @PathVariable Long userId) {
        projects.removeMember(projectId, principal.userId(), userId);
        return ApiResponse.ok(null);
    }
}
