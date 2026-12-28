-- 테스트용 선택 모듈 zeta. 이름은 뒤지만 순서 값이 작아 alpha보다 먼저 실행된다.
CREATE TABLE kasl.zeta_item (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL
);
