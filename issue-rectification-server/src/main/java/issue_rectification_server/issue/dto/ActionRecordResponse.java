package issue_rectification_server.issue.dto;
import issue_rectification_server.issue.entity.*;
import java.time.LocalDateTime;
public record ActionRecordResponse(Long id,IssueActionType actionType,Long operatorId,String operatorName,IssueStatus fromStatus,IssueStatus toStatus,String detail,LocalDateTime createdAt) { }
