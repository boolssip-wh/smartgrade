-- 最终演示只保留教师和助教两种用户身份。
DELETE FROM email_verification_code
WHERE target_account = 'admin';

DELETE FROM teacher_comment_profile
WHERE teacher_id IN (SELECT teacher_id FROM teacher WHERE account = 'admin');

DELETE FROM teacher_notification_channel
WHERE teacher_id IN (SELECT teacher_id FROM teacher WHERE account = 'admin');

DELETE FROM teacher
WHERE account = 'admin';
