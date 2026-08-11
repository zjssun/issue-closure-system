package issue_rectification_server;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class IssueRectificationServerApplicationTests {

    @Test
    void localManagerSeedPasswordMatchesTheDocumentedCredentials() {
        String bcryptHash = "$2a$10$xfBtV7zkNLfevrEhYW/WQek1ZL.c.88Oe3c4r3u9MiH/ACAkAmepW";
        assertThat(new BCryptPasswordEncoder().matches("Manager@2026", bcryptHash)).isTrue();
    }
}