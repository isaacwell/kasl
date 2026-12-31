-- kasl:compatible-with-previous-app: V4가 추가한 외래 키를 확인만 한다
-- 앞 파일이 추가한 외래 키를 이미 있는 행으로 확인한다.
ALTER TABLE kasl.report_objection VALIDATE CONSTRAINT report_objection_author_member_fk;
