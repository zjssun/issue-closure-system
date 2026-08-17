-- 问题整改系统：第 8 章验收与关闭
-- 手动执行顺序：第4章 SQL -> 第5章 SQL -> 第6章 SQL -> 第7章主SQL
--              ->（如需要）第7章整改起止日期补充SQL -> 本文件。
-- 本文件仅供在 XAMPP/phpMyAdmin 中手动执行，应用不会自动执行。
USE issue_rectification;

-- 1. 问题关闭快照：只有 APPROVE 成功后 closed_at 才有值。
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'issue_record'
     AND COLUMN_NAME = 'closed_at') = 0,
  'ALTER TABLE issue_record ADD COLUMN closed_at DATETIME(3) NULL AFTER due_date',
  'SELECT 1'
);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.STATISTICS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'issue_record'
     AND INDEX_NAME = 'idx_issue_record_status_closed') = 0,
  'ALTER TABLE issue_record ADD KEY idx_issue_record_status_closed (status, closed_at, id)',
  'SELECT 1'
);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 修复历史异常快照：未关闭问题不保留关闭时间。
UPDATE issue_record SET closed_at = NULL WHERE status <> 'CLOSED' AND closed_at IS NOT NULL;

-- 2. 动作幂等结果快照：重放 APPROVE 时返回原关闭时间，不能读取问题当前状态伪造结果。
SET @ddl = IF(
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'issue_action_record'
     AND COLUMN_NAME = 'result_closed_at') = 0,
  'ALTER TABLE issue_action_record ADD COLUMN result_closed_at DATETIME(3) NULL AFTER result_due_date',
  'SELECT 1'
);
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 3. 将动作检查约束从第 7 章集合扩展为验收和退回动作。
-- 兼容 XAMPP 常见的 MariaDB 与 MySQL 8 删除 CHECK 语法。
SET @drop_issue_action_check = (
  SELECT CASE
    WHEN COUNT(*) = 0 THEN 'SELECT 1'
    WHEN VERSION() LIKE '%MariaDB%' THEN 'ALTER TABLE issue_action_record DROP CONSTRAINT chk_issue_action_type'
    ELSE 'ALTER TABLE issue_action_record DROP CHECK chk_issue_action_type'
  END
  FROM information_schema.TABLE_CONSTRAINTS
  WHERE CONSTRAINT_SCHEMA = DATABASE()
    AND TABLE_NAME = 'issue_action_record'
    AND CONSTRAINT_NAME = 'chk_issue_action_type'
    AND CONSTRAINT_TYPE = 'CHECK'
);
PREPARE drop_issue_action_check_stmt FROM @drop_issue_action_check;
EXECUTE drop_issue_action_check_stmt;
DEALLOCATE PREPARE drop_issue_action_check_stmt;

ALTER TABLE issue_action_record
  ADD CONSTRAINT chk_issue_action_type
  CHECK (action_type IN ('CREATE','ASSIGN','REASSIGN','START','SUBMIT','APPROVE','REJECT'));

-- 4. 一致性检查（只查询，不修改业务数据）。
SELECT COUNT(*) AS invalid_open_issue_closed_at
FROM issue_record
WHERE status <> 'CLOSED' AND closed_at IS NOT NULL;

SELECT COUNT(*) AS invalid_approve_snapshot
FROM issue_action_record
WHERE action_type = 'APPROVE' AND result_closed_at IS NULL;
