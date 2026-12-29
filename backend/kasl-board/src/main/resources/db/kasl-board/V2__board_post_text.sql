-- 검색용 본문의 글자(태그를 뺀 본문). 공개 검색이 글마다 태그를 지우는 정규식을 돌리지 않게 저장해 둔다.
-- 앱이 아니라 트리거가 채운다: 본문을 고치는 경로가 무엇이든(이전 버전의 앱으로 되돌린 뒤에도) 본문과 어긋나지 않고, 글의 행에 함께 있어
-- 본문을 지우면 사본도 없어진다. 생성 열(STORED)은 테이블을 다시 쓰는 동안 읽기까지 막으므로 쓰지 않는다.
-- 식은 BodyText.sql과 같아야 한다(BoardPostTextTest가 비교한다).
ALTER TABLE kasl.board_post ADD COLUMN body_text text;

CREATE FUNCTION kasl.board_post_fill_text() RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    NEW.body_text := regexp_replace(replace(replace(replace(replace(regexp_replace(NEW.body, '<[^>]*>', ' ', 'g'),
        '&nbsp;', ' '), '&lt;', '<'), '&gt;', '>'), '&amp;', '&'), '\s+', ' ', 'g');
    RETURN NEW;
END
$$;

CREATE TRIGGER board_post_fill_text_tr BEFORE INSERT OR UPDATE ON kasl.board_post
    FOR EACH ROW EXECUTE FUNCTION kasl.board_post_fill_text();

-- 비어 있으면 검색에서 조용히 빠지므로 막는다. 이미 있는 글은 다음 파일이 채운 뒤에 확인한다.
ALTER TABLE kasl.board_post ADD CONSTRAINT board_post_body_text_ck CHECK (body_text IS NOT NULL) NOT VALID;
