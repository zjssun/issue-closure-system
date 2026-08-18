package issue_rectification_server.issue;

import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.BusinessTime;
import issue_rectification_server.issue.dto.IssueExportRow;
import issue_rectification_server.issue.dto.IssueQueryCriteria;
import issue_rectification_server.issue.entity.IssuePriority;
import issue_rectification_server.issue.entity.IssueStatus;
import issue_rectification_server.issue.entity.IssueType;
import issue_rectification_server.project.ProjectAccessService;
import issue_rectification_server.project.ProjectMapper;
import issue_rectification_server.project.entity.Project;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Files;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IssueExportServiceTest {
    @Mock private IssueExportMapper mapper;
    @Mock private ProjectMapper projects;
    @Mock private ProjectAccessService access;

    private IssueExportService service;
    private ExportProperties properties;

    @BeforeEach
    void setUp() {
        BusinessTime time = new BusinessTime(ZoneId.of("Asia/Shanghai"),
            Clock.fixed(Instant.parse("2026-08-18T02:30:00Z"), ZoneId.of("Asia/Shanghai")));
        properties = new ExportProperties();
        properties.setMaxRows(10000); properties.setRowWindowSize(20);
        service = new IssueExportService(mapper, projects, access, new IssueQuerySupport(time), properties, time);
    }

    @Test
    void requiresOneManagedProject() {
        IssueQueryCriteria criteria = new IssueQueryCriteria();
        assertThatThrownBy(() -> service.generate(7L, criteria))
            .isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.code()).isEqualTo("EXPORT_PROJECT_REQUIRED"));
        verify(access, never()).requireManager(any(), any());
    }

    @Test
    void refusesResultsAboveConfiguredLimitBeforeCreatingWorkbook() {
        properties.setMaxRows(2);
        IssueQueryCriteria criteria = criteria();
        when(projects.selectById(41L)).thenReturn(project("项目"));
        when(mapper.count(eq(7L), eq(criteria), eq(LocalDate.of(2026, 8, 18)))).thenReturn(3L);

        assertThatThrownBy(() -> service.generate(7L, criteria))
            .isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.code()).isEqualTo("EXPORT_ROW_LIMIT_EXCEEDED"));
        verify(mapper, never()).rows(any(), any(), any(), any(Long.class), any(Integer.class));
    }

    @Test
    void zeroRowsProducesHeaderOnlyWorkbookAndDeletesArtifactOnClose() throws Exception {
        IssueQueryCriteria criteria = criteria();
        when(projects.selectById(41L)).thenReturn(project("零数据项目"));
        when(mapper.count(eq(7L), eq(criteria), any())).thenReturn(0L);

        var artifact = service.generate(7L, criteria);
        var path = artifact.path();
        assertThat(path).exists();
        try (var input = Files.newInputStream(path); var workbook = new XSSFWorkbook(input)) {
            var sheet = workbook.getSheet("问题台账");
            assertThat(sheet.getLastRowNum()).isZero();
            assertThat(sheet.getRow(0).getLastCellNum()).isEqualTo((short) 13);
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("问题编号");
        }
        artifact.close();
        assertThat(path).doesNotExist();
    }

    @Test
    void writesSafeStringsChineseEnumsAndNumericDates() throws Exception {
        IssueQueryCriteria criteria = criteria();
        when(projects.selectById(41L)).thenReturn(project("A/项目\r\n.."));
        when(mapper.count(eq(7L), eq(criteria), any())).thenReturn(1L);
        when(mapper.rows(eq(7L), eq(criteria), any(), eq(0L), eq(20))).thenReturn(List.of(row()));

        try (var artifact = service.generate(7L, criteria);
             var input = Files.newInputStream(artifact.path());
             var workbook = new XSSFWorkbook(input)) {
            assertThat(artifact.fileName()).doesNotContain("/", "\r", "\n", "..");
            var row = workbook.getSheet("问题台账").getRow(1);
            assertThat(row.getCell(1).getCellType()).isEqualTo(CellType.STRING);
            assertThat(row.getCell(1).getStringCellValue()).startsWith("'").contains("=1+1");
            assertThat(row.getCell(3).getStringCellValue()).isEqualTo("质量");
            assertThat(row.getCell(4).getStringCellValue()).isEqualTo("高");
            assertThat(row.getCell(5).getStringCellValue()).isEqualTo("待整改");
            assertThat(row.getCell(9).getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(row.getCell(11).getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(row.getCell(12).getCellType()).isEqualTo(CellType.BLANK);
            assertThat(workbook.getNumberOfSheets()).isEqualTo(1);
        }
    }

    @Test
    void sanitizesAllSpreadsheetFormulaPrefixesIncludingLeadingWhitespace() {
        assertThat(IssueExportService.safeCellText("=1+1")).isEqualTo("'=1+1");
        assertThat(IssueExportService.safeCellText("+CMD")).isEqualTo("'+CMD");
        assertThat(IssueExportService.safeCellText("-1+2")).isEqualTo("'-1+2");
        assertThat(IssueExportService.safeCellText("@SUM")).isEqualTo("'@SUM");
        assertThat(IssueExportService.safeCellText("\t=1+1")).isEqualTo("' =1+1");
    }

    private static IssueQueryCriteria criteria() {
        IssueQueryCriteria criteria = new IssueQueryCriteria(); criteria.setProjectId(41L); return criteria;
    }

    private static Project project(String name) {
        Project project = new Project(); project.setId(41L); project.setName(name); project.setCode("P1"); return project;
    }

    private static IssueExportRow row() {
        IssueExportRow row = new IssueExportRow();
        row.setIssueNo("ISS-20260818-0001"); row.setTitle("\t=1+1"); row.setProjectName("项目");
        row.setIssueType(IssueType.QUALITY); row.setPriority(IssuePriority.HIGH);
        row.setStatus(IssueStatus.PENDING_RECTIFICATION); row.setLocation("一层");
        row.setCreatorName("登记人"); row.setAssigneeName("整改人");
        row.setDueDate(LocalDate.of(2026, 8, 17)); row.setCreatedAt(LocalDateTime.of(2026, 8, 16, 9, 30));
        return row;
    }
}