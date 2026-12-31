-- kasl:compatible-with-previous-app: NULL을 허용하거나 기본값이 있는 열과 색인을 추가하고 NOT NULL을 제거한다. 이전 앱은 member_id를 언제나 저장하므로 새 제약을 통과한다
-- 회원 업로드의 용량을 회원이 아니라 단체 같은 범위로 집계할 수 있게 하고, 문서 업로드를 구분한다.
-- account는 사이트가 정한 범위('club:12')다. NULL이면 올린 회원 본인의 용량이다.
-- 회원이 탈퇴하면 본인의 행은 지금처럼 함께 삭제되고, 범위에 집계한 행은 member_id만 비우고 남는다:
-- 파일이 단체의 글에 붙어 있는 동안 그 단체의 사용량에서 빠지지 않아야 한다. 파일이 삭제되면 행도 삭제된다.
ALTER TABLE kasl.member_upload ADD COLUMN account text;
ALTER TABLE kasl.member_upload ADD COLUMN kind text NOT NULL DEFAULT 'IMAGE';
ALTER TABLE kasl.member_upload ALTER COLUMN member_id DROP NOT NULL;
ALTER TABLE kasl.member_upload
    ADD CONSTRAINT member_upload_account_ck CHECK (account ~ '^[a-z][a-z0-9-]{0,49}:[0-9]{1,19}$') NOT VALID;
ALTER TABLE kasl.member_upload
    ADD CONSTRAINT member_upload_kind_ck CHECK (kind IN ('IMAGE', 'DOCUMENT')) NOT VALID;
ALTER TABLE kasl.member_upload
    ADD CONSTRAINT member_upload_counted_ck CHECK (member_id IS NOT NULL OR account IS NOT NULL) NOT VALID;

CREATE INDEX member_upload_account_ix ON kasl.member_upload (account) WHERE account IS NOT NULL;
