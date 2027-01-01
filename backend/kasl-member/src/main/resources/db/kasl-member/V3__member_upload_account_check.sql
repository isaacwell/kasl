-- kasl:compatible-with-previous-app: V2가 추가한 제약을 확인만 한다. 이전 앱이 저장한 행은 기본값과 member_id가 있어 통과한다
-- V2가 추가한 제약을 이미 있는 회원 업로드에 대해 확인한다. 읽기와 쓰기를 차단하지 않는다.
ALTER TABLE kasl.member_upload VALIDATE CONSTRAINT member_upload_account_ck;
ALTER TABLE kasl.member_upload VALIDATE CONSTRAINT member_upload_kind_ck;
ALTER TABLE kasl.member_upload VALIDATE CONSTRAINT member_upload_counted_ck;
