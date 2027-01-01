-- 코어 테스트용 사이트 스키마 변경. 기한 삭제 선언(RetentionSchedule)의 테스트 테이블. memo와 file_name은 긴 글 열의 경고를 확인하는 데 사용한다.
CREATE TABLE site.test_counsel (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    parent_id bigint,
    member_id bigint,
    created_at timestamptz,
    closed_at timestamptz,
    status text NOT NULL DEFAULT 'CLOSED',
    memo text,
    summary text,
    file_name varchar(300),
    CONSTRAINT test_counsel_status_ck CHECK (status IN ('OPEN', 'CLOSED')),
    CONSTRAINT test_counsel_summary_ck CHECK (char_length(summary) BETWEEN 1 AND 200)
);
