-- 테스트용: 사이트 스키마에 테이블을 두는 묶음. 스키마를 적지 않은 이름이 site 스키마에 만들어지는지 본다.
CREATE TABLE test_sample (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL
);
