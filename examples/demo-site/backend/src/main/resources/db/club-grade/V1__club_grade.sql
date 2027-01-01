-- 동호회 등급 견본 (org.example.demo.clubgrade). 관리자가 회원마다 정한다.
-- grade: ClubGrade 상수의 이름이다. 정하지 않은 상태로 되돌리면 NULL이다.
CREATE TABLE site.club_grade (
    member_id bigint PRIMARY KEY REFERENCES kasl.member (id) ON DELETE CASCADE,
    grade text,
    version bigint NOT NULL
);
