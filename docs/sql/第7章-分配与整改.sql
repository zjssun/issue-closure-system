-- 问题整改系统：第 7 章分配与整改
-- 手动执行顺序：第4章 SQL -> 第5章 SQL -> 第6章 SQL -> 本文件。
-- 本文件仅供在 XAMPP/phpMyAdmin 中手动执行，应用不会自动执行。
USE issue_rectification;

-- 1. 问题快照：补充整改开始日期并记录最后操作人。due_date 继续作为整改结束日期。
ALTER TABLE issue_record
  ADD COLUMN rectification_start_date DATE NULL AFTER assignee_id,
  ADD COLUMN updated_by BIGINT NULL AFTER created_by,
  ADD KEY idx_issue_record_updated_by (updated_by),
  ADD CONSTRAINT fk_issue_record_updated_by FOREIGN KEY (updated_by) REFERENCES sys_user(id);

-- 历史问题把登记人作为最后操作人；保留 NULL 兼容能力。
UPDATE issue_record SET updated_by = created_by WHERE updated_by IS NULL;

-- 2. 扩展不可变动作记录，支持乐观锁结果快照和动作幂等。
ALTER TABLE issue_action_record
  ADD COLUMN client_action_id CHAR(36) NULL AFTER operator_id,
  ADD COLUMN old_assignee_id BIGINT NULL AFTER to_status,
  ADD COLUMN new_assignee_id BIGINT NULL AFTER old_assignee_id,
  ADD COLUMN old_rectification_start_date DATE NULL AFTER new_assignee_id,
  ADD COLUMN new_rectification_start_date DATE NULL AFTER old_rectification_start_date,
  ADD COLUMN old_due_date DATE NULL AFTER new_rectification_start_date,
  ADD COLUMN new_due_date DATE NULL AFTER old_due_date,
  MODIFY COLUMN detail LONGTEXT NULL,
  ADD COLUMN result_version INT NULL AFTER detail,
  ADD COLUMN result_assignee_id BIGINT NULL AFTER result_version,
  ADD COLUMN result_rectification_start_date DATE NULL AFTER result_assignee_id,
  ADD COLUMN result_due_date DATE NULL AFTER result_rectification_start_date,
  ADD UNIQUE KEY uk_issue_action_operator_client (operator_id, client_action_id),
  ADD KEY idx_issue_action_old_assignee (old_assignee_id),
  ADD KEY idx_issue_action_new_assignee (new_assignee_id),
  ADD KEY idx_issue_action_result_assignee (result_assignee_id),
  ADD CONSTRAINT fk_issue_action_old_assignee FOREIGN KEY (old_assignee_id) REFERENCES sys_user(id),
  ADD CONSTRAINT fk_issue_action_new_assignee FOREIGN KEY (new_assignee_id) REFERENCES sys_user(id),
  ADD CONSTRAINT fk_issue_action_result_assignee FOREIGN KEY (result_assignee_id) REFERENCES sys_user(id);

-- 第 6 章只允许 CREATE；替换为第 7 章动作集合。
-- XAMPP 可能使用 MariaDB，而 MySQL 8 与 MariaDB 的删除 CHECK 语法不同，因此按版本动态选择。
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
  ADD CONSTRAINT chk_issue_action_type CHECK (action_type IN ('CREATE','ASSIGN','REASSIGN','START','SUBMIT'));

-- 历史 CREATE 动作没有客户端动作标识，保持 NULL；补齐可返回的版本结果。
UPDATE issue_action_record SET result_version = 0 WHERE action_type = 'CREATE' AND result_version IS NULL;

-- 3. 区分登记附件与整改提交附件。历史附件统一视为 ISSUE_CREATE。
ALTER TABLE issue_attachment
  ADD COLUMN business_purpose VARCHAR(30) NOT NULL DEFAULT 'ISSUE_CREATE' AFTER uploader_id,
  ADD COLUMN target_issue_id BIGINT NULL AFTER business_purpose,
  ADD KEY idx_issue_attachment_purpose_target (business_purpose, target_issue_id, status),
  ADD CONSTRAINT fk_issue_attachment_target_issue FOREIGN KEY (target_issue_id) REFERENCES issue_record(id),
  ADD CONSTRAINT chk_issue_attachment_purpose CHECK (business_purpose IN ('ISSUE_CREATE','RECTIFICATION_SUBMIT'));

UPDATE issue_attachment SET business_purpose = 'ISSUE_CREATE' WHERE business_purpose IS NULL OR business_purpose = '';

-- 4. 精确关联每次 SUBMIT 动作和本次整改附件，动作与关联均只新增、不修改历史。
CREATE TABLE IF NOT EXISTS issue_action_attachment (
  id BIGINT NOT NULL AUTO_INCREMENT,
  action_record_id BIGINT NOT NULL,
  attachment_id BIGINT NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_issue_action_attachment (action_record_id, attachment_id),
  KEY idx_issue_action_attachment_attachment (attachment_id),
  CONSTRAINT fk_issue_action_attachment_action FOREIGN KEY (action_record_id) REFERENCES issue_action_record(id),
  CONSTRAINT fk_issue_action_attachment_attachment FOREIGN KEY (attachment_id) REFERENCES issue_attachment(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
