-- 페이지마다 "도움이 됐나요"의 답을 센 수. 답마다 행을 쌓지 않고 페이지마다 한 행을 고친다: 누가 언제 답했는지 남지 않고,
-- 로그인하지 않은 방문자가 많이 보내도 테이블이 커지지 않는다.
CREATE TABLE site.helpful_vote (
    page text NOT NULL,
    helpful bigint NOT NULL DEFAULT 0,
    not_helpful bigint NOT NULL DEFAULT 0,
    CONSTRAINT helpful_vote_pk PRIMARY KEY (page)
);
