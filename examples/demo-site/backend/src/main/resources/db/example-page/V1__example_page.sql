-- 견본 페이지 (단일 페이지형: 언어마다 레코드 하나를 고친다. 공개 상태와 휴지통이 없다).
CREATE TABLE site.example_page (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    locale text NOT NULL,
    title text NOT NULL,
    body text NOT NULL,
    html_sanitizer_version integer NOT NULL,
    CONSTRAINT example_page_locale_ux UNIQUE (locale)
);
