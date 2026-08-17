package issue_rectification_server.issue;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.issue.dto.AttachmentResponse;
import issue_rectification_server.issue.entity.*;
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
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class AttachmentService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter STORAGE_DATE = DateTimeFormatter.ofPattern("yyyy/MM/dd");
    private static final Set<String> SAFE_IMAGES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp", "image/bmp");

    private final IssueAttachmentMapper attachments;
    private final ProjectAccessService access;
    private final ProjectMapper projects;
    private final IssueRecordMapper issues;
    private final AttachmentProperties properties;

    public AttachmentService(IssueAttachmentMapper attachments, ProjectAccessService access,
                             ProjectMapper projects, IssueRecordMapper issues, AttachmentProperties properties) {
        this.attachments = attachments;
        this.access = access;
        this.projects = projects;
        this.issues = issues;
        this.properties = properties;
    }

    @Transactional
    public AttachmentResponse uploadTemp(Long userId, Long projectId, MultipartFile file) {
        return uploadTemp(userId, projectId, AttachmentBusinessPurpose.ISSUE_CREATE, null, file);
    }

    @Transactional
    public AttachmentResponse uploadTemp(Long userId, Long projectId, AttachmentBusinessPurpose purpose,
                                         Long issueId, MultipartFile file) {
        AttachmentBusinessPurpose actualPurpose = purpose == null ? AttachmentBusinessPurpose.ISSUE_CREATE : purpose;
        if (actualPurpose == AttachmentBusinessPurpose.RECTIFICATION_SUBMIT) {
            validateRectificationUpload(userId, projectId, issueId);
        } else {
            access.requireRole(projectId, userId, ProjectRole.MEMBER, ProjectRole.MANAGER);
        }
        Project project = projects.selectById(projectId);
        if (project == null) throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND, "项目不存在", HttpStatus.NOT_FOUND);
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

        IssueAttachment entity = new IssueAttachment();
        entity.setProjectId(projectId);
        entity.setUploaderId(userId);
        entity.setBusinessPurpose(actualPurpose);
        entity.setTargetIssueId(actualPurpose == AttachmentBusinessPurpose.RECTIFICATION_SUBMIT ? issueId : null);
        entity.setOriginalName(originalName);
        entity.setStorageName(storageName);
        entity.setStorageRelativePath(folder + "/" + storageName);
        entity.setFileSize(file.getSize());
        entity.setExtension(extension.isEmpty() ? null : extension);
        entity.setDetectedContentType(detect(target, file.getContentType()));
        entity.setStatus(AttachmentStatus.TEMP);
        try {
            attachments.insert(entity);
        } catch (RuntimeException exception) {
            try { Files.deleteIfExists(target); } catch (IOException ignored) { }
            throw new BusinessException(ErrorCode.ATTACHMENT_STORAGE_FAILED, "附件记录保存失败，请稍后重试", HttpStatus.INTERNAL_SERVER_ERROR);
        }
        return response(entity);
    }

    private void validateRectificationUpload(Long userId, Long projectId, Long issueId) {
        if (issueId == null || issueId <= 0) {
            throw new BusinessException(ErrorCode.RECTIFICATION_ATTACHMENT_INVALID, "整改附件缺少目标问题", HttpStatus.BAD_REQUEST);
        }
        IssueRecord issue = issues.selectById(issueId);
        if (issue == null) throw new BusinessException(ErrorCode.ISSUE_NOT_FOUND, "问题不存在", HttpStatus.NOT_FOUND);
        access.requireRole(issue.getProjectId(), userId, ProjectRole.RECTIFIER);
        if (!issue.getProjectId().equals(projectId)) forbiddenRectification();
        if (!userId.equals(issue.getAssigneeId())) {
            throw new BusinessException(ErrorCode.ISSUE_NOT_CURRENT_ASSIGNEE, "只有当前责任人可以上传整改附件", HttpStatus.FORBIDDEN);
        }
        if (issue.getStatus() != IssueStatus.PENDING_RECTIFICATION && issue.getStatus() != IssueStatus.RECTIFYING) {
            throw new BusinessException(ErrorCode.ISSUE_ACTION_NOT_ALLOWED, "当前状态不能上传整改附件", HttpStatus.CONFLICT);
        }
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
        List<Long> uniqueIds = unique(ids, ErrorCode.TOO_MANY_ATTACHMENTS, "每个问题最多上传 6 个附件");
        List<IssueAttachment> result = new ArrayList<>();
        Instant cutoff = Instant.now().minus(properties.getTempTtl());
        for (Long id : uniqueIds) {
            IssueAttachment attachment = required(id);
            if (!projectId.equals(attachment.getProjectId()) || !userId.equals(attachment.getUploaderId())) forbidden();
            boolean expired = expired(attachment, cutoff);
            AttachmentBusinessPurpose purpose = attachment.getBusinessPurpose();
            if (purpose != null && purpose != AttachmentBusinessPurpose.ISSUE_CREATE) unavailable();
            if (attachment.getTargetIssueId() != null || attachment.getStatus() != AttachmentStatus.TEMP
                || attachment.getIssueId() != null || expired) unavailable();
            result.add(attachment);
        }
        return result;
    }

    public List<IssueAttachment> validateRectificationForBinding(Long userId, IssueRecord issue, List<Long> ids) {
        List<Long> uniqueIds = unique(ids, ErrorCode.RECTIFICATION_ATTACHMENT_LIMIT_EXCEEDED, "每次整改最多上传 6 个附件");
        List<IssueAttachment> result = new ArrayList<>();
        Instant cutoff = Instant.now().minus(properties.getTempTtl());
        for (Long id : uniqueIds) {
            IssueAttachment attachment = required(id);
            boolean valid = issue.getProjectId().equals(attachment.getProjectId())
                && userId.equals(attachment.getUploaderId())
                && issue.getId().equals(attachment.getTargetIssueId())
                && attachment.getBusinessPurpose() == AttachmentBusinessPurpose.RECTIFICATION_SUBMIT
                && attachment.getStatus() == AttachmentStatus.TEMP
                && attachment.getIssueId() == null
                && !expired(attachment, cutoff);
            if (!valid) forbiddenRectification();
            result.add(attachment);
        }
        return result;
    }

    public void bind(List<IssueAttachment> list, Long issueId) {
        bindInternal(list, issueId, ErrorCode.ATTACHMENT_NOT_AVAILABLE);
    }

    public void bindRectification(List<IssueAttachment> list, Long issueId) {
        bindInternal(list, issueId, ErrorCode.RECTIFICATION_ATTACHMENT_INVALID);
    }

    private void bindInternal(List<IssueAttachment> list, Long issueId, String conflictCode) {
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        for (IssueAttachment attachment : list) {
            AttachmentBusinessPurpose purpose = attachment.getBusinessPurpose() == null
                ? AttachmentBusinessPurpose.ISSUE_CREATE : attachment.getBusinessPurpose();
            int affected = attachments.bindTemp(attachment.getId(), attachment.getProjectId(), attachment.getUploaderId(),
                purpose.name(), attachment.getTargetIssueId(), issueId, now);
            if (affected != 1) {
                throw new BusinessException(conflictCode, "附件状态已变化，请重新上传", HttpStatus.CONFLICT);
            }
            attachment.setBusinessPurpose(purpose);
            attachment.setIssueId(issueId);
            attachment.setStatus(AttachmentStatus.BOUND);
            attachment.setBoundAt(now);
        }
    }

    public List<AttachmentResponse> listBound(Long issueId) {
        QueryWrapper<IssueAttachment> query = new QueryWrapper<>();
        query.eq("issue_id", issueId).eq("status", AttachmentStatus.BOUND)
            .and(value -> value.eq("business_purpose", AttachmentBusinessPurpose.ISSUE_CREATE).or().isNull("business_purpose"))
            .orderByAsc("id");
        return attachments.selectList(query).stream().map(this::response).toList();
    }

    public List<AttachmentResponse> listByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        Map<Long, IssueAttachment> byId = new HashMap<>();
        for (IssueAttachment attachment : attachments.selectBatchIds(ids)) byId.put(attachment.getId(), attachment);
        return ids.stream().map(byId::get).filter(Objects::nonNull).map(this::response).toList();
    }

    @Scheduled(cron = "0 30 * * * *")
    public void cleanupExpiredTemp() {
        if (!StringUtils.hasText(properties.getStorageRoot())) return;
        LocalDateTime cutoff = LocalDateTime.now(BUSINESS_ZONE).minus(properties.getTempTtl());
        for (IssueAttachment attachment : attachments.selectList(new LambdaQueryWrapper<IssueAttachment>()
            .eq(IssueAttachment::getStatus, AttachmentStatus.TEMP).lt(IssueAttachment::getCreatedAt, cutoff))) {
            try { deleteFile(attachment); attachments.deleteById(attachment.getId()); } catch (RuntimeException ignored) { }
        }
    }

    private List<Long> unique(List<Long> ids, String code, String message) {
        List<Long> values = ids == null ? List.of() : ids.stream().filter(Objects::nonNull).distinct().toList();
        if (values.size() > properties.getMaxFilesPerIssue()) {
            throw new BusinessException(code, message, HttpStatus.BAD_REQUEST);
        }
        return values;
    }

    private static boolean expired(IssueAttachment attachment, Instant cutoff) {
        return attachment.getCreatedAt() == null || attachment.getCreatedAt().atZone(BUSINESS_ZONE).toInstant().isBefore(cutoff);
    }

    private AttachmentResponse response(IssueAttachment attachment) {
        return new AttachmentResponse(attachment.getId(), attachment.getOriginalName(), attachment.getFileSize(),
            attachment.getDetectedContentType(), previewable(attachment.getDetectedContentType()),
            "/api/attachments/" + attachment.getId() + "/download",
            "/api/attachments/" + attachment.getId() + "/preview");
    }

    private IssueAttachment required(Long id) {
        IssueAttachment attachment = attachments.selectById(id);
        if (attachment == null) throw new BusinessException(ErrorCode.ATTACHMENT_NOT_FOUND, "附件不存在", HttpStatus.NOT_FOUND);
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
        if (!path.startsWith(root)) throw new BusinessException(ErrorCode.ATTACHMENT_STORAGE_FAILED, "附件存储标识不安全", HttpStatus.INTERNAL_SERVER_ERROR);
        return path;
    }

    private void deleteFile(IssueAttachment attachment) {
        try { Files.deleteIfExists(safeResolve(storageRoot(), attachment.getStorageRelativePath())); }
        catch (IOException exception) { throw new BusinessException(ErrorCode.ATTACHMENT_STORAGE_FAILED, "附件删除失败，请稍后重试", HttpStatus.INTERNAL_SERVER_ERROR); }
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
            if (StringUtils.hasText(probed) && !probed.toLowerCase(Locale.ROOT).startsWith("image/")) return probed.toLowerCase(Locale.ROOT);
        } catch (IOException ignored) { }
        if (StringUtils.hasText(supplied) && !supplied.toLowerCase(Locale.ROOT).startsWith("image/")) return supplied.toLowerCase(Locale.ROOT);
        return "application/octet-stream";
    }

    private static String detectImageByMagic(Path path) {
        byte[] header = new byte[16];
        int read;
        try (InputStream input = Files.newInputStream(path)) { read = input.read(header); } catch (IOException exception) { return null; }
        if (read >= 3 && (header[0] & 0xff) == 0xff && (header[1] & 0xff) == 0xd8 && (header[2] & 0xff) == 0xff) return "image/jpeg";
        if (read >= 8 && Arrays.equals(Arrays.copyOf(header, 8), new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a})) return "image/png";
        if (read >= 6) { String gif = new String(header, 0, 6, java.nio.charset.StandardCharsets.US_ASCII); if (gif.equals("GIF87a") || gif.equals("GIF89a")) return "image/gif"; }
        if (read >= 2 && header[0] == 'B' && header[1] == 'M') return "image/bmp";
        if (read >= 12) { String riff = new String(header, 0, 4, java.nio.charset.StandardCharsets.US_ASCII); String webp = new String(header, 8, 4, java.nio.charset.StandardCharsets.US_ASCII); if (riff.equals("RIFF") && webp.equals("WEBP")) return "image/webp"; }
        return null;
    }

    private static boolean previewable(String type) { return type != null && SAFE_IMAGES.contains(type.toLowerCase(Locale.ROOT)); }
    private static void forbidden() { throw new BusinessException(ErrorCode.ATTACHMENT_FORBIDDEN, "无权使用该附件", HttpStatus.FORBIDDEN); }
    private static void unavailable() { throw new BusinessException(ErrorCode.ATTACHMENT_NOT_AVAILABLE, "附件当前不可用", HttpStatus.CONFLICT); }
    private static void forbiddenRectification() { throw new BusinessException(ErrorCode.RECTIFICATION_ATTACHMENT_INVALID, "整改附件不属于当前操作", HttpStatus.FORBIDDEN); }

    public record FilePayload(Path path, String originalName, String contentType) { }
}
