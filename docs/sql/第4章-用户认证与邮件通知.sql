-- 问题整改系统：第 4 章用户认证、会话与邮件通知
-- 请在 XAMPP/phpMyAdmin 中选择（或先创建）issue_rectification 数据库后手动执行。
-- sys_user 只保存系统账号信息；项目成员关系和项目角色将在第 5 章保存到 project_member.project_role。

CREATE DATABASE IF NOT EXISTS issue_rectification
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;
USE issue_rectification;

CREATE TABLE IF NOT EXISTS sys_user (
  id BIGINT NOT NULL AUTO_INCREMENT,
  username VARCHAR(50) NOT NULL,
  email VARCHAR(254) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL,
  email_verified_at DATETIME(3) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  display_name VARCHAR(50) NOT NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  deleted TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_user_username (username),
  UNIQUE KEY uk_sys_user_email (email),
  KEY idx_sys_user_display_name (display_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS auth_session (
  id CHAR(36) NOT NULL,
  user_id BIGINT NOT NULL,
  expires_at DATETIME(3) NOT NULL,
  revoked_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_auth_session_user_id (user_id),
  KEY idx_auth_session_expires_at (expires_at),
  CONSTRAINT fk_auth_session_user FOREIGN KEY (user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS notification_record (
  id BIGINT NOT NULL AUTO_INCREMENT,
  business_event_key VARCHAR(160) NOT NULL,
  event_type VARCHAR(60) NOT NULL,
  recipient_user_id BIGINT NULL,
  recipient_email VARCHAR(254) NOT NULL,
  template_code VARCHAR(80) NOT NULL,
  send_status VARCHAR(20) NOT NULL,
  attempt_count INT NOT NULL DEFAULT 0,
  next_retry_at DATETIME(3) NULL,
  sent_at DATETIME(3) NULL,
  last_failure_summary VARCHAR(500) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_notification_event_template_recipient (business_event_key, template_code, recipient_email),
  KEY idx_notification_send_status_retry (send_status, next_retry_at),
  KEY idx_notification_recipient_user_id (recipient_user_id),
  CONSTRAINT fk_notification_recipient_user FOREIGN KEY (recipient_user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 本地演示账号：manager / Manager@2026。请在首次部署后立即修改密码。
-- 该名称仅为登录账号，不代表任何项目角色。下列摘要是 BCrypt，绝不在任何 API 响应中返回。
INSERT INTO sys_user (username, email, email_verified_at, password_hash, display_name, enabled, deleted)
VALUES ('manager', 'manager@example.test', NOW(3), '$2a$10$xfBtV7zkNLfevrEhYW/WQek1ZL.c.88Oe3c4r3u9MiH/ACAkAmepW', '本地演示账号', 1, 0)
ON DUPLICATE KEY UPDATE updated_at = CURRENT_TIMESTAMP(3);
