package issue_rectification_server.security;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import issue_rectification_server.security.entity.AuthSession;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface AuthSessionMapper extends BaseMapper<AuthSession> {
    @Update("""
        UPDATE auth_session
        SET revoked_at = #{revokedAt}
        WHERE user_id = #{userId}
          AND id <> #{currentSessionId}
          AND revoked_at IS NULL
        """)
    int revokeOtherActiveSessions(
        @Param("userId") Long userId,
        @Param("currentSessionId") String currentSessionId,
        @Param("revokedAt") LocalDateTime revokedAt);
}
