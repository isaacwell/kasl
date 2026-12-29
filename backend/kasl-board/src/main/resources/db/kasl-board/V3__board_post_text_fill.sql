-- 이미 있는 글의 body_text를 트리거로 채운다. 행만 잠그므로 그동안 목록과 글을 읽을 수 있다. V2와 파일을 나눈 이유: 한 트랜잭션이면 열을
-- 더할 때의 테이블 잠금이 다 채울 때까지 이어진다. 글의 수정 시각과 버전은 바꾸지 않는다.
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL;

ALTER TABLE kasl.board_post VALIDATE CONSTRAINT board_post_body_text_ck;
