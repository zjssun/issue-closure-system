-- 问题整改系统：第 6 章问题登记、附件与操作记录
-- 手动执行顺序：第4章 SQL -> 第5章 SQL -> 本文件。请勿由应用自动执行。
USE issue_rectification;

CREATE TABLE IF NOT EXISTS issue_number_sequence (
  business_date DATE NOT NULL,
  current_value BIGINT NOT NULL DEFAULT 0,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (business_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS issue_record (
  id BIGINT NOT NULL AUTO_INCREMENT,
  issue_no VARCHAR(40) NOT NULL,
  client_request_id CHAR(36) NOT NULL,
  project_id BIGINT NOT NULL,
  title VARCHAR(100) NOT NULL,
  description VARCHAR(2000) NOT NULL,
  issue_type VARCHAR(20) NOT NULL,
  location VARCHAR(100) NULL,
  priority VARCHAR(20) NOT NULL,
  status VARCHAR(30) NOT NULL,
  suggested_assignee_id BIGINT NULL,
  assignee_id BIGINT NULL,
  due_date DATE NULL,
  created_by BIGINT NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  version INT NOT NULL DEFAULT 0,
  deleted TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_issue_record_issue_no (issue_no),
  UNIQUE KEY uk_issue_record_creator_request (created_by, client_request_id),
  KEY idx_issue_record_project_created (project_id, created_at, id),
  KEY idx_issue_record_status_created (status, created_at, id),
  KEY idx_issue_record_priority_created (priority, created_at, id),
  KEY idx_issue_record_assignee_status (assignee_id, status),
  KEY idx_issue_record_due_status (due_date, status),
  KEY idx_issue_record_created_by (created_by),
  CONSTRAINT chk_issue_record_type CHECK (issue_type IN ('QUALITY','SAFETY','SCHEDULE','OTHER')),
  CONSTRAINT chk_issue_record_priority CHECK (priority IN ('LOW','MEDIUM','HIGH')),
  CONSTRAINT chk_issue_record_status CHECK (status IN ('PENDING_ASSIGNMENT','PENDING_RECTIFICATION','RECTIFYING','PENDING_ACCEPTANCE','CLOSED')),
  CONSTRAINT fk_issue_record_project FOREIGN KEY (project_id) REFERENCES project(id),
  CONSTRAINT fk_issue_record_suggested_assignee FOREIGN KEY (suggested_assignee_id) REFERENCES sys_user(id),
  CONSTRAINT fk_issue_record_assignee FOREIGN KEY (assignee_id) REFERENCES sys_user(id),
  CONSTRAINT fk_issue_record_created_by FOREIGN KEY (created_by) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS issue_action_record (
  id BIGINT NOT NULL AUTO_INCREMENT,
  issue_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  action_type VARCHAR(30) NOT NULL,
  operator_id BIGINT NOT NULL,
  from_status VARCHAR(30) NULL,
  to_status VARCHAR(30) NOT NULL,
  detail VARCHAR(500) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_issue_action_timeline (issue_id, created_at, id),
  KEY idx_issue_action_project (project_id),
  CONSTRAINT chk_issue_action_type CHECK (action_type IN ('CREATE')),
  CONSTRAINT fk_issue_action_issue FOREIGN KEY (issue_id) REFERENCES issue_record(id),
  CONSTRAINT fk_issue_action_project FOREIGN KEY (project_id) REFERENCES project(id),
  CONSTRAINT fk_issue_action_operator FOREIGN KEY (operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS issue_attachment (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL,
  issue_id BIGINT NULL,
  uploader_id BIGINT NOT NULL,
  original_name VARCHAR(255) NOT NULL,
  storage_name VARCHAR(100) NOT NULL,
  storage_relative_path VARCHAR(255) NOT NULL,
  file_size BIGINT NOT NULL,
  extension VARCHAR(30) NULL,
  detected_content_type VARCHAR(120) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'TEMP',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  bound_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_issue_attachment_storage_name (storage_name),
  KEY idx_issue_attachment_temp_cleanup (status, created_at),
  KEY idx_issue_attachment_issue (issue_id, status, id),
  KEY idx_issue_attachment_project (project_id, status),
  KEY idx_issue_attachment_uploader (uploader_id, status),
  CONSTRAINT chk_issue_attachment_status CHECK (status IN ('TEMP','BOUND')),
  CONSTRAINT fk_issue_attachment_project FOREIGN KEY (project_id) REFERENCES project(id),
  CONSTRAINT fk_issue_attachment_issue FOREIGN KEY (issue_id) REFERENCES issue_record(id),
  CONSTRAINT fk_issue_attachment_uploader FOREIGN KEY (uploader_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
