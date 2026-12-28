-- 테스트용: 실행될 때의 lock_timeout을 남긴다.
CREATE TABLE kasl.lock_probe AS SELECT current_setting('lock_timeout') AS lock_timeout,
    current_setting('statement_timeout') AS statement_timeout;
