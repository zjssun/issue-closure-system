-- 问题整改系统：第 7 章整改起止日期补充脚本
-- 仅当“第7章-分配与整改.sql”已经执行过时，手动执行本文件。
-- 如果尚未执行第 7 章主脚本，直接执行更新后的主脚本即可，不需要再执行本文件。
USE issue_rectification;

-- issue_record：当前整改周期的开始日期；due_date 继续表示结束日期。
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'issue_record'
     AND COLUMN_NAME = 'rectification_start_date') = 0,
  'ALTER TABLE issue_record ADD COLUMN rectification_start_date DATE NULL AFTER assignee_id',
  'SELECT 1'
);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- issue_action_record：保存每次分配前后的开始日期，以及幂等结果快照。
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'issue_action_record'
     AND COLUMN_NAME = 'old_rectification_start_date') = 0,
  'ALTER TABLE issue_action_record ADD COLUMN old_rectification_start_date DATE NULL AFTER new_assignee_id',
  'SELECT 1'
);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'issue_action_record'
     AND COLUMN_NAME = 'new_rectification_start_date') = 0,
  'ALTER TABLE issue_action_record ADD COLUMN new_rectification_start_date DATE NULL AFTER old_rectification_start_date',
  'SELECT 1'
);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'issue_action_record'
     AND COLUMN_NAME = 'result_rectification_start_date') = 0,
  'ALTER TABLE issue_action_record ADD COLUMN result_rectification_start_date DATE NULL AFTER result_assignee_id',
  'SELECT 1'
);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
