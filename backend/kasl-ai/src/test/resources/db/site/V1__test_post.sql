-- kasl-ai 테스트용 사이트 스키마. 공개 상태와 휴지통이 있는 테스트 글(TestPost): 번역 만들기와 방문자 AI의 검색 도구를 테스트한다.
CREATE TABLE site.test_post (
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
    deleted_at timestamptz,
    deleted_by bigint,
    title text NOT NULL,
    body text NOT NULL DEFAULT '',
    html_sanitizer_version integer NOT NULL DEFAULT 0,
    CONSTRAINT test_post_status_ck CHECK (status IN ('DRAFT', 'SCHEDULED', 'PUBLISHED', 'HIDDEN'))
);
