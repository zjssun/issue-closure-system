package issue_rectification_server.issue.dto;

import issue_rectification_server.issue.entity.IssuePriority;
import issue_rectification_server.issue.entity.IssueStatus;
import issue_rectification_server.issue.entity.IssueType;

import java.time.LocalDate;

public class IssueQueryCriteria {
    private Long projectId;
    private String keyword;
    private IssueType issueType;
    private IssuePriority priority;
    private IssueStatus status;
    private IssueStatusGroup statusGroup;
    private Long assigneeId;
    private Boolean overdue;
    private LocalDate createdFrom;
    private LocalDate createdTo;
    private Boolean managedOnly;

    public Long getProjectId() { return projectId; }
    public void setProjectId(Long projectId) { this.projectId = projectId; }
    public String getKeyword() { return keyword; }
    public void setKeyword(String keyword) { this.keyword = keyword; }
    public IssueType getIssueType() { return issueType; }
    public void setIssueType(IssueType issueType) { this.issueType = issueType; }
    public IssuePriority getPriority() { return priority; }
    public void setPriority(IssuePriority priority) { this.priority = priority; }
    public IssueStatus getStatus() { return status; }
    public void setStatus(IssueStatus status) { this.status = status; }
    public IssueStatusGroup getStatusGroup() { return statusGroup; }
    public void setStatusGroup(IssueStatusGroup statusGroup) { this.statusGroup = statusGroup; }
    public Long getAssigneeId() { return assigneeId; }
    public void setAssigneeId(Long assigneeId) { this.assigneeId = assigneeId; }
    public Boolean getOverdue() { return overdue; }
    public void setOverdue(Boolean overdue) { this.overdue = overdue; }
    public LocalDate getCreatedFrom() { return createdFrom; }
    public void setCreatedFrom(LocalDate createdFrom) { this.createdFrom = createdFrom; }
    public LocalDate getCreatedTo() { return createdTo; }
    public void setCreatedTo(LocalDate createdTo) { this.createdTo = createdTo; }
    public Boolean getManagedOnly() { return managedOnly; }
    public void setManagedOnly(Boolean managedOnly) { this.managedOnly = managedOnly; }
}
