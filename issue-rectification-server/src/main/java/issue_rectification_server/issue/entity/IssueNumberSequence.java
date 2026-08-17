package issue_rectification_server.issue.entity;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.time.LocalDateTime;
@Getter @Setter @TableName("issue_number_sequence")
public class IssueNumberSequence { @TableId private LocalDate businessDate; private Long currentValue; private LocalDateTime updatedAt; }
