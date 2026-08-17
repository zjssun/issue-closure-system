package issue_rectification_server.issue.dto;

import java.util.List;

public record AcceptanceOptionsResponse(
    List<IssueProjectOptionResponse> managerProjects,
    List<EnumOptionResponse> issueTypes,
    List<EnumOptionResponse> priorities) { }
