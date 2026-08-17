package issue_rectification_server.issue;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.issue.dto.AttachmentResponse;
import issue_rectification_server.issue.entity.AttachmentStatus;
import issue_rectification_server.issue.entity.IssueAttachment;
import issue_rectification_server.project.ProjectAccessService;
import issue_rectification_server.project.ProjectMapper;
import issue_rectification_server.project.entity.Project;
import issue_rectification_server.project.entity.ProjectRole;
import issue_rectification_server.project.entity.ProjectStatus;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class AttachmentService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter STORAGE_DATE = DateTimeFormatter.ofPattern("yyyy/MM/dd");
    private static final Set<String> SAFE_IMAGES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp", "image/bmp");

    private final IssueAttachmentMapper attachments;
    private final ProjectAccessService access;
    private final ProjectMapper projects;
    private final AttachmentProperties properties;

    public AttachmentService(IssueAttachmentMapper attachments, ProjectAccessService access,
                             ProjectMapper projects, AttachmentProperties properties) {
        this.attachments = attachments;
        this.access = access;
        this.projects = projects;
        this.properties = properties;
    }

    @Transactional
    public AttachmentResponse uploadTemp(Long userId, Long projectId, MultipartFile file) {
        access.requireRole(projectId, userId, ProjectRole.MEMBER, ProjectRole.MANAGER);
        Project project = projects.selectById(projectId);
        if (project == null) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND, "项目不存在", HttpStatus.NOT_FOUND);
        }
        if (project.getStatus() != ProjectStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.PROJECT_INACTIVE, "停用项目不能上传新附件", HttpStatus.CONFLICT);
        }
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "请选择要上传的文件", HttpStatus.BAD_REQUEST);
        }
        if (file.getSize() > properties.getMaxFileSize().toBytes()) {
            throw new BusinessException(ErrorCode.ATTACHMENT_TOO_LARGE, "单个附件不能超过 200 MB", HttpStatus.PAYLOAD_TOO_LARGE);
        }

        String originalName = safeName(file.getOriginalFilename());
        String extension = extension(originalName);
        String storageName = UUID.randomUUID().toString().replace("-", "") + (extension.isEmpty() ? "" : "." + extension);
        Path root = storageRoot();
        String folder = LocalDate.now(BUSINESS_ZONE).format(STORAGE_DATE);
        Path target = safeResolve(root, folder + "/" + storageName);
        try {
            Files.createDirectories(target.getParent());
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            throw new BusinessException(ErrorCode.ATTACHMENT_STORAGE_FAILED, "附件保存失败，请稍后重试", HttpStatus.INTERNAL_SERVER_ERROR);
        }

        String detectedContentType = detect(target, file.getContentType());
        IssueAttachment entity = new IssueAttachment();
        entity.setProjectId(projectId);
        entity.setUploaderId(userId);
        entity.setOriginalName(originalName);
        entity.setStorageName(storageName);
        entity.setStorageRelativePath(folder + "/" + storageName);
        entity.setFileSize(file.getSize());
        entity.setExtension(extension.isEmpty() ? null : extension);
        entity.setDetectedContentType(detectedContentType);
        entity.setStatus(AttachmentStatus.TEMP);
        try {
            attachments.insert(entity);
        } catch (RuntimeException exception) {
            try {
                Files.deleteIfExists(target);
            } catch (IOException ignored) {
                // Preserve the database error while making a best effort to remove the orphan file.
            }
            throw new BusinessException(ErrorCode.ATTACHMENT_STORAGE_FAILED, "附件记录保存失败，请稍后重试", HttpStatus.INTERNAL_SERVER_ERROR);
        }
        return response(entity);
    }

    @Transactional
    public void deleteTemp(Long userId, Long attachmentId) {
        IssueAttachment attachment = required(attachmentId);
        if (attachment.getStatus() != AttachmentStatus.TEMP || attachment.getIssueId() != null) unavailable();
        if (!userId.equals(attachment.getUploaderId())) forbidden();
        deleteFile(attachment);
        attachments.deleteById(attachment.getId());
    }

    public FilePayload load(Long userId, Long attachmentId, boolean preview) {
        IssueAttachment attachment = required(attachmentId);
        access.requireMember(attachment.getProjectId(), userId);
        if (attachment.getStatus() != AttachmentStatus.BOUND || attachment.getIssueId() == null) unavailable();
        if (preview && !previewable(attachment.getDetectedContentType())) {
            throw new BusinessException(ErrorCode.ATTACHMENT_NOT_AVAILABLE, "该文件不支持安全预览，请下载后查看", HttpStatus.CONFLICT);
        }
        Path path = safeResolve(storageRoot(), attachment.getStorageRelativePath());
        if (!Files.isRegularFile(path)) {
            throw new BusinessException(ErrorCode.ATTACHMENT_NOT_AVAILABLE, "附件文件不可用", HttpStatus.NOT_FOUND);
        }
        return new FilePayload(path, attachment.getOriginalName(), attachment.getDetectedContentType());
    }

    public List<IssueAttachment> validateForBinding(Long userId, Long projectId, List<Long> ids) {
        List<Long> uniqueIds = ids == null ? List.of() : ids.stream().filter(Objects::nonNull).distinct().toList();
        if (uniqueIds.size() > properties.getMaxFilesPerIssue()) {
            throw new BusinessException(ErrorCode.TOO_MANY_ATTACHMENTS, "每个问题最多上传 6 个附件", HttpStatus.BAD_REQUEST);
        }
        List<IssueAttachment> result = new ArrayList<>();
        Instant cutoff = Instant.now().minus(properties.getTempTtl());
        for (Long id : uniqueIds) {
            IssueAttachment attachment = required(id);
            if (!projectId.equals(attachment.getProjectId()) || !userId.equals(attachment.getUploaderId())) forbidden();
            boolean expired = attachment.getCreatedAt() == null
                || attachment.getCreatedAt().atZone(BUSINESS_ZONE).toInstant().isBefore(cutoff);
            if (attachment.getStatus() != AttachmentStatus.TEMP || attachment.getIssueId() != null || expired) unavailable();
            result.add(attachment);
        }
        return result;
    }

    public void bind(List<IssueAttachment> list, Long issueId) {
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        for (IssueAttachment attachment : list) {
            attachment.setIssueId(issueId);
            attachment.setStatus(AttachmentStatus.BOUND);
            attachment.setBoundAt(now);
            attachments.updateById(attachment);
        }
    }

    public List<AttachmentResponse> listBound(Long issueId) {
        return attachments.selectList(new LambdaQueryWrapper<IssueAttachment>()
                .eq(IssueAttachment::getIssueId, issueId)
                .eq(IssueAttachment::getStatus, AttachmentStatus.BOUND)
                .orderByAsc(IssueAttachment::getId))
            .stream().map(this::response).toList();
    }

    @Scheduled(cron = "0 30 * * * *")
    public void cleanupExpiredTemp() {
        if (!StringUtils.hasText(properties.getStorageRoot())) return;
        LocalDateTime cutoff = LocalDateTime.now(BUSINESS_ZONE).minus(properties.getTempTtl());
        for (IssueAttachment attachment : attachments.selectList(new LambdaQueryWrapper<IssueAttachment>()
            .eq(IssueAttachment::getStatus, AttachmentStatus.TEMP)
            .lt(IssueAttachment::getCreatedAt, cutoff))) {
            try {
                deleteFile(attachment);
                attachments.deleteById(attachment.getId());
            } catch (RuntimeException ignored) {
                // A later cleanup run can retry this record.
            }
        }
    }

    private AttachmentResponse response(IssueAttachment attachment) {
        return new AttachmentResponse(attachment.getId(), attachment.getOriginalName(), attachment.getFileSize(),
            attachment.getDetectedContentType(), previewable(attachment.getDetectedContentType()),
            "/api/attachments/" + attachment.getId() + "/download",
            "/api/attachments/" + attachment.getId() + "/preview");
    }

    private IssueAttachment required(Long id) {
        IssueAttachment attachment = attachments.selectById(id);
        if (attachment == null) {
            throw new BusinessException(ErrorCode.ATTACHMENT_NOT_FOUND, "附件不存在", HttpStatus.NOT_FOUND);
        }
        return attachment;
    }

    private Path storageRoot() {
        if (!StringUtils.hasText(properties.getStorageRoot())) {
            throw new BusinessException(ErrorCode.ATTACHMENT_STORAGE_FAILED, "附件存储目录尚未配置", HttpStatus.INTERNAL_SERVER_ERROR);
        }
        try {
            Path root = Paths.get(properties.getStorageRoot()).toAbsolutePath().normalize();
            Files.createDirectories(root);
            return root;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.ATTACHMENT_STORAGE_FAILED, "附件存储目录不可用", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private static Path safeResolve(Path root, String relative) {
        Path path = root.resolve(relative).normalize();
        if (!path.startsWith(root)) {
            throw new BusinessException(ErrorCode.ATTACHMENT_STORAGE_FAILED, "附件存储标识不安全", HttpStatus.INTERNAL_SERVER_ERROR);
        }
        return path;
    }

    private void deleteFile(IssueAttachment attachment) {
        try {
            Files.deleteIfExists(safeResolve(storageRoot(), attachment.getStorageRelativePath()));
        } catch (IOException exception) {
            throw new BusinessException(ErrorCode.ATTACHMENT_STORAGE_FAILED, "附件删除失败，请稍后重试", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private static String safeName(String name) {
        String value = StringUtils.hasText(name) ? name.replace('\\', '/') : "未命名文件";
        int lastSlash = value.lastIndexOf('/');
        if (lastSlash >= 0) value = value.substring(lastSlash + 1);
        value = value.replaceAll("[\\p{Cntrl}/\\\\:*?\"<>|]", "_").trim();
        if (value.isEmpty()) value = "未命名文件";
        return value.length() > 255 ? value.substring(value.length() - 255) : value;
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 1 || dot == name.length() - 1) return "";
        String value = name.substring(dot + 1).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return value.substring(0, Math.min(20, value.length()));
    }

    private static String detect(Path path, String supplied) {
        String imageType = detectImageByMagic(path);
        if (imageType != null) return imageType;
        try {
            String probed = Files.probeContentType(path);
            if (StringUtils.hasText(probed) && !probed.toLowerCase(Locale.ROOT).startsWith("image/")) {
                return probed.toLowerCase(Locale.ROOT);
            }
        } catch (IOException ignored) {
            // Fall through to the client hint for non-image download metadata only.
        }
        if (StringUtils.hasText(supplied) && !supplied.toLowerCase(Locale.ROOT).startsWith("image/")) {
            return supplied.toLowerCase(Locale.ROOT);
        }
        return "application/octet-stream";
    }

    private static String detectImageByMagic(Path path) {
        byte[] header = new byte[16];
        int read;
        try (InputStream input = Files.newInputStream(path)) {
            read = input.read(header);
        } catch (IOException exception) {
            return null;
        }
        if (read >= 3 && (header[0] & 0xff) == 0xff && (header[1] & 0xff) == 0xd8 && (header[2] & 0xff) == 0xff) return "image/jpeg";
        if (read >= 8 && Arrays.equals(Arrays.copyOf(header, 8), new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a})) return "image/png";
        if (read >= 6) {
            String gif = new String(header, 0, 6, java.nio.charset.StandardCharsets.US_ASCII);
            if (gif.equals("GIF87a") || gif.equals("GIF89a")) return "image/gif";
        }
        if (read >= 2 && header[0] == 'B' && header[1] == 'M') return "image/bmp";
        if (read >= 12) {
            String riff = new String(header, 0, 4, java.nio.charset.StandardCharsets.US_ASCII);
            String webp = new String(header, 8, 4, java.nio.charset.StandardCharsets.US_ASCII);
            if (riff.equals("RIFF") && webp.equals("WEBP")) return "image/webp";
        }
        return null;
    }

    private static boolean previewable(String type) {
        return type != null && SAFE_IMAGES.contains(type.toLowerCase(Locale.ROOT));
    }

    private static void forbidden() {
        throw new BusinessException(ErrorCode.ATTACHMENT_FORBIDDEN, "无权使用该附件", HttpStatus.FORBIDDEN);
    }

    private static void unavailable() {
        throw new BusinessException(ErrorCode.ATTACHMENT_NOT_AVAILABLE, "附件当前不可用", HttpStatus.CONFLICT);
    }

    public record FilePayload(Path path, String originalName, String contentType) { }
}