package issue_rectification_server.issue;

import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.issue.entity.AttachmentBusinessPurpose;
import issue_rectification_server.issue.entity.AttachmentStatus;
import issue_rectification_server.issue.entity.IssueAttachment;
import issue_rectification_server.issue.entity.IssueRecord;
import issue_rectification_server.project.ProjectAccessService;
import issue_rectification_server.project.ProjectMapper;
import issue_rectification_server.project.entity.Project;
import issue_rectification_server.project.entity.ProjectStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AttachmentServiceTest {
    @Mock private IssueAttachmentMapper attachments;
    @Mock private ProjectAccessService access;
    @Mock private ProjectMapper projects;
    @Mock private IssueRecordMapper issues;
    @TempDir Path tempDir;

    @Test
    void rejectsOversizedFileBeforeWritingMetadata() {
        AttachmentProperties properties = properties();
        properties.setMaxFileSize(DataSize.ofBytes(3));
        when(projects.selectById(41L)).thenReturn(activeProject());
        MockMultipartFile file = new MockMultipartFile("file", "large.bin", "application/octet-stream", new byte[]{1, 2, 3, 4});

        assertThatThrownBy(() -> service(properties).uploadTemp(7L, 41L, file))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.ATTACHMENT_TOO_LARGE);
        verify(attachments, never()).insert(any(IssueAttachment.class));
    }

    @Test
    void clientImageHintWithoutImageMagicIsNeverPreviewable() {
        AttachmentProperties properties = properties();
        when(projects.selectById(41L)).thenReturn(activeProject());
        when(attachments.insert(any(IssueAttachment.class))).thenAnswer(invocation -> {
            IssueAttachment attachment = invocation.getArgument(0);
            attachment.setId(11L);
            attachment.setCreatedAt(LocalDateTime.now());
            return 1;
        });
        MockMultipartFile file = new MockMultipartFile("file", "report.png", "image/png", "not an image".getBytes());

        var response = service(properties).uploadTemp(7L, 41L, file);

        assertThat(response.previewable()).isFalse();
        assertThat(response.contentType()).isEqualTo("application/octet-stream");
    }

    @Test
    void pngMagicIsDetectedAsSafePreviewRegardlessOfClientHint() {
        AttachmentProperties properties = properties();
        when(projects.selectById(41L)).thenReturn(activeProject());
        when(attachments.insert(any(IssueAttachment.class))).thenAnswer(invocation -> {
            IssueAttachment attachment = invocation.getArgument(0);
            attachment.setId(12L);
            attachment.setCreatedAt(LocalDateTime.now());
            return 1;
        });
        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 0};
        MockMultipartFile file = new MockMultipartFile("file", "现场照片.bin", "application/octet-stream", png);

        var response = service(properties).uploadTemp(7L, 41L, file);

        assertThat(response.previewable()).isTrue();
        assertThat(response.contentType()).isEqualTo("image/png");
    }

    @Test
    void bindingRejectsMoreThanSixDistinctAttachments() {
        AttachmentProperties properties = properties();

        assertThatThrownBy(() -> service(properties).validateForBinding(7L, 41L, List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L)))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.TOO_MANY_ATTACHMENTS);
        verify(attachments, never()).selectById(any());
    }

    @Test
    void rectificationBindingAcceptsOnlyMatchingUserProjectIssueAndPurpose() {
        AttachmentProperties properties = properties();
        IssueRecord issue = new IssueRecord();
        issue.setId(88L);
        issue.setProjectId(41L);
        IssueAttachment attachment = rectificationAttachment(31L, 7L, 41L, 88L);
        when(attachments.selectById(31L)).thenReturn(attachment);

        List<IssueAttachment> result = service(properties).validateRectificationForBinding(7L, issue, List.of(31L));

        assertThat(result).containsExactly(attachment);
    }

    @Test
    void rectificationBindingRejectsAttachmentFromAnotherIssue() {
        AttachmentProperties properties = properties();
        IssueRecord issue = new IssueRecord();
        issue.setId(88L);
        issue.setProjectId(41L);
        when(attachments.selectById(31L)).thenReturn(rectificationAttachment(31L, 7L, 41L, 99L));

        assertThatThrownBy(() -> service(properties).validateRectificationForBinding(7L, issue, List.of(31L)))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).code())
            .isEqualTo(ErrorCode.RECTIFICATION_ATTACHMENT_INVALID);
    }

    @Test
    void bindingUsesConditionalTempUpdateToPreventDoubleBinding() {
        AttachmentProperties properties = properties();
        IssueAttachment attachment = rectificationAttachment(31L, 7L, 41L, 88L);
        when(attachments.bindTemp(eq(31L), eq(41L), eq(7L), eq("RECTIFICATION_SUBMIT"), eq(88L),
            eq(88L), any(LocalDateTime.class))).thenReturn(1);

        service(properties).bindRectification(List.of(attachment), 88L);

        assertThat(attachment.getStatus()).isEqualTo(AttachmentStatus.BOUND);
        assertThat(attachment.getIssueId()).isEqualTo(88L);
        verify(attachments, never()).updateById(any(IssueAttachment.class));
    }
    private AttachmentService service(AttachmentProperties properties) {
        return new AttachmentService(attachments, access, projects, issues, properties);
    }

    private AttachmentProperties properties() {
        AttachmentProperties properties = new AttachmentProperties();
        properties.setStorageRoot(tempDir.toString());
        return properties;
    }

    private static IssueAttachment rectificationAttachment(Long id, Long uploaderId, Long projectId, Long targetIssueId) {
        IssueAttachment attachment = new IssueAttachment();
        attachment.setId(id);
        attachment.setUploaderId(uploaderId);
        attachment.setProjectId(projectId);
        attachment.setTargetIssueId(targetIssueId);
        attachment.setBusinessPurpose(AttachmentBusinessPurpose.RECTIFICATION_SUBMIT);
        attachment.setStatus(AttachmentStatus.TEMP);
        attachment.setCreatedAt(LocalDateTime.now());
        return attachment;
    }
    private static Project activeProject() {
        Project project = new Project();
        project.setId(41L);
        project.setStatus(ProjectStatus.ACTIVE);
        return project;
    }
}
