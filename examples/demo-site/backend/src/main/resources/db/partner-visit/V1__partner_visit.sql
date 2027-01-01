-- 제휴사의 서버가 보낸 방문 접수. 장소와 사람 수만 저장하고, 받은 본문은 저장하지 않는다.
CREATE TABLE site.partner_visit (
    id bigint GENERATED ALWAYS AS IDENTITY,
    place text NOT NULL,
    visitors integer NOT NULL,
    received_at timestamptz NOT NULL,
    CONSTRAINT partner_visit_pk PRIMARY KEY (id),
    CONSTRAINT partner_visit_visitors_ck CHECK (visitors BETWEEN 1 AND 1000)
);
