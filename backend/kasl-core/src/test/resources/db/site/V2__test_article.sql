-- 코어 테스트용 사이트 스키마 변경. 공개 상태와 휴지통이 있는 테스트 엔티티(TestArticle)의 테이블.
CREATE TABLE site.test_article (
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
    slug text,
    body text NOT NULL DEFAULT '',
    html_sanitizer_version integer NOT NULL DEFAULT 0,
    CONSTRAINT test_article_status_ck CHECK (status IN ('DRAFT', 'SCHEDULED', 'PUBLISHED', 'HIDDEN'))
);

-- slug는 같은 언어 안에서, 삭제되지 않은 것끼리만 고유하다.
CREATE UNIQUE INDEX test_article_slug_ux ON site.test_article (locale, slug) WHERE deleted_at IS NULL;
