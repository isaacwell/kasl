-- 이미 있는 글의 body_text를 트리거로 채운다. 행만 잠그므로 그동안 목록과 글을 읽을 수 있다. V2와 파일을 나눈 이유: 한 트랜잭션이면 열을
-- 더할 때의 테이블 잠금이 다 채울 때까지 이어진다. 글의 수정 시각과 버전은 바꾸지 않는다.
-- 문장을 id의 나머지로 나눈 이유: 문장 실행 한도(기본 60초)는 문장마다 걸린다. 한 문장이면 글이 많은 사이트에서 한도를 넘고, 다시 실행해도 같다.
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 0;
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 1;
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 2;
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 3;
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 4;
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 5;
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 6;
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 7;
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 8;
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 9;
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 10;
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 11;
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 12;
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 13;
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 14;
UPDATE kasl.board_post SET body = body WHERE body_text IS NULL AND id % 16 = 15;

-- 빠진 글이 있으면 여기서 실패한다.
ALTER TABLE kasl.board_post VALIDATE CONSTRAINT board_post_body_text_ck;
