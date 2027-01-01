-- kasl:compatible-with-previous-app: 새 테이블만 추가한다
-- 외부 서버가 보낸 이벤트 가운데 처리한 것. 같은 이벤트를 다시 받으면 처리하지 않는다.
-- 처리한 결과와 같은 트랜잭션에서 저장하므로, 처리가 취소되면 이 행도 남지 않는다.
-- 본문은 저장하지 않는다: 개인정보가 있을 수 있고 보관할 근거가 없다. body_sha256은 번호가 같은데 내용이 다른 요청을 구분한다.
CREATE TABLE kasl.inbound_event (
    caller text NOT NULL,
    event_id text NOT NULL,
    body_sha256 bytea NOT NULL,
    received_at timestamptz NOT NULL,
    CONSTRAINT inbound_event_pk PRIMARY KEY (caller, event_id),
    CONSTRAINT inbound_event_event_id_ck CHECK (char_length(event_id) BETWEEN 1 AND 200),
    CONSTRAINT inbound_event_body_ck CHECK (octet_length(body_sha256) = 32)
);

-- 보관 기간이 지난 행의 삭제와 최근에 처리한 이벤트가 있는지의 확인
CREATE INDEX inbound_event_received_ix ON kasl.inbound_event (received_at);
