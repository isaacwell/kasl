-- 댓글 모듈과 회원 모듈의 연결. 두 모듈이 함께 있을 때만 적용한다(CommentMemberMigration).
-- 회원을 가리키는 열은 kasl.member를 외래 키로 가리킨다: 회원 파기 검사(MemberPurgeInspector)가 남은 행을 찾는다.

-- 회원 댓글의 작성자. 회원을 파기하면 행이 함께 지워져 댓글은 "탈퇴한 회원"의 글로 남는다.
CREATE TABLE kasl.comment_member_author (
    comment_id bigint PRIMARY KEY REFERENCES kasl.comment (id) ON DELETE CASCADE,
    member_id bigint NOT NULL REFERENCES kasl.member (id) ON DELETE CASCADE
);

CREATE INDEX comment_member_author_member_ix ON kasl.comment_member_author (member_id);

-- 회원의 댓글 알림 설정(내 정보). 행이 없으면 받는다. 내 글의 댓글 알림과 내 댓글의 답글 알림을 한꺼번에 끈다.
CREATE TABLE kasl.comment_member_setting (
    member_id bigint PRIMARY KEY REFERENCES kasl.member (id) ON DELETE CASCADE,
    notice boolean NOT NULL,
    updated_at timestamptz NOT NULL
);
