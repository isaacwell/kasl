-- 테스트용 사이트 기능: 회원이 쓴 글. 회원 파기 검사가 이 테이블의 참조(member_id)를 카탈로그에서 찾는다.
-- author_hidden: "보호자 동의 필요" 회원의 글을 가리는 표시(MemberContentHandler.hideAuthorContent).
-- 신고 조치·탈퇴 삭제의 hidden과 따로 둔다: 되돌릴 때 이 표시만 거둔다.
CREATE TABLE site.member_note (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint REFERENCES kasl.member (id),
    body text NOT NULL,
    hidden boolean NOT NULL DEFAULT false,
    purge_pending boolean NOT NULL DEFAULT false,
    author_hidden boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX member_note_member_ix ON site.member_note (member_id);
