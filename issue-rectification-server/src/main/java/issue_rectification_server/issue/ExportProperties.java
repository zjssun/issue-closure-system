package issue_rectification_server.issue;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.export")
public class ExportProperties {
    private int maxRows = 10000;
    private int rowWindowSize = 100;

    public int getMaxRows() { return maxRows; }
    public void setMaxRows(int maxRows) { this.maxRows = maxRows; }
    public int getRowWindowSize() { return rowWindowSize; }
    public void setRowWindowSize(int rowWindowSize) { this.rowWindowSize = rowWindowSize; }
}
