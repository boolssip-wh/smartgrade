-- 助教演示账号使用独立演示密码：Assist2026。
UPDATE teacher
SET password_hash = '$2a$10$4ObRAgzUnr84b9HzRHdMSOjwEy/Wn3w0NOFTv2Zhnq6ebwUS/lFbW',
    failed_login_attempts = 0,
    locked_until = NULL
WHERE account = 'assistant1';
