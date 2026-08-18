package issue_rectification_server.issue;

import issue_rectification_server.issue.dto.IssueQueryCriteria;
import issue_rectification_server.security.SessionPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

@RestController
@RequestMapping("/api/issues")
public class IssueExportController {
    private final IssueExportService service;

    public IssueExportController(IssueExportService service) {
        this.service = service;
    }

    @GetMapping("/export")
    public void export(@AuthenticationPrincipal SessionPrincipal principal,
                       @ModelAttribute IssueQueryCriteria criteria,
                       HttpServletResponse response) throws IOException {
        try (IssueExportService.ExportArtifact artifact = service.generate(principal.userId(), criteria)) {
            String encoded = URLEncoder.encode(artifact.fileName(), StandardCharsets.UTF_8).replace("+", "%20");
            response.setContentType(IssueExportService.CONTENT_TYPE);
            response.setHeader("Content-Disposition",
                "attachment; filename=issue-ledger.xlsx; filename*=UTF-8''" + encoded);
            response.setContentLengthLong(Files.size(artifact.path()));
            Files.copy(artifact.path(), response.getOutputStream());
            response.flushBuffer();
        }
    }
}
