-- 코어 테스트용 사이트 스키마 변경. BaseEntity를 상속한 테스트 엔티티(TestNote)의 테이블.
CREATE TABLE site.test_note (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    title text NOT NULL
);
