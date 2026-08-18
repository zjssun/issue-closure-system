-- 问题整改系统：第 9 章统计查询索引
-- 本文件仅供在 XAMPP/phpMyAdmin 中手动执行，应用不会自动执行。
-- 执行前请先完成第 4～8 章 SQL。
USE issue_rectification;

-- 1. 支持按负责人范围筛选项目，覆盖 user_id + project_role + project_id 的权限连接。
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.STATISTICS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'project_member'
     AND INDEX_NAME = 'idx_project_member_user_role_project') = 0,
  'ALTER TABLE project_member ADD KEY idx_project_member_user_role_project (user_id, project_role, project_id)',
  'SELECT 1'
);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2. 支持按项目和关闭时间统计关闭趋势。
-- 第 8 章已有 (status, closed_at, id)，但看板首先按负责人项目范围连接，因此补充项目维度索引。
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.STATISTICS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'issue_record'
     AND INDEX_NAME = 'idx_issue_record_project_closed') = 0,
  'ALTER TABLE issue_record ADD KEY idx_issue_record_project_closed (project_id, closed_at, id)',
  'SELECT 1'
);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 3. 只读检查。
SHOW INDEX FROM project_member WHERE Key_name = 'idx_project_member_user_role_project';
SHOW INDEX FROM issue_record WHERE Key_name = 'idx_issue_record_project_closed';