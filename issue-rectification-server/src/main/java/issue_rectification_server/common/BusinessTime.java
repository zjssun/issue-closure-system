package issue_rectification_server.common;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

@Component
public class BusinessTime {
    private final ZoneId zoneId;
    private final Clock clock;

    @Autowired
    public BusinessTime(@Value("${app.business-zone:Asia/Shanghai}") String zoneId) {
        this(ZoneId.of(zoneId), null);
    }

    public BusinessTime(ZoneId zoneId, Clock clock) {
        this.zoneId = zoneId;
        this.clock = clock == null ? Clock.system(zoneId) : clock.withZone(zoneId);
    }

    public ZoneId zoneId() { return zoneId; }
    public LocalDate today() { return LocalDate.now(clock); }
    public LocalDateTime now() { return LocalDateTime.now(clock); }
    public OffsetDateTime offsetNow() { return OffsetDateTime.now(clock); }
}
