package issue_rectification_server.user;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import issue_rectification_server.common.BusinessException;
import issue_rectification_server.common.ErrorCode;
import issue_rectification_server.security.AuthSessionMapper;
import issue_rectification_server.user.dto.ChangeMyPasswordRequest;
import issue_rectification_server.user.dto.UpdateMyProfileRequest;
import issue_rectification_server.user.entity.User;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Locale;

@Service
public class UserService {
    private final UserMapper mapper;
    private final AuthSessionMapper sessions;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserMapper mapper, AuthSessionMapper sessions, PasswordEncoder passwordEncoder) {
        this.mapper = mapper;
        this.sessions = sessions;
        this.passwordEncoder = passwordEncoder;
    }

    public static String email(String value) {
        return value == null ? null : value.trim().toLowerCase(Locale.ROOT);
    }

    public User findByIdentifier(String identifier) {
        String value = identifier.trim();
        return mapper.selectOne(new LambdaQueryWrapper<User>()
            .eq(User::getUsername, value)
            .or()
            .eq(User::getEmail, email(value)));
    }

    public User findRequired(Long id) {
        User user = mapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND, "用户不存在", HttpStatus.NOT_FOUND);
        }
        return user;
    }

    public User createRegisteredUser(String username, String displayName, String normalizedEmail, String password) {
        validatePassword(username, password);
        ensureAvailable(username, normalizedEmail);
        User user = build(username, displayName, normalizedEmail, password, true);
        insertOrReportDuplicate(user);
        return user;
    }

    @Transactional
    public User updateMyProfile(Long userId, UpdateMyProfileRequest request) {
        User user = findRequired(userId);
        user.setDisplayName(request.displayName().trim());
        mapper.updateById(user);
        return user;
    }

    @Transactional
    public void changeMyPassword(Long userId, String currentSessionId, ChangeMyPasswordRequest request) {
        User user = findRequired(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.CURRENT_PASSWORD_INCORRECT, "原密码不正确", HttpStatus.BAD_REQUEST);
        }
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "两次输入的新密码不一致", HttpStatus.BAD_REQUEST);
        }
        validatePassword(user.getUsername(), request.newPassword());
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        mapper.updateById(user);
        revokeOtherSessions(userId, currentSessionId);
    }

    public void ensureAvailableForEmail(String normalizedEmail) {
        if (mapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getEmail, normalizedEmail)) > 0) {
            throw new BusinessException(ErrorCode.EMAIL_ALREADY_EXISTS, "邮箱已存在", HttpStatus.CONFLICT);
        }
    }

    public void ensureAvailable(String username, String normalizedEmail) {
        if (mapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getUsername, username)) > 0) {
            throw new BusinessException(ErrorCode.USERNAME_ALREADY_EXISTS, "账号已存在", HttpStatus.CONFLICT);
        }
        ensureAvailableForEmail(normalizedEmail);
    }

    public void validatePassword(String username, String password) {
        if (password.equalsIgnoreCase(username)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "密码不能与登录账号相同", HttpStatus.BAD_REQUEST);
        }
    }

    private void revokeOtherSessions(Long userId, String currentSessionId) {
        sessions.revokeOtherActiveSessions(userId, currentSessionId, LocalDateTime.now());
    }

    private User build(String username, String displayName, String normalizedEmail, String password, boolean enabled) {
        User user = new User();
        user.setUsername(username);
        user.setDisplayName(displayName);
        user.setEmail(normalizedEmail);
        user.setEmailVerifiedAt(LocalDateTime.now());
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setEnabled(enabled);
        return user;
    }

    private void insertOrReportDuplicate(User user) {
        try {
            mapper.insert(user);
        } catch (DataIntegrityViolationException exception) {
            if (mapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getUsername, user.getUsername())) > 0) {
                throw new BusinessException(ErrorCode.USERNAME_ALREADY_EXISTS, "账号已存在", HttpStatus.CONFLICT);
            }
            if (mapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getEmail, user.getEmail())) > 0) {
                throw new BusinessException(ErrorCode.EMAIL_ALREADY_EXISTS, "邮箱已存在", HttpStatus.CONFLICT);
            }
            throw exception;
        }
    }
}
