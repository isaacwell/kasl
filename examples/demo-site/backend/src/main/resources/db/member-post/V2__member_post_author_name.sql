-- 글쓴이의 이름을 저장하지 않는다. 회원 번호(member_id)만 남기고 화면은 볼 때마다 지금 닉네임을 묻는다(MemberLookup.nicknames).
-- 저장해 두면 회원이 닉네임을 바꾼 뒤에도 옛 닉네임(실명일 수 있다)이 옛 글에 계속 보인다.
-- 저장된 이름을 비우고 열은 남긴다: 열을 지우는 변경은 옛 버전의 앱이 함께 도는 배포 동안 옛 앱의 조회를 실패하게 한다.
UPDATE site.member_post SET author_name = NULL WHERE author_name IS NOT NULL;

COMMENT ON COLUMN site.member_post.author_name IS '쓰지 않는다. 글쓴이의 이름은 member_id로 지금 닉네임을 묻는다';
