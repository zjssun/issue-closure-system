package issue_rectification_server.issue.dto;

public record AssigneeOptionResponse(Long userId, String username, String displayName, String emailMasked) { }