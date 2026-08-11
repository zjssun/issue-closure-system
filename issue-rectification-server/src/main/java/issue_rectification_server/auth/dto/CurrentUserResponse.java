package issue_rectification_server.auth.dto;

import issue_rectification_server.user.entity.User;

public record CurrentUserResponse(
    Long id,
    String username,
    String email,
    String displayName,
    boolean enabled) {

    public static CurrentUserResponse from(User user) {
        return new CurrentUserResponse(
            user.getId(),
            user.getUsername(),
            user.getEmail(),
            user.getDisplayName(),
            Boolean.TRUE.equals(user.getEnabled()));
    }
}
