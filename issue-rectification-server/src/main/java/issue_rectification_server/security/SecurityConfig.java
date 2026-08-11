package issue_rectification_server.security;

import issue_rectification_server.common.ApiResponse;
import issue_rectification_server.common.ErrorCode;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper mapper, SessionAuthenticationFilter filter)
        throws Exception {
        http.csrf(csrf -> csrf.disable())
            .cors(cors -> { })
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(authorize -> authorize
                .requestMatchers("/api/public/**", "/api/auth/login", "/api/auth/register", "/api/auth/email-codes", "/actuator/health")
                .permitAll()
                .anyRequest()
                .authenticated())
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint((request, response, error) -> json(
                    response, mapper, HttpServletResponse.SC_UNAUTHORIZED, ErrorCode.UNAUTHORIZED, "登录状态已失效或未登录"))
                .accessDeniedHandler((request, response, error) -> json(
                    response, mapper, HttpServletResponse.SC_FORBIDDEN, ErrorCode.FORBIDDEN, "无权执行此操作")))
            .formLogin(form -> form.disable())
            .httpBasic(basic -> basic.disable())
            .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private static void json(HttpServletResponse response, ObjectMapper mapper, int status, String code, String message)
        throws java.io.IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        mapper.writeValue(response.getOutputStream(), ApiResponse.error(code, message));
    }
}
