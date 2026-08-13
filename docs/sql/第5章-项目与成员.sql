-- 问题整改系统：第 5 章项目与项目成员
-- 请先在 XAMPP/phpMyAdmin 中选择（或先创建）issue_rectification 数据库，并先执行第 4 章 SQL。
-- 本文件创建项目与成员关系；不修改 sys_user，也不在应用启动时初始化任何项目角色。
-- 所有已登录用户都可以通过业务接口创建项目，并自动成为该项目的 MANAGER。

CREATE DATABASE IF NOT EXISTS issue_rectification
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;
USE issue_rectification;

CREATE TABLE IF NOT EXISTS project (
  id BIGINT NOT NULL AUTO_INCREMENT,
  name VARCHAR(100) NOT NULL,
  code VARCHAR(30) NOT NULL,
  description VARCHAR(500) NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  created_by BIGINT NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  deleted TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_project_code (code),
  KEY idx_project_updated_at_id (updated_at, id),
  KEY idx_project_created_by (created_by),
  CONSTRAINT chk_project_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
  CONSTRAINT fk_project_created_by FOREIGN KEY (created_by) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS project_member (
  id BIGINT NOT NULL AUTO_INCREMENT,
  project_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  project_role VARCHAR(30) NOT NULL,
  joined_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_project_member_project_user (project_id, user_id),
  KEY idx_project_member_user_id (user_id),
  KEY idx_project_member_project_id (project_id),
  KEY idx_project_member_project_role (project_id, project_role),
  CONSTRAINT chk_project_member_role CHECK (project_role IN ('MEMBER', 'RECTIFIER', 'MANAGER')),
  CONSTRAINT fk_project_member_project FOREIGN KEY (project_id) REFERENCES project(id),
  CONSTRAINT fk_project_member_user FOREIGN KEY (user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 以下内容仅初始化可选的演示项目和演示项目负责人，不是普通用户创建项目的前置条件。
-- 如果下方 SELECT 找不到 username = 'manager' 的账号，请先执行“第4章-用户认证与邮件通知.sql”。
-- 不硬编码用户 ID，不创建任何明文密码账号；可重复执行。
INSERT INTO project (name, code, description, status, created_by, deleted)
SELECT '问题整改演示项目', 'ISSUE-DEMO-001', '用于初始化项目负责人和验证第 5 章功能的演示项目', 'ACTIVE', u.id, 0
FROM sys_user u
WHERE u.username = 'manager' AND u.enabled = 1 AND u.deleted = 0
ON DUPLICATE KEY UPDATE
  updated_at = CURRENT_TIMESTAMP(3);

INSERT INTO project_member (project_id, user_id, project_role)
SELECT p.id, u.id, 'MANAGER'
FROM project p
JOIN sys_user u ON u.username = 'manager' AND u.enabled = 1 AND u.deleted = 0
WHERE p.code = 'ISSUE-DEMO-001' AND p.deleted = 0
ON DUPLICATE KEY UPDATE
  updated_at = CURRENT_TIMESTAMP(3);
