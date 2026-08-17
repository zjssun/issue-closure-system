package issue_rectification_server.issue;

import issue_rectification_server.common.ApiResponse;
import issue_rectification_server.issue.dto.AttachmentResponse;
import issue_rectification_server.issue.entity.AttachmentBusinessPurpose;
import issue_rectification_server.security.SessionPrincipal;
import jakarta.validation.constraints.Positive;
import org.springframework.core.io.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/attachments")
@Validated
public class AttachmentController {
    private final AttachmentService service;

    public AttachmentController(AttachmentService service) { this.service = service; }

    @PostMapping(value = "/temp", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<AttachmentResponse> upload(@AuthenticationPrincipal SessionPrincipal principal,
                                                   @RequestParam @Positive Long projectId,
                                                   @RequestParam(defaultValue = "ISSUE_CREATE") AttachmentBusinessPurpose purpose,
                                                   @RequestParam(required = false) @Positive Long issueId,
                                                   @RequestPart("file") MultipartFile file) {
        return ApiResponse.ok(service.uploadTemp(principal.userId(), projectId, purpose, issueId, file));
    }

    @DeleteMapping("/temp/{id}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal SessionPrincipal principal, @PathVariable Long id) {
        service.deleteTemp(principal.userId(), id);
        return ApiResponse.ok(null);
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(@AuthenticationPrincipal SessionPrincipal principal, @PathVariable Long id) {
        return binary(service.load(principal.userId(), id, false), false);
    }

    @GetMapping("/{id}/preview")
    public ResponseEntity<Resource> preview(@AuthenticationPrincipal SessionPrincipal principal, @PathVariable Long id) {
        return binary(service.load(principal.userId(), id, true), true);
    }

    private static ResponseEntity<Resource> binary(AttachmentService.FilePayload file, boolean inline) {
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
            .filename(file.originalName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.contentType()))
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .header("X-Content-Type-Options", "nosniff")
            .body(new FileSystemResource(file.path()));
    }
}