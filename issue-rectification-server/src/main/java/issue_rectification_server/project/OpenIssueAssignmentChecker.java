package issue_rectification_server.project;

/**
 * 第 6 章接入问题模块后，以真实“未关闭责任问题”查询替换本实现。
 * 当前项目阶段尚未建立问题表，因此默认没有未关闭责任问题。
 */
public interface OpenIssueAssignmentChecker {
    boolean hasOpenAssignedIssues(Long projectId, Long userId);
}
