-- 업그레이드 테스트의 견본 데이터 (./kasl-repo test upgrade: 직전 릴리스 스키마와 견본 데이터).
-- 기준선을 만들 때(release freeze) 지금 스키마에 한 번 넣는다. 덤프에 함께 담겨, 다음 버전의 migrate가 "데이터가 있는 DB"에서 돈다.
-- 코어·선택 모듈·사이트의 테이블을 하나씩 건드린다. 실제 값은 넣지 않는다(가상 값만).
-- ./kasl-repo test upgrade가 업그레이드 뒤에 아래 제목과 주소를 앱에서 다시 찾는다: 문구를 바꾸면 그 명령도 고친다.
-- 스키마가 바뀌어 이 파일이 들어가지 않으면 test upgrade가 실패한다: 그때 이 파일을 지금 스키마에 맞춘다(릴리스된 기준선은 그대로 둔다).

-- 사이트: 공개된 견본 게시물 하나
INSERT INTO site.example_post (created_at, updated_at, version, status, published_at, locale, title, body,
        html_sanitizer_version, starts_on, venue)
VALUES (now(), now(), 0, 'PUBLISHED', now(), 'ko', '업그레이드 기준 글', '<p>기준선에 있던 본문입니다.</p>', 1,
        DATE '2026-04-08', '대강당');

-- 선택 모듈(kasl-board): 공개된 글 하나. 게시판의 행은 앱이 시작할 때 설정(kasl.board.boards)대로 만들어 이미 있다
INSERT INTO kasl.board_post (created_at, updated_at, version, status, published_at, locale, board_id, title, body,
        html_sanitizer_version, pinned)
SELECT now(), now(), 0, 'PUBLISHED', now(), 'ko', id, '업그레이드 기준 게시글', '<p>기준선에 있던 게시글입니다.</p>', 1, false
  FROM kasl.board WHERE slug = 'notice';

-- 코어: 옛 주소 리다이렉트 하나
INSERT INTO kasl.redirect (old_path, new_path, prefix, source, created_at)
VALUES ('/upgrade-old-path', '/example-posts', false, 'admin', now());
