package issue_rectification_server.security;

public record SessionPrincipal(Long userId, String username, String displayName, String sessionId) { }
