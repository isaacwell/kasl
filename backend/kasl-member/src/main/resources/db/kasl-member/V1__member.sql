-- 회원 (선택 모듈 kasl-member).
-- 테이블은 kasl 스키마에 둔다. app·ops의 권한은 부트스트랩의 기본 권한(ALTER DEFAULT PRIVILEGES)이 붙인다.
-- 회원을 가리키는 열은 모두 kasl.member (id)를 ON DELETE CASCADE(또는 SET NULL)로 참조한다: 탈퇴하면 회원 행을 바로 지우고
-- 딸린 행이 함께 사라진다. 회원 파기 검사가 DB 카탈로그에서 이 참조를 찾아 남은 행이 없는지 본다.

-- 회원 계정. 로그인 아이디는 이메일(소문자)이다.
-- status: APPROVAL_PENDING(승인 대기) / ACTIVE / SUSPENDED / GUARDIAN_REQUIRED(관리자가 "만 14세 미만 확인됨"으로 표시해 보호자
--         동의가 필요한 계정). 가입은 이메일 인증 코드를 확인한 뒤에야 계정을 만든다.
-- failed_login_count, locked_until, two_step_locked_until, last_login_at은 로그인 처리가 따로 커밋한다.
-- policy_version은 가입하거나 다시 확인한 때의 처리방침 버전 번호다(시행 중인 처리방침이 없었으면 NULL).
-- terms_version·terms_agreed_at은 가입하거나 바뀐 약관에 다시 동의한 때의 이용약관 버전과 시각이다. 계약의 동의라 철회가 없고 탈퇴로
-- 끝난다. 회원 행과 함께 사라진다: 탈퇴 뒤에 보관할 법적 근거가 없다.
-- 다시 동의하기 전의 버전과 시각은 kasl.member_terms_history에 남긴다.
-- suspended_at은 정지한 시각이다. 이용계약을 해지하기 전에 의견을 받는 기간을 세는 데 쓴다. 정지를 풀면 비운다.
-- dormant_notice_at은 장기 미이용 파기를 미리 알린 시각이다. 로그인하면 지운다. 백업에서 복원한 뒤에도 비워 새로 알린다.
-- nickname_key는 닉네임을 비교하는 키다(NFKC, 공백·보이지 않는 글자 제거, 소문자. 앱이 계산한다). 글과 댓글에서 회원을 닉네임으로 구별하므로
-- 키가 같은 회원을 둘 두지 않는다. 회원 행과 함께 사라져 탈퇴한 회원의 닉네임은 바로 다시 사용할 수 있다.
CREATE TABLE kasl.member (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email text NOT NULL,
    nickname text NOT NULL,
    nickname_key text NOT NULL,
    locale text NOT NULL,
    status text NOT NULL,
    password_hash text,
    failed_login_count integer NOT NULL DEFAULT 0,
    locked_until timestamptz,
    -- 2단계 로그인의 두 번째 확인이 풀리는 시각. 첫 확인을 통과한 사람이 인증 코드를 한도만큼 틀렸을 때만 채운다. 주소만 알면 남이 걸 수
    -- 있는 비밀번호 잠금(locked_until)과 나눠, 그 잠금이 소셜 로그인과 두 번째 확인까지 막지 않게 한다.
    two_step_locked_until timestamptz,
    last_login_at timestamptz,
    email_verified_at timestamptz NOT NULL,
    status_changed_at timestamptz NOT NULL,
    suspended_at timestamptz,
    -- 복원 뒤 이메일 주소가 이전 값으로 돌아가 본인 확인이 필요한 정지. 이 정지에는 로그인 화면의 탈퇴·삭제를 열지 않는다.
    identity_check boolean NOT NULL DEFAULT false,
    -- 회원이 2단계 로그인을 켠 시각. NULL이면 사용하지 않는다. 켜면 비밀번호나 소셜 계정으로 로그인한 뒤 패스키나 이메일 인증 코드로 한 번
    -- 더 확인해야 세션을 연다.
    two_step_enabled_at timestamptz,
    policy_version text,
    terms_version integer NOT NULL,
    terms_agreed_at timestamptz NOT NULL,
    dormant_notice_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT member_email_ux UNIQUE (email),
    CONSTRAINT member_nickname_key_ux UNIQUE (nickname_key),
    CONSTRAINT member_email_ck CHECK (email = lower(email) AND char_length(email) <= 254),
    CONSTRAINT member_status_ck CHECK (status IN ('APPROVAL_PENDING', 'ACTIVE', 'SUSPENDED', 'GUARDIAN_REQUIRED')),
    CONSTRAINT member_suspended_at_ck CHECK ((status = 'SUSPENDED') = (suspended_at IS NOT NULL)),
    CONSTRAINT member_identity_check_ck CHECK (NOT identity_check OR status = 'SUSPENDED'),
    CONSTRAINT member_terms_version_ck CHECK (terms_version >= 1)
);

-- 관리자 목록(상태별, 최근 가입 순)과 예약 작업(상태와 시각으로 고른다).
CREATE INDEX member_status_ix ON kasl.member (status, status_changed_at);
CREATE INDEX member_created_ix ON kasl.member (created_at DESC, id DESC);

-- 바뀐 약관에 다시 동의하기 전에 동의했던 이용약관의 버전과 시각. 지금 동의한 것은 kasl.member에만 있고, 다시 동의할 때마다 그때까지의 값이 여기로
-- 온다(가장 앞의 행이 가입할 때의 동의다). 미성년자가 법정대리인의 동의 없이 한 재동의를 취소하면(민법 제5조) 남길 버전의 행을 회원 행으로 되돌리고
-- 그 뒤의 행을 지운다. 다시 동의한 적이 없는 회원은 행이 없다.
CREATE TABLE kasl.member_terms_history (
    member_id bigint NOT NULL REFERENCES kasl.member (id) ON DELETE CASCADE,
    version integer NOT NULL,
    agreed_at timestamptz NOT NULL,
    CONSTRAINT member_terms_history_pk PRIMARY KEY (member_id, version),
    CONSTRAINT member_terms_history_version_ck CHECK (version >= 1)
);

-- 비밀번호 재설정 링크 토큰. 원문은 메일에만 있고 여기에는 SHA-256(16진수)만 둔다.
CREATE TABLE kasl.member_token (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint NOT NULL REFERENCES kasl.member (id) ON DELETE CASCADE,
    kind text NOT NULL,
    token_hash text NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at timestamptz,
    created_at timestamptz NOT NULL,
    CONSTRAINT member_token_hash_ux UNIQUE (token_hash),
    CONSTRAINT member_token_kind_ck CHECK (kind = 'RESET')
);

CREATE INDEX member_token_member_ix ON kasl.member_token (member_id, kind);

-- 초대(가입 방식 invite). 아직 회원이 아니므로 받는 주소를 여기에 둔다. 가입을 마치면 바로 지우고, 기한이 지난 것은 예약
-- 작업이 지운다.
CREATE TABLE kasl.member_invite (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email text NOT NULL,
    locale text NOT NULL,
    token_hash text NOT NULL,
    expires_at timestamptz NOT NULL,
    invited_by bigint,
    created_at timestamptz NOT NULL,
    CONSTRAINT member_invite_hash_ux UNIQUE (token_hash),
    CONSTRAINT member_invite_email_ux UNIQUE (email),
    CONSTRAINT member_invite_email_ck CHECK (email = lower(email) AND char_length(email) <= 254)
);

-- 회원 세션. 관리자 세션(kasl.spring_session)과 따로 둔다. 쿠키의 값은 여기에 SHA-256(16진수)으로만 있다.
-- self_check_attempts: 로그인한 세션에서 한 본인 확인(지금 비밀번호 확인)의 시도 수. 로그인 잠금
-- (kasl.member.failed_login_count·locked_until)과 따로 센다: 해시를 비교하기 전에 조건부 UPDATE로 하나를 예약하고, 맞히면 0으로
-- 되돌리고, 한도에 닿아 틀리면 그 세션을 끝낸다.
-- 회원 세션은 덤프에서 뺀다: backup 역할이 읽지 못하고, 덤프는 구조만 담는다. 복원한 서버에서 백업 때의 세션 쿠키가 되살아나지 않는다.
CREATE TABLE kasl.member_session (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint NOT NULL REFERENCES kasl.member (id) ON DELETE CASCADE,
    token_hash text NOT NULL,
    created_at timestamptz NOT NULL,
    last_activity_at timestamptz NOT NULL,
    self_check_attempts integer NOT NULL DEFAULT 0,
    CONSTRAINT member_session_hash_ux UNIQUE (token_hash)
);

CREATE INDEX member_session_member_ix ON kasl.member_session (member_id);
CREATE INDEX member_session_activity_ix ON kasl.member_session (last_activity_at);

SELECT kasl.backup_exclude('kasl.member_session');

-- 선택 항목의 동의 기록. 철회하면 withdrawn_at을 채우고 행은 남긴다(다시 동의하면 새 행).
-- guardian_*: 만 14세가 되기 전의 아동 회원이 동의한 행이면 그 자리에서 동의한 보호자의 확인 결과(본인인증 업체, 보호자 DI의
-- HMAC, 확인 문구의 버전). 본인이 동의한 행은 셋 다 비어 있다.
CREATE TABLE kasl.member_consent (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint NOT NULL REFERENCES kasl.member (id) ON DELETE CASCADE,
    item text NOT NULL,
    version text NOT NULL,
    agreed_at timestamptz NOT NULL,
    withdrawn_at timestamptz,
    guardian_provider text,
    guardian_di_hmac text,
    guardian_statement_version text
);

CREATE UNIQUE INDEX member_consent_active_ux ON kasl.member_consent (member_id, item) WHERE withdrawn_at IS NULL;
-- 회원을 파기할 때의 외래 키 확인과 동의 이력. 철회한 동의도 찾아야 해서 위의 부분 인덱스로는 할 수 없다.
CREATE INDEX member_consent_member_ix ON kasl.member_consent (member_id);

-- 예약 작업의 실패 상태(탈퇴 회원 콘텐츠의 야간 정리 등). 실패하면 관리자 화면에 알리고 다음 날 다시 시도한다.
CREATE TABLE kasl.member_job_state (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    job text NOT NULL,
    failed_at timestamptz,
    failure_count integer NOT NULL DEFAULT 0,
    CONSTRAINT member_job_state_job_ux UNIQUE (job)
);

-- 회원이 로그인한 적이 있는 IP. 새 기기(처음 보는 IP) 로그인 알림의 판정에만 쓴다(관리자의 kasl.admin_login_ip와 용도가 같다).
-- 주소 원문은 두지 않는다: ip_hash는 서버 비밀 값의 HMAC-SHA256(회원 id와 IPv4 주소 또는 IPv6 /64)이다. 180일 쓰지 않으면 지운다.
CREATE TABLE kasl.member_login_ip (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint NOT NULL REFERENCES kasl.member (id) ON DELETE CASCADE,
    ip_hash text NOT NULL,
    first_seen_at timestamptz NOT NULL,
    last_seen_at timestamptz NOT NULL,
    CONSTRAINT member_login_ip_ux UNIQUE (member_id, ip_hash)
);

CREATE INDEX member_login_ip_last_seen_ix ON kasl.member_login_ip (last_seen_at);

-- 회원 업로드의 기록과 회원당 용량 집계.
-- 회원이 올린 파일마다 한 행이다. 용량은 올릴 때의 보관본과 사본의 합이고, 회원의 사용량은 이 행들의 합이다.
-- 파일이 지워지면(글에 붙이지 않아 24시간 뒤 정리, 글에서 뺌, 글의 영구 삭제) 행이 함께 사라져 사용량이 줄어든다.
-- 회원이 탈퇴하면 행이 사라진다. 글에 남긴 파일은 그 글의 것으로 남고, 지운 글의 파일은 기능의 야간 정리가 지운다.
CREATE TABLE kasl.member_upload (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint NOT NULL REFERENCES kasl.member (id) ON DELETE CASCADE,
    file_public_id text NOT NULL REFERENCES kasl.file (public_id) ON DELETE CASCADE,
    size_bytes bigint NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT member_upload_file_ux UNIQUE (file_public_id),
    CONSTRAINT member_upload_size_ck CHECK (size_bytes >= 0)
);

CREATE INDEX member_upload_member_ix ON kasl.member_upload (member_id);

-- 패스키의 user handle: 패스키를 처음 등록할 때 만드는 무작위 값이다(이메일 같은 개인정보를 인증기에 넣지 않는다).
CREATE TABLE kasl.member_passkey_handle (
    member_id bigint PRIMARY KEY REFERENCES kasl.member (id) ON DELETE CASCADE,
    user_handle bytea NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT member_passkey_handle_ux UNIQUE (user_handle)
);

-- 회원의 선택 패스키. 관리자의 kasl.admin_credential과 같은 항목이다.
CREATE TABLE kasl.member_credential (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint NOT NULL REFERENCES kasl.member (id) ON DELETE CASCADE,
    credential_id bytea NOT NULL,
    public_key bytea NOT NULL,
    aaguid bytea NOT NULL,
    sign_count bigint NOT NULL,
    uv_initialized boolean NOT NULL,
    backup_eligible boolean NOT NULL,
    backup_state boolean NOT NULL,
    name text NOT NULL,
    created_at timestamptz NOT NULL,
    last_used_at timestamptz,
    CONSTRAINT member_credential_id_ux UNIQUE (credential_id),
    CONSTRAINT member_credential_name_ck CHECK (char_length(name) BETWEEN 1 AND 50)
);

CREATE INDEX member_credential_member_ix ON kasl.member_credential (member_id);

-- 본인인증 결과. 회원 기본 정보와 테이블을 나눠 접근과 파기를 따로 다룬다.
-- 사이트가 설정(kasl.member.identity.store)에서 고른 항목만 채운다. 주민등록번호와 생년월일은 두지 않는다.
-- di_hmac: DI 원문이 아니라 사이트의 비밀 키로 만든 HMAC-SHA256(16진수). 같은 사람인지 비교만 한다(중복 가입 방지).
-- ci_encrypted: 비어 있다. CI는 보관하지 않는다(CI를 고르면 앱이 시작하지 않는다).
CREATE TABLE kasl.member_identity (
    member_id bigint PRIMARY KEY REFERENCES kasl.member (id) ON DELETE CASCADE,
    provider text NOT NULL,
    di_hmac text,
    adult_verified_on date,
    name text,
    ci_encrypted bytea,
    verified_at timestamptz NOT NULL,
    CONSTRAINT member_identity_di_ux UNIQUE (di_hmac),
    CONSTRAINT member_identity_name_ck CHECK (name IS NULL OR char_length(name) <= 100)
);

-- 소셜 계정 연결. 같은 이메일이라도 자동으로 잇지 않는다: 행은 본인이 로그인한 상태에서
-- 직접 연결했을 때만 생긴다. 제공자의 식별자만 두고 이메일·이름·프로필은 두지 않는다.
CREATE TABLE kasl.member_social (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint NOT NULL REFERENCES kasl.member (id) ON DELETE CASCADE,
    provider text NOT NULL,
    provider_user_id text NOT NULL,
    linked_at timestamptz NOT NULL,
    CONSTRAINT member_social_account_ux UNIQUE (provider, provider_user_id),
    CONSTRAINT member_social_member_ux UNIQUE (member_id, provider),
    CONSTRAINT member_social_provider_ck CHECK (provider ~ '^[a-z][a-z0-9-]{0,29}$')
);

-- 가입, 이메일 변경, 로그인의 두 번째 확인, 로그인 수단을 바꾸기 전의 확인에 쓰는 인증 코드.
-- 코드는 요청한 브라우저의 세션에 묶는다: binding_hash는 그 세션에만 둔 무작위 값의 SHA-256이다.
-- code_hash는 페퍼에서 파생한 키의 HMAC(행 id와 코드)이고 원문은 메일에만 있다. 세션마다·용도마다 하나뿐이다:
-- 새 코드를 요청하면 앞 행을 지우고 새로 넣는다(앞 코드는 쓸 수 없다).
-- purpose: SIGNUP(가입. member_id 없음) / EMAIL_CHANGE(로그인한 회원의 이메일 변경) / LOGIN(2단계 로그인을 켠 회원의 두 번째 확인.
-- 회원마다 하나: 새로 보내면 다른 브라우저의 것도 지운다) / TWO_STEP_ENABLE·TWO_STEP_DISABLE(2단계 로그인을 켬·끔) /
-- PASSKEY_REGISTER·EMAIL_CHANGE_CONFIRM·WITHDRAW(2단계 로그인을 켠 회원이 패스키를 등록하거나 이메일을 변경하거나 탈퇴하기 전에 지금 주소로 받는 코드).
-- 가입 밖에는 member_id가 있다.
-- email: 코드를 보낸 주소(소문자). 가입이면 확인된 뒤 계정을 만들 때 쓴다. 기한이 지나면 예약 작업이 행을 지운다.
-- attempts: 틀린 입력의 수(5번이면 그 코드는 쓸 수 없다). verified_at·verified_until: 가입 코드를 맞힌 시각과 그 뒤
-- 가입을 마쳐야 하는 기한(30분).
-- extensions: 같은 코드의 기한을 늘린 횟수(KWCAG 6.2.1 응답시간 조절). 코드 하나에 10번까지이고, 늘릴 때마다 기한을 그때부터
-- 10분으로 하되 코드를 만든 때(created_at)부터 100분을 넘지 않는다.
-- verified_extensions: 확인된 상태(코드를 맞힌 뒤 가입을 마쳐야 하는 30분)를 늘린 수(KWCAG 6.2.1). 늘릴 때마다 verified_until을 지금부터
-- 30분으로 하고, 10번까지, 맞힌 때부터 300분(10배)을 넘지 않는다(MemberEmailCodes.VERIFIED_MAX_EXTENSIONS·VERIFIED_MAX_LIFETIME).
-- 코드의 연장 수(extensions)와는 따로 센다.
CREATE TABLE kasl.member_email_code (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    purpose text NOT NULL,
    binding_hash text NOT NULL,
    member_id bigint REFERENCES kasl.member (id) ON DELETE CASCADE,
    email text NOT NULL,
    locale text NOT NULL,
    code_hash text NOT NULL,
    attempts integer NOT NULL DEFAULT 0,
    expires_at timestamptz NOT NULL,
    verified_at timestamptz,
    verified_until timestamptz,
    created_at timestamptz NOT NULL,
    extensions integer NOT NULL DEFAULT 0,
    verified_extensions integer NOT NULL DEFAULT 0,
    CONSTRAINT member_email_code_binding_ux UNIQUE (binding_hash, purpose),
    CONSTRAINT member_email_code_purpose_ck CHECK (purpose IN ('SIGNUP', 'EMAIL_CHANGE', 'LOGIN',
        'TWO_STEP_ENABLE', 'TWO_STEP_DISABLE', 'PASSKEY_REGISTER', 'EMAIL_CHANGE_CONFIRM', 'WITHDRAW')),
    CONSTRAINT member_email_code_member_ck CHECK ((purpose = 'SIGNUP') = (member_id IS NULL)),
    CONSTRAINT member_email_code_email_ck CHECK (email = lower(email) AND char_length(email) <= 254),
    CONSTRAINT member_email_code_extensions_ck CHECK (extensions BETWEEN 0 AND 10),
    CONSTRAINT member_email_code_verified_extensions_ck CHECK (verified_extensions BETWEEN 0 AND 10)
);

CREATE INDEX member_email_code_member_ix ON kasl.member_email_code (member_id);
CREATE INDEX member_email_code_expires_ix ON kasl.member_email_code (expires_at);

-- 로그인 유지: 기기(브라우저) 하나에 시리즈 하나다. 쿠키의 값은 "시리즈.토큰"이고
-- DB에는 둘의 SHA-256만 둔다. 쓸 때마다 토큰을 바꾼다(previous_token_hash에 앞 토큰을 두고 rotated_at부터 잠깐만 받는다:
-- 한 화면이 동시에 보낸 요청). 그보다 오래된 토큰이 오면 훔친 것으로 보고 시리즈를 지운다. expires_at은 만든 때부터 정한
-- 기간(기본 30일)이고 쓸 때 늘리지 않는다. session_id는 이 시리즈로 연 마지막 회원 세션(외래 키를 두지 않는다: 세션은 따로
-- 끝나고 지워진다). 시리즈를 끊으면 그 세션도 함께 지운다. device_label은 User-Agent에서 고른 브라우저·운영체제 이름
-- ("Chrome · Windows")이고 User-Agent 원문과 IP는 두지 않는다. 비밀번호 재설정·변경, 이메일 변경, 정지, 탈퇴(행 삭제) 때 그
-- 회원의 행을 모두 지운다.
CREATE TABLE kasl.member_keep_login (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint NOT NULL REFERENCES kasl.member (id) ON DELETE CASCADE,
    series_hash text NOT NULL,
    token_hash text NOT NULL,
    previous_token_hash text,
    rotated_at timestamptz,
    session_id bigint,
    device_label text,
    created_at timestamptz NOT NULL,
    last_used_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    CONSTRAINT member_keep_login_series_ux UNIQUE (series_hash),
    CONSTRAINT member_keep_login_label_ck CHECK (char_length(device_label) <= 60)
);

CREATE INDEX member_keep_login_member_ix ON kasl.member_keep_login (member_id);
CREATE INDEX member_keep_login_session_ix ON kasl.member_keep_login (session_id);
CREATE INDEX member_keep_login_expires_ix ON kasl.member_keep_login (expires_at);

-- 복원 뒤 다시 적용이 비밀번호를 지운 회원. 앱이 일반 모드로 돌기 시작하면 예약 작업이 재설정 링크가 든 안내 메일을
-- 보내고 행을 지운다(서버 명령으로 도는 다시 적용에서는 보내지 않는다: 앱이 뜨기 전에 30분짜리 링크가 나가지 않게).
-- 행에는 회원의 id와 지운 시각만 있다.
CREATE TABLE kasl.member_reset_notice (
    member_id bigint PRIMARY KEY REFERENCES kasl.member (id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL
);

-- 아동 회원의 법정대리인 동의 기록 (개인정보 보호법 제22조의2). 회원마다 한 행이고
-- 회원을 지우면 함께 지운다. 보호자가 가입 화면에서 확인 문구를 체크하고 휴대폰 본인인증(성인 확인)을 마친 뒤에야 계정을 만든다.
--   보호자 동의 필요(consented_at IS NULL): 관리자가 "만 14세 미만 확인됨"으로 표시한 계정(상태 GUARDIAN_REQUIRED).
--     requested_at은 표시한 때, expires_at은 동의 기한이다(지나면 예약 작업이 계정째 파기한다. 기한은 5일 이하,
--     ComplianceDefaults.CHILD_GUARDIAN_UNCONFIRMED_DEADLINE_MAX). 관리자가 표시를 되돌리면 행을 지운다.
--     notice_due: 백업에서 복원해 기한을 다시 잡았고 아직 회원에게 알리지 않았다. 알릴 때까지 파기하지 않는다
--     (백업 뒤에 보호자가 동의했는지 알 수 없다)
--   동의함(consented_at IS NOT NULL): "아동 가입" 표시. 동의 일시, 본인인증 업체(provider), 보호자 DI의 HMAC(di_hmac,
--     member_identity와 같은 키), 보호자가 체크한 확인 문구의 버전(statement_version), 동의한 때(basis: signup 가입 때,
--     restore 표시된 뒤), 본인이 "만 14세가 되었습니다"로 바꾼 때(turned_14_at)만 둔다. 보호자의 성명·연락처는 받지 않는다.
--     동의를 입증하려고 아동이 탈퇴할 때까지 둔다. 한 보호자가 여러 아동에게 동의할 수 있어 di_hmac에는 고유 제약이 없다
CREATE TABLE kasl.member_guardian (
    member_id bigint PRIMARY KEY REFERENCES kasl.member (id) ON DELETE CASCADE,
    expires_at timestamptz,
    requested_at timestamptz NOT NULL,
    consented_at timestamptz,
    provider text,
    di_hmac text,
    statement_version text,
    basis text,
    turned_14_at timestamptz,
    notice_due boolean NOT NULL DEFAULT false,
    CONSTRAINT member_guardian_provider_ck CHECK (provider IS NULL OR provider ~ '^[a-z][a-z0-9-]{0,29}$'),
    CONSTRAINT member_guardian_state_ck CHECK (
        (consented_at IS NULL AND expires_at IS NOT NULL AND provider IS NULL AND di_hmac IS NULL
            AND statement_version IS NULL AND basis IS NULL AND turned_14_at IS NULL)
        OR (consented_at IS NOT NULL AND expires_at IS NULL AND provider IS NOT NULL AND di_hmac IS NOT NULL
            AND statement_version IS NOT NULL AND basis IN ('signup', 'restore') AND NOT notice_due))
);

-- 유출 통지를 받은 회원 (법 제34조). 통지는 코어의 유출 사고·통지 기록(kasl.privacy_incident,
-- kasl.privacy_incident_notice)에 있고 회원 모듈은 통지 경로 하나(member-mail)다. 그 경로로 받은 회원만 이 표에 남긴다(회원이
-- 탈퇴하면 그 행만 사라지고 통지의 건수는 남는다).
CREATE TABLE kasl.member_incident_recipient (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    notice_id bigint NOT NULL REFERENCES kasl.privacy_incident_notice (id) ON DELETE CASCADE,
    member_id bigint NOT NULL REFERENCES kasl.member (id) ON DELETE CASCADE,
    CONSTRAINT member_incident_recipient_ux UNIQUE (notice_id, member_id)
);

CREATE INDEX member_incident_recipient_member_ix ON kasl.member_incident_recipient (member_id);

-- 개인정보 이용·제공 내역 통지의 거부 (개인정보 보호법 시행령 제15조의3 ② 1호).
-- 통지를 받지 않겠다고 밝힌 회원과 그 시각. 다시 받겠다고 하면 행을 지운다(바뀐 사실은 감사 로그에 남는다).
-- method: 거부를 받은 방법. SELF(내 정보), MAIL_LINK(통지 메일의 링크), 그 밖은 관리자가 대신 적은 것
-- (전화, 서면, 전자우편 답장, 방문, 기타). 거부의 방법은 법에 정해져 있지 않아 어떤 방법으로 받은 거부도 따른다.
-- received_on: 관리자가 대신 적을 때 정보주체가 거부 의사를 밝힌 날. 본인이 직접 고른 것은 refused_at이 그 때다.
-- 회원을 지우면 함께 지워진다. 기본 권한으로 app이 쓰므로 GRANT 없음.
CREATE TABLE kasl.member_usage_notice_refusal (
    member_id bigint PRIMARY KEY REFERENCES kasl.member (id) ON DELETE CASCADE,
    refused_at timestamptz NOT NULL,
    method text NOT NULL CHECK (method IN ('SELF', 'MAIL_LINK', 'PHONE', 'PAPER', 'EMAIL_REPLY', 'VISIT', 'OTHER')),
    received_on date,
    CHECK ((method IN ('SELF', 'MAIL_LINK')) = (received_on IS NULL))
);

-- 예약 정지 (저작권법 제133조의2 ②·③). 기관 등의 요청(신고 모듈의 kasl.legal_request)으로 정한 기간 정지를
-- 시작 시각에 걸고 끝 시각에 저절로 푼다. 시작 전에 정지를 통지한다(정지하기 7일 전).
-- source: 정지의 근거(감사 로그의 source, 예: legal-request). request_id: 정지를 정한 요청 번호(신고 모듈의 표를 가리키지만
--   모듈 사이에 외래 키는 두지 않는다). 복원 뒤 다시 적용이 만든 예약은 0이다(그 요청은 백업에 없고, 번호를 새 요청이 다시 쓴다)
--   요청의 글을 나누면 정지할 회원의 글이 있는 요청의 번호로 바뀐다. first_request_id: 처음 예약한 요청 번호. 다시 적용 기록에
--   남는 값이라 나눈 뒤에도 바꾸지 않는다(나누기 전의 백업으로 돌아가도 같은 예약을 찾는다)
-- started_at: 이 예약이 정지를 건 시각(다른 예약의 정지를 넘겨받았으면 그 예약이 건 시각). 아직 걸지 못했으면 NULL이다.
--   값이 있을 때만 끝 시각에 정지를 푼다. ended_at: 끝 시각을 처리한 시각
-- 회원을 지우면 함께 지워진다. 기본 권한으로 app이 쓰므로 GRANT 없음.
CREATE TABLE kasl.member_scheduled_suspension (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint NOT NULL REFERENCES kasl.member (id) ON DELETE CASCADE,
    starts_at timestamptz NOT NULL,
    ends_at timestamptz NOT NULL,
    source text NOT NULL,
    request_id bigint NOT NULL,
    first_request_id bigint NOT NULL,
    created_at timestamptz NOT NULL,
    started_at timestamptz,
    ended_at timestamptz,
    CONSTRAINT member_scheduled_suspension_period_ck CHECK (ends_at > starts_at),
    CONSTRAINT member_scheduled_suspension_source_ck CHECK (char_length(source) BETWEEN 1 AND 50)
);

CREATE INDEX member_scheduled_suspension_due_ix ON kasl.member_scheduled_suspension (starts_at)
    WHERE ended_at IS NULL;
CREATE INDEX member_scheduled_suspension_member_ix ON kasl.member_scheduled_suspension (member_id);

-- 신고한 회원: 회원을 파기하면 신고는 비회원 신고처럼 남는다. 신고 표(kasl.report)는 선택 모듈 kasl-moderation의 것이고
-- 회원 모듈이 없는 사이트(비회원 댓글만)에도 있어 외래 키를 회원 모듈이 건다(모듈 순서: moderation 40 → member 50).
ALTER TABLE kasl.report ADD CONSTRAINT report_reporter_member_fk
    FOREIGN KEY (reporter_member_id) REFERENCES kasl.member (id) ON DELETE SET NULL;

-- 기관 등의 요청이 가리킨 글을 쓴 회원: 회원을 파기하면 요청의 처리 경과에서 회원 번호를 지운다.
ALTER TABLE kasl.legal_request_target ADD CONSTRAINT legal_request_target_author_member_fk
    FOREIGN KEY (author_member_id) REFERENCES kasl.member (id) ON DELETE SET NULL;

CREATE INDEX legal_request_target_author_ix ON kasl.legal_request_target (author_member_id)
    WHERE author_member_id IS NOT NULL;
