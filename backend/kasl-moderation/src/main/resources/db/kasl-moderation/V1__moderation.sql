-- 신고와 임시조치 (선택 모듈 kasl-moderation). 신고 기능은 회원 모듈이 아니라 이 모듈에
-- 둔다: 회원 모듈이 없는 사이트의 비회원 댓글에도 정보통신망법 제44조의2와
-- 전기통신사업법 제22조의5의 절차가 필요하다. 회원 모듈과 댓글 모듈이 이 모듈에 의존한다.
-- 기본 권한으로 app이 쓰므로 GRANT 없음.
-- 신고한 사람은 회원 id나 비회원의 IP 해시(마스터 키에서 파생한 키의 HMAC)로만 남긴다. 주소 원문은 두지 않는다.
-- reporter_member_id: 회원 모듈이 있을 때만 값이 생긴다. 회원 모듈의 스키마 변경(이 모듈 뒤에 돈다)이 kasl.member를 가리키는
--   외래 키(ON DELETE SET NULL)를 건다: 회원 모듈이 없는 사이트에는 kasl.member가 없다.
-- status: OPEN(접수) → BLOCKED(임시조치·즉시 차단, measure_until까지) / REMOVED(삭제) / DISMISSED(조치하지 않음) / RESTORED(차단을 풂)
-- illegal_kinds: 불법촬영물 등 신고의 세부 사유(별지 서식의 다섯 칸, 중복). 다른 사유는 NULL(처리 중에 불법촬영물등으로 확인해 표시한
--   신고는 관리자가 고른 세부 사유)
-- illegal_marked_at: 다른 사유(욕설·스팸·권리침해 등)로 접수된 신고를 관리자가 처리하면서 불법촬영물등으로 확인해 표시한 시각.
--   접수 사유(reason)는 신고인이 고른 그대로 두고(신고서), 관리자 판단을 따로 남긴다. 표시는 되돌리지 않는다
-- illegal: 불법촬영물등 신고인지(접수 사유가 불법촬영물등이거나 처리 중에 표시함). 보관 기간, 신고기록목록, 심의 요청,
--   수사기관 신고 기록, 다시 자동 차단하지 않는 판단, 제목 가림이 이 열을 본다. 같은 사람의 거듭 신고를 묶는 판단은
--   접수 사유를 본다(정식 신고서는 접수 사유가 불법촬영물등인 신고에만 받는다)
-- location: 신고한 글을 보는 공개 화면의 주소(사이트 주소 + 기능이 알려 준 경로). 신고 기록의 "유통 위치"
-- agency_name·agency_channel: 관리자가 등록한 기관·단체의 삭제 요청(시행령 제30조의5 ①). 신고한 사람이 없다
-- formal_at: 정식 신고·삭제요청서(2단계)를 받은 시각. 연락처는 report_contact에 따로 둔다(파기한 뒤에도 정식 신고였다는
--   사실은 남는다)
-- formal_token_hash·formal_token_expires_at: 접수 직후에만 2단계를 받는 일회용 값(SHA-256). 쓰거나 처리하면 비운다
-- measure_started_at: 임시조치를 처음 건 시각. 다시 걸어도 처음부터 30일을 넘기지 못한다(정보통신망법 제44조의2 ④)
-- review_requested_on·review_replied_on·review_result: 방송미디어통신심의위원회 심의 요청일, 회신일, 결과
--   (APPLICABLE 해당 / NOT_APPLICABLE 비해당 / NOT_REVIEWED 심의하지 않음, 정보통신에 관한 심의규정 제11조 ⑤).
--   심의 중에는 차단을 유지하고, 해당이면 삭제한다(시행령 제30조의5 ⑤). 부가통신사업자인 사이트만 요청한다
-- review_reason: 위원회가 심의하지 않기로 하고 통보한 사유. NOT_REVIEWED에만 있다
-- auto_block_skipped: 불법촬영물 등의 신고를 접수하면서 바로 막지 않은 까닭. 막았거나 다른 사유의 신고는 NULL
--   'reviewed-before': 관리자가 같은 사유의 신고를 살펴보고 풀었거나 조치하지 않기로 한 글이다. 판단한 뒤에
--     글이 고쳐졌을 수 있어 점검 알림 report-auto-block-skipped가 이 값도 센다
--   'guest-limit': 비회원 신고의 자동 차단 상한(신고인 하루, 사이트 전체 한 시간)을 넘었다
--   'member-limit': 회원 신고의 자동 차단 상한(회원마다 하루)을 넘었다
--     점검 알림 report-auto-block-skipped가 두 값을 센다. 정식 신고서(2단계)를 받아 그때 막으면(이 차단에도 상한이 있다) NULL로 비운다
-- personal_channel: 신고 버튼을 누를 수 없는 피해자 등(회원만 보는 글과 그 댓글을 볼 수 없는 비회원)이 알려 온 삭제 요청을
--   관리자가 대신 등록한 것. 값이 있으면 개인 요청이고 요청이 온 경로다: INQUIRY(1:1 문의) / EMAIL / PHONE / POST(우편) /
--   OTHER. 기관·단체 요청(agency_name·agency_channel)과 함께 쓰지 않는다. 요청한 사람의 이름·연락처는 두지 않는다
-- delete_requested_at, delete_request_cause: 신고 처리 중의 삭제 요청. 처리 중인 신고(OPEN·BLOCKED)가 있는 콘텐츠를
--   작성자가 지우면 기능은 내용을 비우지 않고 잠가 두고(공개·작성자 화면에서는 지운 것과 같다), 신고 처리가 끝나는 트랜잭션에서
--   비운다. 신고 표에는 내용의 사본을 두지 않고 요청을 받은 사실과 시각만 남긴다. 요청 때 처리 중이던 그 콘텐츠의 신고 모두에
--   적는다. 보존 상한은 없고, 요청 뒤 7일이 지나도록 처리하지 않은 신고를 점검 알림과 운영 알림 메일로 알린다.
--   cause: AUTHOR(작성자가 지움: 본인 삭제, 탈퇴하며 "내 글 삭제") / OWNER_PURGED(댓글이 달린 글이 영구 삭제됨) /
--   CONTENT_PURGE(그 글의 영구 삭제가 요청돼 코어가 남겨 둠)
-- investigator_reported_on, investigator_agency, investigator_receipt: 아청법 제34조 ②의 신고의무 기관이 성착취물 신고를 처리할
--   때 남기는 수사기관 신고 기록. 신고한 날(한국 날짜), 신고한 수사기관(예: 가상경찰서 여성청소년과), 접수번호(선택).
--   기관의 법적 성격이 신고의무 기관이고 사유에 아동·청소년성착취물이 있는 신고를 삭제로 처리할 때 앱이 날짜와 기관을
--   꼭 받는다. 날짜와 기관은 함께 있거나 함께 없다
-- legal_request_id: 이 신고 행이 어느 기관 요청(kasl.legal_request)으로 막혔는지. 값이 있는 신고는 신고 처리 화면에서
--   조치하지 않고 요청의 흐름으로만 푼다/지운다. 외래 키는 요청 표를 만든 뒤 건다(요청의 대상 글 표가 신고 표를 가리킨다)
-- author_hide_notice: 글을 가린 사실을 글쓴이에게 이메일로 알렸는지. SENT(글쓴이가 안다) / NO_ADDRESS(주소가 없어 알리지 못함) /
--   NOT_SENT(이미 가려져 있던 글이거나 알리지 않기로 한 기관 요청이라 알리지 않음). 막지 않은 신고는 NULL. 글을 막고 있는 신고 가운데
--   하나라도 알렸으면 막고 있는 신고 모두 SENT다. 알린 적이 없는 글이 다시 공개될 때 알리면 가려졌던 사실이 드러나므로 이 값을 본다
-- author_release_notice: 막은 것을 푼 사실을 글쓴이에게 알렸는지. 값은 같다. 풀지 않은 신고는 NULL
-- auto_block_skipped, personal_channel, delete_request_cause의 값은 앱이 정한 것뿐이라 CHECK를 걸지 않는다.
CREATE TABLE kasl.report (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    target_type text NOT NULL,
    target_id bigint NOT NULL,
    reason text NOT NULL,
    detail text,
    reporter_member_id bigint,
    reporter_ip_hash text,
    status text NOT NULL,
    auto_blocked boolean NOT NULL DEFAULT false,
    measure_until timestamptz,
    handled_by bigint,
    handled_by_name text,
    handled_at timestamptz,
    handle_note text,
    created_at timestamptz NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    illegal_kinds text[],
    location text,
    agency_name text,
    agency_channel text,
    formal_at timestamptz,
    formal_token_hash text,
    formal_token_expires_at timestamptz,
    measure_started_at timestamptz,
    review_requested_on date,
    review_replied_on date,
    review_result text,
    review_reason text,
    auto_block_skipped text,
    personal_channel text,
    delete_requested_at timestamptz,
    delete_request_cause text,
    investigator_reported_on date,
    investigator_agency text,
    investigator_receipt text,
    legal_request_id bigint,
    illegal_marked_at timestamptz,
    author_hide_notice text,
    author_release_notice text,
    illegal boolean GENERATED ALWAYS AS (reason = 'ILLEGAL_FILMING' OR illegal_marked_at IS NOT NULL) STORED,
    CONSTRAINT report_reason_ck CHECK (reason IN ('RIGHTS_INFRINGEMENT', 'ILLEGAL_FILMING', 'ILLEGAL_CONTENT', 'SPAM',
                                                  'ABUSE', 'OTHER')),
    CONSTRAINT report_status_ck CHECK (status IN ('OPEN', 'BLOCKED', 'REMOVED', 'DISMISSED', 'RESTORED')),
    CONSTRAINT report_author_notice_ck CHECK (
        (author_hide_notice IS NULL OR author_hide_notice IN ('SENT', 'NO_ADDRESS', 'NOT_SENT'))
        AND (author_release_notice IS NULL OR author_release_notice IN ('SENT', 'NO_ADDRESS', 'NOT_SENT'))),
    CONSTRAINT report_detail_ck CHECK (detail IS NULL OR char_length(detail) <= 1000),
    CONSTRAINT report_illegal_kinds_ck
        CHECK (illegal_kinds IS NULL OR (cardinality(illegal_kinds) BETWEEN 1 AND 5
            AND illegal_kinds <@ ARRAY['NONCONSENSUAL_FILMING', 'NONCONSENSUAL_DISTRIBUTION', 'SYNTHETIC_MEDIA',
                                       'SYNTHETIC_MEDIA_DISTRIBUTION', 'CHILD_SEXUAL_EXPLOITATION']::text[])),
    CONSTRAINT report_illegal_mark_ck
        CHECK (illegal_marked_at IS NULL OR (reason <> 'ILLEGAL_FILMING' AND illegal_kinds IS NOT NULL)),
    CONSTRAINT report_illegal_kinds_reason_ck
        CHECK (illegal_kinds IS NULL OR reason = 'ILLEGAL_FILMING' OR illegal_marked_at IS NOT NULL),
    CONSTRAINT report_location_ck CHECK (location IS NULL OR char_length(location) <= 2000),
    CONSTRAINT report_agency_ck
        CHECK ((agency_name IS NULL) = (agency_channel IS NULL)
            AND (agency_name IS NULL OR char_length(agency_name) <= 100)
            AND (agency_channel IS NULL OR agency_channel IN ('EMAIL', 'DOCUMENT', 'PHONE', 'OTHER'))),
    CONSTRAINT report_review_ck
        CHECK ((review_result IS NULL OR review_result IN ('APPLICABLE', 'NOT_APPLICABLE', 'NOT_REVIEWED'))
            AND (review_replied_on IS NULL OR review_requested_on IS NOT NULL)
            AND ((review_result IS NULL) = (review_replied_on IS NULL))
            AND ((review_reason IS NOT NULL) = (review_result IS NOT DISTINCT FROM 'NOT_REVIEWED'))),
    CONSTRAINT report_investigator_agency_ck CHECK (investigator_agency IS NULL
        OR (char_length(investigator_agency) BETWEEN 1 AND 200 AND investigator_reported_on IS NOT NULL)),
    CONSTRAINT report_investigator_receipt_ck CHECK (investigator_receipt IS NULL
        OR (char_length(investigator_receipt) BETWEEN 1 AND 100 AND investigator_agency IS NOT NULL))
);

CREATE INDEX report_status_ix ON kasl.report (status, created_at DESC);
CREATE INDEX report_target_ix ON kasl.report (target_type, target_id);
CREATE INDEX report_reporter_ix ON kasl.report (reporter_member_id);

-- 신고인의 연락처. 신고 표와 따로 두고 내용은 암호화한다(Sealer: 마스터 키에서 파생한 키 kasl.report.seal의
-- AES-256-GCM. 마스터 키를 변경하면 새 키로 다시 암호화한다. 덧붙인 데이터는 "report-contact:<신고 id>"). 평문 열은 없다.
-- kind: ILLEGAL_FILMING_FORMAL(불법촬영물 정식 신고: 성명·휴대폰 번호·이메일·생년월일(선택), 동의로 받고 처리 완료일부터
--   3년) / RIGHTS_EMAIL(권리침해 신고의 비회원 이메일: 처리 결과 통지용, 동의로 받고 처리 완료 뒤 5일)
-- locale: 알림 메일의 언어. consent_version: 동의 문구의 버전
-- notice_*: 정식 신고의 처리 결과 통지(신고일부터 14일, 유통방지 고시 제5조 ③). 연장은 마지막 것만 남긴다. 고시는 한 번의 연장을
--   허용하고, 앱은 사전조치의무사업자의 사이트에서만 두 번째부터 거부한다
-- result_notified_at: 처리 결과(삭제·해제·조치하지 않음)를 보낸 시각
-- retain_until: 신고 처리가 끝난 때 정하는 파기 시각. 처리 중에는 NULL이다. 지나면 정리 작업이 행을 지운다
CREATE TABLE kasl.report_contact (
    report_id bigint PRIMARY KEY REFERENCES kasl.report (id) ON DELETE CASCADE,
    kind text NOT NULL,
    sealed text NOT NULL,
    locale text NOT NULL,
    consent_version text NOT NULL,
    consented_at timestamptz NOT NULL,
    notice_due_on date,
    notice_extended_until date,
    notice_extension_reason text,
    notice_extended_at timestamptz,
    result_notified_at timestamptz,
    retain_until timestamptz,
    created_at timestamptz NOT NULL,
    CONSTRAINT report_contact_kind_ck CHECK (kind IN ('ILLEGAL_FILMING_FORMAL', 'RIGHTS_EMAIL')),
    CONSTRAINT report_contact_notice_ck CHECK ((kind = 'ILLEGAL_FILMING_FORMAL') = (notice_due_on IS NOT NULL)),
    CONSTRAINT report_contact_extension_ck CHECK ((notice_extended_until IS NULL)
        = (notice_extension_reason IS NULL)
        AND (notice_extension_reason IS NULL OR char_length(notice_extension_reason) <= 500))
);

CREATE INDEX report_contact_retain_ix ON kasl.report_contact (retain_until);

-- 기관 등의 게시물 삭제 요청과 저작권 게시중단.
-- 관리자가 받은 요청서(선관위·후보자·방송미디어통신위원회·방송미디어통신심의위원회·개인정보보호위원회·문화체육관광부장관·
-- 한국저작권보호원의 요청, 권리주장자의 복제·전송 중단 요청)를 등록한다. 공개 접수는 없다. 기본 권한으로 app이 쓰므로 GRANT 없음.
-- intake_no: 접수 번호. 등록 한 번마다 하나를 받는다. 저작권 게시중단은 통보받은 날·재개 요청 기간·재개예정일이 게시자마다 따로라
--   (저작권법 제103조 ③, 시행령 제42조·제43조) 게시자마다 요청을 나누고, 함께 만든 요청은 번호가 같다. 어느 근거든 글을 나눠 생긴 요청도 번호가 같다
-- basis: 근거. ELECTION(공직선거법 제82조의4 ④ 선관위) / CANDIDATE(같은 항 후보자) / KCC_ORDER(정보통신망법 제44조의7 ③·④) /
--   KCSC_CORRECTION(방송미디어통신위원회의 설치 및 운영에 관한 법률 제22조 4호, 같은 법 시행령 제7조 ②·③,
--   정보통신에 관한 심의규정 제16조) /
--   EXPOSED_DATA(개인정보 보호법 제34조의2 ②) / COPYRIGHT_ORDER(저작권법 제133조의2) / COPYRIGHT_RECOMMENDATION(제133조의3) /
--   COPYRIGHT_EMERGENCY(제133조의4) / COPYRIGHT_INFO_ORDER(제103조의3) / COPYRIGHT_TAKEDOWN(제103조)
-- measure: 요청 내용. 근거마다 고를 수 있는 값은 앱이 정한다(LegalRequestBasis)
-- requester: 요청한 곳(기관 이름). 저작권 게시중단과 후보자의 요청이면 "-": 권리주장자와 후보자의 이름은 legal_request_contact에만 둔다.
--   담당자 개인의 정보는 받지 않는다
-- received_on: 받은 날(한국 날짜). due_on: 요청서의 이행기간이나 명령서의 기한(근거에 따라 선택)
-- document_no: 요청서·명령서의 문서번호(선택, 이의신청서에 적는다)
-- detail: 요청 내용의 요약(개인정보를 적지 않는다). work: 저작물(제호 등, 저작권 게시중단)
-- comply, comply_reason: 따를 의무가 없는 요청(후보자 요청, 보호원 시정권고)에서 담당자가 고른 것과 이유
-- notify_author, notify_reason: 법이 게시자 통지를 정하지 않은 근거(제44조의7 명령, 시정요구, 긴급차단, 노출된 개인정보,
--   저작권 명령·시정권고의 삭제·접속차단)에서 담당자가 고른 것과 이유
-- opinion: 의견제출·의견진술 기회를 받았는지(제44조의7 ⑤, 방송미디어통신위원회의 설치 및 운영에 관한 법률 제26조 ②)
-- status: OPEN(처리 중) / CLOSED(끝남)
-- stage, stage_on: 흐름의 단계와 그 단계의 날짜(이의신청 기한, 재개 요청 기한, 재개 판단 기한, 재개예정일, 다시 확인할 날)
-- objection_from: 선관위 "삭제" 요청의 이의신청 기간을 다시 세기 시작한 날(한국 날짜). 백업에서 복원한 요청에만 있다. 없으면 등록한 날부터 센다
-- objection_restart: 복원했지만 앱이 아직 다시 열리지 않아 그 기간을 세지 않는다. 앱이 열린 뒤 매시 작업이 objection_from을 적고 거짓으로 한다
-- resume_restored: 재개예정일을 기다리는 저작권 게시중단을 백업에서 복원했다. 백업 뒤에 받은 소송 제기 통보의 기록이 사라졌을 수 있다
-- resume_check_on: 복원한 뒤 앱이 다시 열려 매시 작업이 그 요청을 처음 본 날(한국 날짜). 단계가 바뀌면 두 값을 지운다
-- result_reported_on: 조치 결과를 요청한 곳에 통보한(정보를 제출한) 날
-- retention_hold_reason, retention_hold_review_on: 분쟁·소송이 진행 중이라 보관 기간이 지나도 지우지 않고 둘 때의 이유와 다시 확인할 날
--   (1년 안). 두 값은 함께 있거나 함께 없다
CREATE SEQUENCE kasl.legal_request_intake_seq;

CREATE TABLE kasl.legal_request (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    intake_no bigint NOT NULL,
    basis text NOT NULL,
    measure text NOT NULL,
    requester text NOT NULL,
    received_on date NOT NULL,
    due_on date,
    document_no text,
    detail text,
    work text,
    comply boolean,
    comply_reason text,
    notify_author boolean,
    notify_reason text,
    opinion text,
    status text NOT NULL,
    stage text,
    stage_on date,
    objection_from date,
    objection_restart boolean NOT NULL DEFAULT false,
    resume_restored boolean NOT NULL DEFAULT false,
    resume_check_on date,
    result_reported_on date,
    created_by bigint NOT NULL,
    created_by_name text NOT NULL,
    created_at timestamptz NOT NULL,
    closed_at timestamptz,
    retention_hold_reason text,
    retention_hold_review_on date,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT legal_request_basis_ck CHECK (basis IN ('ELECTION', 'CANDIDATE', 'KCC_ORDER', 'KCSC_CORRECTION',
                                                      'EXPOSED_DATA', 'COPYRIGHT_ORDER', 'COPYRIGHT_RECOMMENDATION',
                                                      'COPYRIGHT_EMERGENCY', 'COPYRIGHT_INFO_ORDER',
                                                      'COPYRIGHT_TAKEDOWN')),
    CONSTRAINT legal_request_status_ck CHECK (status IN ('OPEN', 'CLOSED')),
    CONSTRAINT legal_request_requester_ck CHECK (char_length(requester) BETWEEN 1 AND 100),
    CONSTRAINT legal_request_text_ck CHECK ((document_no IS NULL OR char_length(document_no) <= 100)
        AND (detail IS NULL OR char_length(detail) <= 2000) AND (work IS NULL OR char_length(work) <= 500)
        AND (comply_reason IS NULL OR char_length(comply_reason) <= 1000)
        AND (notify_reason IS NULL OR char_length(notify_reason) <= 1000)),
    CONSTRAINT legal_request_comply_ck CHECK ((comply IS NULL) = (comply_reason IS NULL)),
    CONSTRAINT legal_request_notify_ck CHECK ((notify_author IS NULL) = (notify_reason IS NULL)),
    CONSTRAINT legal_request_hold_ck CHECK ((retention_hold_reason IS NULL) = (retention_hold_review_on IS NULL)
        AND (retention_hold_reason IS NULL OR char_length(retention_hold_reason) <= 1000))
);

CREATE INDEX legal_request_status_ix ON kasl.legal_request (status, received_on DESC);
CREATE INDEX legal_request_intake_ix ON kasl.legal_request (intake_no, id);

-- 요청의 대상 글(요청서의 주소 목록). report_id: 그 글을 막은 신고 행(가림·삭제·되돌림은 신고 행으로 한다. 막지 않는 요청이면 NULL)
-- location: 등록할 때의 공개 주소. author_member_id: 등록할 때의 글쓴 회원(계정 정지, 정보 제공 명령에 쓴다). 요청이 끝난 뒤에는 쓰지
--   않으므로 매시 작업이 요청자 연락처와 함께 비운다. 회원을 파기하면 바로 비운다(외래 키는 회원 모듈이 건다)
CREATE TABLE kasl.legal_request_target (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_id bigint NOT NULL REFERENCES kasl.legal_request (id) ON DELETE CASCADE,
    target_type text NOT NULL,
    target_id bigint NOT NULL,
    report_id bigint REFERENCES kasl.report (id) ON DELETE SET NULL,
    location text,
    author_member_id bigint,
    CONSTRAINT legal_request_target_ux UNIQUE (request_id, target_type, target_id)
);

CREATE INDEX legal_request_target_report_ix ON kasl.legal_request_target (report_id);
CREATE INDEX legal_request_target_target_ix ON kasl.legal_request_target (target_type, target_id);

-- 요청의 사건: 이의신청과 결과, 게시자 통지, 경고 전달, 결과 통보, 정보 제출, 해제 명령, 확정 통지, 재개 요청·판단, 소송 제기 통보,
-- 글 나누기(result: 상대 요청의 id), 글을 나눠 다른 요청에 있게 된 계정 정지(result: 그 요청의 id) 등.
-- occurred_on: 그 일이 있은 날(한국 날짜). channel: 경로(메일, 전화, 1:1 문의 등). result: 결과의 값. note: 메모(개인정보를 적지 않는다)
-- created_by: 적은 관리자. 예약 작업이 한 일은 NULL
-- 이의신청서, 후보자의 주소·전화번호를 담는 칸은 없다.
CREATE TABLE kasl.legal_request_event (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_id bigint NOT NULL REFERENCES kasl.legal_request (id) ON DELETE CASCADE,
    kind text NOT NULL,
    occurred_on date NOT NULL,
    channel text,
    result text,
    note text,
    created_by bigint,
    created_by_name text,
    created_at timestamptz NOT NULL,
    CONSTRAINT legal_request_event_note_ck CHECK ((note IS NULL OR char_length(note) <= 1000)
        AND (channel IS NULL OR char_length(channel) <= 50) AND (result IS NULL OR char_length(result) <= 200))
);

CREATE INDEX legal_request_event_request_ix ON kasl.legal_request_event (request_id, id);

-- 권리주장자와 재개 요청자의 연락처, 요청한 후보자의 이름. report_contact처럼 Sealer로 암호화한다(덧붙인 데이터
-- "legal-request-contact:<요청 id>:<kind>"). 평문 열은 없다. 매시 작업이 요청이 끝난 때(closed_at)부터 사이트가 고른 "요청자 연락처와
-- 요청서 사본"의 보관 기간(설정 kasl.legal.request-documents-retention-months)이 지난 행을 지운다. 분쟁·소송으로 붙잡아 두었거나
-- 자동 삭제 보류가 걸린 요청이면 지우지 않는다
CREATE TABLE kasl.legal_request_contact (
    request_id bigint NOT NULL REFERENCES kasl.legal_request (id) ON DELETE CASCADE,
    kind text NOT NULL,
    sealed text NOT NULL,
    created_at timestamptz NOT NULL,
    PRIMARY KEY (request_id, kind),
    CONSTRAINT legal_request_contact_kind_ck CHECK (kind IN ('CLAIMANT', 'RESUME_REQUESTER', 'CANDIDATE'))
);

-- 받은 서류: 요청서·명령서, 재개 요청서, 소명·본인 확인 자료. 내용은 코어의 암호화 보관(kasl.file_vault, 까닭
-- LEGAL_REQUEST, 주인 legal-request-intake:<접수 번호>)에 두고 여기에는 번호와 종류만 둔다. 공개 주소가 없다.
-- 같은 접수의 요청들이 한 보관본을 함께 가리킬 수 있다. 가리키는 행이 모두 없어질 때 암호를 파기한다
-- kind: REQUEST(요청서·명령서. 저작권 게시중단이면 작성자에게 보내는 통보에 사본으로 붙인다) / RESUME_REQUEST(재개 요청서. 재개를
--   인정하면 권리주장자에게 붙여 보낸다) / ATTACHMENT(소명·본인 확인 자료 등. 메일로 보내지 않는다)
-- 요청의 보관 기간이 지나면 매시 작업이 이 행을 지우고, 다른 요청이 가리키지 않으면 암호를 파기한다(FileVault.destroy)
CREATE TABLE kasl.legal_request_file (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_id bigint NOT NULL REFERENCES kasl.legal_request (id) ON DELETE CASCADE,
    vault_id bigint NOT NULL REFERENCES kasl.file_vault (id) ON DELETE CASCADE,
    kind text NOT NULL,
    created_by bigint NOT NULL,
    created_by_name text NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT legal_request_file_vault_ux UNIQUE (request_id, vault_id),
    CONSTRAINT legal_request_file_kind_ck CHECK (kind IN ('REQUEST', 'RESUME_REQUEST', 'ATTACHMENT'))
);

-- 요청으로 찾는 조회는 위의 고유 제약(request_id로 시작)이 맡는다.
CREATE INDEX legal_request_file_vault_ix ON kasl.legal_request_file (vault_id);

-- 신고 행을 막은 기관 요청. 요청을 지울 때(보관 기간이 지나 파기) report.legal_request_id를 비우고, 요청 상세의 대상 글과
-- 가린 글의 근거(legalBlockBasis)가 이 열로 신고 행을 찾는다
ALTER TABLE kasl.report ADD CONSTRAINT report_legal_request_fk
    FOREIGN KEY (legal_request_id) REFERENCES kasl.legal_request (id) ON DELETE SET NULL;

CREATE INDEX report_legal_request_ix ON kasl.report (legal_request_id);
