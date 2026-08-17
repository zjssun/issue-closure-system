package issue_rectification_server.issue;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import issue_rectification_server.issue.entity.IssueNumberSequence;
import org.apache.ibatis.annotations.*;
import java.time.LocalDate;
@Mapper public interface IssueNumberSequenceMapper extends BaseMapper<IssueNumberSequence> {
 @Insert("INSERT INTO issue_number_sequence(business_date,current_value,updated_at) VALUES(#{date},0,NOW(3)) ON DUPLICATE KEY UPDATE updated_at=updated_at") int ensureDate(LocalDate date);
 @Select("SELECT current_value FROM issue_number_sequence WHERE business_date=#{date} FOR UPDATE") Long lockCurrentValue(LocalDate date);
 @Update("UPDATE issue_number_sequence SET current_value=#{value},updated_at=NOW(3) WHERE business_date=#{date}") int updateValue(@Param("date") LocalDate date,@Param("value") long value);
}
