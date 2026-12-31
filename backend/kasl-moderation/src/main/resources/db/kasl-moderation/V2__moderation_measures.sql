-- kasl:compatible-with-previous-app: 새 테이블과, NULL을 허용하거나 기본값이 있는 열만 추가한다. 이전 앱이 저장하는 행은 기본값으로 제약을 통과한다
-- 조치 조회와 운영자 조치에 필요한 신고 열.
-- blocked_at: 이 신고로 글을 처음 차단한 시각(접수 즉시 차단, 임시조치, 심의 요청, 법적 요청). 해제하거나 삭제해도 남긴다: 게시자의 조치 내역에
--   언제부터 숨김 처리했는지를 표시한다. 차단하지 않은 신고와, 0.1.x에서 차단했다가 끝난 신고 가운데 시각을 알 수 없는 것은 NULL이다
-- origin: 신고 행이 어디에서 시작되었는지. REPORT(방문자·회원의 신고) / AGENCY(관리자가 등록한 기관·단체의 요청과 법적 요청) /
--   PERSONAL(관리자가 등록한 개인의 요청) / OPERATOR(신고나 요청 없이 운영자가 직접 한 조치)
-- applicant_notified_on, applicant_notice_channel, applicant_notice_skip_reason: 관리자가 대신 등록한 개인의 권리침해 요청에 결과를
--   알린 날(한국 날짜)과 경로, 또는 알리지 못한 이유(정보통신망법 제44조의2 ②). 연락처를 저장하지 않으므로 메일로 알리지 못해 관리자가
--   직접 알리고 적는다. 마지막 조치의 값이고, 조치마다의 값은 감사 로그에 있다
-- location_rejected: 기능이 준 게시 위치의 전체 주소가 허용한 호스트의 주소가 아니라 위치 없이 접수했는지. 점검 알림이 센다
-- objection_token_hash, objection_token_expires_at: 게시자에게 조치를 알린 메일에 넣은 의견 제출 링크의 일회용 값(SHA-256). 제출하거나 조치가 끝나면
--   비운다. 숨김 처리되어 있는 동안에는 기한이 없고(NULL), 삭제했으면 사이트가 정한 날수까지다
-- 이미 있는 행의 값은 다음 파일이 채운다: 한 트랜잭션이면 열을 추가할 때의 테이블 잠금이 다 채울 때까지 이어진다.
ALTER TABLE kasl.report ADD COLUMN blocked_at timestamptz;
ALTER TABLE kasl.report ADD COLUMN origin text NOT NULL DEFAULT 'REPORT';
ALTER TABLE kasl.report ADD COLUMN applicant_notified_on date;
ALTER TABLE kasl.report ADD COLUMN applicant_notice_channel text;
ALTER TABLE kasl.report ADD COLUMN applicant_notice_skip_reason text;
ALTER TABLE kasl.report ADD COLUMN location_rejected boolean NOT NULL DEFAULT false;
ALTER TABLE kasl.report ADD COLUMN objection_token_hash text;
ALTER TABLE kasl.report ADD COLUMN objection_token_expires_at timestamptz;
ALTER TABLE kasl.report ADD CONSTRAINT report_origin_ck
    CHECK (origin IN ('REPORT', 'AGENCY', 'PERSONAL', 'OPERATOR')) NOT VALID;
ALTER TABLE kasl.report ADD CONSTRAINT report_applicant_notice_ck
    CHECK ((applicant_notified_on IS NULL) = (applicant_notice_channel IS NULL)
        AND (applicant_notice_channel IS NULL
             OR applicant_notice_channel IN ('INQUIRY', 'EMAIL', 'PHONE', 'POST', 'OTHER'))
        AND (applicant_notice_skip_reason IS NULL
             OR (applicant_notified_on IS NULL AND char_length(applicant_notice_skip_reason) <= 500))) NOT VALID;

-- 불법촬영물 등 신고를 접수하면서 바로 차단한 것의 운영 알림을 묶어 보내려고 잠시 쌓아 두는 곳. 차단한 트랜잭션에서 한 행을 넣고, 5분마다 도는
-- 예약 작업이 지우면서 읽어 메일 한 통으로 보낸다. 시각만 둔다: 신고와 대상은 신고 기록에 있다. 운영 알림을 받는 사람이 없으면 넣지 않는다.
CREATE TABLE kasl.report_auto_block_alert (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    blocked_at timestamptz NOT NULL
);

-- 조치에 대한 게시자의 의견. 조치(신고 행) 하나에 하나이고 신고 기록과 함께 지워진다. 사이트가 의견 제출 화면을 사용하기로 정했을 때만 생긴다.
-- author_member_id: 의견을 제출한 회원. 회원이 아닌 게시자이면 NULL이고, 회원이 탈퇴하면 비운다(외래 키는 회원 모듈의 마이그레이션이 추가한다)
-- result: 회신할 때의 결과. KEPT(유지) / RELEASED(해제) / REMOVED(삭제)
CREATE TABLE kasl.report_objection (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    report_id bigint NOT NULL REFERENCES kasl.report (id) ON DELETE CASCADE,
    target_type text NOT NULL,
    target_id bigint NOT NULL,
    author_member_id bigint,
    body text NOT NULL,
    locale text NOT NULL,
    status text NOT NULL DEFAULT 'RECEIVED',
    result text,
    answer text,
    submitted_at timestamptz NOT NULL,
    answered_at timestamptz,
    answered_by bigint,
    answered_by_name text,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT report_objection_report_uq UNIQUE (report_id),
    CONSTRAINT report_objection_status_ck CHECK (status IN ('RECEIVED', 'ANSWERED')),
    CONSTRAINT report_objection_body_ck CHECK (char_length(body) BETWEEN 1 AND 2000),
    CONSTRAINT report_objection_answer_ck CHECK ((status = 'ANSWERED') = (answer IS NOT NULL)
        AND (answer IS NULL) = (result IS NULL) AND (answer IS NULL) = (answered_at IS NULL)
        AND (answer IS NULL OR char_length(answer) BETWEEN 1 AND 2000)
        AND (result IS NULL OR result IN ('KEPT', 'RELEASED', 'REMOVED')))
);
CREATE INDEX report_objection_target_ix ON kasl.report_objection (target_type, target_id);
CREATE INDEX report_objection_open_ix ON kasl.report_objection (submitted_at) WHERE status = 'RECEIVED';
-- 회원 모듈의 외래 키가 회원을 파기할 때 찾는 열
CREATE INDEX report_objection_author_ix ON kasl.report_objection (author_member_id)
    WHERE author_member_id IS NOT NULL;
