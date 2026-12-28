-- 테스트용 사이트 부가 정보: 회원과 1:1. 회원이 탈퇴하면 외래 키가 함께 지운다(회원 파기 검사에 잡힌다).
CREATE TABLE site.member_profile (
    member_id bigint PRIMARY KEY REFERENCES kasl.member (id) ON DELETE CASCADE,
    department text NOT NULL,
    position text
);
