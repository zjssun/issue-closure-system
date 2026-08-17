package issue_rectification_server.issue;
import java.time.LocalDateTime;
public record IssueCreatedMailEvent(Long issueId,Long projectId,String projectName,String issueNo,String title,String statusLabel,String creatorName,LocalDateTime occurredAt) { }
