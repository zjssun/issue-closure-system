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
@RestController @RequestMapping("/api/issues") @Validated
public class IssueController {
 private final IssueService service; public IssueController(IssueService service){this.service=service;}
 @GetMapping("/options") public ApiResponse<IssueOptionsResponse> options(@AuthenticationPrincipal SessionPrincipal p){return ApiResponse.ok(service.options(p.userId()));}
 @PostMapping public ApiResponse<CreateIssueResponse> create(@AuthenticationPrincipal SessionPrincipal p,@Valid @RequestBody CreateIssueRequest r){return ApiResponse.ok(service.create(p.userId(),r));}
 @GetMapping public ApiResponse<IssueListResponse> list(@AuthenticationPrincipal SessionPrincipal p,@RequestParam(defaultValue="1") @Min(1) long page,@RequestParam(defaultValue="20") @Min(1) @Max(100) long pageSize,@RequestParam(required=false) String keyword,@RequestParam(required=false) Long projectId,@RequestParam(required=false) IssueType issueType,@RequestParam(required=false) IssuePriority priority,@RequestParam(required=false) IssueStatus status,@RequestParam(required=false) Long assigneeId,@RequestParam(required=false) Boolean overdue,@RequestParam(required=false) LocalDate createdFrom,@RequestParam(required=false) LocalDate createdTo){return ApiResponse.ok(service.list(p.userId(),page,pageSize,keyword,projectId,issueType,priority,status,assigneeId,overdue,createdFrom,createdTo));}
 @GetMapping("/{issueId}") public ApiResponse<IssueDetailResponse> detail(@AuthenticationPrincipal SessionPrincipal p,@PathVariable Long issueId){return ApiResponse.ok(service.detail(p.userId(),issueId));}
}
