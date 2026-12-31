-- kasl:compatible-with-previous-app: 이전 앱이 사용하지 않는 새 테이블에 외래 키를 추가한다
-- 조치에 대한 의견을 제출한 회원: 회원을 파기하면 의견은 비회원 게시자의 의견처럼 남고 신고 기록과 함께 지워진다. 의견 테이블(kasl.report_objection)은
-- 신고 모듈의 것이고 회원 모듈이 없는 사이트에도 있어 외래 키를 회원 모듈이 추가한다. 이 열의 색인은 테이블과 함께 신고 모듈이 만든다.
-- 이미 있는 행의 확인은 다음 파일이 한다: 한 트랜잭션이면 확인하는 동안 테이블을 읽을 수 없다.
ALTER TABLE kasl.report_objection ADD CONSTRAINT report_objection_author_member_fk
    FOREIGN KEY (author_member_id) REFERENCES kasl.member (id) ON DELETE SET NULL NOT VALID;
