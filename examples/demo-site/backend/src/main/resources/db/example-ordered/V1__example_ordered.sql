-- 견본 정렬 항목 (정렬 목록형: 개수가 적고 관리자가 순서를 직접 정한다. 공개 상태는 없고 휴지통은 쓴다).
CREATE TABLE site.example_ordered (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    deleted_at timestamptz,
    deleted_by bigint,
    name text NOT NULL,
    description text NOT NULL,
    sort_order integer NOT NULL
);
