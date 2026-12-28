-- 기본 게시판 (선택 모듈 kasl-board).
-- 테이블은 kasl 스키마에 둔다. app·ops의 권한은 부트스트랩의 기본 권한(ALTER DEFAULT PRIVILEGES)이 붙인다.

-- 게시판의 설명과, 분류·글이 매달리는 자리. 게시판의 주소·이름·순서는 사이트 설정(kasl.board.boards)이 정하고, 앱이 시작할 때
-- 설정에 있는 게시판의 행이 없으면 만든다. 설정에서 빠진 게시판의 행과 글은 지우지 않고 방문자에게 보이지 않게 둔다.
-- 앞의 여섯 열은 BaseEntity의 열이다.
CREATE TABLE kasl.board (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    slug text NOT NULL,
    description text NOT NULL,
    CONSTRAINT board_slug_uq UNIQUE (slug),
    CONSTRAINT board_slug_ck CHECK (slug ~ '^[a-z][a-z0-9-]{0,49}$')
);

-- 게시판마다의 분류 목록(없어도 된다).
CREATE TABLE kasl.board_category (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    board_id bigint NOT NULL REFERENCES kasl.board (id) ON DELETE CASCADE,
    name text NOT NULL,
    sort_order integer NOT NULL
);

CREATE INDEX board_category_board_ix ON kasl.board_category (board_id, sort_order);

-- 게시판 설명의 다른 언어 값. 기본 언어의 값은 kasl.board.description이다. 행이 없는 언어는 기본 언어의 값으로 보인다.
-- 언어는 사이트가 켠 언어의 BCP 47 표기다.
CREATE TABLE kasl.board_description (
    board_id bigint NOT NULL REFERENCES kasl.board (id) ON DELETE CASCADE,
    locale text NOT NULL,
    description text NOT NULL,
    CONSTRAINT board_description_pk PRIMARY KEY (board_id, locale)
);

-- 분류 이름의 다른 언어 값. 기본 언어의 이름은 kasl.board_category.name이다. 없는 언어는 기본 언어의 이름으로 보인다.
CREATE TABLE kasl.board_category_name (
    category_id bigint NOT NULL REFERENCES kasl.board_category (id) ON DELETE CASCADE,
    locale text NOT NULL,
    name text NOT NULL,
    CONSTRAINT board_category_name_pk PRIMARY KEY (category_id, locale)
);

-- 게시글. 앞의 여섯 열은 BaseEntity, 다음 다섯 열은 Publishable, deleted_* 는 휴지통(Trashable)의 열이다.
-- 파일을 가리키는 열은 두지 않는다(kasl.file_link). 분류를 지우면 그 분류의 글은 관리자가 고른 분류나 분류 없음으로 옮긴다.
-- 글이 하나라도(휴지통 포함) 있는 게시판의 행은 지울 수 없다(참조가 막는다).
CREATE TABLE kasl.board_post (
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
    board_id bigint NOT NULL REFERENCES kasl.board (id),
    category_id bigint REFERENCES kasl.board_category (id) ON DELETE SET NULL,
    title text NOT NULL,
    body text NOT NULL,
    html_sanitizer_version integer NOT NULL,
    pinned boolean NOT NULL,
    CONSTRAINT board_post_status_ck CHECK (status IN ('DRAFT', 'SCHEDULED', 'PUBLISHED', 'HIDDEN'))
);

-- 공개 목록: 게시판과 언어별로, 상단 고정 먼저, 그다음 게시 시각의 내림차순.
CREATE INDEX board_post_public_ix ON kasl.board_post (board_id, locale, pinned DESC, published_at DESC, id DESC)
    WHERE status = 'PUBLISHED' AND deleted_at IS NULL;
-- 예약 공개 작업이 매분 본다.
CREATE INDEX board_post_scheduled_ix ON kasl.board_post (scheduled_at) WHERE status = 'SCHEDULED';
-- 관리자 목록(게시판별)과 게시판 삭제 때의 참조 확인.
CREATE INDEX board_post_board_ix ON kasl.board_post (board_id, id DESC);
-- 다른 언어판이 있는 글을 열 때마다 그 언어판들을 찾는다.
CREATE INDEX board_post_translation_ix ON kasl.board_post (translation_group_id) WHERE translation_group_id IS NOT NULL;
-- 분류를 지울 때 그 분류의 글을 찾는다.
CREATE INDEX board_post_category_ix ON kasl.board_post (category_id) WHERE category_id IS NOT NULL;
