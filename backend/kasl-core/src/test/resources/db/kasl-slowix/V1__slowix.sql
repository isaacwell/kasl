-- 테스트용: 색인을 만드는 데 3초쯤 걸리는 테이블. 식 색인의 함수가 행마다 잔다(문장 실행 한도와 취소된 색인 만들기의 테스트)
CREATE TABLE kasl.slowix_item (
    id bigint PRIMARY KEY
);

INSERT INTO kasl.slowix_item (id) VALUES (1);

CREATE FUNCTION kasl.slowix_wait(value bigint) RETURNS bigint
    LANGUAGE plpgsql IMMUTABLE
    AS $$
BEGIN
    PERFORM pg_sleep(3);
    RETURN value;
END
$$;
