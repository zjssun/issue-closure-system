package issue_rectification_server.issue;

import issue_rectification_server.common.ApiResponse;
import issue_rectification_server.issue.dto.*;
import issue_rectification_server.issue.entity.*;
import issue_rectification_server.security.SessionPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/issues")
@Validated
public class IssueController {
    private final IssueService service;
    private final IssueWorkflowService workflow;

    public IssueController(IssueService service, IssueWorkflowService workflow) {
        this.service = service;
        this.workflow = workflow;
    }

    @GetMapping("/options")
    public ApiResponse<IssueOptionsResponse> options(@AuthenticationPrincipal SessionPrincipal principal) {
        return ApiResponse.ok(service.options(principal.userId()));
    }

    @PostMapping
    public ApiResponse<CreateIssueResponse> create(@AuthenticationPrincipal SessionPrincipal principal,
                                                    @Valid @RequestBody CreateIssueRequest request) {
        return ApiResponse.ok(service.create(principal.userId(), request));
    }

    @GetMapping
    public ApiResponse<IssueListResponse> list(@AuthenticationPrincipal SessionPrincipal principal,
                                               @RequestParam(defaultValue = "1") @Min(1) long page,
                                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) long pageSize,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) Long projectId,
                                               @RequestParam(required = false) IssueType issueType,
                                               @RequestParam(required = false) IssuePriority priority,
                                               @RequestParam(required = false) IssueStatus status,
                                               @RequestParam(required = false) Long assigneeId,
                                               @RequestParam(required = false) Boolean overdue,
                                               @RequestParam(required = false) LocalDate createdFrom,
                                               @RequestParam(required = false) LocalDate createdTo) {
        return ApiResponse.ok(service.list(principal.userId(), page, pageSize, keyword, projectId, issueType,
            priority, status, assigneeId, overdue, createdFrom, createdTo));
    }

    @GetMapping("/{issueId}")
    public ApiResponse<IssueDetailResponse> detail(@AuthenticationPrincipal SessionPrincipal principal,
                                                   @PathVariable Long issueId) {
        return ApiResponse.ok(service.detail(principal.userId(), issueId));
    }

    @GetMapping("/{issueId}/timeline")
    public ApiResponse<List<ActionRecordResponse>> timeline(@AuthenticationPrincipal SessionPrincipal principal,
                                                             @PathVariable Long issueId) {
        return ApiResponse.ok(service.timeline(principal.userId(), issueId));
    }

    @GetMapping("/{issueId}/assignee-options")
    public ApiResponse<List<AssigneeOptionResponse>> assigneeOptions(@AuthenticationPrincipal SessionPrincipal principal,
                                                                     @PathVariable Long issueId) {
        return ApiResponse.ok(workflow.assigneeOptions(principal.userId(), issueId));
    }

    @PostMapping("/{issueId}/assign")
    public ApiResponse<IssueActionResponse> assign(@AuthenticationPrincipal SessionPrincipal principal,
                                                   @PathVariable Long issueId,
                                                   @Valid @RequestBody AssignIssueRequest request) {
        return ApiResponse.ok(workflow.assign(principal.userId(), issueId, request));
    }

    @PostMapping("/{issueId}/start")
    public ApiResponse<IssueActionResponse> start(@AuthenticationPrincipal SessionPrincipal principal,
                                                  @PathVariable Long issueId,
                                                  @Valid @RequestBody StartRectificationRequest request) {
        return ApiResponse.ok(workflow.start(principal.userId(), issueId, request));
    }

    @PostMapping("/{issueId}/submit")
    public ApiResponse<IssueActionResponse> submit(@AuthenticationPrincipal SessionPrincipal principal,
                                                   @PathVariable Long issueId,
                                                   @Valid @RequestBody SubmitRectificationRequest request) {
        return ApiResponse.ok(workflow.submit(principal.userId(), issueId, request));
    }
}