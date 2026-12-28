-- 회원 글 견본 (회원 공개 콘텐츠: 로그인한 회원만 읽고 쓴다).
-- member_id는 kasl.member (id)를 참조한다: 회원 파기 검사가 이 참조를 카탈로그에서 찾는다. 탈퇴하면 작성자를 비운다.
-- author_name은 쓴 때의 닉네임이다. 탈퇴하면 비워 화면이 "탈퇴한 회원"으로 보인다.
-- measure: 신고에 따른 조치. BLOCKED(임시조치·즉시 차단, 되돌릴 수 있다) / REMOVED(삭제). 조치한 글은 목록에 자리를 남겨 조치 사실을 알린다.
-- hidden: 지웠지만 행이 남은 글. 탈퇴하며 "게시물 삭제"를 고른 글, 정보주체 요구로 지운 글, 신고 처리 때문에 잠가 둔 글이다. 목록·상세에서 빠진다.
-- purge_pending: 내용과 파일을 아직 비우지 않은 글. delete_requested_at이 없으면 야간 작업이 비운다.
-- author_hidden: "보호자 동의 필요"(만 14세 미만 확인됨) 회원의 글을 가리는 표시(MemberContentHandler.hideAuthorContent).
--   신고 조치(measure)·탈퇴 삭제(hidden)와 따로 둔다: 보호자가 동의하거나 관리자가 되돌리면 이 표시만 지운다. 목록·상세는 이 표시가
--   있는 글을 빼고, 글과 작성자의 연결·내용·파일은 그대로 둔다(보관만 한다).
-- delete_requested_at: 신고 처리 중의 삭제 요청. 글이나 그 글의 댓글에 처리 중인 신고가 있는데 글쓴이가 지웠거나, 탈퇴하며
--   "게시물 삭제"를 골랐거나, 관리자가 정보주체 요구로 지운 시각. 그 글은 hidden이라 회원에게는 지운 글과 같고(목록·상세에서 빠진다), 제목·본문·파일은 신고 처리가 끝날 때까지 남아
--   관리자 신고 상세에서만 보인다. 그 신고들이 모두 끝나면 코어가 MemberPostService.finishPurge를 불러 글을 지운다(purge_pending이면
--   내용과 파일만 지우고 행은 남긴다).
-- exposure_hidden: 관리자가 "개인정보 노출 점검"에서 [숨김]을 누른 글.
--   다른 회원의 목록·상세에는 숨긴 사실만 남기고 내용은 글쓴이만 본다. [숨김 해제]로 다시 보인다. 신고 조치(measure), 탈퇴 삭제(hidden), 보호자 동의 대기(author_hidden)와 따로 둔다:
--   해제할 때 다른 표시를 건드리지 않게 한다.
-- edited_at: 글쓴이가 마지막으로 고친 시각(화면의 "수정됨"). 고친 적이 없으면 NULL이다. 고치기 전 내용은 남기지 않는다:
--   영장·법령 근거의 보류는 걸 때 사본을 떠 둔다.
-- body: 편집기로 쓴 본문을 정화한 저장본(HTML). 회원 모듈의 MemberBodies로만 저장하고 내보낸다. html_sanitizer_version은 그때의 정화 규칙 버전이다.
-- version: 글쓴이가 고칠 때마다 오른다. 화면이 읽은 값과 다르면 저장을 거부한다(다른 탭에서 먼저 고친 내용을 덮어쓰지 않는다).
CREATE TABLE site.member_post (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint REFERENCES kasl.member (id),
    author_name text,
    title text NOT NULL,
    body text NOT NULL,
    html_sanitizer_version integer NOT NULL,
    measure text,
    hidden boolean NOT NULL DEFAULT false,
    purge_pending boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL,
    author_hidden boolean NOT NULL DEFAULT false,
    delete_requested_at timestamptz,
    exposure_hidden boolean NOT NULL DEFAULT false,
    edited_at timestamptz,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT member_post_measure_ck CHECK (measure IS NULL OR measure IN ('BLOCKED', 'REMOVED'))
);

CREATE INDEX member_post_list_ix ON site.member_post (id DESC) WHERE NOT hidden;
CREATE INDEX member_post_member_ix ON site.member_post (member_id);
