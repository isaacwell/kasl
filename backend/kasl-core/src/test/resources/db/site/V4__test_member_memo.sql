-- 코어 테스트용 사이트 스키마 변경. 콘텐츠 종류가 아닌 회원만 보는 글(신고 대상의 회원 글처럼 JdbcClient로 읽는 테이블)의 테스트 테이블.
CREATE TABLE site.test_member_memo (
    id bigint PRIMARY KEY,
    title text NOT NULL
);
