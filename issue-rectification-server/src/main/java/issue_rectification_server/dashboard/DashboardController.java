package issue_rectification_server.dashboard;

import issue_rectification_server.common.ApiResponse;
import issue_rectification_server.dashboard.dto.DashboardOptionsResponse;
import issue_rectification_server.dashboard.dto.DashboardSummaryResponse;
import issue_rectification_server.security.SessionPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {
    private final DashboardService service;

    public DashboardController(DashboardService service) {
        this.service = service;
    }

    @GetMapping("/options")
    public ApiResponse<DashboardOptionsResponse> options(@AuthenticationPrincipal SessionPrincipal principal) {
        return ApiResponse.ok(service.options(principal.userId()));
    }

    @GetMapping("/summary")
    public ApiResponse<DashboardSummaryResponse> summary(@AuthenticationPrincipal SessionPrincipal principal,
                                                         @RequestParam(required = false) Long projectId,
                                                         @RequestParam(required = false) LocalDate startDate,
                                                         @RequestParam(required = false) LocalDate endDate) {
        return ApiResponse.ok(service.summary(principal.userId(), projectId, startDate, endDate));
    }
}
