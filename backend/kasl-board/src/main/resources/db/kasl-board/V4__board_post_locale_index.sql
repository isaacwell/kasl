-- 모든 게시판의 공개 목록: 언어별로, 상단 고정 먼저, 그다음 게시 시각의 내림차순. 게시판 하나의 목록은 board_post_public_ix가 맡는다.
CREATE INDEX CONCURRENTLY board_post_public_all_ix ON kasl.board_post (locale, pinned DESC, published_at DESC, id DESC)
    WHERE status = 'PUBLISHED' AND deleted_at IS NULL;
