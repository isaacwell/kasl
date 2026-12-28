-- 코어 테스트용 사이트 스키마 변경. 회원만 보는 콘텐츠 종류의 테스트 엔티티(TestMemberNote)의 테이블.
CREATE TABLE site.test_member_note (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    status text NOT NULL,
    published_at timestamptz,
    scheduled_at timestamptz,
    locale text NOT NULL,
    translation_group_id uuid,
    title text NOT NULL,
    CONSTRAINT test_member_note_status_ck CHECK (status IN ('DRAFT', 'SCHEDULED', 'PUBLISHED', 'HIDDEN'))
);
