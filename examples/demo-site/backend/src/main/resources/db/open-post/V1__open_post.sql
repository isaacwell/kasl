-- 회원 이야기 견본 (회원이 작성하고 누구나 열람하는 글).
-- member_id는 kasl.member (id)를 참조한다: 회원 파기 검사가 이 참조를 카탈로그에서 찾는다. 탈퇴하면 비우고 화면은 "탈퇴한 회원"으로 표시한다.
--   작성자의 이름은 저장하지 않는다. 화면을 만들 때마다 현재 닉네임을 조회한다.
-- body: 편집기로 작성한 본문을 정화한 저장본(HTML). html_sanitizer_version은 저장할 때의 정화 규칙 버전이다.
-- measure: 신고에 따른 조치. BLOCKED(임시조치·즉시 차단, 해제할 수 있다) / REMOVED(삭제). 글이 있던 자리에 조치한 사실을 표시한다.
-- measure_unread: 작성자가 아직 확인하지 않은 조치나 해제가 있는지. 조치의 사유와 범위는 저장하지 않는다: 관리자가 나중에 변경할 수 있어
--   화면을 만들 때마다 신고 모듈에 조회한다.
-- hidden: 삭제했지만 행이 남은 글. purge_pending: 내용과 파일을 아직 비우지 않은 글(야간 작업이 비운다).
-- delete_requested_at: 처리 중인 신고가 있어 삭제하지 않고 남겨 둔 글. 신고 처리가 끝나면 삭제한다.
-- author_hidden: "보호자 동의 필요" 회원의 글을 숨기는 표시. exposure_hidden: 관리자가 "개인정보 노출 점검"에서 숨긴 글.
--   숨기는 이유마다 열을 따로 둔다: 하나를 해제할 때 다른 이유의 숨김까지 해제하지 않게 한다. 하나라도 해당하면 이미지도 비공개다.
-- version: 작성자가 수정할 때마다 증가한다. 화면이 읽은 값과 다르면 저장을 거부한다.
CREATE TABLE site.open_post (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint REFERENCES kasl.member (id),
    title text NOT NULL,
    body text NOT NULL,
    html_sanitizer_version integer NOT NULL,
    measure text,
    measure_unread boolean NOT NULL DEFAULT false,
    hidden boolean NOT NULL DEFAULT false,
    purge_pending boolean NOT NULL DEFAULT false,
    delete_requested_at timestamptz,
    author_hidden boolean NOT NULL DEFAULT false,
    exposure_hidden boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL,
    edited_at timestamptz,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT open_post_measure_ck CHECK (measure IS NULL OR measure IN ('BLOCKED', 'REMOVED'))
);

CREATE INDEX open_post_list_ix ON site.open_post (id DESC) WHERE NOT hidden AND NOT author_hidden;
CREATE INDEX open_post_member_ix ON site.open_post (member_id);
