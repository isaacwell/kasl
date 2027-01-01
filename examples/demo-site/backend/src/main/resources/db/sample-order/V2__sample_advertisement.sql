-- 표시·광고 기록의 견본. 사이트가 한 표시·광고의 내용과 기간을 적는 표이고, 구매자 정보는 없다(전자상거래법 시행령 제6조 ① 1호).
-- ended_at: 표시·광고를 마친 때. 6개월의 보존 기간을 이때부터 센다. 마치지 않았으면 NULL이다.
CREATE TABLE site.sample_advertisement (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title text NOT NULL,
    content text NOT NULL,
    started_at timestamptz NOT NULL,
    ended_at timestamptz
);

CREATE INDEX sample_advertisement_ended_ix ON site.sample_advertisement (ended_at);
