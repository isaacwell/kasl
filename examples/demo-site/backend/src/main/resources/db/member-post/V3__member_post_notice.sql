-- 회원마다의 새 글 알림 설정 (org.example.demo.memberpost.MemberPostNotices). 설정한 적이 없는 회원에게는 보내지 않는다.
-- notified_at: 이 회원에게 마지막으로 알림 메일을 보낸 시각. 글이 잇달아 올라와도 한 시간에 한 통만 보낸다.
CREATE TABLE site.member_post_notice (
    member_id bigint PRIMARY KEY REFERENCES kasl.member (id) ON DELETE CASCADE,
    notice boolean NOT NULL,
    notified_at timestamptz
);
