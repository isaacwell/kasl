-- 견본 게시물 (게시물형: 목록 + 상세, 공개 상태, 본문, 첨부, 휴지통). 데모에서는 "행사 안내"로 쓴다.
-- 앞의 여섯 열은 BaseEntity, 다음 다섯 열은 Publishable, deleted_* 는 휴지통(Trashable)의 열이다. 파일을 가리키는 열은 두지 않는다(kasl.file_link).
CREATE TABLE site.example_post (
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
    body text NOT NULL,
    html_sanitizer_version integer NOT NULL,
    -- 게시판에 없는 이 기능만의 열(행사 날짜와 장소). 필요 없으면 이 세 열과 아래 제약 example_post_dates_ck를 지운다.
    starts_on date NOT NULL,
    -- 비어 있으면 하루 행사다.
    ends_on date,
    venue text NOT NULL,
    CONSTRAINT example_post_dates_ck CHECK (ends_on IS NULL OR ends_on >= starts_on),
    CONSTRAINT example_post_status_ck CHECK (status IN ('DRAFT', 'SCHEDULED', 'PUBLISHED', 'HIDDEN'))
);

-- 공개 목록: 언어별로, 게시 시각의 내림차순.
CREATE INDEX example_post_public_ix ON site.example_post (locale, published_at DESC, id DESC)
    WHERE status = 'PUBLISHED' AND deleted_at IS NULL;
-- 예약 공개 작업이 매분 본다.
CREATE INDEX example_post_scheduled_ix ON site.example_post (scheduled_at) WHERE status = 'SCHEDULED';
-- 다른 언어판이 있는 글을 열 때마다 그 언어판들을 찾는다.
CREATE INDEX example_post_translation_ix ON site.example_post (translation_group_id)
    WHERE translation_group_id IS NOT NULL;
