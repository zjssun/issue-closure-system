package issue_rectification_server.issue;

import issue_rectification_server.common.ApiResponse;
import issue_rectification_server.issue.dto.ApproveIssueRequest;
import issue_rectification_server.issue.dto.IssueActionResponse;
import issue_rectification_server.issue.dto.RejectIssueRequest;
import issue_rectification_server.security.SessionPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/issues")
public class IssueAcceptanceController {
    private final AcceptanceService service;

    public IssueAcceptanceController(AcceptanceService service) {
        this.service = service;
    }

    @PostMapping("/{issueId}/approve")
    public ApiResponse<IssueActionResponse> approve(@AuthenticationPrincipal SessionPrincipal principal,
                                                    @PathVariable Long issueId,
                                                    @Valid @RequestBody ApproveIssueRequest request) {
        return ApiResponse.ok(service.approve(principal.userId(), issueId, request));
    }

    @PostMapping("/{issueId}/reject")
    public ApiResponse<IssueActionResponse> reject(@AuthenticationPrincipal SessionPrincipal principal,
                                                   @PathVariable Long issueId,
                                                   @Valid @RequestBody RejectIssueRequest request) {
        return ApiResponse.ok(service.reject(principal.userId(), issueId, request));
    }
}
