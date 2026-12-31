-- kasl:compatible-with-previous-app: 새 열의 값만 채우고 제약을 확인한다. 이전 앱이 이 변경 뒤에 저장한 신고는 출처가 기본값이고 조치를 시작한 시각이 비어 있지만 처리와 기한에는 영향이 없다
-- 이미 있는 신고의 blocked_at을 채운다. 행만 잠그므로 그동안 신고를 읽을 수 있다. 버전은 변경하지 않는다.
-- 접수하면서 차단한 신고와 법적 요청으로 만든 신고는 접수한 시각이 차단한 시각이다. 그 밖에 지금 차단 중인 신고는 임시조치를 처음 한 시각이나
-- 처리한 시각이다. 이미 해제하거나 삭제한 신고는 처리할 때 임시조치의 시작 시각을 비웠으므로 채우지 않는다.
UPDATE kasl.report
   SET blocked_at = CASE WHEN auto_blocked OR legal_request_id IS NOT NULL THEN created_at
                         ELSE coalesce(measure_started_at, handled_at) END
 WHERE status IN ('BLOCKED', 'REMOVED', 'RESTORED')
   AND (status = 'BLOCKED' OR auto_blocked OR legal_request_id IS NOT NULL);

-- 관리자가 대신 등록한 요청의 출처를 채운다. 나머지는 신고라 기본값 그대로다.
UPDATE kasl.report
   SET origin = CASE WHEN personal_channel IS NOT NULL THEN 'PERSONAL' ELSE 'AGENCY' END
 WHERE personal_channel IS NOT NULL OR agency_name IS NOT NULL;

ALTER TABLE kasl.report VALIDATE CONSTRAINT report_origin_ck;
ALTER TABLE kasl.report VALIDATE CONSTRAINT report_applicant_notice_ck;
