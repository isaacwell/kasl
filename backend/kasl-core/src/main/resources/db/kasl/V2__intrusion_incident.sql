-- kasl:compatible-with-previous-app: 새 테이블과 NULL을 허용하는 열만 추가하고 기존 테이블의 제약은 NOT VALID로 추가한다. 이전 앱이 저장하는 행은 새 열이 비어 있어 제약을 통과한다
-- 침해사고 기록 (정보통신망법 제48조의3, 제48조의10). 개인정보와 관계없는 침해사고(화면 변조, 서비스 거부 공격, 악성코드)도 기록한다.
-- 개인정보가 유출된 사고는 kasl.privacy_incident에 기록하고 intrusion_incident_id로 연결한다. 연결하면 침해사고 신고는 이 표에서만 관리한다.
-- outage: 서비스 장애나 기능 중단이 있었는지. user_info_impact: 이용자 정보에 미친 영향(없음 / 개인정보 / 그 밖의 이용자 정보나 유용 / 확인 중).
-- report_status: 과학기술정보통신부장관이나 한국인터넷진흥원에 한 신고. user_notice_status: 이용자 통지. relief_status: 피해구제 사항 제출.
-- 정보주체의 개인정보를 입력하는 항목은 없다.
CREATE TABLE kasl.intrusion_incident (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title text NOT NULL,
    known_at timestamptz NOT NULL,
    known_how text NOT NULL,
    occurred_note text,
    cause text,
    damage text,
    response text,
    prevention text,
    outage text NOT NULL,
    outage_from timestamptz,
    outage_until timestamptz,
    user_info_impact text NOT NULL,
    user_info_note text,
    report_status text NOT NULL,
    reported_at timestamptz,
    report_note text,
    follow_up_report_note text,
    late_reason text,
    user_notice_status text NOT NULL,
    user_noticed_at timestamptz,
    user_notice_note text,
    relief_status text,
    relief_submitted_on date,
    relief_extended_until date,
    relief_note text,
    status text NOT NULL,
    closed_at timestamptz,
    created_by_name text NOT NULL,
    created_at timestamptz NOT NULL,
    updated_by_name text,
    updated_at timestamptz,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT intrusion_incident_title_ck CHECK (char_length(title) BETWEEN 1 AND 200),
    CONSTRAINT intrusion_incident_known_how_ck CHECK (char_length(known_how) BETWEEN 1 AND 500),
    CONSTRAINT intrusion_incident_texts_ck CHECK (char_length(occurred_note) BETWEEN 1 AND 500
        AND char_length(cause) BETWEEN 1 AND 1000
        AND char_length(damage) BETWEEN 1 AND 1000
        AND char_length(response) BETWEEN 1 AND 1000
        AND char_length(prevention) BETWEEN 1 AND 1000),
    CONSTRAINT intrusion_incident_notes_ck CHECK (char_length(user_info_note) BETWEEN 1 AND 500
        AND char_length(report_note) BETWEEN 1 AND 500
        AND char_length(follow_up_report_note) BETWEEN 1 AND 1000
        AND char_length(late_reason) BETWEEN 1 AND 500
        AND char_length(user_notice_note) BETWEEN 1 AND 1000
        AND char_length(relief_note) BETWEEN 1 AND 500),
    CONSTRAINT intrusion_incident_outage_ck CHECK (outage IN ('YES', 'NO')
        AND (outage = 'YES') = (outage_from IS NOT NULL)
        AND (outage_until IS NULL OR (outage_from IS NOT NULL AND outage_until >= outage_from))),
    CONSTRAINT intrusion_incident_impact_ck CHECK (user_info_impact IN ('NONE', 'PERSONAL', 'OTHER', 'UNKNOWN')
        AND (user_info_impact <> 'OTHER' OR user_info_note IS NOT NULL)),
    CONSTRAINT intrusion_incident_report_ck CHECK (report_status IN ('REPORTED', 'PENDING', 'COVERED', 'NOT_APPLICABLE')
        AND (report_status = 'REPORTED') = (reported_at IS NOT NULL)
        AND (report_status NOT IN ('COVERED', 'NOT_APPLICABLE') OR report_note IS NOT NULL)),
    CONSTRAINT intrusion_incident_notice_ck CHECK (user_notice_status IN ('NOTIFIED', 'PENDING', 'COVERED',
        'NOT_REQUIRED')
        AND (user_notice_status = 'NOTIFIED') = (user_noticed_at IS NOT NULL)
        AND (user_notice_status NOT IN ('COVERED', 'NOT_REQUIRED') OR user_notice_note IS NOT NULL)),
    CONSTRAINT intrusion_incident_relief_ck CHECK (
        (relief_status IS NOT NULL) = (report_status IN ('REPORTED', 'COVERED'))
        AND (relief_status IS NULL OR relief_status IN ('SUBMITTED', 'PENDING', 'NOT_SUBMITTED'))
        AND (relief_status IS NOT DISTINCT FROM 'SUBMITTED') = (relief_submitted_on IS NOT NULL)
        AND (relief_status IS DISTINCT FROM 'NOT_SUBMITTED' OR relief_note IS NOT NULL)
        AND (relief_extended_until IS NULL OR report_status = 'REPORTED')
        AND (relief_note IS NULL OR relief_status IS NOT NULL)),
    CONSTRAINT intrusion_incident_status_ck CHECK (status IN ('OPEN', 'CLOSED')
        AND (status = 'CLOSED') = (closed_at IS NOT NULL))
);

CREATE INDEX intrusion_incident_known_ix ON kasl.intrusion_incident (known_at DESC, id DESC);
CREATE INDEX intrusion_incident_closed_ix ON kasl.intrusion_incident (closed_at) WHERE closed_at IS NOT NULL;

-- 유출 사고와의 연결. 침해사고 신고는 한쪽에서만 관리하므로 연결한 유출 사고에는 신고 값이 없다.
-- 이미 있는 행의 확인은 다음 파일이 한다(한 트랜잭션이면 확인하는 동안에도 테이블 잠금이 이어진다).
ALTER TABLE kasl.privacy_incident ADD COLUMN intrusion_incident_id bigint;
ALTER TABLE kasl.privacy_incident ADD CONSTRAINT privacy_incident_intrusion_incident_id_fkey
    FOREIGN KEY (intrusion_incident_id) REFERENCES kasl.intrusion_incident (id) NOT VALID;
COMMENT ON CONSTRAINT privacy_incident_intrusion_incident_id_fkey ON kasl.privacy_incident
    IS 'kasl:no-index 유출 사고는 많아야 몇십 건이다';
ALTER TABLE kasl.privacy_incident ADD CONSTRAINT privacy_incident_intrusion_link_ck CHECK (intrusion_incident_id IS NULL
    OR (intrusion_report_status IS NULL AND intrusion_reported_at IS NULL AND intrusion_report_note IS NULL)) NOT VALID;
