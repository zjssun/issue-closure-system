package issue_rectification_server.dashboard.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class DashboardEventCountRow {
    private LocalDate eventDate;
    private long count;
}
