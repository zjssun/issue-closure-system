package issue_rectification_server.issue;
import issue_rectification_server.common.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
@Service
public class IssueNumberService {
 private static final DateTimeFormatter DATE=DateTimeFormatter.BASIC_ISO_DATE; private final IssueNumberSequenceMapper sequences;
 public IssueNumberService(IssueNumberSequenceMapper sequences){this.sequences=sequences;}
 public String next(LocalDate businessDate){
  sequences.ensureDate(businessDate); Long current=sequences.lockCurrentValue(businessDate);
  if(current==null) throw new BusinessException(ErrorCode.ISSUE_NUMBER_GENERATION_FAILED,"问题编号生成失败",HttpStatus.INTERNAL_SERVER_ERROR);
  long next=Math.addExact(current,1); if(sequences.updateValue(businessDate,next)!=1) throw new BusinessException(ErrorCode.ISSUE_NUMBER_GENERATION_FAILED,"问题编号生成失败",HttpStatus.INTERNAL_SERVER_ERROR);
  return "ISS-"+DATE.format(businessDate)+"-"+String.format("%04d",next);
 }
}
