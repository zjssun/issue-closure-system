package issue_rectification_server.issue;

import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.BusinessTime;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.issue.dto.IssueExportRow;
import issue_rectification_server.issue.dto.IssueQueryCriteria;
import issue_rectification_server.issue.entity.IssuePriority;
import issue_rectification_server.issue.entity.IssueStatus;
import issue_rectification_server.issue.entity.IssueType;
import issue_rectification_server.project.ProjectAccessService;
import issue_rectification_server.project.ProjectMapper;
import issue_rectification_server.project.entity.Project;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class IssueExportService {
    public static final String CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String[] HEADERS = {"问题编号", "标题", "项目", "类型", "紧急程度", "状态", "发现位置",
        "创建人", "责任人", "整改期限", "是否超期", "创建时间", "关闭时间"};
    private static final int[] WIDTHS = {20, 36, 28, 14, 14, 18, 24, 18, 18, 15, 12, 22, 22};
    private static final Pattern UNSAFE_FILE_CHARS = Pattern.compile("[\\\\/:*?\"<>|\\p{Cntrl}]");
    private static final Map<IssueType, String> TYPE_NAMES = Map.of(
        IssueType.QUALITY, "质量", IssueType.SAFETY, "安全", IssueType.SCHEDULE, "进度", IssueType.OTHER, "其他");
    private static final Map<IssuePriority, String> PRIORITY_NAMES = Map.of(
        IssuePriority.LOW, "低", IssuePriority.MEDIUM, "中", IssuePriority.HIGH, "高");
    private static final Map<IssueStatus, String> STATUS_NAMES = Map.of(
        IssueStatus.PENDING_ASSIGNMENT, "待分配", IssueStatus.PENDING_RECTIFICATION, "待整改",
        IssueStatus.RECTIFYING, "整改中", IssueStatus.PENDING_ACCEPTANCE, "待验收", IssueStatus.CLOSED, "已关闭");

    private final IssueExportMapper mapper;
    private final ProjectMapper projects;
    private final ProjectAccessService access;
    private final IssueQuerySupport querySupport;
    private final ExportProperties properties;
    private final BusinessTime businessTime;

    public IssueExportService(IssueExportMapper mapper, ProjectMapper projects, ProjectAccessService access,
                              IssueQuerySupport querySupport, ExportProperties properties, BusinessTime businessTime) {
        this.mapper = mapper;
        this.projects = projects;
        this.access = access;
        this.querySupport = querySupport;
        this.properties = properties;
        this.businessTime = businessTime;
    }

    @Transactional(readOnly = true)
    public ExportArtifact generate(Long userId, IssueQueryCriteria criteria) {
        if (criteria.getProjectId() == null) {
            throw new BusinessException(ErrorCode.EXPORT_PROJECT_REQUIRED, "请选择你负责的项目", HttpStatus.BAD_REQUEST);
        }
        querySupport.validate(criteria);
        access.requireManager(criteria.getProjectId(), userId);
        Project project = projects.selectById(criteria.getProjectId());
        if (project == null) throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND, "项目不存在", HttpStatus.NOT_FOUND);
        criteria.setKeyword(IssueQuerySupport.trimToNull(criteria.getKeyword()));
        LocalDate today = businessTime.today();
        long count = mapper.count(userId, criteria, today);
        if (count > properties.getMaxRows()) {
            throw new BusinessException(ErrorCode.EXPORT_ROW_LIMIT_EXCEEDED,
                "导出结果超过 " + properties.getMaxRows() + " 条，请缩小筛选范围", HttpStatus.PAYLOAD_TOO_LARGE);
        }

        Path file = null;
        SXSSFWorkbook workbook = null;
        try {
            Path directory = controlledTempDirectory();
            file = Files.createTempFile(directory, "issue-ledger-", ".xlsx");
            workbook = new SXSSFWorkbook(Math.max(10, properties.getRowWindowSize()));
            workbook.setCompressTempFiles(true);
            writeWorkbook(workbook, userId, criteria, today, count);
            try (OutputStream output = Files.newOutputStream(file, StandardOpenOption.TRUNCATE_EXISTING)) {
                workbook.write(output);
            }
            String fileName = "问题台账_" + safeFilePart(project.getName()) + "_"
                + businessTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".xlsx";
            return new ExportArtifact(file, fileName, count);
        } catch (BusinessException exception) {
            deleteQuietly(file);
            throw exception;
        } catch (Exception exception) {
            deleteQuietly(file);
            throw new BusinessException(ErrorCode.EXPORT_GENERATION_FAILED, "问题台账生成失败，请稍后重试", HttpStatus.INTERNAL_SERVER_ERROR);
        } finally {
            if (workbook != null) {
                try { workbook.close(); } catch (IOException ignored) { }
                workbook.dispose();
            }
        }
    }

    private void writeWorkbook(SXSSFWorkbook workbook, Long userId, IssueQueryCriteria criteria,
                               LocalDate today, long count) {
        Sheet sheet = workbook.createSheet("问题台账");
        sheet.createFreezePane(0, 1);
        CellStyle headerStyle = headerStyle(workbook);
        CellStyle dateStyle = dateStyle(workbook, "yyyy-mm-dd");
        CellStyle dateTimeStyle = dateStyle(workbook, "yyyy-mm-dd hh:mm:ss");
        Row header = sheet.createRow(0);
        for (int i = 0; i < HEADERS.length; i++) {
            Cell cell = header.createCell(i, CellType.STRING);
            cell.setCellValue(HEADERS[i]);
            cell.setCellStyle(headerStyle);
            sheet.setColumnWidth(i, WIDTHS[i] * 256);
        }
        int rowNumber = 1;
        int batchSize = Math.max(10, Math.min(properties.getRowWindowSize(), 500));
        for (long offset = 0; offset < count; offset += batchSize) {
            List<IssueExportRow> rows = mapper.rows(userId, criteria, today, offset, batchSize);
            for (IssueExportRow item : rows) {
                Row row = sheet.createRow(rowNumber++);
                text(row, 0, item.getIssueNo());
                text(row, 1, item.getTitle());
                text(row, 2, item.getProjectName());
                text(row, 3, TYPE_NAMES.getOrDefault(item.getIssueType(), String.valueOf(item.getIssueType())));
                text(row, 4, PRIORITY_NAMES.getOrDefault(item.getPriority(), String.valueOf(item.getPriority())));
                text(row, 5, STATUS_NAMES.getOrDefault(item.getStatus(), String.valueOf(item.getStatus())));
                text(row, 6, item.getLocation());
                text(row, 7, item.getCreatorName());
                text(row, 8, item.getAssigneeName() == null ? "未分配" : item.getAssigneeName());
                date(row, 9, item.getDueDate(), dateStyle);
                boolean overdue = item.getDueDate() != null && item.getDueDate().isBefore(today) && item.getStatus() != IssueStatus.CLOSED;
                text(row, 10, overdue ? "是" : "否");
                dateTime(row, 11, item.getCreatedAt(), dateTimeStyle);
                dateTime(row, 12, item.getClosedAt(), dateTimeStyle);
            }
            if (rows.isEmpty()) break;
        }
    }

    private static CellStyle headerStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.ROYAL_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        return style;
    }

    private static CellStyle dateStyle(Workbook workbook, String pattern) {
        CellStyle style = workbook.createCellStyle();
        style.setDataFormat(workbook.createDataFormat().getFormat(pattern));
        return style;
    }

    private static void text(Row row, int column, String value) {
        Cell cell = row.createCell(column, CellType.STRING);
        cell.setCellValue(safeCellText(value));
    }

    private static void date(Row row, int column, LocalDate value, CellStyle style) {
        Cell cell = row.createCell(column);
        if (value == null) { cell.setBlank(); return; }
        cell.setCellValue(Date.valueOf(value));
        cell.setCellStyle(style);
    }

    private static void dateTime(Row row, int column, java.time.LocalDateTime value, CellStyle style) {
        Cell cell = row.createCell(column);
        if (value == null) { cell.setBlank(); return; }
        cell.setCellValue(Timestamp.valueOf(value));
        cell.setCellStyle(style);
    }

    static String safeCellText(String value) {
        if (value == null) return "";
        StringBuilder cleaned = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (character == '\t' || character == '\r') cleaned.append(' ');
            else if (character == '\n' || character >= 0x20) cleaned.append(character);
        }
        String result = cleaned.toString();
        int first = 0;
        while (first < result.length() && Character.isWhitespace(result.charAt(first))) first++;
        if (first < result.length() && "=+-@".indexOf(result.charAt(first)) >= 0) return "'" + result;
        return result;
    }

    static String safeFilePart(String value) {
        String result = value == null ? "未命名项目" : UNSAFE_FILE_CHARS.matcher(value).replaceAll("_").trim();
        while (result.contains("..")) result = result.replace("..", "_");
        if (result.isBlank()) result = "未命名项目";
        return result.length() > 60 ? result.substring(0, 60) : result;
    }

    private static Path controlledTempDirectory() throws IOException {
        Path base = Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath().normalize();
        Path directory = base.resolve("issue-rectification-exports").normalize();
        if (!directory.startsWith(base)) throw new IOException("invalid temp directory");
        return Files.createDirectories(directory);
    }

    private static void deleteQuietly(Path path) {
        if (path != null) try { Files.deleteIfExists(path); } catch (IOException ignored) { }
    }

    public record ExportArtifact(Path path, String fileName, long rows) implements AutoCloseable {
        @Override public void close() { deleteQuietly(path); }
    }
}
