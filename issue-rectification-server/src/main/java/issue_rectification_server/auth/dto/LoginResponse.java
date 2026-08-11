package issue_rectification_server.auth.dto;
public record LoginResponse(String accessToken, CurrentUserResponse user) { }
