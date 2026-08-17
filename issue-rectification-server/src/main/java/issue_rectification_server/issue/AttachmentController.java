package issue_rectification_server.issue;
import issue_rectification_server.common.ApiResponse;
import issue_rectification_server.issue.dto.AttachmentResponse;
import issue_rectification_server.security.SessionPrincipal;
import jakarta.validation.constraints.Positive;
import org.springframework.core.io.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.nio.charset.StandardCharsets;
@RestController @RequestMapping("/api/attachments") @Validated
public class AttachmentController {
 private final AttachmentService service; public AttachmentController(AttachmentService service){this.service=service;}
 @PostMapping(value="/temp",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) public ApiResponse<AttachmentResponse> upload(@AuthenticationPrincipal SessionPrincipal p,@RequestParam @Positive Long projectId,@RequestPart("file") MultipartFile file){return ApiResponse.ok(service.uploadTemp(p.userId(),projectId,file));}
 @DeleteMapping("/temp/{id}") public ApiResponse<Void> delete(@AuthenticationPrincipal SessionPrincipal p,@PathVariable Long id){service.deleteTemp(p.userId(),id);return ApiResponse.ok(null);}
 @GetMapping("/{id}/download") public ResponseEntity<Resource> download(@AuthenticationPrincipal SessionPrincipal p,@PathVariable Long id){return binary(service.load(p.userId(),id,false),false);}
 @GetMapping("/{id}/preview") public ResponseEntity<Resource> preview(@AuthenticationPrincipal SessionPrincipal p,@PathVariable Long id){return binary(service.load(p.userId(),id,true),true);}
 private static ResponseEntity<Resource> binary(AttachmentService.FilePayload f,boolean inline){ContentDisposition d=(inline?ContentDisposition.inline():ContentDisposition.attachment()).filename(f.originalName(),StandardCharsets.UTF_8).build();return ResponseEntity.ok().contentType(MediaType.parseMediaType(f.contentType())).header(HttpHeaders.CONTENT_DISPOSITION,d.toString()).header("X-Content-Type-Options","nosniff").body(new FileSystemResource(f.path()));}
}
