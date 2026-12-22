-- 开发演示数据清理：只保留李超老师、助教和管理员三个演示账号。
DELETE FROM email_verification_code;
DELETE FROM teacher_comment_profile
WHERE teacher_id NOT IN (1, 2, 3);
DELETE FROM teacher_notification_channel
WHERE teacher_id NOT IN (1, 2, 3);
DELETE FROM teacher
WHERE account NOT IN ('teacher1', 'assistant1', 'admin');

UPDATE teacher
SET email = '3865327010@qq.com',
    failed_login_attempts = 0,
    locked_until = NULL
WHERE account IN ('teacher1', 'assistant1', 'admin');

DELETE FROM teacher_notification_channel
WHERE teacher_id IN (1, 2, 3);

INSERT INTO teacher_notification_channel
    (teacher_id, phone, contact, sms_enabled, updated_at)
SELECT teacher_id, '3865327010@qq.com', '3865327010@qq.com', TRUE, CURRENT_TIMESTAMP
FROM teacher
WHERE account IN ('teacher1', 'assistant1', 'admin');
