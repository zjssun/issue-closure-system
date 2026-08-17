package issue_rectification_server.issue;

import issue_rectification_server.common.ApiResponse;
import issue_rectification_server.issue.dto.AcceptanceOptionsResponse;
import issue_rectification_server.issue.dto.PendingAcceptanceListResponse;
import issue_rectification_server.issue.entity.IssuePriority;
import issue_rectification_server.issue.entity.IssueType;
import issue_rectification_server.security.SessionPrincipal;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/acceptances")
@Validated
public class AcceptanceController {
    private final AcceptanceService service;

    public AcceptanceController(AcceptanceService service) {
        this.service = service;
    }

    @GetMapping("/options")
    public ApiResponse<AcceptanceOptionsResponse> options(@AuthenticationPrincipal SessionPrincipal principal) {
        return ApiResponse.ok(service.options(principal.userId()));
    }

    @GetMapping("/pending")
    public ApiResponse<PendingAcceptanceListResponse> pending(
        @AuthenticationPrincipal SessionPrincipal principal,
        @RequestParam(defaultValue = "1") @Min(1) long page,
        @RequestParam(defaultValue = "20") @Min(1) @Max(100) long pageSize,
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) Long projectId,
        @RequestParam(required = false) IssueType issueType,
        @RequestParam(required = false) IssuePriority priority) {
        return ApiResponse.ok(service.pending(principal.userId(), page, pageSize, keyword, projectId, issueType, priority));
    }
}
