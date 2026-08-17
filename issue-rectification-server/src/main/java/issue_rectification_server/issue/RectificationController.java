package issue_rectification_server.issue;

import issue_rectification_server.common.ApiResponse;
import issue_rectification_server.issue.dto.MyRectificationListResponse;
import issue_rectification_server.issue.entity.IssueStatus;
import issue_rectification_server.security.SessionPrincipal;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/rectifications")
@Validated
public class RectificationController {
    private final IssueWorkflowService workflow;

    public RectificationController(IssueWorkflowService workflow) {
        this.workflow = workflow;
    }

    @GetMapping("/mine")
    public ApiResponse<MyRectificationListResponse> mine(@AuthenticationPrincipal SessionPrincipal principal,
                                                         @RequestParam(defaultValue = "1") @Min(1) long page,
                                                         @RequestParam(defaultValue = "20") @Min(1) @Max(100) long pageSize,
                                                         @RequestParam(required = false) String keyword,
                                                         @RequestParam(required = false) Long projectId,
                                                         @RequestParam(required = false) IssueStatus status,
                                                         @RequestParam(required = false) Boolean overdue) {
        return ApiResponse.ok(workflow.mine(principal.userId(), page, pageSize, keyword, projectId, status, overdue));
    }
}