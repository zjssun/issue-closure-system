package issue_rectification_server.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import java.time.Duration;

@Configuration
@ConfigurationProperties(prefix = "app.session")
public class SessionProperties {
    private Duration ttl = Duration.ofDays(7); private String hmacSecret;
    public Duration getTtl() { return ttl; } public void setTtl(Duration ttl) { this.ttl = ttl; }
    public String getHmacSecret() { return hmacSecret; } public void setHmacSecret(String hmacSecret) { this.hmacSecret = hmacSecret; }
}
