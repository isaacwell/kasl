-- 회원 부가 정보 견본: 동호회 활동 정보 (org.example.demo.member.ClubProfileExtension). 회원과 1:1이고 회원 본인이 적고 고친다.
-- region: ClubRegion 상수의 이름이다. 상수를 없애거나 이름을 바꿀 때는 저장된 값을 옮기는 스키마 변경을 함께 넣는다.
CREATE TABLE site.club_profile (
    member_id bigint PRIMARY KEY REFERENCES kasl.member (id) ON DELETE CASCADE,
    region text,
    term integer,
    intro text
);
