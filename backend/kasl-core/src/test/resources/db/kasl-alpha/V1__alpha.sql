-- 테스트용 선택 모듈 alpha. zeta의 테이블을 참조하므로 zeta가 먼저 실행돼야 성공한다.
CREATE TABLE kasl.alpha_item (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    zeta_id bigint NOT NULL REFERENCES kasl.zeta_item (id)
);
