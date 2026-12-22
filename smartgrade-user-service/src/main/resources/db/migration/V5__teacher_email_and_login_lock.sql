ALTER TABLE teacher ADD COLUMN email VARCHAR(254);
ALTER TABLE teacher ADD COLUMN failed_login_attempts INT DEFAULT 0 NOT NULL;
ALTER TABLE teacher ADD COLUMN locked_until TIMESTAMP;

-- 当前开发阶段允许一个邮箱注册多个账号，因此先使用普通索引。
CREATE INDEX idx_teacher_email ON teacher(email);

-- 正式上线启用“一邮箱一账号”时，删除普通索引并执行下面语句：
-- DROP INDEX idx_teacher_email ON teacher;
-- CREATE UNIQUE INDEX uk_teacher_email ON teacher(email);
