package issue_rectification_server.verification;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import java.time.Duration;

@Configuration @ConfigurationProperties(prefix = "app.registration")
public class RegistrationProperties {
    private boolean enabled = true; private int emailCodeLength = 6; private Duration emailCodeTtl = Duration.ofMinutes(10); private Duration resendInterval = Duration.ofSeconds(60); private int maxVerifyAttempts = 5; private int maxEmailRequestsPerWindow = 5; private int maxIpRequestsPerWindow = 20; private int maxRegistrationRequestsPerWindow = 10; private Duration rateLimitWindow = Duration.ofHours(1); private String codeHmacSecret;
    public boolean isEnabled() { return enabled; } public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public int getEmailCodeLength() { return emailCodeLength; } public void setEmailCodeLength(int emailCodeLength) { this.emailCodeLength = emailCodeLength; }
    public Duration getEmailCodeTtl() { return emailCodeTtl; } public void setEmailCodeTtl(Duration emailCodeTtl) { this.emailCodeTtl = emailCodeTtl; }
    public Duration getResendInterval() { return resendInterval; } public void setResendInterval(Duration resendInterval) { this.resendInterval = resendInterval; }
    public int getMaxVerifyAttempts() { return maxVerifyAttempts; } public void setMaxVerifyAttempts(int maxVerifyAttempts) { this.maxVerifyAttempts = maxVerifyAttempts; }
    public int getMaxEmailRequestsPerWindow() { return maxEmailRequestsPerWindow; } public void setMaxEmailRequestsPerWindow(int maxEmailRequestsPerWindow) { this.maxEmailRequestsPerWindow = maxEmailRequestsPerWindow; }
    public int getMaxIpRequestsPerWindow() { return maxIpRequestsPerWindow; } public void setMaxIpRequestsPerWindow(int maxIpRequestsPerWindow) { this.maxIpRequestsPerWindow = maxIpRequestsPerWindow; }
    public int getMaxRegistrationRequestsPerWindow() { return maxRegistrationRequestsPerWindow; } public void setMaxRegistrationRequestsPerWindow(int maxRegistrationRequestsPerWindow) { this.maxRegistrationRequestsPerWindow = maxRegistrationRequestsPerWindow; }
    public Duration getRateLimitWindow() { return rateLimitWindow; } public void setRateLimitWindow(Duration rateLimitWindow) { this.rateLimitWindow = rateLimitWindow; }
    public String getCodeHmacSecret() { return codeHmacSecret; } public void setCodeHmacSecret(String codeHmacSecret) { this.codeHmacSecret = codeHmacSecret; }
}
