package issue_rectification_server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;
import issue_rectification_server.issue.AttachmentProperties;
import issue_rectification_server.issue.ExportProperties;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({AttachmentProperties.class, ExportProperties.class})
public class IssueRectificationServerApplication {

	public static void main(String[] args) {
		SpringApplication.run(IssueRectificationServerApplication.class, args);
	}

}
