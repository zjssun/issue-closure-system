package issue_rectification_server.common;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

import java.time.ZoneId;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BusinessTimeBeanTest {
    @Test
    void springCreatesBusinessTimeUsingConfiguredZone() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(
                new MapPropertySource("test", Map.of("app.business-zone", "UTC")));
            context.register(BusinessTime.class);
            context.refresh();

            assertThat(context.getBean(BusinessTime.class).zoneId()).isEqualTo(ZoneId.of("UTC"));
        }
    }
}