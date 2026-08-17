package issue_rectification_server.issue;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import java.time.Duration;
@ConfigurationProperties(prefix="app.attachment")
public class AttachmentProperties {
 private DataSize maxFileSize=DataSize.ofMegabytes(200); private int maxFilesPerIssue=6; private Duration tempTtl=Duration.ofHours(24); private String storageRoot;
 public DataSize getMaxFileSize(){return maxFileSize;} public void setMaxFileSize(DataSize v){maxFileSize=v;}
 public int getMaxFilesPerIssue(){return maxFilesPerIssue;} public void setMaxFilesPerIssue(int v){maxFilesPerIssue=v;}
 public Duration getTempTtl(){return tempTtl;} public void setTempTtl(Duration v){tempTtl=v;}
 public String getStorageRoot(){return storageRoot;} public void setStorageRoot(String v){storageRoot=v;}
}
