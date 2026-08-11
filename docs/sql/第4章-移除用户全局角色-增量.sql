-- 第 4 章角色模型调整：已执行旧版 SQL 的数据库手动增量参考。
-- 本文件不会自动执行，也不会删除账号、认证会话或通知记录。
-- 执行前请务必先确认当前实际建表定义和 CHECK 约束名称：
SHOW CREATE TABLE sys_user;

-- 在上方输出中找到旧 role 列对应的 CHECK 约束名称后，按当前 MySQL/XAMPP 版本选择其中一种语法执行。
-- 将 <实际约束名> 替换为 SHOW CREATE TABLE 的真实名称（例如 sys_user_chk_1），不要直接复制尖括号。
-- MySQL 8 常见语法：
-- ALTER TABLE sys_user DROP CHECK <实际约束名>;
-- 部分版本可使用：
-- ALTER TABLE sys_user DROP CONSTRAINT <实际约束名>;

-- 确认旧 role CHECK 已移除后，再删除旧的全局角色字段：
-- ALTER TABLE sys_user DROP COLUMN role;

-- 完成后再次确认：
-- SHOW CREATE TABLE sys_user;
-- 本次迁移不创建 project_member，也不新增 project_role；项目成员关系和项目角色留待第 5 章实现。
