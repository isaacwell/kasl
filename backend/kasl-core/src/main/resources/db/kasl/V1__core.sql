-- 코어 스키마.
-- kasl 스키마의 테이블·시퀀스·함수에는 부트스트랩 SQL의 기본 권한으로 app·ops 권한이 자동으로 붙는다.
-- kasl_audit 스키마는 기본 권한이 없으므로 이 파일에서 테이블마다 SELECT와 열을 지정한 INSERT, 함수마다 실행 권한을 준다.
-- 역할 이름은 직접 쓰지 않고 Flyway 자리(${app_role})로 쓴다. 사이트마다 이름이 다를 수 있다(kasl.db.role-prefix).
-- 보존 스키마 kasl_retained(보류를 걸 때 뜬 사본)는 부트스트랩 SQL이 만들고 권한을 정한다: app은 읽기·쓰기, backup은 읽기,
-- ops는 권한이 없다. 그 스키마의 테이블은 이 파일이 만든다.

-- 세션과 예약 작업 잠금 -----------------------------------------------------------------------------

-- Spring Session JDBC (spring-session-jdbc의 schema-postgresql.sql과 같은 구조, kasl 스키마)
CREATE TABLE kasl.spring_session (
    primary_id char(36) NOT NULL,
    session_id char(36) NOT NULL,
    creation_time bigint NOT NULL,
    last_access_time bigint NOT NULL,
    max_inactive_interval int NOT NULL,
    expiry_time bigint NOT NULL,
    principal_name varchar(100),
    CONSTRAINT spring_session_pk PRIMARY KEY (primary_id)
);

CREATE UNIQUE INDEX spring_session_ix1 ON kasl.spring_session (session_id);
CREATE INDEX spring_session_ix2 ON kasl.spring_session (expiry_time);
CREATE INDEX spring_session_ix3 ON kasl.spring_session (principal_name);

CREATE TABLE kasl.spring_session_attributes (
    session_primary_id char(36) NOT NULL,
    attribute_name varchar(200) NOT NULL,
    attribute_bytes bytea NOT NULL,
    CONSTRAINT spring_session_attributes_pk PRIMARY KEY (session_primary_id, attribute_name),
    CONSTRAINT spring_session_attributes_fk FOREIGN KEY (session_primary_id)
        REFERENCES kasl.spring_session (primary_id) ON DELETE CASCADE
);

-- ShedLock (예약 작업이 앱 여러 개에서 겹치지 않게 하는 잠금)
CREATE TABLE kasl.shedlock (
    name varchar(64) NOT NULL PRIMARY KEY,
    lock_until timestamp NOT NULL,
    locked_at timestamp NOT NULL,
    locked_by varchar(255) NOT NULL
);

-- 감사 로그 ------------------------------------------------------
-- id와 occurred_at은 DB가 정한다. 앱이 탈취돼도 봉인한 과거 날짜에 기록을 끼워 넣지 못하게 app에는 이 두 열의 INSERT 권한을 주지 않는다.
-- subject_ref: 정보주체 참조. 목록 열람은 화면에 나온 참조를 쉼표로 잇는다.
CREATE TABLE kasl_audit.audit_log (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at timestamptz NOT NULL DEFAULT now(),
    actor_type text NOT NULL,
    actor_id bigint,
    actor_name text,
    channel text NOT NULL,
    action text NOT NULL,
    target_type text,
    target_id text,
    target_label text,
    subject_ref text,
    detail jsonb,
    ip inet,
    user_agent text,
    CONSTRAINT audit_log_actor_type_ck CHECK (actor_type IN ('ADMIN', 'MEMBER', 'SYSTEM')),
    CONSTRAINT audit_log_channel_ck CHECK (channel IN ('UI', 'AI_ASSISTANT', 'SYSTEM'))
);

CREATE INDEX audit_log_occurred_at_ix ON kasl_audit.audit_log (occurred_at);
CREATE INDEX audit_log_actor_ix ON kasl_audit.audit_log (actor_type, actor_id, occurred_at);
CREATE INDEX audit_log_action_ix ON kasl_audit.audit_log (action, occurred_at);
CREATE INDEX audit_log_target_ix ON kasl_audit.audit_log (target_type, target_id);
CREATE INDEX audit_log_ip_ix ON kasl_audit.audit_log (ip, occurred_at) WHERE ip IS NOT NULL;
-- "이 정보주체가 나온 기록"을 참조 하나로 찾는다: string_to_array(subject_ref, ',') @> ARRAY[참조] (AuditLog.find)
-- 부분 인덱스라 조회에 subject_ref IS NOT NULL을 함께 적어야 쓰인다(배열 조건만으로는 PostgreSQL이 이 조건을 끌어내지 못한다).
-- subject_ref 전체에는 B-tree 인덱스를 만들지 않는다: 여럿을 이은 값이 길어 한 항목의 한도(2704바이트)를 넘으면 기록 자체가 실패한다.
CREATE INDEX audit_log_subject_refs_ix ON kasl_audit.audit_log
    USING gin (string_to_array(subject_ref, ','))
    WHERE subject_ref IS NOT NULL;
-- 봉인마다 마지막 검증 결과를 바로 찾는다. 봉인 화면의 "검증 결과" 열, 감사 로그 위 봉인 상자,
-- 대시보드 점검 알림이 읽는다. 검증 기록(audit.seal.verify)은 두 가지다: 행마다의 [검증]은 대상 번호가 봉인 순번이고, 매일 검증과
-- [전체 봉인 검증]은 실행마다 대상 번호가 빈 기록 한 행(상세에 검증한 범위와 기록이 변경된 봉인)을 남긴다.
-- 행마다의 기록은 (그 순번, id 역순)으로, 실행 기록은 (빈 순번, id 역순)으로 최근 것부터 읽어 그 봉인을 범위에 담은 첫 기록에서 멈춘다.
CREATE INDEX audit_log_seal_verify_ix ON kasl_audit.audit_log (target_id, id)
    WHERE action = 'audit.seal.verify' AND target_type = 'audit-seal';

GRANT SELECT ON kasl_audit.audit_log TO ${app_role};
GRANT INSERT (
    actor_type,
    actor_id,
    actor_name,
    channel,
    action,
    target_type,
    target_id,
    target_label,
    subject_ref,
    detail,
    ip,
    user_agent
) ON kasl_audit.audit_log TO ${app_role};

-- 감사 로그 봉인. 봉인과 파기는 migrator 소유의 SECURITY DEFINER 함수만 쓴다. app은 읽기만 한다.
CREATE TABLE kasl_audit.audit_seal (
    seq bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    from_id bigint NOT NULL,
    to_id bigint NOT NULL,
    row_count bigint NOT NULL,
    hash bytea NOT NULL,
    format_version int NOT NULL,
    sealed_at timestamptz NOT NULL DEFAULT now(),
    purged_at timestamptz,
    CONSTRAINT audit_seal_range_ck CHECK (from_id <= to_id),
    CONSTRAINT audit_seal_row_count_ck CHECK (row_count >= 0)
);

CREATE UNIQUE INDEX audit_seal_to_id_ux ON kasl_audit.audit_seal (to_id);

GRANT SELECT ON kasl_audit.audit_seal TO ${app_role};

-- 감사 로그 봉인, 검증, 파기 함수 ---------------------
-- migrator 소유의 SECURITY DEFINER다. app은 실행만 할 수 있고 본문을 바꿀 수 없다.
-- search_path를 고정하고(pg_temp는 맨 끝) 모든 객체를 스키마까지 적는다.

-- 봉인 값 계산. 형식 버전 1:
--   행 한 줄 = jsonb_build_array(id, occurred_at(UTC, 마이크로초, 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
--              actor_type, actor_id, actor_name, channel, action, target_type, target_id, target_label,
--              subject_ref, detail, ip(주소/마스크 길이), user_agent)::text 의 UTF-8 바이트
--   봉인 값  = id 순서로 h := sha256(h || sha256(행 한 줄)), 처음 h는 빈 바이트열
-- 형식을 바꿀 때는 이 함수를 고치지 않고 새 버전 분기를 더한다(앞 버전으로 봉인한 것도 계속 검증해야 한다).
-- app에는 실행 권한을 주지 않는다. 봉인과 검증 함수 안에서만 부른다.
CREATE FUNCTION kasl_audit.seal_hash(p_from_id bigint, p_to_id bigint, p_format_version integer)
    RETURNS TABLE (cnt bigint, digest bytea)
    LANGUAGE plpgsql
    SET search_path = pg_catalog, kasl_audit, pg_temp
AS $$
DECLARE
    v_line text;
    v_hash bytea := ''::bytea;
    v_count bigint := 0;
BEGIN
    IF p_format_version <> 1 THEN
        RAISE EXCEPTION '모르는 봉인 형식 버전: %', p_format_version USING ERRCODE = '22023';
    END IF;
    FOR v_line IN
        SELECT pg_catalog.jsonb_build_array(
                   l.id,
                   pg_catalog.to_char(l.occurred_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
                   l.actor_type,
                   l.actor_id,
                   l.actor_name,
                   l.channel,
                   l.action,
                   l.target_type,
                   l.target_id,
                   l.target_label,
                   l.subject_ref,
                   l.detail,
                   pg_catalog.host(l.ip) || '/' || pg_catalog.masklen(l.ip),
                   l.user_agent)::text
          FROM kasl_audit.audit_log l
         WHERE l.id BETWEEN p_from_id AND p_to_id
         ORDER BY l.id
    LOOP
        v_hash := pg_catalog.sha256(v_hash || pg_catalog.sha256(pg_catalog.convert_to(v_line, 'UTF8')));
        v_count := v_count + 1;
    END LOOP;
    cnt := v_count;
    digest := v_hash;
    RETURN NEXT;
END
$$;

-- 봉인: 직전 봉인 다음 id부터 지금의 최대 id까지를 한 단위로 묶어 봉인 값을 audit_seal에 넣고 새 순번을 돌려준다.
-- 봉인할 행이 없으면 NULL. 범위는 빈틈없이 잇는다(from_id = 직전 to_id + 1).
-- 상한은 audit_log를 EXCLUSIVE로 잠가 기록 중이던 트랜잭션이 모두 끝난 뒤의 최대 id다. 읽기는 막지 않는다.
-- 잠금은 부른 쪽 트랜잭션이 끝날 때 풀리므로 앱은 이 함수만 부르는 짧은 트랜잭션으로 실행한다.
-- 잠금 대기는 p_lock_timeout_ms(100~60000으로 자른다)까지다. 넘으면 55P03으로 실패하고 앱이 다시 시도한다.
CREATE FUNCTION kasl_audit.seal(p_lock_timeout_ms integer DEFAULT 5000)
    RETURNS bigint
    LANGUAGE plpgsql
    SECURITY DEFINER
    SET search_path = pg_catalog, kasl_audit, pg_temp
    SET lock_timeout = '5s'
AS $$
DECLARE
    v_timeout integer := GREATEST(100, LEAST(60000, COALESCE(p_lock_timeout_ms, 5000)));
    v_from bigint;
    v_to bigint;
    v_count bigint;
    v_hash bytea;
    v_seq bigint;
BEGIN
    PERFORM pg_catalog.set_config('lock_timeout', v_timeout::text, true);
    -- 봉인끼리 겹치지 않게 봉인 테이블을 먼저 잠근다.
    LOCK TABLE kasl_audit.audit_seal IN EXCLUSIVE MODE;
    LOCK TABLE kasl_audit.audit_log IN EXCLUSIVE MODE;

    SELECT COALESCE(pg_catalog.max(s.to_id), 0) + 1 INTO v_from FROM kasl_audit.audit_seal s;
    SELECT pg_catalog.max(l.id) INTO v_to FROM kasl_audit.audit_log l;
    IF v_to IS NULL OR v_to < v_from THEN
        RETURN NULL;
    END IF;

    SELECT h.cnt, h.digest INTO v_count, v_hash FROM kasl_audit.seal_hash(v_from, v_to, 1) h;
    IF v_count = 0 THEN
        RETURN NULL;
    END IF;

    INSERT INTO kasl_audit.audit_seal (from_id, to_id, row_count, hash, format_version)
    VALUES (v_from, v_to, v_count, v_hash, 1)
    RETURNING seq INTO v_seq;
    RETURN v_seq;
END
$$;

-- 검증: 봉인 하나의 값을 다시 계산해 비교한다.
--   'OK' 행 수와 봉인 값이 같다 / 'MISMATCH' 다르다 / 'PURGED' 파기한 봉인 / 'NOT_FOUND' 그런 순번이 없다
-- 파기와 동시에 돌 때 거짓 경보가 나지 않게 봉인 행을 FOR SHARE로 잡는다(파기는 FOR UPDATE).
CREATE FUNCTION kasl_audit.verify_seal(p_seq bigint)
    RETURNS text
    LANGUAGE plpgsql
    SECURITY DEFINER
    SET search_path = pg_catalog, kasl_audit, pg_temp
AS $$
DECLARE
    v_seal kasl_audit.audit_seal%ROWTYPE;
    v_count bigint;
    v_hash bytea;
BEGIN
    SELECT s.* INTO v_seal FROM kasl_audit.audit_seal s WHERE s.seq = p_seq FOR SHARE;
    IF NOT FOUND THEN
        RETURN 'NOT_FOUND';
    END IF;
    IF v_seal.purged_at IS NOT NULL THEN
        RETURN 'PURGED';
    END IF;
    SELECT h.cnt, h.digest INTO v_count, v_hash
      FROM kasl_audit.seal_hash(v_seal.from_id, v_seal.to_id, v_seal.format_version) h;
    IF v_count = v_seal.row_count AND v_hash = v_seal.hash THEN
        RETURN 'OK';
    END IF;
    RETURN 'MISMATCH';
END
$$;

-- 파기: 봉인 단위로만 지운다. 단위의 모든 행과 봉인 시각이 보관 기간을 넘긴 봉인만 행을 지우고 파기 시각을 남긴다.
-- 보관 기간의 하한(3년, ComplianceDefaults.AUDIT_LOG_RETENTION과 같다)은 여기서 강제하고 기준 시각은 DB의 now()다.
CREATE FUNCTION kasl_audit.purge(p_retention interval)
    RETURNS TABLE (seal_seq bigint, deleted_rows bigint)
    LANGUAGE plpgsql
    SECURITY DEFINER
    SET search_path = pg_catalog, kasl_audit, pg_temp
AS $$
DECLARE
    c_min_retention CONSTANT interval := interval '3 years';
    v_now timestamptz := pg_catalog.now();
    v_cutoff timestamptz;
    v_seal record;
    v_deleted bigint;
BEGIN
    IF p_retention IS NULL OR (v_now - p_retention) > (v_now - c_min_retention) THEN
        RAISE EXCEPTION '감사 로그 보관 기간은 %보다 짧을 수 없다: %', c_min_retention, p_retention
            USING ERRCODE = '22023';
    END IF;
    v_cutoff := v_now - p_retention;

    FOR v_seal IN
        SELECT s.seq, s.from_id, s.to_id
          FROM kasl_audit.audit_seal s
         WHERE s.purged_at IS NULL
           AND s.sealed_at < v_cutoff
           AND NOT EXISTS (SELECT FROM kasl_audit.audit_log l
                            WHERE l.id BETWEEN s.from_id AND s.to_id
                              AND l.occurred_at >= v_cutoff)
         ORDER BY s.seq
           FOR UPDATE OF s
    LOOP
        DELETE FROM kasl_audit.audit_log l WHERE l.id BETWEEN v_seal.from_id AND v_seal.to_id;
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        UPDATE kasl_audit.audit_seal s SET purged_at = v_now WHERE s.seq = v_seal.seq;
        seal_seq := v_seal.seq;
        deleted_rows := v_deleted;
        RETURN NEXT;
    END LOOP;
END
$$;

GRANT EXECUTE ON FUNCTION kasl_audit.seal(integer) TO ${app_role};
GRANT EXECUTE ON FUNCTION kasl_audit.verify_seal(bigint) TO ${app_role};
GRANT EXECUTE ON FUNCTION kasl_audit.purge(interval) TO ${app_role};

-- 설정 저장소 -------------------------------------------------
-- 관리자가 화면에서 바꾸는 값. 키는 코드에 정의하고 정의되지 않은 키는 앱이 저장하지 않는다.
-- 기본 키는 (key, locale)이고 언어와 무관한 값은 locale이 빈 문자열이다. version은 고칠 때마다 1씩 오른다(동시 수정 확인).
CREATE TABLE kasl.setting (
    key text NOT NULL,
    locale text NOT NULL DEFAULT '',
    value jsonb NOT NULL,
    updated_by bigint,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT setting_pk PRIMARY KEY (key, locale)
);

-- 횟수 제한 ---------------------------------------------------------------
-- 종류(kind)와 방문자 키(client_key)마다 행 하나다. 창이 끝나면(expires_at) 다음 요청이 같은 행을 새 창으로 다시 쓴다.
-- client_key: IPv4는 주소, IPv6는 /64 대역. 계정별 제한은 계정 id 등 그 종류가 정한 값.
CREATE TABLE kasl.rate_limit (
    kind text NOT NULL,
    client_key text NOT NULL,
    window_start timestamptz NOT NULL,
    count integer NOT NULL,
    expires_at timestamptz NOT NULL,
    CONSTRAINT rate_limit_pk PRIMARY KEY (kind, client_key),
    CONSTRAINT rate_limit_count_ck CHECK (count >= 0)
);

-- 관리자 계정, 역할, 권한, 패스키, 토큰, 복구 코드 ------------------

-- 역할: 권한 묶음. system = true인 행은 고정 역할 "최고관리자" 하나뿐이다.
CREATE TABLE kasl.admin_role (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL,
    description text,
    system boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    CONSTRAINT admin_role_name_ux UNIQUE (name)
);

CREATE UNIQUE INDEX admin_role_system_ux ON kasl.admin_role (system) WHERE system;

-- 역할의 권한: 메뉴 × 동작. 메뉴 목록은 코드의 메뉴 등록에서 온다. 코드에서 사라진 메뉴의 행은 판정에서 무시한다.
CREATE TABLE kasl.admin_role_permission (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    admin_role_id bigint NOT NULL,
    menu_key text NOT NULL,
    action text NOT NULL,
    CONSTRAINT admin_role_permission_role_fk FOREIGN KEY (admin_role_id)
        REFERENCES kasl.admin_role (id) ON DELETE CASCADE,
    CONSTRAINT admin_role_permission_ux UNIQUE (admin_role_id, menu_key, action),
    CONSTRAINT admin_role_permission_action_ck CHECK (action IN ('VIEW', 'CREATE', 'UPDATE', 'DELETE', 'EXPORT'))
);

-- "최고관리자만 씀"으로 표시한 메뉴. 기본 권한으로 app이 쓰므로 GRANT 없음.
-- 역할에 배정되지 않은 메뉴 가운데 최고관리자 혼자 쓰기로 한 것을 적어, 대시보드의 "역할에 배정되지 않은 메뉴" 알림에서 뺀다.
-- 행이 없는 메뉴(나중에 새로 생긴 메뉴 포함)는 그대로 알림에 나온다. 표시와 해제는 사유와 함께 감사 로그(auth.menu.super-admin-only)에 남는다.
-- 코드에서 없어진 메뉴의 행은 판정에서 무시한다(admin_role_permission과 같다).
CREATE TABLE kasl.admin_menu_super_admin_only (
    menu_key text PRIMARY KEY,
    marked_at timestamptz NOT NULL,
    CONSTRAINT admin_menu_super_admin_only_key_ck CHECK (char_length(menu_key) BETWEEN 1 AND 100)
);

-- 관리자 계정. username은 바뀔 수 있어 다른 테이블은 id로만 가리킨다.
-- webauthn_user_handle: 패스키에 담기는 무작위 값.
-- failed_login_count, locked_until, last_login_at: 로그인 처리가 별도 트랜잭션으로 직접 고친다.
-- pending_email: 이메일 변경에서 확인을 기다리는 새 주소. 확인 링크를 누르면 email로 옮긴다.
-- link_mail_status: 초대·재설정 링크 메일의 발송 결과. 발송 스레드가 SQL로 직접 고친다(version을 올리지 않는다).
CREATE TABLE kasl.admin_user (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    webauthn_user_handle bytea NOT NULL,
    username text NOT NULL,
    display_name text NOT NULL,
    email text,
    email_verified_at timestamptz,
    admin_role_id bigint NOT NULL,
    status text NOT NULL,
    failed_login_count integer NOT NULL DEFAULT 0,
    locked_until timestamptz,
    expires_on date,
    last_login_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    pending_email text,
    link_mail_status text,
    CONSTRAINT admin_user_username_ux UNIQUE (username),
    CONSTRAINT admin_user_handle_ux UNIQUE (webauthn_user_handle),
    CONSTRAINT admin_user_role_fk FOREIGN KEY (admin_role_id) REFERENCES kasl.admin_role (id),
    CONSTRAINT admin_user_username_ck CHECK (username = lower(username)),
    CONSTRAINT admin_user_status_ck CHECK (status IN ('PENDING', 'ACTIVE', 'DISABLED')),
    CONSTRAINT admin_user_failed_login_count_ck CHECK (failed_login_count >= 0),
    CONSTRAINT admin_user_link_mail_status_ck CHECK (link_mail_status IN ('SENDING', 'SENT', 'FAILED'))
);

CREATE INDEX admin_user_role_ix ON kasl.admin_user (admin_role_id);

-- 인증 수단. 지금은 패스키뿐이다. public_key는 COSE 공개 키(CBOR)이고,
-- aaguid와 표시 값(uv_initialized, backup_eligible, backup_state)은 WebAuthn4J 검증에 쓴다.
CREATE TABLE kasl.admin_credential (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    admin_user_id bigint NOT NULL,
    type text NOT NULL DEFAULT 'PASSKEY',
    credential_id bytea NOT NULL,
    public_key bytea NOT NULL,
    aaguid bytea NOT NULL,
    sign_count bigint NOT NULL,
    uv_initialized boolean NOT NULL,
    backup_eligible boolean NOT NULL,
    backup_state boolean NOT NULL,
    name text NOT NULL,
    suspended_at timestamptz,
    last_used_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    CONSTRAINT admin_credential_user_fk FOREIGN KEY (admin_user_id)
        REFERENCES kasl.admin_user (id) ON DELETE CASCADE,
    CONSTRAINT admin_credential_credential_id_ux UNIQUE (credential_id),
    CONSTRAINT admin_credential_type_ck CHECK (type IN ('PASSKEY')),
    CONSTRAINT admin_credential_sign_count_ck CHECK (sign_count >= 0)
);

CREATE INDEX admin_credential_user_ix ON kasl.admin_credential (admin_user_id);

-- 복구 코드. code_sealed: 코드의 SHA-256을 서버의 마스터 키에서 파생한 키로 암호화한 값(키를 변경하면 새 키로 다시 암호화한다).
-- 발급과 사용은 복구 기능이 맡는다.
CREATE TABLE kasl.admin_recovery_code (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    admin_user_id bigint NOT NULL,
    code_sealed text NOT NULL,
    batch_id uuid NOT NULL,
    used_at timestamptz,
    created_at timestamptz NOT NULL,
    CONSTRAINT admin_recovery_code_user_fk FOREIGN KEY (admin_user_id)
        REFERENCES kasl.admin_user (id) ON DELETE CASCADE
);

CREATE INDEX admin_recovery_code_user_ix ON kasl.admin_recovery_code (admin_user_id);

-- 링크의 토큰. 원문은 저장하지 않고 SHA-256 해시만 둔다.
-- recovery_code_id: 복구 확인 링크가 어느 복구 코드로 시작됐는지. 링크를 연 때 그 코드를 사용 처리한다.
CREATE TABLE kasl.admin_token (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    admin_user_id bigint NOT NULL,
    kind text NOT NULL,
    token_hash bytea NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at timestamptz,
    revoked_at timestamptz,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    recovery_code_id bigint,
    CONSTRAINT admin_token_user_fk FOREIGN KEY (admin_user_id)
        REFERENCES kasl.admin_user (id) ON DELETE CASCADE,
    CONSTRAINT admin_token_hash_ux UNIQUE (token_hash),
    CONSTRAINT admin_token_kind_ck
        CHECK (kind IN ('INVITE', 'RESET', 'ADD_DEVICE', 'EMAIL_VERIFY', 'RECOVERY_CONFIRM')),
    CONSTRAINT admin_token_recovery_code_fk FOREIGN KEY (recovery_code_id)
        REFERENCES kasl.admin_recovery_code (id) ON DELETE SET NULL
);

CREATE INDEX admin_token_user_ix ON kasl.admin_token (admin_user_id);
CREATE INDEX admin_token_recovery_code_ix ON kasl.admin_token (recovery_code_id) WHERE recovery_code_id IS NOT NULL;

-- 계정이 로그인한 적 있는 IP. "처음 보는 IP에서 로그인" 알림의 판단 자료다.
-- ip_key: IPv4는 주소, IPv6는 /64 대역. 오래 쓰지 않은 행은 예약 작업이 지운다.
CREATE TABLE kasl.admin_login_ip (
    admin_user_id bigint NOT NULL,
    ip_key text NOT NULL,
    first_seen_at timestamptz NOT NULL,
    last_seen_at timestamptz NOT NULL,
    CONSTRAINT admin_login_ip_pk PRIMARY KEY (admin_user_id, ip_key),
    CONSTRAINT admin_login_ip_user_fk FOREIGN KEY (admin_user_id)
        REFERENCES kasl.admin_user (id) ON DELETE CASCADE
);

-- 메일 --------------------------------------------------------

-- 한 번에 여러 사람에게 보낸 메일의 결과. 발송 대기의 행은 30일 뒤 지우므로, 몇 통이 전송됐고 몇 통이 끝내 실패했는지를 여기에 남긴다.
-- 받는 사람을 가리키는 값은 두지 않는다. 아직 결과가 없는 수(발송 대기)는 total - sent - failed다. 묶음을 만든 기능의 기록(유출 통지, 이용·제공 내역 통지)과 함께 지운다.
-- opened_at: 묶음을 연 때. 5일이 지나면 남은 메일을 실패로 끝낸다. 하루 한도가 받는 사람 수보다 작은 메일 서비스에서도 며칠에 나눠 보내게 한 사람의 메일(24시간)보다 길다.
-- service_failures, paused_until: 메일 서비스가 받지 않아(발송 한도 초과 등) 이어서 쉰 횟수와 다시 보낼 때. 한 통이라도 보내면 지운다.
CREATE TABLE kasl.mail_batch (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    total integer NOT NULL,
    sent integer NOT NULL DEFAULT 0,
    failed integer NOT NULL DEFAULT 0,
    opened_at timestamptz NOT NULL,
    service_failures integer NOT NULL DEFAULT 0,
    paused_until timestamptz,
    CONSTRAINT mail_batch_counts_ck CHECK (sent >= 0 AND failed >= 0 AND sent + failed <= total),
    CONSTRAINT mail_batch_service_failures_ck CHECK (service_failures >= 0)
);

-- 발송 대기. 알림 메일만 본문을 담고, 보낸 뒤(또는 끝내 못 보낸 뒤) 본문을 지운다.
-- 링크가 든 메일(초대, 이메일 확인, 복구 확인)은 본문 없이 종류·받는 사람·결과만 남긴다(토큰이 DB와 백업에 평문으로 남지 않게).
-- 받는 사람 주소(recipient)는 다시 보내야 하는 동안(PENDING, 최대 24시간, 묶음의 메일은 최대 5일)만 둔다. 보냈거나 끝내 못 보낸 행(SENT·FAILED)과
-- 링크 메일의 결과 행은 주소를 비우고 키 있는 해시(recipient_key, 서버 키에서 파생한 키의 HMAC-SHA256, 16진수 64자)만 남긴다.
-- 행은 30일 남고 백업에도 들어가므로, 연락처를 파기한 뒤(신고 연락처는 처리 완료 + 5일)나 회원을 파기한 뒤에도 평문 주소가 남지 않게 한다.
-- "그 사람에게 갔는가"는 같은 키로 만든 해시를 비교해 판단한다.
-- attachment_vault_ids: 알림 메일에 붙일 파일의 암호화 보관 번호(kasl.file_vault). 파일 내용은 발송 대기에
--   두지 않고 보낼 때 풀며, 보냈거나 실패로 끝나면 본문과 함께 지운다.
-- batch_id: 한 번에 여러 사람에게 보낸 메일의 묶음(kasl.mail_batch). 묶음이 아니면 비어 있다.
CREATE TABLE kasl.mail_outbox (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    kind text NOT NULL,
    recipient text,
    locale text NOT NULL,
    subject text,
    body text,
    body_html text,
    status text NOT NULL,
    attempts integer NOT NULL DEFAULT 0,
    next_attempt_at timestamptz,
    last_error text,
    created_at timestamptz NOT NULL,
    sent_at timestamptz,
    recipient_key text,
    attachment_vault_ids bigint[],
    batch_id bigint REFERENCES kasl.mail_batch (id) ON DELETE SET NULL,
    CONSTRAINT mail_outbox_status_ck CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    CONSTRAINT mail_outbox_attempts_ck CHECK (attempts >= 0)
);

-- 한 사람에게 가는 메일(batch_id IS NULL)과 묶음의 메일을 따로, 보낼 때가 된 순서로 꺼낸다
CREATE INDEX mail_outbox_pending_ix ON kasl.mail_outbox (batch_id, next_attempt_at, id) WHERE status = 'PENDING';
CREATE INDEX mail_outbox_created_ix ON kasl.mail_outbox (created_at);
CREATE INDEX mail_outbox_batch_ix ON kasl.mail_outbox (batch_id) WHERE batch_id IS NOT NULL;

-- 메일 장애 상태. 행은 하나뿐이고 앱 여러 개가 같은 값을 본다.
-- 연속 실패가 기준(kasl.mail.outage-threshold)에 닿으면 장애로 보고, 한 번 성공하면 0으로 돌린다.
CREATE TABLE kasl.mail_health (
    id smallint PRIMARY KEY,
    consecutive_failures integer NOT NULL DEFAULT 0,
    last_success_at timestamptz,
    last_failure_at timestamptz,
    CONSTRAINT mail_health_single_row_ck CHECK (id = 1),
    CONSTRAINT mail_health_failures_ck CHECK (consecutive_failures >= 0)
);

INSERT INTO kasl.mail_health (id) VALUES (1);

-- 파일과 미디어 -------------------------------------
-- 사이트 테이블은 파일을 직접 참조하지 않고 file_link로만 연결한다. 파일이 아직 쓰이는지 판단할 근거가 이 한 곳뿐이다.

-- 파일 한 개 (이미지는 슬롯 제한 안의 보관본).
-- public_id: 밖으로 내보내는 파일 id. 저장 경로의 uuid와 같은 값이라 추측할 수 없다. id(bigint)는 DB 안에서만 쓴다.
-- storage_key: 저장 경로(yyyy/mm/{uuid}/이름). 도메인 없이 저장하고 내보낼 때 media 도메인을 붙인다.
-- visibility: 연결(file_link.owner_visibility)에서 계산한 값. 제공할 때는 이 값과 quarantined_at만 본다.
-- quarantined_at: 악성프로그램 탐지로 격리한 시각. 값이 있으면 연결과 관계없이 비공개다.
-- uploaded_by: 올린 관리자의 id. 다른 계정 종류(회원)가 들어올 수 있어 외래 키를 두지 않는다.
-- slot: 이미지가 올라온 슬롯. 사본 다시 만들기(regenerate-images --slot=…)가 대상을 고른다. 문서는 NULL이다.
-- quarantine_reason: 격리의 까닭. 비어 있으면 악성코드 탐지다. ILLEGAL_COPY는 불법촬영물등으로 확인한 신고의 글을
--         삭제할 때 함께 격리한 같은 이미지(sha256)다: 평문 보관본과 사본을 지운다. 격리는 까닭과 관계없이 풀지 않는다.
CREATE TABLE kasl.file (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    public_id text NOT NULL,
    kind text NOT NULL,
    storage_key text NOT NULL,
    original_name text NOT NULL,
    content_type text NOT NULL,
    size_bytes bigint NOT NULL,
    sha256 text NOT NULL,
    width integer,
    height integer,
    default_alt text,
    visibility text NOT NULL DEFAULT 'PRIVATE',
    quarantined_at timestamptz,
    quarantine_signature text,
    uploaded_by bigint,
    created_at timestamptz NOT NULL,
    slot text,
    quarantine_reason text,
    CONSTRAINT file_public_id_ux UNIQUE (public_id),
    CONSTRAINT file_storage_key_ux UNIQUE (storage_key),
    CONSTRAINT file_public_id_ck CHECK (public_id ~ '^[A-Za-z0-9_-]{1,64}$'),
    CONSTRAINT file_kind_ck CHECK (kind IN ('IMAGE', 'DOCUMENT')),
    CONSTRAINT file_visibility_ck CHECK (visibility IN ('PUBLIC', 'PRIVATE')),
    CONSTRAINT file_quarantine_private_ck CHECK (quarantined_at IS NULL OR visibility = 'PRIVATE'),
    CONSTRAINT file_size_ck CHECK (size_bytes >= 0),
    CONSTRAINT file_slot_ck CHECK (slot IS NULL OR slot ~ '^[a-z][a-z0-9-]{0,39}$'),
    CONSTRAINT file_quarantine_reason_ck CHECK (quarantine_reason = 'ILLEGAL_COPY')
);

CREATE INDEX file_created_ix ON kasl.file (created_at);
CREATE INDEX file_quarantined_ix ON kasl.file (quarantined_at) WHERE quarantined_at IS NOT NULL;
CREATE INDEX file_slot_ix ON kasl.file (slot, id) WHERE slot IS NOT NULL;
-- 같은 이미지(sha256)를 찾는 조회: 불법촬영물등 삭제의 함께 격리, 신고 처리 화면의 "같은 이미지가 다른 글 N곳"
CREATE INDEX file_sha256_ix ON kasl.file (sha256);

-- 크기별 사본. name은 폭(480, 960 …)이나 og(기준점 포함). 이미지 처리 단계가 채운다.
CREATE TABLE kasl.file_variant (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    file_id bigint NOT NULL,
    name text NOT NULL,
    storage_key text NOT NULL,
    width integer NOT NULL,
    height integer NOT NULL,
    size_bytes bigint NOT NULL,
    CONSTRAINT file_variant_file_fk FOREIGN KEY (file_id) REFERENCES kasl.file (id) ON DELETE CASCADE,
    CONSTRAINT file_variant_name_ux UNIQUE (file_id, name),
    CONSTRAINT file_variant_storage_key_ux UNIQUE (storage_key)
);

-- 파일 소유자(글 한 건)의 공개 범위. files.setOwnerVisibility가 쓴다.
-- 연결이 하나도 없는 글에도 값이 남아 있어야, 이미 공개된 글에 나중에 붙인 파일이 바로 공개된다.
CREATE TABLE kasl.file_owner (
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    visibility text NOT NULL,
    CONSTRAINT file_owner_pk PRIMARY KEY (owner_type, owner_id),
    CONSTRAINT file_owner_visibility_ck CHECK (visibility IN ('PRIVATE', 'MEMBER', 'PUBLIC'))
);

-- 이 파일을 누가 쓰는지 + 잘라 보여 줄 기준점 + 그 글에서의 설명 + 소유 글의 공개 범위.
-- 같은 글의 같은 자리(role)에 같은 파일은 한 번만 연결한다(본문에 두 번 넣어도 설명은 하나를 함께 쓴다).
-- alt_state: 이미지 연결의 설명 상태. NULL은 아직 정하지 않았다는 뜻이고(문서 연결은 늘 NULL) 이미지라면 공개를 막는다.
CREATE TABLE kasl.file_link (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    file_id bigint NOT NULL,
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    role text NOT NULL,
    sort_order integer NOT NULL DEFAULT 0,
    focal_x numeric(4, 3),
    focal_y numeric(4, 3),
    alt_text text,
    alt_state text,
    long_description text,
    owner_visibility text NOT NULL DEFAULT 'PRIVATE',
    created_at timestamptz NOT NULL,
    CONSTRAINT file_link_file_fk FOREIGN KEY (file_id) REFERENCES kasl.file (id),
    CONSTRAINT file_link_ux UNIQUE (owner_type, owner_id, role, file_id),
    CONSTRAINT file_link_alt_state_ck CHECK (alt_state IN ('DESCRIBED', 'DECORATIVE', 'REQUESTED')),
    CONSTRAINT file_link_owner_visibility_ck CHECK (owner_visibility IN ('PRIVATE', 'MEMBER', 'PUBLIC')),
    CONSTRAINT file_link_focal_ck CHECK ((focal_x IS NULL AND focal_y IS NULL)
        OR (focal_x BETWEEN 0 AND 1 AND focal_y BETWEEN 0 AND 1))
);

CREATE INDEX file_link_file_ix ON kasl.file_link (file_id);
CREATE INDEX file_link_requested_ix ON kasl.file_link (owner_type, owner_id) WHERE alt_state = 'REQUESTED';

-- 디스크 삭제와 캐시 퍼지의 대기열 (파일 생애주기의 "삭제 대기").
-- 파일 행을 지우거나 비공개로 바꾸는 트랜잭션이 함께 넣고, 커밋 직후 한 번 실행한다. 실패하면 예약 작업이 1분마다 다시 한다.
-- delete_object: 저장소에서 지울지. purge_cache: 캐시에서 지울지(공개된 적 있는 주소만).
CREATE TABLE kasl.file_purge_job (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    storage_key text NOT NULL,
    delete_object boolean NOT NULL,
    purge_cache boolean NOT NULL,
    attempts integer NOT NULL DEFAULT 0,
    last_error text,
    next_attempt_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT file_purge_job_attempts_ck CHECK (attempts >= 0)
);

CREATE INDEX file_purge_job_next_ix ON kasl.file_purge_job (next_attempt_at);

-- og 사본(1200×630) 만들기의 대기열.
-- 대표 이미지 연결이 생기거나 기준점이 바뀌는 트랜잭션이 함께 넣고, 커밋 뒤에 만든다. 실패하면 예약 작업이 1분마다 다시 한다.
-- variant_name: 만들 사본의 이름(og-<가로 천분율>-<세로 천분율>). 파일과 기준점의 조합마다 하나다.
CREATE TABLE kasl.file_og_job (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    file_id bigint NOT NULL,
    variant_name text NOT NULL,
    focal_x numeric(4, 3) NOT NULL,
    focal_y numeric(4, 3) NOT NULL,
    status text NOT NULL DEFAULT 'PENDING',
    attempts integer NOT NULL DEFAULT 0,
    last_error text,
    next_attempt_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT file_og_job_file_fk FOREIGN KEY (file_id) REFERENCES kasl.file (id) ON DELETE CASCADE,
    CONSTRAINT file_og_job_ux UNIQUE (file_id, variant_name),
    CONSTRAINT file_og_job_status_ck CHECK (status IN ('PENDING', 'FAILED')),
    CONSTRAINT file_og_job_attempts_ck CHECK (attempts >= 0),
    CONSTRAINT file_og_job_focal_ck CHECK (focal_x BETWEEN 0 AND 1 AND focal_y BETWEEN 0 AND 1)
);

CREATE INDEX file_og_job_pending_ix ON kasl.file_og_job (next_attempt_at) WHERE status = 'PENDING';

-- 직전 실행의 이미지 슬롯 설정. 앱이 시작할 때 지금 설정과 비교해, 보관 크기나 사본 목록이 달라진 슬롯을 알린다.
-- definition: 저장 결과에 영향을 주는 값(보관 크기, 형식, 사본 폭)을 한 줄로 적은 것.
-- changed_at: 달라진 것을 알아챈 시각. 사본 다시 만들기가 끝나면 NULL로 돌린다.
CREATE TABLE kasl.image_slot_state (
    name text PRIMARY KEY,
    definition text NOT NULL,
    previous_definition text,
    changed_at timestamptz
);

-- 업로드 차단(검사기 탐지, 서버 백신이 막음)의 운영 알림을 묶어 보내려고 잠시 쌓아 두는 곳.
-- 차단 감사 기록(file.upload.blocked)과 같은 트랜잭션에서 한 행을 넣고, 5분마다 도는 예약 작업이 지우면서 읽어 메일 한 통으로 보낸다.
-- 운영 알림을 받는 사람이 없는 사이트에는 넣지 않는다. 건마다의 기록은 감사 로그이고 이 행은 메일을 보낼 때까지만 있다.
-- 파일 이름·내용·해시·크기와 올린 사람은 두지 않는다(감사 로그에만 있다). 탐지 이름은 검사기 탐지에만, 원인은 서버 백신에만 있다.
CREATE TABLE kasl.file_upload_block_alert (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at timestamptz NOT NULL,
    detected_by text NOT NULL,
    cause text,
    signature text,
    temp_name text,
    CONSTRAINT file_upload_block_alert_detected_by_ck CHECK (
        (detected_by = 'scanner' AND cause IS NULL)
        OR (detected_by = 'host-antivirus' AND cause IN ('removed', 'unreadable', 'modified', 'received-unreadable')
            AND signature IS NULL))
);

-- 예약 공개가 막힌 글 ------------------------------------------
-- 예약 시각이 됐지만 설명이 끝나지 않은 이미지가 있어 공개하지 못한 글. 대시보드가 알린다. 글마다 한 행이다.
-- 처음 막혔을 때 넣고, 글의 공개 상태가 바뀌거나(공개됨, 예약 취소) 글이 지워지면 지운다.
CREATE TABLE kasl.scheduled_publish_failure (
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    failed_at timestamptz NOT NULL,
    image_count integer NOT NULL,
    CONSTRAINT scheduled_publish_failure_pk PRIMARY KEY (owner_type, owner_id)
);

-- 팝업존: 공지 팝업을 대신하는 공지 영역 ------------------------------------------
-- 정렬 목록형이다. 앞의 여섯 열은 BaseEntity, deleted_* 는 휴지통(Trashable)의 열이다. 이미지는 열로 두지 않는다(kasl.file_link).
-- 공개 상태 열은 없다: 게시 기간(starts_at 이상, ends_at 미만) 안에 있으면 방문자에게 보이고 끝나면 자동으로 내려간다.
CREATE TABLE kasl.popup_zone_item (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    deleted_at timestamptz,
    deleted_by bigint,
    title text NOT NULL,
    body_text text,
    link_url text,
    new_window boolean NOT NULL DEFAULT false,
    placement text NOT NULL,
    locale text NOT NULL,
    starts_at timestamptz NOT NULL,
    ends_at timestamptz,
    sort_order integer NOT NULL,
    CONSTRAINT popup_zone_item_placement_ck CHECK (placement IN ('TOP', 'LEFT', 'RIGHT', 'CONTENT')),
    CONSTRAINT popup_zone_item_period_ck CHECK (ends_at IS NULL OR ends_at > starts_at)
);

-- 공개 조회: 언어와 위치별로, 관리자가 정한 순서대로.
CREATE INDEX popup_zone_item_public_ix ON kasl.popup_zone_item (locale, placement, sort_order, id)
    WHERE deleted_at IS NULL;

-- 조회수 ----------------------------------------------------------------------
-- 글 테이블이 아니라 여기에 둔다: 글 행을 갱신하지 않으므로 관리자 수정의 동시 수정 충돌(409)이 잘못 뜨지 않는다.
-- owner_type, owner_id: 파일 연결과 같은 소유자 표기(예: notice, 12). 기능의 테이블은 site 스키마에 있어 FK를 두지 않는다.
-- IP나 방문자를 식별하는 값은 두지 않는다. 중복 판단은 앱의 메모리에서만 한다.
CREATE TABLE kasl.view_count (
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    count bigint NOT NULL,
    CONSTRAINT view_count_pk PRIMARY KEY (owner_type, owner_id),
    CONSTRAINT view_count_count_ck CHECK (count >= 0)
);

-- 공개 폼의 제출 기록 ----------------------------------------------------
-- field_values: 항목 이름 → 값. 폼 정의(코드)로 검증한 값만 들어간다.
-- consented_at, consent_text: 동의를 받는 폼에서 동의한 시각과 그때 보여 준 문구(수집·이용, 국외 이전).
-- policy_version: 그때 시행 중이던 처리방침의 버전 번호. 시행 중인 처리방침이 없었으면 NULL이다.
-- purge_at: 파기 예정 시각. 야간 작업이 이 시각이 지난 행을 지운다. 방문자의 IP는 저장하지 않는다.
-- 답변(1:1 문의). member_id: 로그인한 회원이 답변 받는 폼(replyable)으로 낸 제출이면 그 회원의 id. 회원 모듈이 없는 사이트도
--            있어 kasl.member를 외래 키로 가리키지 않는다. 회원을 파기하면 회원 모듈이 NULL로 비운다(MemberContentHandler).
-- reply_body: 관리자의 답변(글자만). 질문과 같은 행이라 보유 기간이 지나면 함께 파기된다.
-- replied_by, replied_at: 처음 답변한 관리자와 시각. reply_updated_by, reply_updated_at: 마지막으로 고친 관리자와 시각.
--            고친 이력(누가, 언제, 다시 알렸는지)은 감사 로그(form.submission.reply)에 남고 본문은 남기지 않는다.
-- list_title_hidden: 관리자가 접수 목록에서 이 접수의 제목(목록에 보이는 한 줄 글 항목)을 가렸는지. 목록에서만 가린다: 원문은 field_values에
--            그대로 있고 접수 상세에서 보인다. 가리기·풀기는 감사 로그에 남고 제목 내용은 남기지 않는다.
-- idempotency_key: 중복 제출 막기. 화면이 양식을 열 때마다 만든 무작위 값(UUID). 응답을 받지 못해 같은 제출을 다시 보내도 같은 값이 오므로
--            서버는 새 행을 만들지 않고 처음 받은 결과를 돌려준다. 값은 제출 행에만 있어 행이 파기되면 함께 없어진다(따로 보관 기간이 없다).
--            값을 보내지 않은 제출(사이트의 다른 클라이언트)은 NULL이고 서로 겹치지 않는다.
CREATE TABLE kasl.form_submission (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    form_key text NOT NULL,
    field_values jsonb NOT NULL,
    locale text NOT NULL,
    status text NOT NULL,
    consented_at timestamptz,
    consent_text text,
    policy_version text,
    handled_by bigint,
    handled_at timestamptz,
    purge_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    version bigint NOT NULL,
    member_id bigint,
    reply_body text,
    replied_by bigint,
    replied_at timestamptz,
    reply_updated_by bigint,
    reply_updated_at timestamptz,
    list_title_hidden boolean NOT NULL DEFAULT false,
    idempotency_key uuid,
    CONSTRAINT form_submission_status_ck CHECK (status IN ('RECEIVED', 'IN_PROGRESS', 'ANSWERED', 'CLOSED'))
);

-- 관리자 목록: 폼별로 최근 것부터, 상태로 거른다.
CREATE INDEX form_submission_list_ix ON kasl.form_submission (form_key, status, id DESC);
-- 야간 파기 작업.
CREATE INDEX form_submission_purge_ix ON kasl.form_submission (purge_at);
-- 회원의 "내 문의"(최근 것부터)와, 탈퇴할 때 그 회원의 제출을 찾는 조회.
CREATE INDEX form_submission_member_ix ON kasl.form_submission (member_id, id DESC) WHERE member_id IS NOT NULL;
-- 같은 제출을 다시 받아도 한 행만 둔다.
CREATE UNIQUE INDEX form_submission_idempotency_ux ON kasl.form_submission (form_key, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

-- 비회원이 답변을 보는 링크의 토큰. 원문은 메일에만 있고 여기에는 SHA-256만 둔다.
-- 기한 안에는 여러 번 열 수 있다. 제출을 파기하면 함께 지워지고, 기한이 지난 행은 야간 작업이 지운다.
-- 같은 제출에 새 링크를 보내면 앞의 링크는 지운다(살아 있는 링크는 하나).
CREATE TABLE kasl.form_reply_token (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    submission_id bigint NOT NULL REFERENCES kasl.form_submission (id) ON DELETE CASCADE,
    token_hash bytea NOT NULL,
    expires_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT form_reply_token_hash_ux UNIQUE (token_hash)
);

CREATE INDEX form_reply_token_submission_ix ON kasl.form_reply_token (submission_id);
CREATE INDEX form_reply_token_expires_ix ON kasl.form_reply_token (expires_at);

-- IP 접근 제어의 규칙 ------------------------------------------------
-- kind: ALLOW_ONLY(전용 허용: 하나라도 있으면 관리자 영역은 그 안의 IP만), ALLOW_EXCEPTION("국내만" 규칙의 예외, 만료일 필수),
--       BLOCK(차단). 판정 순서는 차단 → 전용 허용 → 국내만이다.
-- cidr: 주소 하나(203.0.113.7)나 대역(203.0.113.0/24, 2001:db8::/32)의 표준 표기. 앱이 표기를 하나로 맞춰 넣는다.
-- scope: 차단의 적용 범위. ADMIN(관리자 영역만) / SITE(사이트 전체). 허용 규칙은 관리자 영역에만 뜻이 있어 항상 ADMIN이다.
-- expires_at: 이 시각부터 적용하지 않는다. NULL이면 기한이 없다. 만료된 행은 매일 예약 작업이 지운다.
-- created_by: 넣은 관리자의 id. 서버 명령(allow-ip)과 복원 뒤 다시 적용으로 넣은 행은 NULL이다.
-- "관리자 접속은 국내만" 켜고 끄기는 설정 저장소(kasl.setting)의 kasl.access.admin-domestic-only에 둔다.
CREATE TABLE kasl.ip_access_rule (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    kind text NOT NULL,
    cidr text NOT NULL,
    scope text NOT NULL,
    expires_at timestamptz,
    reason text NOT NULL,
    created_by bigint,
    created_at timestamptz NOT NULL,
    CONSTRAINT ip_access_rule_kind_ck CHECK (kind IN ('ALLOW_ONLY', 'ALLOW_EXCEPTION', 'BLOCK')),
    CONSTRAINT ip_access_rule_scope_ck CHECK (scope IN ('ADMIN', 'SITE')),
    CONSTRAINT ip_access_rule_exception_expiry_ck CHECK (kind <> 'ALLOW_EXCEPTION' OR expires_at IS NOT NULL),
    CONSTRAINT ip_access_rule_allow_scope_ck CHECK (kind = 'BLOCK' OR scope = 'ADMIN'),
    CONSTRAINT ip_access_rule_kind_cidr_uq UNIQUE (kind, cidr)
);

-- 처리방침, 내부 관리계획, 아동용 개인정보 안내의 버전 ------------------------
-- kind: PRIVACY_POLICY(처리방침, /privacy에 공개) / INTERNAL_PLAN(내부 관리계획, 최고관리자만) /
--       CHILD_PRIVACY(아동용 개인정보 안내, /privacy/children에 공개).
-- version: 종류 안의 버전 번호(1부터). 공개 폼의 동의 기록(form_submission.policy_version)에 이 번호가 남는다.
-- status: DRAFT(초안) → SCHEDULED(시행 예정, 예고 중) → CURRENT(시행 중) → ARCHIVED(이전 버전).
--         시행 중인 버전과 이전 버전은 고치지 않는다. 종류마다 시행 중인 버전은 하나, 진행 중인 버전(초안·시행 예정)도 하나다.
-- effective_from: 시행 시각. 시행 예정이면 시행일(한국 시간)의 0시, 바로 시행했으면 시행한 시각이다.
-- effective_to: 다음 버전이 시행된 시각. 시행 중인 버전은 NULL이다.
-- body_html: 정화한 저장본. html_sanitizer_version은 그때의 정화 규칙 버전이다.
-- generated_from: 본문을 만들 때(시행하면 그때)의 설정 요약({"facts": {"<이름>": "<값>"}}). 지금 설정과 다르면 "갱신 필요"를 알린다.
-- major_change: 중대한 변경(처리 항목·목적 변경, 제3자 제공·국외 이전 추가)인지. 예고 일수가 달라진다.
-- reconsent_required: 이 버전부터 동의를 다시 받아야 하는 변경(국외 이전 항목 변경)인지.
-- change_reason: 방문자에게 알리는 바꾸는 이유(물건이나 유료 서비스를 파는 사이트의 이용약관을 바꿀 때만).
-- approved_*: 승인 기록. 내부 관리계획은 시행할 때 꼭 있어야 한다. approved_at은 승인일(날짜)이다.
-- created_by, updated_by: 관리자의 id. lock_version: 동시 수정을 막는 값(version은 문서의 버전 번호라 따로 둔다).
-- privacy_checked_version: 아동용 안내가 어느 처리방침 버전에 맞춰 확인됐는지(처리방침의 버전 번호, 아동용 안내의 행에만).
--         시행할 때와 관리자가 "확인함"을 누를 때 적는다. 시행 중인 처리방침의 버전과 다르면 점검 알림을 띄운다.
CREATE TABLE kasl.policy_document (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    kind text NOT NULL,
    version integer NOT NULL,
    status text NOT NULL,
    effective_from timestamptz,
    effective_to timestamptz,
    body_html text NOT NULL,
    html_sanitizer_version integer NOT NULL,
    generated_from jsonb NOT NULL,
    major_change boolean NOT NULL,
    reconsent_required boolean NOT NULL,
    change_reason text,
    approved_by_name text,
    approved_by_title text,
    approved_at date,
    approval_ref text,
    created_by bigint,
    created_at timestamptz NOT NULL,
    updated_by bigint,
    updated_at timestamptz NOT NULL,
    lock_version bigint NOT NULL,
    privacy_checked_version integer,
    CONSTRAINT policy_document_kind_ck CHECK (kind IN ('PRIVACY_POLICY', 'INTERNAL_PLAN', 'CHILD_PRIVACY', 'TERMS')),
    CONSTRAINT policy_document_status_ck CHECK (status IN ('DRAFT', 'SCHEDULED', 'CURRENT', 'ARCHIVED')),
    CONSTRAINT policy_document_version_ck CHECK (version >= 1),
    CONSTRAINT policy_document_effective_ck CHECK (status = 'DRAFT' OR effective_from IS NOT NULL),
    CONSTRAINT policy_document_kind_version_uq UNIQUE (kind, version)
);

-- 종류마다 시행 중인 버전은 하나다.
CREATE UNIQUE INDEX policy_document_current_uq ON kasl.policy_document (kind) WHERE status = 'CURRENT';
-- 종류마다 진행 중인 버전(초안이나 시행 예정)은 하나다.
CREATE UNIQUE INDEX policy_document_pending_uq ON kasl.policy_document (kind)
    WHERE status IN ('DRAFT', 'SCHEDULED');

-- 정기 점검의 결과 기록 --------------------------------------
-- 모두 kasl_audit 스키마에 둔다: app은 SELECT와 열을 지정한 INSERT만 한다(고치거나 지울 수 없다).
-- id와 recorded_at은 DB가 정하고 app에는 이 두 열의 INSERT 권한을 주지 않는다. 점검 일시처럼 업무에 쓰는 시각은
-- 앱이 넣는 열(reviewed_at 등)에 따로 둔다. recorded_at은 "이 행이 실제로 언제 들어왔는가"를 DB 시각으로 남겨
-- 과거 날짜로 끼워 넣은 기록을 가려낼 수 있게 하고, 파기의 기준으로 쓴다.
-- 점검자의 이름과 역할은 기록 시점의 값을 그대로 적는다(계정이 나중에 바뀌거나 지워져도 누가 점검했는지 남는다).

-- 접속기록 점검 (안전성 확보조치 기준 제8조 ②)
CREATE TABLE kasl_audit.access_review (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    reviewed_at timestamptz NOT NULL,
    reviewer_id bigint NOT NULL,
    reviewer_name text NOT NULL,
    reviewer_role text NOT NULL,
    period_from timestamptz NOT NULL,
    period_to timestamptz NOT NULL,
    opinion text NOT NULL,
    -- 서버 접속기록(SSH·sudo)은 앱이 읽지 않는다. 운영 보고로 확인했는지를 점검자가 표시만 한다.
    server_access_checked boolean NOT NULL,
    -- 확인한 이상 징후: {"OFF_HOURS_LOGIN": 2, "REPEATED_FAILURE": 0, …} (종류별 건수, 서버가 다시 계산한 값)
    anomalies jsonb NOT NULL,
    -- 점검 기간 시작부터 저장 시각까지의 조치: {"ipBlocks": 1, "roleChanges": 0, "suspensions": 0}
    actions jsonb NOT NULL,
    CONSTRAINT access_review_period_ck CHECK (period_from < period_to)
);

CREATE INDEX access_review_reviewed_at_ix ON kasl_audit.access_review (reviewed_at);

GRANT SELECT ON kasl_audit.access_review TO ${app_role};
GRANT INSERT (
    reviewed_at,
    reviewer_id,
    reviewer_name,
    reviewer_role,
    period_from,
    period_to,
    opinion,
    server_access_checked,
    anomalies,
    actions
) ON kasl_audit.access_review TO ${app_role};

-- 정기 권한 점검 (안전성 확보조치 기준 제5조 ①·②). 점검 한 건과 계정별 결정
CREATE TABLE kasl_audit.account_review (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    reviewed_at timestamptz NOT NULL,
    reviewer_id bigint NOT NULL,
    reviewer_name text NOT NULL,
    reviewer_role text NOT NULL,
    opinion text,
    kept_count integer NOT NULL,
    changed_count integer NOT NULL,
    suspended_count integer NOT NULL
);

CREATE INDEX account_review_reviewed_at_ix ON kasl_audit.account_review (reviewed_at);

GRANT SELECT ON kasl_audit.account_review TO ${app_role};
GRANT INSERT (
    reviewed_at,
    reviewer_id,
    reviewer_name,
    reviewer_role,
    opinion,
    kept_count,
    changed_count,
    suspended_count
) ON kasl_audit.account_review TO ${app_role};

CREATE TABLE kasl_audit.account_review_item (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    account_review_id bigint NOT NULL,
    admin_user_id bigint NOT NULL,
    username text NOT NULL,
    display_name text NOT NULL,
    role_name text NOT NULL,
    decision text NOT NULL,
    new_role_name text,
    reason text NOT NULL,
    CONSTRAINT account_review_item_review_fk FOREIGN KEY (account_review_id)
        REFERENCES kasl_audit.account_review (id),
    CONSTRAINT account_review_item_decision_ck CHECK (decision IN ('KEEP', 'CHANGE_ROLE', 'SUSPEND')),
    CONSTRAINT account_review_item_account_uq UNIQUE (account_review_id, admin_user_id)
);

GRANT SELECT ON kasl_audit.account_review_item TO ${app_role};
GRANT INSERT (
    account_review_id,
    admin_user_id,
    username,
    display_name,
    role_name,
    decision,
    new_role_name,
    reason
) ON kasl_audit.account_review_item TO ${app_role};

-- 내부 관리계획 이행 점검 (안전성 확보조치 기준 제4조 ①·④). 화면은 묶음으로 묻고 18개 호마다 한 줄로 기록한다: 점검 한 건과 호별 답(plan_review_item),
-- 미흡 항목에 덧붙이는 조치 기록(plan_review_action)
CREATE TABLE kasl_audit.plan_review (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    reviewed_at timestamptz NOT NULL,
    reviewer_id bigint NOT NULL,
    reviewer_name text NOT NULL,
    reviewer_role text NOT NULL,
    -- 점검일(한국 시간의 날짜). 실제 점검한 날을 적을 수 있다(오늘이거나 그 전).
    reviewed_on date NOT NULL,
    -- 점검한 내부 관리계획의 버전 번호(점검할 때 시행 중이던 것)
    plan_version integer NOT NULL,
    -- 종합 의견(선택)
    summary text,
    -- 항목 목록의 버전(고시 번호, ComplianceDefaults.INTERNAL_PLAN_ITEMS_REVISION)
    checklist_revision text NOT NULL,
    CONSTRAINT plan_review_summary_ck CHECK (char_length(summary) BETWEEN 1 AND 2000)
);

CREATE INDEX plan_review_reviewed_on_ix ON kasl_audit.plan_review (reviewed_on);

GRANT SELECT ON kasl_audit.plan_review TO ${app_role};
GRANT INSERT (
    reviewed_at,
    reviewer_id,
    reviewer_name,
    reviewer_role,
    reviewed_on,
    plan_version,
    summary,
    checklist_revision
) ON kasl_audit.plan_review TO ${app_role};

-- 이행 점검의 항목별 답. 점검 한 건에 18행(InternalPlanItem). 고치거나 지우지 않는다.
-- item_key·item_no: 항목의 고정된 이름과 고시 제4조 ①의 호 번호. item_title·basis: 기록 시점의 항목 이름과 근거 글(고시가 바뀌어도 앞선 기록이 그때의 글로 읽힌다).
-- status: COMPLIANT(지키고 있음) / INSUFFICIENT(미흡) / NOT_APPLICABLE(해당 없음, 16·18호만. 앱이 검사한다).
-- memo: 지키고 있음이면 선택, 미흡이면 모자란 점, 해당 없음이면 사유(둘은 필수). action·action_due_on: 미흡일 때만 있는 다음 조치와 기한(필수).
-- group_key·check_key: 어느 묶음의 어느 확인할 것으로 답했는지. 확인할 것 하나가 호 둘을 맡으면 두 줄의 답과 조치가 같다.
-- check_text: 점검한 사람이 사실인지 답한 문장(사람의 이름은 넣지 않는다). 문구가 바뀌어도 무엇에 답했는지 읽힌다.
-- 보관: 그 점검 기록과 함께 purge_review_records가 지운다.
CREATE TABLE kasl_audit.plan_review_item (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    plan_review_id bigint NOT NULL,
    item_key text NOT NULL,
    item_no integer NOT NULL,
    item_title text NOT NULL,
    basis text NOT NULL,
    status text NOT NULL,
    memo text,
    action text,
    action_due_on date,
    group_key text NOT NULL,
    check_key text NOT NULL,
    check_text text NOT NULL,
    CONSTRAINT plan_review_item_review_fk FOREIGN KEY (plan_review_id) REFERENCES kasl_audit.plan_review (id),
    CONSTRAINT plan_review_item_key_uq UNIQUE (plan_review_id, item_key),
    CONSTRAINT plan_review_item_status_ck CHECK (status IN ('COMPLIANT', 'INSUFFICIENT', 'NOT_APPLICABLE')),
    CONSTRAINT plan_review_item_memo_ck CHECK (status = 'COMPLIANT' OR memo IS NOT NULL),
    CONSTRAINT plan_review_item_action_ck CHECK ((status = 'INSUFFICIENT') = (action IS NOT NULL)),
    CONSTRAINT plan_review_item_due_ck CHECK ((status = 'INSUFFICIENT') = (action_due_on IS NOT NULL)),
    CONSTRAINT plan_review_item_memo_length_ck CHECK (char_length(memo) BETWEEN 1 AND 1000),
    CONSTRAINT plan_review_item_action_length_ck CHECK (char_length(action) BETWEEN 1 AND 1000)
);

GRANT SELECT ON kasl_audit.plan_review_item TO ${app_role};
GRANT INSERT (
    plan_review_id,
    item_key,
    item_no,
    item_title,
    basis,
    status,
    memo,
    action,
    action_due_on,
    group_key,
    check_key,
    check_text
) ON kasl_audit.plan_review_item TO ${app_role};

-- 이행 점검의 미흡 항목에 덧붙이는 조치 기록 (audit_check와 같은 방식). 고치거나 지우지 않는다. 완료를 되돌리면 REOPENED를 덧붙인다.
-- kind: DONE(조치 완료: 완료일 done_on, 한 일 note, 조치한 사람이나 부서 done_by, 증빙이 있는 곳 evidence)
--       DUE_CHANGED(기한 변경: 새 기한 new_due_on, 사유 note) / REOPENED(완료 취소: 사유 note).
-- recorded_by_*: 적은 관리자의 id와 그때의 표시 이름·역할. 날짜 범위와 상태 전이는 다른 행을 봐야 해서 앱이 검사한다(PlanReviews).
-- 보관: 그 점검 기록과 함께 purge_review_records가 지운다(조치 기록의 recorded_at으로 따로 세지 않는다).
CREATE TABLE kasl_audit.plan_review_action (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    plan_review_item_id bigint NOT NULL,
    kind text NOT NULL,
    done_on date,
    done_by text,
    note text NOT NULL,
    evidence text,
    new_due_on date,
    recorded_by_id bigint NOT NULL,
    recorded_by_name text NOT NULL,
    recorded_by_role text NOT NULL,
    CONSTRAINT plan_review_action_item_fk FOREIGN KEY (plan_review_item_id) REFERENCES kasl_audit.plan_review_item (id),
    CONSTRAINT plan_review_action_kind_ck CHECK (kind IN ('DONE', 'DUE_CHANGED', 'REOPENED')),
    CONSTRAINT plan_review_action_done_on_ck CHECK ((kind = 'DONE') = (done_on IS NOT NULL)),
    CONSTRAINT plan_review_action_new_due_ck CHECK ((kind = 'DUE_CHANGED') = (new_due_on IS NOT NULL)),
    CONSTRAINT plan_review_action_done_only_ck CHECK (kind = 'DONE' OR (done_by IS NULL AND evidence IS NULL)),
    CONSTRAINT plan_review_action_note_ck CHECK (char_length(note) BETWEEN 1 AND 2000),
    CONSTRAINT plan_review_action_done_by_ck CHECK (char_length(done_by) BETWEEN 1 AND 100),
    CONSTRAINT plan_review_action_evidence_ck CHECK (char_length(evidence) BETWEEN 1 AND 1000)
);

CREATE INDEX plan_review_action_item_ix ON kasl_audit.plan_review_action (plan_review_item_id, id);

GRANT SELECT ON kasl_audit.plan_review_action TO ${app_role};
GRANT INSERT (
    plan_review_item_id,
    kind,
    done_on,
    done_by,
    note,
    evidence,
    new_due_on,
    recorded_by_id,
    recorded_by_name,
    recorded_by_role
) ON kasl_audit.plan_review_action TO ${app_role};

-- 장기 미사용 계정의 유지 사유. 다음 안내 시각까지 안내 목록에서 숨긴다
CREATE TABLE kasl_audit.dormant_account_keep (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    decided_at timestamptz NOT NULL,
    admin_user_id bigint NOT NULL,
    username text NOT NULL,
    display_name text NOT NULL,
    role_name text NOT NULL,
    reason text NOT NULL,
    next_notice_at timestamptz NOT NULL,
    decided_by_id bigint NOT NULL,
    decided_by_name text NOT NULL,
    decided_by_role text NOT NULL
);

CREATE INDEX dormant_account_keep_account_ix ON kasl_audit.dormant_account_keep (admin_user_id, next_notice_at);

GRANT SELECT ON kasl_audit.dormant_account_keep TO ${app_role};
GRANT INSERT (
    decided_at,
    admin_user_id,
    username,
    display_name,
    role_name,
    reason,
    next_notice_at,
    decided_by_id,
    decided_by_name,
    decided_by_role
) ON kasl_audit.dormant_account_keep TO ${app_role};

-- 악성프로그램 검사 요약 (안전성 확보조치 기준 제9조). 서버의 결과 파일을 확인할 때마다 한 줄.
-- 탐지된 파일의 경로와 이름, 작업이 남긴 설명은 넣지 않는다.
CREATE TABLE kasl_audit.malware_scan_log (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    kind text NOT NULL,
    started_at timestamptz,
    finished_at timestamptz NOT NULL,
    result text NOT NULL,
    -- 엔진·서명 버전(clamdscan --version의 한 줄, 예: ClamAV 1.5.3/27800/…)
    signature_version text,
    scanned_files bigint,
    detections integer,
    CONSTRAINT malware_scan_log_kind_ck CHECK (kind IN ('FULL_SCAN', 'SIGNATURE_UPDATE')),
    CONSTRAINT malware_scan_log_result_ck CHECK (result IN ('OK', 'FAILED', 'REJECTED')),
    -- 같은 결과를 두 번 넣지 않는다: 결과 파일의 끝난 시각이 같으면 같은 결과다.
    CONSTRAINT malware_scan_log_result_uq UNIQUE (kind, finished_at)
);

GRANT SELECT ON kasl_audit.malware_scan_log TO ${app_role};
GRANT INSERT (
    kind,
    started_at,
    finished_at,
    result,
    signature_version,
    scanned_files,
    detections
) ON kasl_audit.malware_scan_log TO ${app_role};

-- 개인정보취급자 교육 기록 (개인정보 보호법 제28조 ②).
-- 교육 실시 한 번마다 한 행이다. 교육 내용은 고객사가 정하고 KASL은 실시를 적는 자리만 둔다. 고치거나 지우지 않는다.
-- trained_on: 실시한 날(한국 날짜. 오늘이거나 그 전. 관리자 계정을 만들기 전에 한 교육도 적는다).
-- other_audience: 관리자 계정이 없는 대상(예: 회원 명단을 다루는 자원봉사자 2명). 계정이 있는 사람은 privacy_training_attendee에 한 명씩 있고,
--   둘 가운데 하나는 있어야 한다(다른 테이블의 행을 봐야 해서 앱이 검사한다: PrivacyTrainings).
-- summary: 내용 요약. recorded_by_*: 적은 관리자의 id와 그때의 표시 이름·역할. recorded_at: DB가 정한 기록 시각(파기의 기준).
-- 보관: 다른 점검 기록과 같이 보관 기간이 지나면 purge_review_records가 교육받은 사람과 함께 지운다.
CREATE TABLE kasl_audit.privacy_training (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    trained_on date NOT NULL,
    other_audience text,
    summary text NOT NULL,
    recorded_by_id bigint NOT NULL,
    recorded_by_name text NOT NULL,
    recorded_by_role text NOT NULL,
    CONSTRAINT privacy_training_other_audience_ck CHECK (char_length(other_audience) BETWEEN 1 AND 500)
);

CREATE INDEX privacy_training_trained_on_ix ON kasl_audit.privacy_training (trained_on);

GRANT SELECT ON kasl_audit.privacy_training TO ${app_role};
GRANT INSERT (
    trained_on,
    other_audience,
    summary,
    recorded_by_id,
    recorded_by_name,
    recorded_by_role
) ON kasl_audit.privacy_training TO ${app_role};

-- 교육받은 관리자. 한 명에 한 행이고, 사람마다의 마지막 교육일을 여기서 센다.
-- admin_user_id: 계정의 id. 계정이 없어져도 기록을 읽을 수 있게 외래 키를 두지 않는다. display_name: 적은 시점의 표시 이름.
-- 로그인 이름, 이메일, 역할은 교육 참석을 확인하는 데 필요하지 않아 남기지 않는다.
CREATE TABLE kasl_audit.privacy_training_attendee (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    privacy_training_id bigint NOT NULL,
    admin_user_id bigint NOT NULL,
    display_name text NOT NULL,
    CONSTRAINT privacy_training_attendee_training_fk
        FOREIGN KEY (privacy_training_id) REFERENCES kasl_audit.privacy_training (id),
    CONSTRAINT privacy_training_attendee_uq UNIQUE (privacy_training_id, admin_user_id)
);

GRANT SELECT ON kasl_audit.privacy_training_attendee TO ${app_role};
GRANT INSERT (
    privacy_training_id,
    admin_user_id,
    display_name
) ON kasl_audit.privacy_training_attendee TO ${app_role};

-- 근무 시간 외 판정의 휴일. 판정은 이 표만 읽는다.
-- source KASL: 매일 예약 작업(과 앱 시작)이 「관공서의 공휴일에 관한 규정」의 규칙(ComplianceDefaults.PUBLIC_HOLIDAY_RULES)과
--   음력 날짜 표로 올해·내년을 계산해 오늘 이후의 빠진 날만 넣는다(kind PUBLIC·SUBSTITUTE·ELECTION, rule_key는 이름의 키).
--   규칙이 KASL 업데이트로 바뀌면 오늘 이후의 KASL 행만 다시 계산해 고치거나 지운다. 화면에서 지울 수 없다.
-- source ADMIN: 최고관리자가 재인증하고 화면에서 더한 날(kind ORGANIZATION 기관 휴무일, TEMPORARY 임시공휴일, ELECTION 선거일).
-- 오늘(한국 시간)보다 앞선 날짜의 행은 고치거나 지우지 않는다: 지난 기록의 근무 시간 외 판정이 바뀌지 않게 한다. 최고관리자가 지난 날을 잘못 더했을 때만 더한 그날에 지울 수 있다.
-- 넣고 고치고 지운 일은 감사 기록(review.holiday.add·change·remove)에 남는다. 기본 권한으로 app이 쓰므로 GRANT 없음.
CREATE TABLE kasl.site_holiday (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    holiday_on date NOT NULL,
    kind text NOT NULL,
    source text NOT NULL,
    rule_key text,
    name text,
    created_at timestamptz NOT NULL DEFAULT now(),
    created_by_id bigint,
    created_by_name text,
    CONSTRAINT site_holiday_day_ux UNIQUE (holiday_on),
    CONSTRAINT site_holiday_kind_ck CHECK (kind IN ('PUBLIC', 'SUBSTITUTE', 'ELECTION', 'TEMPORARY', 'ORGANIZATION')),
    CONSTRAINT site_holiday_source_ck CHECK (
        (source = 'KASL' AND kind IN ('PUBLIC', 'SUBSTITUTE', 'ELECTION') AND rule_key IS NOT NULL
            AND name IS NULL AND created_by_id IS NULL AND created_by_name IS NULL)
        OR (source = 'ADMIN' AND kind IN ('ELECTION', 'TEMPORARY', 'ORGANIZATION') AND rule_key IS NULL
            AND name IS NOT NULL AND created_by_id IS NOT NULL AND created_by_name IS NOT NULL)
    ),
    CONSTRAINT site_holiday_name_ck CHECK (name IS NULL OR char_length(name) BETWEEN 1 AND 100)
);

-- 다음 해의 공휴일을 확인했다는 기록. 매년 12월 1일부터 다음 해 1월 31일까지 최고관리자 대시보드에 "공휴일 확인" 점검 알림이 보이고,
-- 그 해를 확인하면 사라진다. 해마다 한 행. 확인한 일은 감사 기록(review.holiday.check)에도 남는다. 기본 권한으로 app이 쓰므로 GRANT 없음.
CREATE TABLE kasl.site_holiday_check (
    holiday_year integer PRIMARY KEY,
    checked_at timestamptz NOT NULL DEFAULT now(),
    checked_by_id bigint NOT NULL,
    checked_by_name text NOT NULL
);

-- 근무 시간 외 판정의 기관 근무 시간과 계정별 제외.
-- 판정은 기록의 시각에 적용되던 기준으로 한다: 기준을 바꾸면 새 행을 더하고(적용 시작 시각과 함께) 지난 행은 고치거나 지우지 않는다.
-- 기본 권한으로 app이 쓰므로 GRANT 없음.

-- 기관 근무 시간의 이력. 한 행이 effective_from부터 다음 행의 effective_from까지 적용된다.
-- source CONFIG: 처음 값. 앱이 처음 뜰 때 설정 파일(kasl.review.anomaly.work-start-hour 등)로 한 번 넣는다(effective_from은 1970-01-01).
-- source ADMIN: 최고관리자가 재인증하고 화면에서 더한 기준. effective_from은 오늘이면 저장한 시각, 앞날이면 그날 0시(한국 시간)다.
-- enabled false: 기관 전체의 근무 시간 외 판정을 끈다(24시간 운영 기관 등). reason이 꼭 있다.
-- holidays_off: 휴일 표(site_holiday)의 날을 종일 근무 시간 외로 보는지.
-- 지울 수 있는 것은 아직 적용되지 않은(effective_from이 지금보다 뒤인) ADMIN 행뿐이다. 지난 기록의 판정이 바뀌지 않게 한다.
CREATE TABLE kasl.work_hours (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    effective_from timestamptz NOT NULL,
    enabled boolean NOT NULL,
    holidays_off boolean NOT NULL,
    reason text,
    source text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    created_by_id bigint,
    created_by_name text,
    CONSTRAINT work_hours_from_ux UNIQUE (effective_from),
    CONSTRAINT work_hours_reason_ck CHECK (
        (enabled AND reason IS NULL) OR (NOT enabled AND char_length(reason) BETWEEN 1 AND 500)
    ),
    CONSTRAINT work_hours_source_ck CHECK (
        (source = 'CONFIG' AND created_by_id IS NULL AND created_by_name IS NULL)
        OR (source = 'ADMIN' AND created_by_id IS NOT NULL AND created_by_name IS NOT NULL)
    )
);

-- 기준 하나의 요일별 근무 시간(하루에 시간대 하나). 행이 없는 요일은 쉬는 요일(종일 근무 시간 외)이다.
-- day_of_week: 1 월요일 ~ 7 일요일(ISO). 분은 한국 시간 0시부터의 분이고 end_minute 1440은 24:00이다.
CREATE TABLE kasl.work_hours_day (
    work_hours_id bigint NOT NULL REFERENCES kasl.work_hours (id) ON DELETE CASCADE,
    day_of_week integer NOT NULL,
    start_minute integer NOT NULL,
    end_minute integer NOT NULL,
    PRIMARY KEY (work_hours_id, day_of_week),
    CONSTRAINT work_hours_day_dow_ck CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT work_hours_day_range_ck CHECK (start_minute >= 0 AND end_minute <= 1440 AND start_minute < end_minute)
);

-- 근무 시간 외 판정에서 뺀 계정(교대 근무자 등)의 이력. started_at부터 ended_at(없으면 지금)까지 그 계정의 기록은 근무 시간 외로 보지 않는다.
-- 시작과 끝은 저장한 시각이다(앞이나 뒤로 정하지 않는다). 사유가 꼭 있다. 행을 지우지 않는다: 끝내면 ended_*를 채운다.
-- admin_user_id에 외래 키를 두지 않는다: 계정이 없어져도 언제부터 언제까지 뺐는지는 남아야 한다. admin_name은 그때의 표시 이름이다.
CREATE TABLE kasl.work_hours_exemption (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    admin_user_id bigint NOT NULL,
    admin_name text NOT NULL,
    reason text NOT NULL,
    started_at timestamptz NOT NULL,
    started_by_id bigint NOT NULL,
    started_by_name text NOT NULL,
    ended_at timestamptz,
    ended_by_id bigint,
    ended_by_name text,
    CONSTRAINT work_hours_exemption_reason_ck CHECK (char_length(reason) BETWEEN 1 AND 500),
    CONSTRAINT work_hours_exemption_end_ck CHECK (
        (ended_at IS NULL AND ended_by_id IS NULL AND ended_by_name IS NULL)
        OR (ended_at IS NOT NULL AND ended_by_id IS NOT NULL AND ended_by_name IS NOT NULL AND ended_at >= started_at)
    )
);

-- 한 계정에 끝나지 않은 제외는 하나다.
CREATE UNIQUE INDEX work_hours_exemption_open_ux ON kasl.work_hours_exemption (admin_user_id) WHERE ended_at IS NULL;

-- 감사 기록의 확인 결과와 사유 확인(소명) (안전성 확보조치 기준 제8조 ②).
-- 감사 기록(audit_log)은 고치지 않고 그 id에 이어 쌓는다. 고치거나 지우지 않는다: 판단이 바뀌면 새 확인 결과를 덧붙인다.
-- 같은 내용을 감사 기록(audit.check.*)의 detail에도 남겨 일별 봉인과 반출이 덮는다. 이 표는 찾고 보이기 위한 것이고, 둘이 다르면 봉인된 감사 기록이 맞다.
-- kind: RESULT(확인 결과) / REQUEST(사유 확인(소명) 요청) / EXPLANATION(요청받은 관리자가 적은 소명).
-- verdict: RESULT만. LEGITIMATE(정당한 업무) / MISTAKE(실수로 열람) / IMPROPER(부당한 열람) / INVESTIGATING(확인 중).
-- note: 확인한 내용(누구에게 어떻게 확인했는지) / 요청 내용 / 소명. follow_ups: RESULT의 후속 조치(AuditCheckFollowUp), follow_up_other: "기타"의 내용.
-- request_id: EXPLANATION이 답한 REQUEST의 id(요청 하나에 소명 하나). subject_admin_*: REQUEST를 받은 관리자의 id와 그때의 표시 이름.
-- recorded_by_*: 적은 관리자의 id와 그때의 표시 이름·역할. 보관: 다른 점검 기록과 같이 보관 기간이 지나면 purge_review_records가 지운다.
-- audit_log_id·request_id에 외래 키를 두지 않는다: 감사 기록은 봉인 단위로, 이 표는 행 단위로 따로 파기한다.
CREATE TABLE kasl_audit.audit_check (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    audit_log_id bigint NOT NULL,
    kind text NOT NULL,
    verdict text,
    note text NOT NULL,
    follow_ups text[] NOT NULL DEFAULT '{}',
    follow_up_other text,
    request_id bigint,
    subject_admin_id bigint,
    subject_admin_name text,
    recorded_by_id bigint NOT NULL,
    recorded_by_name text NOT NULL,
    recorded_by_role text NOT NULL,
    CONSTRAINT audit_check_kind_ck CHECK (kind IN ('RESULT', 'REQUEST', 'EXPLANATION')),
    CONSTRAINT audit_check_verdict_ck CHECK (verdict IN ('LEGITIMATE', 'MISTAKE', 'IMPROPER', 'INVESTIGATING')),
    CONSTRAINT audit_check_verdict_kind_ck CHECK ((kind = 'RESULT') = (verdict IS NOT NULL)),
    CONSTRAINT audit_check_request_kind_ck CHECK ((kind = 'EXPLANATION') = (request_id IS NOT NULL)),
    CONSTRAINT audit_check_subject_kind_ck CHECK ((kind = 'REQUEST') = (subject_admin_id IS NOT NULL)),
    CONSTRAINT audit_check_note_ck CHECK (char_length(note) BETWEEN 1 AND 4000),
    CONSTRAINT audit_check_follow_up_other_ck CHECK (char_length(follow_up_other) BETWEEN 1 AND 500)
);

CREATE INDEX audit_check_log_ix ON kasl_audit.audit_check (audit_log_id, id);
CREATE UNIQUE INDEX audit_check_explanation_ux ON kasl_audit.audit_check (request_id) WHERE kind = 'EXPLANATION';
CREATE INDEX audit_check_subject_ix ON kasl_audit.audit_check (subject_admin_id) WHERE kind = 'REQUEST';
CREATE INDEX audit_check_recorded_at_ix ON kasl_audit.audit_check (recorded_at);

GRANT SELECT ON kasl_audit.audit_check TO ${app_role};
GRANT INSERT (
    audit_log_id,
    kind,
    verdict,
    note,
    follow_ups,
    follow_up_other,
    request_id,
    subject_admin_id,
    subject_admin_name,
    recorded_by_id,
    recorded_by_name,
    recorded_by_role
) ON kasl_audit.audit_check TO ${app_role};

-- 개인정보 이용·제공 내역 통지의 기록 (개인정보 보호법 제20조의2, 시행령 제15조의3).
-- 통지 한 번마다 한 행이다. 고치거나 지우지 않는다.
-- noticed_on: 통지한 날(한국 날짜. 오늘이거나 그 전). method: 시행령 제15조의3 ④의 방법.
-- channel: KASL이 보낸 통지의 경로 이름(예: member-mail). 관리자가 KASL 밖에서 한 통지를 적었으면 비어 있다.
-- recipient_count: 통지한 정보주체 수. 받은 사람의 목록은 여기에 두지 않는다(경로의 감사 기록에 정보주체 참조로 남는다).
-- summary: 내용 요약. recorded_by_*: 적은(보낸) 관리자의 id와 그때의 표시 이름·역할.
-- mail_batch_id: 사이트가 이메일로 보낸 통지의 전송 결과(kasl.mail_batch). 직접 적은 기록은 비어 있다. 결과가 먼저 없어져도 통지 기록은 남아야 하므로 외래 키를 두지 않는다.
-- 보관: 다른 점검 기록과 같이 보관 기간이 지나면 purge_review_records가 전송 결과와 함께 지운다.
CREATE TABLE kasl_audit.usage_notice (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    noticed_on date NOT NULL,
    method text NOT NULL,
    channel text,
    recipient_count integer NOT NULL,
    summary text NOT NULL,
    recorded_by_id bigint NOT NULL,
    recorded_by_name text NOT NULL,
    recorded_by_role text NOT NULL,
    mail_batch_id bigint,
    CONSTRAINT usage_notice_method_ck CHECK (method IN ('WRITTEN', 'EMAIL', 'PHONE', 'SMS', 'POPUP', 'OTHER')),
    CONSTRAINT usage_notice_recipient_count_ck CHECK (recipient_count >= 0),
    CONSTRAINT usage_notice_channel_ck CHECK (char_length(channel) BETWEEN 1 AND 50),
    CONSTRAINT usage_notice_summary_ck CHECK (char_length(summary) BETWEEN 1 AND 4000)
);

CREATE INDEX usage_notice_noticed_on_ix ON kasl_audit.usage_notice (noticed_on);

GRANT SELECT ON kasl_audit.usage_notice TO ${app_role};
GRANT INSERT (
    noticed_on,
    method,
    channel,
    recipient_count,
    summary,
    recorded_by_id,
    recorded_by_name,
    recorded_by_role,
    mail_batch_id
) ON kasl_audit.usage_notice TO ${app_role};

-- 그 해에 이용·제공 내역을 알릴 의무가 있는지의 답 (개인정보 보호법 제20조의2 ①, 시행령 제15조의3 ①). 고치거나 지우지 않는다.
-- 같은 해에 여러 행이면 마지막 행이 그 해의 답이다.
-- for_year: 알릴 의무가 있는지를 답한 해(기준은 그 앞 해 10~12월의 하루 평균). target: TARGET(의무가 있음) / NOT_TARGET(없음).
-- counted_total: 답할 때 이 사이트가 개인정보를 보관하던 수의 합계(정보주체 종류마다 센 수를 더한 값).
-- recorded_by_*: 답한 관리자의 id와 그때의 표시 이름·역할.
CREATE TABLE kasl_audit.usage_notice_target (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    for_year integer NOT NULL,
    target text NOT NULL,
    counted_total bigint NOT NULL,
    recorded_by_id bigint NOT NULL,
    recorded_by_name text NOT NULL,
    recorded_by_role text NOT NULL,
    CONSTRAINT usage_notice_target_target_ck CHECK (target IN ('TARGET', 'NOT_TARGET')),
    CONSTRAINT usage_notice_target_counted_total_ck CHECK (counted_total >= 0)
);

GRANT SELECT ON kasl_audit.usage_notice_target TO ${app_role};
GRANT INSERT (
    for_year,
    target,
    counted_total,
    recorded_by_id,
    recorded_by_name,
    recorded_by_role
) ON kasl_audit.usage_notice_target TO ${app_role};

-- 규모에 따른 의무를 이행했는지의 답. 기관의 법적 성격 질문 5·6의 답이 대상일 때만 받는다. 고치거나 지우지 않는다.
-- duty: DAMAGE_GUARANTEE(손해배상책임 보장, 개인정보 보호법 제39조의7) / CISO(정보보호 최고책임자의 지정·신고, 정보통신망법 제45조의3).
-- status: DONE(했음) / NOT_YET(아직 하지 않음). checked_on: 답한 날(한국 날짜).
-- recorded_by_*: 답한 관리자의 id와 그때의 표시 이름·역할.
CREATE TABLE kasl_audit.scale_duty_check (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recorded_at timestamptz NOT NULL DEFAULT now(),
    duty text NOT NULL,
    status text NOT NULL,
    checked_on date NOT NULL,
    recorded_by_id bigint NOT NULL,
    recorded_by_name text NOT NULL,
    recorded_by_role text NOT NULL,
    CONSTRAINT scale_duty_check_duty_ck CHECK (duty IN ('DAMAGE_GUARANTEE', 'CISO')),
    CONSTRAINT scale_duty_check_status_ck CHECK (status IN ('DONE', 'NOT_YET'))
);

GRANT SELECT ON kasl_audit.scale_duty_check TO ${app_role};
GRANT INSERT (
    duty,
    status,
    checked_on,
    recorded_by_id,
    recorded_by_name,
    recorded_by_role
) ON kasl_audit.scale_duty_check TO ${app_role};

-- 점검 기록의 파기: 점검자와 계정의 이름이 들어 있어 보관 기간이 지나면 행 단위로 지운다(봉인 대상이 아니다). 보관 기간은 사이트가 고른다:
-- 앱(ReviewRecords)이 종류마다 적용할 기간을 넘기고, 함수는 종류별 하한을 강제한다. 기준은 DB가 정한 recorded_at과 DB의 now()다.
-- 하한(ReviewRecordKind.floor()와 같게 둔다, 테스트가 맞춰 본다):
--   ACCOUNT_REVIEW 3년(개인정보의 안전성 확보조치 기준 제5조 ③ 권한 내역의 최소 보관),
--   DORMANT_KEEP·AUDIT_CHECK 3년(감사 로그에 사본이 있어 감사 로그와 같이 지운다),
--   나머지 1년(설정의 범위 하한. 앱 계정을 빼앗겨도 1년 안의 기록은 지울 수 없다).
CREATE FUNCTION kasl_audit.purge_review_records(p_kind text, p_retention interval)
    RETURNS bigint
    LANGUAGE plpgsql
    SECURITY DEFINER
    SET search_path = pg_catalog, kasl_audit, pg_temp
AS $$
DECLARE
    c_floor_three CONSTANT interval := interval '3 years';
    c_floor_one CONSTANT interval := interval '1 year';
    v_floor interval;
    v_now timestamptz := pg_catalog.now();
    v_cutoff timestamptz;
    v_deleted bigint;
    v_total bigint := 0;
BEGIN
    v_floor := CASE p_kind
        WHEN 'ACCOUNT_REVIEW' THEN c_floor_three
        WHEN 'DORMANT_KEEP' THEN c_floor_three
        WHEN 'AUDIT_CHECK' THEN c_floor_three
        WHEN 'ACCESS_REVIEW' THEN c_floor_one
        WHEN 'PLAN_REVIEW' THEN c_floor_one
        WHEN 'MALWARE_SCAN' THEN c_floor_one
        WHEN 'PRIVACY_TRAINING' THEN c_floor_one
        WHEN 'USAGE_NOTICE' THEN c_floor_one
        WHEN 'SCALE_DUTY' THEN c_floor_one
    END;
    IF v_floor IS NULL THEN
        RAISE EXCEPTION '모르는 점검 기록 종류다: %', p_kind
            USING ERRCODE = '22023';
    END IF;
    IF p_retention IS NULL OR (v_now - p_retention) > (v_now - v_floor) THEN
        RAISE EXCEPTION '점검 기록(%) 보관 기간은 %보다 짧을 수 없다: %', p_kind, v_floor, p_retention
            USING ERRCODE = '22023';
    END IF;
    v_cutoff := v_now - p_retention;

    IF p_kind = 'ACCESS_REVIEW' THEN
        DELETE FROM kasl_audit.access_review r WHERE r.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_total = ROW_COUNT;
    ELSIF p_kind = 'ACCOUNT_REVIEW' THEN
        -- 항목 → 점검 순서
        DELETE FROM kasl_audit.account_review_item i
         WHERE i.account_review_id IN (SELECT r.id FROM kasl_audit.account_review r WHERE r.recorded_at < v_cutoff);
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;

        DELETE FROM kasl_audit.account_review r WHERE r.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;
    ELSIF p_kind = 'PLAN_REVIEW' THEN
        -- 조치 기록과 항목은 점검 기록의 recorded_at으로 센다(따로 세지 않는다). 조치 기록 → 항목 → 점검 순서
        DELETE FROM kasl_audit.plan_review_action a
         WHERE a.plan_review_item_id IN (
             SELECT i.id FROM kasl_audit.plan_review_item i
               JOIN kasl_audit.plan_review r ON r.id = i.plan_review_id
              WHERE r.recorded_at < v_cutoff);
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;

        DELETE FROM kasl_audit.plan_review_item i
         WHERE i.plan_review_id IN (SELECT r.id FROM kasl_audit.plan_review r WHERE r.recorded_at < v_cutoff);
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;

        DELETE FROM kasl_audit.plan_review r WHERE r.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;
    ELSIF p_kind = 'DORMANT_KEEP' THEN
        DELETE FROM kasl_audit.dormant_account_keep k WHERE k.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_total = ROW_COUNT;
    ELSIF p_kind = 'MALWARE_SCAN' THEN
        DELETE FROM kasl_audit.malware_scan_log m WHERE m.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_total = ROW_COUNT;
    ELSIF p_kind = 'PRIVACY_TRAINING' THEN
        -- 교육받은 사람 → 교육 순서
        DELETE FROM kasl_audit.privacy_training_attendee a
         WHERE a.privacy_training_id IN (SELECT t.id FROM kasl_audit.privacy_training t WHERE t.recorded_at < v_cutoff);
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;

        DELETE FROM kasl_audit.privacy_training t WHERE t.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;
    ELSIF p_kind = 'AUDIT_CHECK' THEN
        DELETE FROM kasl_audit.audit_check c WHERE c.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_total = ROW_COUNT;
    ELSIF p_kind = 'USAGE_NOTICE' THEN
        DELETE FROM kasl.mail_batch b
         WHERE b.id IN (SELECT u.mail_batch_id FROM kasl_audit.usage_notice u WHERE u.recorded_at < v_cutoff);

        DELETE FROM kasl_audit.usage_notice u WHERE u.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;

        DELETE FROM kasl_audit.usage_notice_target t WHERE t.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;
    ELSIF p_kind = 'SCALE_DUTY' THEN
        DELETE FROM kasl_audit.scale_duty_check c WHERE c.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_total = ROW_COUNT;
    END IF;

    RETURN v_total;
END
$$;

GRANT EXECUTE ON FUNCTION kasl_audit.purge_review_records(text, interval) TO ${app_role};

-- 옛 주소 리다이렉트 ----------------------------------------------------
-- 없는 주소(404)가 될 요청에서만 찾아 301로 보낸다. 살아 있는 페이지가 규칙보다 우선이다.
-- old_path: 옛 경로. 사이트 안의 경로(/로 시작), 언어 접두어와 쿼리 없이, 퍼센트 인코딩을 푼 글자로 넣는다. 고유하다.
-- new_path: 새 경로. 사이트 안의 경로만 넣는다(다른 사이트로 보내지 않는다). 앱이 넣을 때 검사한다.
-- prefix: 참이면 접두 규칙이다. old_path와 그 아래의 모든 주소를 new_path 아래의 같은 뒷부분으로 보낸다
--         (/boards/old/12 → /boards/new/12). 거짓이면 old_path와 똑같은 주소만 보낸다.
-- source: 누가 넣었는지. admin(관리자 화면)이나 자동으로 넣은 기능의 이름(board 등).
-- created_by: 넣은 관리자의 id. 자동 규칙도 그 변경을 한 관리자의 id가 들어가고, 서버 명령이나 예약 작업이면 NULL이다.
CREATE TABLE kasl.redirect (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    old_path text NOT NULL,
    new_path text NOT NULL,
    prefix boolean NOT NULL DEFAULT false,
    source text NOT NULL,
    note text,
    created_by bigint,
    created_at timestamptz NOT NULL,
    CONSTRAINT redirect_old_path_uq UNIQUE (old_path),
    CONSTRAINT redirect_old_path_ck CHECK (old_path LIKE '/_%' AND old_path NOT LIKE '//%'),
    CONSTRAINT redirect_new_path_ck CHECK (new_path LIKE '/%' AND new_path NOT LIKE '//%'),
    CONSTRAINT redirect_not_self_ck CHECK (old_path <> new_path)
);

-- "이 주소를 가리키던 규칙"을 새 목적지로 고칠 때 찾는다(사슬 정리).
CREATE INDEX redirect_new_path_idx ON kasl.redirect (new_path);

-- 복원 뒤 다시 적용(replay)의 기준 시각 -----------------
-- 다시 적용 기록은 대상을 id로 가리키는데, 복원하면 id를 매기는 순번도 백업 시점으로 돌아간다. 복원 뒤 앱이 다시 돌면
-- 앞선 기록의 id를 새 대상이 받으므로 아래 시각보다 앞선 기록은 다시 적용하지 않는다. 두 표시 모두 DB 안에 둔다:
-- 다시 복원하면 표시도 백업 시점으로 돌아가 그 DB에 맞는 기록이 다시 대상이 된다.

-- 다시 적용을 깨끗하게(실패·처리기 없음·읽지 못한 것 없이) 끝낸 실행. since: 그 실행의 --since.
CREATE TABLE kasl.replay_run (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    since timestamptz NOT NULL,
    completed_at timestamptz NOT NULL
);

-- 앱이 일반(웹) 모드로 가동을 시작한 가장 최근 시각. replay를 건너뛰었거나 실패한 채로 앱을 띄워도 남는다.
-- 행은 하나다(id는 언제나 true).
CREATE TABLE kasl.app_start (
    id boolean PRIMARY KEY DEFAULT true,
    started_at timestamptz NOT NULL,
    CONSTRAINT app_start_single_ck CHECK (id)
);

-- 휴지통의 보관 기간을 새로 재기 시작한 시각(백업에서 복원하고 다시 적용한 때). 그 전에 휴지통에 넣은 글은 넣은 때가 아니라
-- 이때부터 보관 기간을 센다. 백업 뒤에 되살린 글이 휴지통으로 돌아와 바로 영구 삭제되지 않게 한다. 복원한 적이 없으면 행이 없다.
-- 행은 하나다(id는 언제나 true).
CREATE TABLE kasl.trash_retention_restart (
    id boolean PRIMARY KEY DEFAULT true,
    restarted_at timestamptz NOT NULL,
    CONSTRAINT trash_retention_restart_single_ck CHECK (id)
);

-- 백업에서 복원한 뒤, 법적 보류를 묻는 자동 삭제를 멈춘 표시. 백업 뒤에 등록하거나 연장한 보류는 복원으로 사라지므로 관리자가 다시
-- 등록할 며칠을 둔다. 행은 하나이고(id는 언제나 true) 복원하지 않았거나 그 기간이 끝났으면 없다.
-- reopened_on: 복원한 뒤 앱이 다시 열려 자동 삭제 작업이 처음 돈 날(한국 날짜). 이날부터 센다. 아직 열리지 않았으면 NULL
CREATE TABLE kasl.retention_hold_grace (
    id boolean PRIMARY KEY DEFAULT true,
    reopened_on date,
    CONSTRAINT retention_hold_grace_single_ck CHECK (id)
);

-- 점검 중 확인 링크 ------------------------------------------------
-- 운영자가 서버 명령 issue-preview-link로 링크를 만들면, 받은 사람의 브라우저가 점검 중에도 평소 주소로 사이트를 쓸 수 있다.
-- 점검 회차(round)는 점검 표시 파일(maint on이 만든 파일)의 내용이다. 회차마다 서명 키를 새로 만들고, 점검을 끄거나
-- 회차가 바뀌면 행을 지워 그 회차의 링크와 쿠키를 모두 무효로 한다. 키는 DB에만 있다(Caddy와 함께 쓰는 표시 파일에 두지 않는다).
CREATE TABLE kasl.maintenance_preview_round (
    round text PRIMARY KEY,
    signing_key bytea NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT maintenance_preview_round_key_ck CHECK (octet_length(signing_key) = 32),
    CONSTRAINT maintenance_preview_round_round_ck CHECK (length(round) <= 200)
);

-- 링크 하나. 토큰은 SHA-256만 둔다. label은 운영자가 붙인 표시(받는 사람을 가리키는 짧은 말)이고 개인정보를 넣지 않는다.
-- first_used_at: 처음 쓴 시각(감사 로그의 "사용"은 처음 한 번만 남긴다). 링크는 기한 안에 여러 브라우저에서 쓸 수 있다.
CREATE TABLE kasl.maintenance_preview_link (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    round text NOT NULL REFERENCES kasl.maintenance_preview_round (round) ON DELETE CASCADE,
    token_hash bytea NOT NULL UNIQUE,
    label text,
    expires_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    first_used_at timestamptz,
    CONSTRAINT maintenance_preview_link_label_ck CHECK (label IS NULL OR length(label) <= 40)
);

CREATE INDEX maintenance_preview_link_round_idx ON kasl.maintenance_preview_link (round);

-- 서버 작업의 결과 파일이 없다는 것을 처음 본 시각 ---------------------
-- 결과 파일이 26시간 넘게 이어서 없으면 "결과 없음"으로 알린다. 기준 시각을 DB에 두어 앱이 다시 떠도 26시간을 이어서 센다.
-- 결과 파일이 다시 생기거나 그 역할을 기관 것으로 바꾸면 행을 지운다. 작업마다 행 하나다.
CREATE TABLE kasl.host_job_missing (
    job text PRIMARY KEY,
    since timestamptz NOT NULL
);

-- 태그 ----------------------------------------------------------------------------
-- 글 하나에 붙인 태그 하나가 한 줄이다. 조회수처럼 글 테이블 밖에 두고 기능마다 같은 테이블을 쓴다.
-- owner_type, owner_id: 파일 연결·조회수와 같은 소유자 표기(예: notice, 12). 기능의 테이블은 site 스키마에 있어 FK를 두지 않는다.
--   글을 영구 삭제하면 코어의 휴지통이 함께 지운다.
-- locale: 글의 언어(BCP 47). 태그는 언어마다 따로다(같은 글자라도 언어가 다르면 다른 태그).
-- tag_key: 비교하는 값(NFC로 맞추고 소문자로 바꾼 이름). 같은 글에 같은 태그가 두 번 붙지 않는다.
-- name: 보이는 이름. 같은 기능·언어에 이미 쓰인 태그면 그 모양을 따른다.
-- position: 글에 붙인 순서(0부터).
CREATE TABLE kasl.content_tag (
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    locale text NOT NULL,
    tag_key text NOT NULL,
    name text NOT NULL,
    position integer NOT NULL,
    CONSTRAINT content_tag_pk PRIMARY KEY (owner_type, owner_id, tag_key),
    CONSTRAINT content_tag_name_ck CHECK (char_length(name) BETWEEN 1 AND 30),
    CONSTRAINT content_tag_key_ck CHECK (char_length(tag_key) BETWEEN 1 AND 60),
    CONSTRAINT content_tag_position_ck CHECK (position >= 0)
);

-- 공개 태그 목록과 태그별 글 목록: 기능·언어·태그로 찾는다.
CREATE INDEX content_tag_key_ix ON kasl.content_tag (owner_type, locale, tag_key);

-- backup 역할의 읽기 범위 ------------------------------------------------
-- backup은 덤프(pg_dump)에만 쓰는 읽기 계정이다. 모든 테이블을 읽는 역할(pg_read_all_data) 대신 네 스키마(보존 스키마 kasl_retained 포함)의 테이블·시퀀스를
-- 읽는 권한만 갖고, "덤프에서 빼는 테이블"로 등록한 테이블은 읽지 못한다. 관리자 세션 테이블은 세션 id가 평문으로 있어,
-- backup 자격이 새면 살아 있는 관리자 세션을 가져갈 수 있다.

-- 네 스키마의 USAGE와 테이블·시퀀스의 SELECT는 부트스트랩 SQL의 기본 권한이 준다. 기본 권한은 그 뒤에 만든
-- 테이블에만 붙고, 부트스트랩 SQL은 이미 있는 테이블의 SELECT를 backup에게 주지 않는다(ops에게만 준다). 그래서 여기까지 만든
-- 테이블에는 이 파일이 준다. 빠지면 pg_dump가 권한 오류로 멈춘다. 마지막 두 문장은 이 뒤에 만드는 테이블의 기본 권한이다
-- (부트스트랩 SQL이 이미 주었으면 다섯 문장 모두 달라지는 것이 없다).
-- 덤프에서 빼는 테이블을 등록하기 전에 둔다. backup이 pg_read_all_data를 받았으면 역할을 관리하는 계정만 거둘 수 있다:
-- 부트스트랩 SQL을 다시 실행하면 거둔다(SchemaInspector가 남아 있는 것을 잡는다).
GRANT USAGE ON SCHEMA kasl, kasl_audit, site, kasl_retained TO ${backup_role};
GRANT SELECT ON ALL TABLES IN SCHEMA kasl, kasl_audit, site, kasl_retained TO ${backup_role};
GRANT SELECT ON ALL SEQUENCES IN SCHEMA kasl, kasl_audit, site, kasl_retained TO ${backup_role};
ALTER DEFAULT PRIVILEGES IN SCHEMA kasl, kasl_audit, site, kasl_retained GRANT SELECT ON TABLES TO ${backup_role};
ALTER DEFAULT PRIVILEGES IN SCHEMA kasl, kasl_audit, site, kasl_retained GRANT SELECT ON SEQUENCES TO ${backup_role};

-- 덤프에서 빼는 테이블의 목록. 여기에 적힌 테이블은 backup이 읽지 못하고, 덤프는 구조만 담고 행은 담지 않는다
-- (backup-dump.sh가 이 목록을 읽어 --exclude-table-data로 쓴다). 넣는 길은 kasl.backup_exclude 하나다.
-- 무엇을 덤프에서 뺄지를 정하는 표라서 migrator(주인)만 고친다: app과 ops는 읽기만 한다. app이 고칠 수 있으면 앱이 뚫렸을 때
-- 감사 로그나 업무 테이블을 백업에서 빼 버릴 수 있다.
CREATE TABLE kasl.backup_exclusion (
    schema_name text NOT NULL,
    table_name text NOT NULL,
    CONSTRAINT backup_exclusion_pk PRIMARY KEY (schema_name, table_name),
    CONSTRAINT backup_exclusion_schema_ck CHECK (schema_name IN ('kasl', 'site'))
);

REVOKE INSERT, UPDATE, DELETE ON kasl.backup_exclusion FROM ${app_role}, ${ops_role};

-- 테이블 하나를 덤프에서 뺀다: backup의 SELECT를 거두고 목록에 적는다. 스키마 변경 파일에서 migrator가 부른다.
--     SELECT kasl.backup_exclude('site.visit_token');
-- 뺄 수 있는 것은 잃어도 되는 일회성 데이터(세션, 일회용 토큰, 횟수 제한 카운터)뿐이다: 복원한 DB에는 이 테이블이 빈 채로
-- 돌아온다. 비밀이지만 복원에 필요한 데이터는 빼지 않고 앱에서 암호화한다. kasl·site의 보통 테이블만 받는다(감사 스키마는
-- 받지 않는다). 여러 번 불러도 결과가 같다.
-- pg_dump는 구조만 담는 테이블도 ACCESS SHARE로 잠그고, 잠그려면 테이블 단위의 권한이 있어야 한다(열 단위 권한으로는 안 된다).
-- SELECT 없이 잠글 수 있게 MAINTAIN을 준다: 행을 읽거나 고칠 수 없고 잠금과 VACUUM·ANALYZE·REINDEX만 된다.
CREATE FUNCTION kasl.backup_exclude(target regclass) RETURNS void
    LANGUAGE plpgsql
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    target_schema text;
    target_table text;
    target_kind "char";
BEGIN
    SELECT n.nspname, c.relname, c.relkind
      INTO target_schema, target_table, target_kind
      FROM pg_catalog.pg_class c
      JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
     WHERE c.oid = target;
    IF target_schema IS NULL OR target_schema NOT IN ('kasl', 'site') OR target_kind NOT IN ('r', 'p') THEN
        RAISE EXCEPTION '덤프에서 뺄 수 있는 것은 kasl·site 스키마의 테이블뿐이다: %', target USING ERRCODE = '22023';
    END IF;
    IF target_schema = 'kasl' AND target_table = 'backup_exclusion' THEN
        RAISE EXCEPTION '덤프에서 빼는 테이블의 목록은 뺄 수 없다' USING ERRCODE = '22023';
    END IF;
    EXECUTE format('REVOKE SELECT ON %I.%I FROM %I', target_schema, target_table, '${backup_role}');
    EXECUTE format('GRANT MAINTAIN ON %I.%I TO %I', target_schema, target_table, '${backup_role}');
    INSERT INTO kasl.backup_exclusion (schema_name, table_name)
    VALUES (target_schema, target_table)
    ON CONFLICT DO NOTHING;
END
$$;

REVOKE EXECUTE ON FUNCTION kasl.backup_exclude(regclass) FROM ${app_role}, ${ops_role};

-- 코어의 일회성 테이블: 관리자 세션(세션 id 평문)과 횟수 제한 카운터.
SELECT kasl.backup_exclude('kasl.spring_session');
SELECT kasl.backup_exclude('kasl.spring_session_attributes');
SELECT kasl.backup_exclude('kasl.rate_limit');

-- 영구 삭제의 보존 --------------------------------------
-- 영구 삭제(휴지통 비우기, 보관 기간 만료, 다시 적용, 휴지통 없이 지우는 기능)가 요청됐지만 확인 장치(ContentPurgeGuard: 신고
-- 모듈의 "처리 중인 신고" 등)가 막아 내용을 남겨 둔 글. 글마다 한 행이다. 내용의 사본은 두지 않는다: 글은 제자리에 그대로 있다.
-- 확인 장치가 모두 풀리면 영구 삭제를 마무리하면서 지운다.
-- owner_type, owner_id: 파일 연결·태그와 같은 소유자 표기. 기능의 테이블은 site 스키마에 있어 FK를 두지 않는다.
-- held_at: 영구 삭제가 요청돼 보존을 시작한 시각.
-- cause: 영구 삭제를 부른 까닭. AUTHOR(정보주체 본인의 삭제) / ADMIN(관리자의 영구 삭제) / SYSTEM(보관 기간 만료, 다시 적용 등
--        자동 삭제). 확인 장치가 풀린 뒤 다시 물을 때 같은 까닭으로 묻는다: 본인의 삭제는 근거가 "기타"인 자동 삭제 보류가 막지 않는다.
--        본인의 삭제가 한 번이라도 있었으면 AUTHOR다. 앱은 늘 값을 넣는다.
CREATE TABLE kasl.content_purge_hold (
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    held_at timestamptz NOT NULL,
    cause text NOT NULL DEFAULT 'SYSTEM',
    CONSTRAINT content_purge_hold_pk PRIMARY KEY (owner_type, owner_id),
    CONSTRAINT content_purge_hold_cause_ck CHECK (cause IN ('AUTHOR', 'ADMIN', 'SYSTEM', 'REPLAY'))
);

-- 자동 삭제 보류 -------------------------------------------------
-- 수사기관·법원의 보전 요청, 분쟁 대응처럼 기한이 지나도 지우면 안 되는 대상을 관리자가 등록한다(관리자 화면의 "법적 보류").
-- 근거가 영장·법원 명령이나 법령상 보존 의무이면 등록하는 순간 대상의 사본을 보존 스키마(kasl_retained.hold_snapshot)에
-- 따로 뜨고, 그 뒤의 본인 수정·삭제·탈퇴, 관리자·신고 삭제, 자동 삭제는 평소대로 한다. 근거가 "기타"이면 사본 없이, 등록된
-- 동안 자동으로 지우는 작업(휴지통 영구 삭제, 폼 제출 파기, 회원 파기, IP 해시·신고 기록 파기 등)이 그 대상을 건너뛴다.
-- target_type, target_id: 대상의 종류와 id. 종류는 앱이 아는 이름만 받는다(콘텐츠 종류, form-submission, member, comment,
--         report 등. 기능의 테이블은 다른 스키마·모듈에 있어 FK를 두지 않는다).
-- period_from, period_to: 회원을 대상으로 할 때만 쓰는 범위(한국 시간 날짜, 양 끝 포함). 그 회원이 이 기간에 쓴 것(댓글, 신고)을
--         함께 보류한다. 비운 쪽은 끝이 없다(둘 다 비우면 그 회원이 쓴 것 전체). 회원 행 자체는 기간과 상관없이 보류한다.
--         기간은 등록한 날을 넘지 못한다: 보류는 등록한 때까지 쓴 것만 덮고, 그 뒤의 것은 새 보류로 건다.
-- reason: 보류하는 까닭. reference: 근거 문서의 번호(공문 번호 등). 개인정보를 적지 않는다.
-- expires_on: 보류가 끝나는 날(한국 시간, 이날까지 보류한다). 꼭 있어야 하고 끝나기 전에는 늘릴 수 있다(만료된 영장·법령 근거의
--         보류는 늘리지 않고 새로 등록한다). 끝나면 매시 작업이 사본을 파기하고, "기타" 보류의 대상은 다음 실행부터 평소처럼 지운다.
-- created_by: 등록한 관리자의 id(계정이 지워져도 기록이 남게 FK를 두지 않는다). created_by_name: 그때의 이름.
-- extended_at: 마지막으로 만료일을 바꾼 시각. released_at, released_by_name: 만료 전에 해제한 시각과 관리자.
-- updated_at: 마지막으로 고친 시각(처음에는 등록한 시각. 만료일 변경, 해제, 통지 기록, 통보 기록). 끝난 보류의 행은 끝난 때와 이 시각
--         가운데 늦은 때부터 7일이 지나고 남은 일이 없으면 매시 작업이 지운다(개인정보 보호법 제21조 ①). 예약 작업은 이 값을 바꾸지 않는다.
-- version: 동시 수정을 막는 값.
-- basis: 보류의 근거. COURT_ORDER(영장·법원 명령) / STATUTORY(법령상 보존 의무) / OTHER(기타). 앞의 둘은 등록할 때 사본을 뜨고
--         (개인정보 보호법 제21조 ① 단서·③), OTHER는 자동 삭제만 건너뛴다. 어느 근거도 본인의 삭제·탈퇴를 막거나 미루지 않는다.
--         앱은 늘 값을 넣는다(관리 API에서 필수).
-- 아래는 법적 근거를 화면에서 따라가게 하는 칸이다.
-- reason_type: 근거가 "기타"(OTHER)인 보류의 사유 유형(개인정보 보호법 제15조 ① 6호의 "진행 중인" 분쟁·조사만 받는다).
--         INVESTIGATION(수사·조사) / LITIGATION(소송) / MEDIATION_COMPLAINT(조정·민원) / RIGHTS_INFRINGEMENT(권리침해 신고).
--         OTHER에서만 있고 꼭 있다(앱이 지킨다).
-- legal_basis: 근거 법령(OTHER 보류에 선택으로 적는다. 제15조 ① 2호의 법령 이름과 조문).
-- issued_on: 영장·법원 명령의 발부일(COURT_ORDER. 근거 번호와 둘 중 하나는 꼭 있다).
-- secrecy: 비밀유지 요청이 있는지(COURT_ORDER·STATUTORY에서 꼭 고른다). OTHER는 비어 있다.
-- notice_answer: 본인에게 알려도 되는지에 대한 수사기관의 답(비밀유지 없음일 때 운영자가 적는다).
-- notice_permitted: "수사기관이 통지해도 된다고 확인함". 참일 때만 본인 통지를 보낼 수 있다.
-- notice_record: 본인 통지의 기록(보냈는지, 보내지 않았다면 그 까닭). notice_sent_at, notice_sent_by_name: 화면에서 통지 메일을 보낸
--         시각과 보낸 관리자(앱이 적는다).
-- consent_items: 영장·요청서에 포함됐다고 관리자가 표시한 동의 기반 선택 항목(MARKETING, SENSITIVE, OPTIONAL). 회원 보류(영장·법원 명령,
--         법령상 보존 의무)에서만 쓴다. 표시한 항목의 동의 기록만 회원 사본에 담는다. 보류 중의 탈퇴는 보통의 탈퇴처럼 모두 파기한다.
-- scope: 요청서·영장의 보전 범위("필요한 정보의 범위"). access_handling: 수사기관이 원하는 열람·탈퇴 요구의 처리 방법.
-- investigator_notice_plan: 수사기관이 본인에게 알릴 예정 시기. release_contact_requested: 끝나면 알려 달라고 수사기관에 요청했는지.
--         넷 다 COURT_ORDER·STATUTORY에서 꼭 받는다(앱이 지킨다).
-- disclosure: 법령상 보존 의무(보전요청)의 보류를 본인에게 드러낼지 운영자가 고른 값(HIDE_WHILE_HELD 숨김(보전 중만) /
--         HIDE_AFTER_RELEASE 숨김(해제 뒤에도) / NOTIFY 본인에게 알림). 기본값이 없고 STATUTORY에서 꼭 고른다.
-- consent_notice: 동의 항목을 보관하는 중에 본인이 동의를 철회하면 제37조 ④의 사유를 알릴지(NONE 알리지 않음 / GENERIC 일반
--         문구로 알림). STATUTORY에서 동의 항목을 표시했을 때 꼭 고른다.
-- choice_reason: 위 선택의 까닭(자유 입력). 감사 로그에도 남는다.
-- log_from, log_to, log_ip: 방문자 접속 로그 보전(종류 access-log)의 기간(from 포함, to 제외)과 IP(선택). 서버 작업이 그 기간의 로그를
--         93일 파기와 따로 둔다. 다른 종류에서는 비어 있다.
-- agency_notified_on, agency_notice_note: 보전조치 결과를 수사기관에 통보한 기록. 형사소송법 제215조의2 ⑤: 보전요청을 받은 정보통신서비스
--         제공자는 보전조치를 즉시 취한 뒤 그 결과를 검사 또는 사법경찰관에게 통보한다. 근거가 STATUTORY인 보류에만 적는다. 통보한
--         날(한국 시간)과, 통보 방법·받은 기관 같은 짧은 메모(통보한 날을 적은 때만. 사람의 개인정보는 적지 않게 화면이 안내한다)다.
CREATE TABLE kasl.retention_hold (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    target_type text NOT NULL,
    target_id bigint NOT NULL,
    period_from date,
    period_to date,
    reason text NOT NULL,
    reference text,
    expires_on date NOT NULL,
    created_by bigint,
    created_by_name text NOT NULL,
    created_at timestamptz NOT NULL,
    extended_at timestamptz,
    released_at timestamptz,
    released_by_name text,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    basis text NOT NULL DEFAULT 'OTHER',
    reason_type text,
    legal_basis text,
    issued_on date,
    secrecy boolean,
    notice_answer text,
    notice_permitted boolean NOT NULL DEFAULT false,
    notice_record text,
    notice_sent_at timestamptz,
    notice_sent_by_name text,
    consent_items text[] NOT NULL DEFAULT '{}',
    log_from timestamptz,
    log_to timestamptz,
    log_ip text,
    scope text,
    access_handling text,
    investigator_notice_plan text,
    release_contact_requested boolean NOT NULL DEFAULT false,
    disclosure text,
    consent_notice text,
    choice_reason text,
    agency_notified_on date,
    agency_notice_note text,
    CONSTRAINT retention_hold_type_ck CHECK (target_type ~ '^[a-z][a-z0-9-]{0,49}$'),
    CONSTRAINT retention_hold_reason_ck CHECK (char_length(reason) BETWEEN 1 AND 500),
    CONSTRAINT retention_hold_reference_ck CHECK (reference IS NULL OR char_length(reference) BETWEEN 1 AND 200),
    CONSTRAINT retention_hold_period_ck CHECK (period_from IS NULL OR period_to IS NULL OR period_from <= period_to),
    CONSTRAINT retention_hold_release_ck CHECK ((released_at IS NULL) = (released_by_name IS NULL)),
    CONSTRAINT retention_hold_basis_ck CHECK (basis IN ('COURT_ORDER', 'STATUTORY', 'OTHER')),
    CONSTRAINT retention_hold_reason_type_ck CHECK (reason_type IN ('INVESTIGATION', 'LITIGATION',
        'MEDIATION_COMPLAINT', 'RIGHTS_INFRINGEMENT')),
    CONSTRAINT retention_hold_legal_basis_ck CHECK (char_length(legal_basis) BETWEEN 1 AND 200),
    CONSTRAINT retention_hold_notice_answer_ck CHECK (char_length(notice_answer) BETWEEN 1 AND 500),
    CONSTRAINT retention_hold_notice_record_ck CHECK (char_length(notice_record) BETWEEN 1 AND 500),
    CONSTRAINT retention_hold_consent_items_ck CHECK (consent_items <@ ARRAY['MARKETING', 'SENSITIVE',
        'OPTIONAL']::text[]),
    -- 기간은 둘 다 있거나 둘 다 없고, 끝이 시작보다 뒤다
    CONSTRAINT retention_hold_log_range_ck CHECK ((log_from IS NULL) = (log_to IS NULL)
        AND (log_to IS NULL OR log_from < log_to)),
    CONSTRAINT retention_hold_log_ip_ck CHECK (log_ip ~ '^[0-9A-Fa-f:.]{2,45}$'),
    CONSTRAINT retention_hold_scope_ck CHECK (char_length(scope) BETWEEN 1 AND 500),
    CONSTRAINT retention_hold_access_handling_ck CHECK (char_length(access_handling) BETWEEN 1 AND 500),
    CONSTRAINT retention_hold_investigator_notice_plan_ck CHECK (char_length(investigator_notice_plan)
        BETWEEN 1 AND 200),
    CONSTRAINT retention_hold_disclosure_ck CHECK (disclosure IN ('HIDE_WHILE_HELD', 'HIDE_AFTER_RELEASE',
        'NOTIFY')),
    CONSTRAINT retention_hold_consent_notice_ck CHECK (consent_notice IN ('NONE', 'GENERIC')),
    CONSTRAINT retention_hold_choice_reason_ck CHECK (char_length(choice_reason) BETWEEN 1 AND 500),
    CONSTRAINT retention_hold_agency_notice_ck CHECK (
        (agency_notice_note IS NULL OR agency_notified_on IS NOT NULL)
        AND (agency_notice_note IS NULL OR char_length(agency_notice_note) BETWEEN 1 AND 500)
        AND (agency_notified_on IS NULL OR basis = 'STATUTORY'))
);

-- 자동 삭제 작업이 "이 대상이 보류 중인가"를 묻는 조회
CREATE INDEX retention_hold_target_ix ON kasl.retention_hold (target_type, target_id);

-- 보류 시점 사본.
-- 근거가 영장·법원 명령(COURT_ORDER)이나 법령상 보존 의무(STATUTORY)인 보류를 등록하는 트랜잭션에서 대상의 그때 내용을 뜬다.
-- 보류마다 따로 뜬다: 같은 대상에 보류가 둘이면 사본도 둘이다. 보류가 끝나면(해제는 그 트랜잭션, 만료는 매시 작업) 그 보류의 사본을 지운다.
-- 사본은 보존 스키마(kasl_retained)에만 둔다: app은 읽기·쓰기, backup은 읽기, ops는 권한이 없다(부트스트랩 SQL의 기본 권한).
-- 첨부 파일은 원본을 건드리지 않고 암호화해 복사한다(FileVault.preserve). 감싼 데이터 키와 원래 파일 이름도 이 스키마에 둔다.
-- text_key_name·text_wrapped_key: 신고인 연락처처럼 평문으로 두지 않을 칸의 키. 사본의 파일과 같은 방식으로 잠근다: 사본마다 새 데이터 키로
-- 값을 암호화하고 데이터 키는 서버의 마스터 키에서 파생한 키로 감싸 이 행에 둔다(마스터 키를 변경하면 감싼 키만 다시 감싼다). fields의 그 칸은 value 대신 sealed(암호문)를 담는다.
-- 보류가 끝나 행을 지우면 감싼 키도 함께 지워져 다시 풀 수 없다. 암호화한 칸이 없는 사본은 두 열이 모두 비어 있다.
CREATE TABLE kasl_retained.hold_snapshot (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    hold_id bigint NOT NULL REFERENCES kasl.retention_hold (id),
    target_type text NOT NULL,
    target_id bigint NOT NULL,
    via text NOT NULL,
    member_id bigint,
    written_at timestamptz,
    fields jsonb NOT NULL,
    restricted boolean NOT NULL DEFAULT false,
    captured_at timestamptz NOT NULL,
    text_key_name text,
    text_wrapped_key text,
    CONSTRAINT hold_snapshot_target_uq UNIQUE (hold_id, target_type, target_id),
    CONSTRAINT hold_snapshot_type_ck CHECK (char_length(target_type) BETWEEN 1 AND 50),
    CONSTRAINT hold_snapshot_via_ck CHECK (via IN ('DIRECT', 'MEMBER')),
    CONSTRAINT hold_snapshot_fields_ck CHECK (jsonb_typeof(fields) = 'array'),
    CONSTRAINT hold_snapshot_text_key_ck CHECK ((text_key_name IS NULL) = (text_wrapped_key IS NULL))
);

CREATE TABLE kasl_retained.hold_snapshot_file (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    snapshot_id bigint NOT NULL REFERENCES kasl_retained.hold_snapshot (id) ON DELETE CASCADE,
    file_id text NOT NULL,
    original_name text NOT NULL,
    content_type text NOT NULL,
    size_bytes bigint NOT NULL,
    sha256 text NOT NULL,
    vault_name text NOT NULL,
    wrapped_key text NOT NULL,
    CONSTRAINT hold_snapshot_file_vault_uq UNIQUE (vault_name),
    CONSTRAINT hold_snapshot_file_size_ck CHECK (size_bytes >= 0)
);

CREATE INDEX hold_snapshot_file_snapshot_idx ON kasl_retained.hold_snapshot_file (snapshot_id);

-- 분리 보관한 거래 기록. 물건이나 유료 서비스를 파는 사이트에서 회원이 탈퇴하면 그 회원의 거래 기록을 다른 개인정보와 분리해 여기에 둔다
-- (전자상거래법 제6조 ②·③, 시행령 제6조 ①, 개인정보 보호법 제21조 ③). 남기는 식별 정보는 이름, 전자우편주소, 전화번호, 주소뿐이다. 회원 번호는 두지 않는다.
-- expires_on: 파기하는 날. 그날 새벽의 작업이 지운다. 법적 보류가 걸려 있으면 남긴다. 고치는 길은 없다.
-- source_key·source_id: 기록을 넘긴 기능과 원래 표의 번호. 원래 기록에 걸린 보류를 이어서 지키고 같은 기록을 두 번 두지 않게 한다.
CREATE TABLE kasl_retained.trade_record (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    source_key text NOT NULL,
    source_id bigint NOT NULL,
    kinds text NOT NULL,
    reference text NOT NULL,
    completed_at timestamptz NOT NULL,
    expires_on date NOT NULL,
    separated_at timestamptz NOT NULL,
    name text NOT NULL,
    email text,
    phone text,
    address text,
    fields jsonb NOT NULL,
    CONSTRAINT trade_record_source_uq UNIQUE (source_key, source_id, kinds),
    CONSTRAINT trade_record_kinds_ck CHECK (kinds ~ '^[A-Z_]+(,[A-Z_]+)*$'),
    CONSTRAINT trade_record_fields_ck CHECK (jsonb_typeof(fields) = 'array')
);

CREATE INDEX trade_record_expires_ix ON kasl_retained.trade_record (expires_on);
-- 가입하지 않은 구매자가 거래 번호로 자기 기록을 찾는다.
CREATE INDEX trade_record_reference_ix ON kasl_retained.trade_record (source_key, reference);

-- 점검 예정 안내 (점검 모드의 사전 공지) ----------------------------------------------------
-- 최고관리자가 다가오는 점검 하나를 적는다: 시작, 끝 예정, 짧은 내용. 공개 화면과 관리자 화면이 시작 전 일정 시간(kasl.maintenance.notice-lead-time)부터
-- 끝 예정 시각까지 머리글 아래 안내 자리에 보인다. 서버의 점검 모드(maint on/off)를 켜고 끄지 않는다: 안내만 한다.
-- 한 번에 하나만 둔다(아래 유일 색인). 새 일정은 지금 것을 고치거나 지운 뒤 적는다. 끝난 일정은 지우기 전까지 관리자 화면에만 남는다.
-- reasons: 방문자에게 보이는 짧은 내용(한 줄, 100자 이하). 언어 → 글의 객체이고, 적지 않은 언어의 화면에는 일시만 보인다. 길이는 앱이 본다. 개인정보를 적지 않는다.
-- updated_by: 마지막으로 적은 관리자의 id(계정이 지워져도 남게 FK를 두지 않는다). updated_by_name: 그때의 이름.
-- version: 동시 수정을 막는 값.
CREATE TABLE kasl.maintenance_schedule (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    starts_at timestamptz NOT NULL,
    ends_at timestamptz NOT NULL,
    reasons jsonb NOT NULL DEFAULT '{}'::jsonb,
    updated_by bigint,
    updated_by_name text NOT NULL,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT maintenance_schedule_period_ck CHECK (starts_at < ends_at),
    CONSTRAINT maintenance_schedule_reasons_ck CHECK (jsonb_typeof(reasons) = 'object')
);

-- 일정은 하나뿐이다
CREATE UNIQUE INDEX maintenance_schedule_single_ux ON kasl.maintenance_schedule ((true));

-- 웹 접근성 품질인증 마크 --------------------------------------------------------------
-- 인증을 받은 사이트만 인증기관이 준 마크를 붙인다(디지털포용법 제22조 ②·③, 시행령 제23조·별표 3). KASL은 마크 그림을 넣어 두지 않는다:
-- 최고관리자가 인증기관에서 받은 마크 파일을 올리고 인증기관·인증일·만료일·인증 범위를 적는다. 그림은 파일 연결(소유자 accessibility-mark:1)에 있다.
-- 한 번에 하나만 둔다(아래 유일 색인). 만료일이 지나면 공개 화면에서 저절로 빠지고, 행은 지우기 전까지 관리자 화면에 "만료됨"으로 남는다.
-- certifier: 인증기관 이름(한 줄, 100자 이하). scope: 인증 범위(한 줄, 300자 이하, 예: 사이트 주소).
-- certified_on·expires_on: 인증서의 날짜(한국 날짜). 유효기간은 1년이다(시행령 제21조): 만료일은 인증일 뒤이고 인증일부터 1년을 넘지 않는다
-- (1년 검사는 앱이 한다. DB에는 순서만 둔다: interval 연산에 기대지 않는다).
-- updated_by: 마지막으로 적은 관리자의 id(계정이 지워져도 남게 FK를 두지 않는다). updated_by_name: 그때의 이름.
-- version: 동시 수정을 막는 값.
CREATE TABLE kasl.accessibility_mark (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    certifier text NOT NULL,
    certified_on date NOT NULL,
    expires_on date NOT NULL,
    scope text NOT NULL,
    updated_by bigint,
    updated_by_name text NOT NULL,
    updated_at timestamptz NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT accessibility_mark_period_ck CHECK (certified_on < expires_on),
    CONSTRAINT accessibility_mark_certifier_ck CHECK (char_length(certifier) BETWEEN 1 AND 100),
    CONSTRAINT accessibility_mark_scope_ck CHECK (char_length(scope) BETWEEN 1 AND 300)
);

-- 마크 정보는 하나뿐이다
CREATE UNIQUE INDEX accessibility_mark_single_ux ON kasl.accessibility_mark ((true));

-- 마지막으로 적용한 기관의 법적 성격 ---------------------------------------------
-- 답은 설정 파일(kasl.legal)에만 있다. 앱이 시작할 때 설정 파일의 답을 이 행과 비교해, 다르면 앞의 답과 새 답을 감사 로그에 남기고 이 행을 고친다.
-- 처음 시작할 때는 행을 만들기만 한다. 어긋난 데이터(보류, 동의, 댓글 설정)는 고치지 않는다: 점검 알림이 상태를 보고 알린다.
-- 값은 설정 파일의 이름(소문자, 붙임표)이다. child_protection_facilities: 호 순서로 쉼표로 이은 것(해당 없으면 빈 문자열).
-- damage_guarantee(질문 5 손해배상책임 보장: required | exempt | below), ciso(질문 6 정보보호 최고책임자: report | designate |
--   not-provider), preventive_measure_operator(질문 7 사전조치의무사업자: yes | no).
-- sales_kinds(파는 것: goods,digital,service를 쉼표로 이은 것. 팔지 않으면 none), sales_buyers(주문할 수 있는 사람: members | anyone |
--   팔지 않으면 none), sales_recurring(정기 결제: none | prorated-refund |
--   period-end-or-refund).
CREATE TABLE kasl.legal_profile_applied (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_type text NOT NULL,
    child_protection_facilities text NOT NULL,
    sensitive_membership text NOT NULL,
    telecom_business text NOT NULL,
    applied_at timestamptz NOT NULL,
    damage_guarantee text NOT NULL,
    ciso text NOT NULL,
    preventive_measure_operator text NOT NULL,
    sales_kinds text NOT NULL,
    sales_buyers text NOT NULL,
    sales_recurring text NOT NULL
);

-- 하나뿐이다
CREATE UNIQUE INDEX legal_profile_applied_single_ux ON kasl.legal_profile_applied ((true));

-- 마지막으로 적용한 보관 기간 설정. 값은 설정 파일(kasl.legal.*)에만 있고 관리자 화면에서 바꿀 수 없다.
-- 앱이 일반(웹) 모드로 시작할 때 설정 파일의 값을 이 표와 비교해, 처음이면 "처음 값"을, 바뀌었으면 앞의 값과 새 값을 감사 로그
-- (legal.retention.initial, legal.retention.change)에 남기고 이 표를 고친다. 누가 바꿨는지는 앱이 모른다(행위자는 "설정 파일").
-- name: 설정 이름(예: kasl.legal.records-retention-years). 신고 모듈의 설정은 그 모듈을 켠 사이트에만 있다.
-- value: 적용한 값(해·날은 숫자, 이유는 글). 이유를 적지 않은 개발·테스트 구성이면 비어 있다.
-- applied_at: 이 값을 적용한 시각(그 값으로 시작한 시각).
CREATE TABLE kasl.retention_setting_applied (
    name text PRIMARY KEY,
    value text,
    applied_at timestamptz NOT NULL,
    CONSTRAINT retention_setting_applied_name_ck CHECK (char_length(name) BETWEEN 1 AND 100),
    CONSTRAINT retention_setting_applied_value_ck CHECK (value IS NULL OR char_length(value) <= 300)
);

-- 관리자가 받은 서류의 암호화 보관 --------------------------------------------------------------------------------
-- 기관 요청에서 관리자가 등록한 요청서·명령서·재개 요청서를 암호화해 보관 폴더에 둔다. 파일 하나마다 한 행이고, 보관과
-- 파기의 기록이 여기에 남는다.
-- file_id: 파일 행. 받은 서류는 공개 파일(kasl.file)에서 온 것이 아니라 비어 있다. file_public_id: 무작위 값.
-- original_name, content_type, size_bytes, sha256: 받을 때의 파일 정보.
-- owner_type, owner_id: 서류의 주인(legal-request-intake:<접수 번호>). 같은 접수에서 나뉜 요청들이 보관본 하나를 함께 가리킨다.
-- reason: 까닭(LEGAL_REQUEST).
-- vault_name: 암호화 보관 폴더(업로드 폴더의 .vault/) 안의 암호문 파일 이름. wrapped_key: 파일마다 만든 데이터 키를 서버의 마스터 키에서
--         파생한 키로 감싼 값(마스터 키를 변경하면 이 값만 다시 감싼다). 파기하면 비운다(암호문의 백업 사본도 더는 열 수 없다).
-- vaulted_at: 암호화해 보관한 시각. destroyed_at, destroy_result: 파기한 시각과 결과(DESTROYED 암호문과 키를 지움 / MISSING 암호문이
--         이미 없어 키만 지움).
CREATE TABLE kasl.file_vault (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    file_id bigint REFERENCES kasl.file (id) ON DELETE SET NULL,
    file_public_id text NOT NULL,
    original_name text NOT NULL,
    content_type text NOT NULL,
    size_bytes bigint NOT NULL,
    sha256 text NOT NULL,
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    reason text NOT NULL,
    vault_name text NOT NULL,
    wrapped_key text,
    vaulted_at timestamptz NOT NULL,
    destroyed_at timestamptz,
    destroy_result text,
    CONSTRAINT file_vault_name_ux UNIQUE (vault_name),
    CONSTRAINT file_vault_name_ck CHECK (vault_name ~ '^[0-9a-f]{32}\.kv$'),
    CONSTRAINT file_vault_reason_ck CHECK (reason = 'LEGAL_REQUEST'),
    CONSTRAINT file_vault_destroy_ck CHECK ((destroyed_at IS NULL) = (destroy_result IS NULL)
        AND (destroy_result IS NULL OR destroy_result IN ('DESTROYED', 'MISSING'))
        AND (destroyed_at IS NULL) = (wrapped_key IS NOT NULL))
);

CREATE INDEX file_vault_owner_ix ON kasl.file_vault (owner_type, owner_id);
CREATE INDEX file_vault_file_ix ON kasl.file_vault (file_id);

-- 정보주체 요구, 유출 사고 대응, 제공 기록·대장

-- 정보주체 요구 기록 ----------
-- 회원이 아닌 사람이 했거나 전화·메일·서면·방문·보호위원회 경유로 온 열람·정정·삭제·처리정지·동의 철회 요구(개인정보 보호법 제35~37조).
-- received_on: 받은 날(한국 날짜). due_on: 받은 날 + 10일(시행령 제41조 ④, 제43조 ③, 제44조 ②, 앱이 계산).
-- channel: 받은 경로.
-- kinds: 요구 종류(하나 이상). requester_relation: SELF 본인 / LEGAL_REPRESENTATIVE 만 14세 미만 아동의 법정대리인(제38조 ②) /
--   OTHER_LEGAL_REPRESENTATIVE 그 밖의 법정대리인(성년후견인 등, 시행령 제45조 ① 1호) / DELEGATE 위임받은 대리인(제38조 ①, 시행령 제45조 ②).
-- request_detail: 무엇을 요구했는지(개인정보 원문을 적지 말라고 화면이 안내한다). 보류 화면에서 적은 요구는 비어 있을 수 있다.
-- identity_check: 본인·대리인을 확인한 방법(시행령 제46조 ①). 결과를 정한 요구에는 꼭 있다(NO_DATA도 그렇다: 그 사람의 정보가 없다는
--   사실도 정보다). WITHDRAWN과 UNVERIFIED만 비워 둘 수 있다(아래).
-- subject_ref: 회원이면 member:<id>. 외래 키가 없다(회원 모듈이 없을 수 있고, 회원이 파기돼도 기록은 남는다).
-- requester_name·requester_contact: 결과를 알릴 이름과 연락처 원문. 통지를 적는 트랜잭션에서 비운다.
-- requester_key: 이름+연락처의 키 있는 해시(KeyedHasher). 다음 요구와 이의를 원문 없이 잇는다.
-- hold_id: 자동 삭제 보류에서 적었거나 보류 대상의 요구면 그 보류. 보류 정보는 최고관리자에게만 보인다.
--         끝난 보류의 기록이 지워지면 비워진다(요구는 자기 보관 기간을 따른다).
-- deferred_*: 열람 연기(제35조 ③ 후단, 시행령 제42조 ②). outcome: 결과. refusal_*: 거절·일부 제한의 근거(PARTIAL·REFUSED에서 꼭 있다).
-- objection_method: 이의제기 방법(제38조 ⑤). notified_on·notice_method: 결과를 알린 날과 방법. 알리면 종결(closed_at)이다.
-- closed_at: 처리 기록 보관 기간의 기준.
-- representative_proof: 대리권을 확인한 서류의 종류(시행령 제45조 ②). 본인이면 비어 있고, 결과를 정한 대리인의 요구에는 꼭 있다.
--   POWER_OF_ATTORNEY: 위임장(「개인정보 처리 방법에 관한 고시」 별지 제11호서식). 위임받은 대리인은 늘 이것이다.
--   LEGAL_REPRESENTATION_DOCUMENT: 법정대리인임을 증명하는 서류(가족관계증명서, 후견 등기사항증명서 등).
--   OTHER: 그 밖의 방법. representative_proof_note에 방법을 적는다(200자).
--   법정대리인은 셋 가운데 사례마다 고른다(판례·해석이 없는 빈틈이다). 서류의 원문이나 번호는 남기지 않는다(표준지침 제11조 ⑤).
-- 결과 WITHDRAWN(요구한 사람이 거둬들임)이면 확인 방법과 서류를 비워 둘 수 있다: 확인 기록의 목적(다른 사람에게 개인정보를 주지 않았음을
--   보이기)이 없고, 서류를 내기 전에 그만둔 사람에게 받을 수 없으며, 받지 않은 서류를 더 요구하지 않는다(표준지침 제34조).
--   대신 거둬들인 경로와 사유(action_note)가 꼭 있다(다른 사람이 본인인 척 거둬들였는지 나중에 볼 수 있게).
-- 결과 UNVERIFIED(본인(대리인) 확인이 되지 않아 처리하지 못함)는 거절이 아니다: 거절 근거(법 제35조 ④ 등)를 쓰지 않고, 근거는 시행령
--   제46조 ①(대리인이면 제45조 ②도)로 정해져 있다. 확인 기록을 남기고 결과를 알린 날·방법과 함께 한 번에 종결한다: 이의제기 방법,
--   닫는 까닭(action_note), 종결(closed_at)이 꼭 있다. 이름·연락처 원문은 다른 종결과 같이 비운다. 확인 방법(identity_check) 대신
--   verification_requests가 있어야 한다.
-- unverified_reason: 확인되지 않은 까닭. NO_RESPONSE(응답 없음) / INSUFFICIENT(자료가 모자람) / MISMATCH(일치하지 않음).
-- verification_requests: 확인을 요청한 기록(요청한 날, 연락 경로, 요청한 확인 방법)의 배열. 하나 이상.
--   받은 서류의 사본이나 번호는 남기지 않는다(표준지침 제11조 ⑤, 제34조).
CREATE TABLE kasl.privacy_request (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    received_on date NOT NULL,
    channel text NOT NULL,
    kinds text[] NOT NULL,
    requester_relation text NOT NULL,
    request_detail text,
    identity_check text,
    subject_ref text,
    requester_name text,
    requester_contact text,
    requester_key text,
    hold_id bigint REFERENCES kasl.retention_hold (id) ON DELETE SET NULL,
    due_on date NOT NULL,
    deferred_reason text,
    deferred_notified_on date,
    outcome text,
    refusal_basis text,
    refusal_note text,
    objection_method text,
    action_note text,
    notified_on date,
    notice_method text,
    closed_at timestamptz,
    created_by bigint,
    created_by_name text NOT NULL,
    created_at timestamptz NOT NULL,
    updated_by_name text,
    updated_at timestamptz,
    version bigint NOT NULL DEFAULT 0,
    representative_proof text,
    representative_proof_note text,
    unverified_reason text,
    verification_requests jsonb,
    CONSTRAINT privacy_request_channel_ck CHECK (channel IN ('ONLINE', 'EMAIL', 'PHONE', 'LETTER', 'VISIT', 'OTHER',
        'UNRECORDED')),
    CONSTRAINT privacy_request_kinds_ck CHECK (cardinality(kinds) BETWEEN 1 AND 6
        AND kinds <@ ARRAY['ACCESS', 'CORRECTION', 'DELETION', 'SUSPENSION', 'CONSENT_WITHDRAWAL', 'OTHER']::text[]),
    CONSTRAINT privacy_request_relation_ck CHECK (requester_relation IN ('SELF', 'LEGAL_REPRESENTATIVE',
        'OTHER_LEGAL_REPRESENTATIVE', 'DELEGATE')),
    CONSTRAINT privacy_request_detail_ck CHECK (char_length(request_detail) BETWEEN 1 AND 1000),
    CONSTRAINT privacy_request_identity_ck CHECK (char_length(identity_check) BETWEEN 1 AND 500),
    CONSTRAINT privacy_request_subject_ck CHECK (char_length(subject_ref) BETWEEN 1 AND 100),
    CONSTRAINT privacy_request_name_ck CHECK (char_length(requester_name) BETWEEN 1 AND 100),
    CONSTRAINT privacy_request_contact_ck CHECK (char_length(requester_contact) BETWEEN 1 AND 200),
    CONSTRAINT privacy_request_due_ck CHECK (due_on > received_on),
    CONSTRAINT privacy_request_deferred_ck CHECK ((deferred_reason IS NULL) = (deferred_notified_on IS NULL)
        AND (deferred_reason IS NULL OR char_length(deferred_reason) BETWEEN 1 AND 500)),
    CONSTRAINT privacy_request_outcome_ck CHECK (outcome IN ('DONE', 'PARTIAL', 'REFUSED', 'NO_DATA', 'WITHDRAWN',
        'UNVERIFIED')),
    CONSTRAINT privacy_request_refusal_ck CHECK ((outcome IN ('PARTIAL', 'REFUSED')) = (refusal_basis IS NOT NULL)),
    CONSTRAINT privacy_request_refusal_note_ck CHECK (char_length(refusal_note) BETWEEN 1 AND 500),
    CONSTRAINT privacy_request_objection_ck CHECK (char_length(objection_method) BETWEEN 1 AND 500),
    CONSTRAINT privacy_request_action_ck CHECK (char_length(action_note) BETWEEN 1 AND 500),
    CONSTRAINT privacy_request_notice_ck CHECK ((notified_on IS NULL) = (closed_at IS NULL)
        AND (notice_method IS NULL OR char_length(notice_method) BETWEEN 1 AND 200)
        AND (notified_on IS NULL OR notified_on >= received_on)),
    CONSTRAINT privacy_request_identity_decided_ck CHECK (
    outcome IS NULL OR outcome = 'WITHDRAWN'
    OR (outcome = 'UNVERIFIED' AND jsonb_typeof(verification_requests) = 'array'
        AND jsonb_array_length(verification_requests) BETWEEN 1 AND 10)
    OR (outcome <> 'UNVERIFIED' AND identity_check IS NOT NULL)),
    CONSTRAINT privacy_request_withdrawn_note_ck CHECK (
    outcome IS DISTINCT FROM 'WITHDRAWN' OR action_note IS NOT NULL),
    CONSTRAINT privacy_request_proof_ck CHECK (
    (representative_proof IS NULL OR representative_proof IN ('POWER_OF_ATTORNEY', 'LEGAL_REPRESENTATION_DOCUMENT',
        'OTHER'))
    AND (requester_relation <> 'SELF' OR representative_proof IS NULL)
    AND (requester_relation <> 'DELEGATE' OR representative_proof = 'POWER_OF_ATTORNEY')
    AND (outcome IS NULL OR outcome IN ('WITHDRAWN', 'UNVERIFIED') OR requester_relation = 'SELF'
        OR representative_proof IS NOT NULL)
    AND ((representative_proof = 'OTHER') = (representative_proof_note IS NOT NULL))
    AND (representative_proof_note IS NULL OR char_length(representative_proof_note) BETWEEN 1 AND 200)),
    CONSTRAINT privacy_request_unverified_ck CHECK (
    (unverified_reason IS NULL OR unverified_reason IN ('NO_RESPONSE', 'INSUFFICIENT', 'MISMATCH'))
    AND ((outcome IS NOT DISTINCT FROM 'UNVERIFIED') = (unverified_reason IS NOT NULL))
    AND ((outcome IS NOT DISTINCT FROM 'UNVERIFIED') = (verification_requests IS NOT NULL))
    AND (outcome IS DISTINCT FROM 'UNVERIFIED'
        OR (objection_method IS NOT NULL AND action_note IS NOT NULL AND closed_at IS NOT NULL
            AND refusal_basis IS NULL)))
);

-- 목록(받은 날 최근 것부터), 열린 요구의 기한 알림, 파기
CREATE INDEX privacy_request_received_ix ON kasl.privacy_request (received_on DESC, id DESC);
CREATE INDEX privacy_request_open_ix ON kasl.privacy_request (due_on) WHERE closed_at IS NULL;
CREATE INDEX privacy_request_closed_ix ON kasl.privacy_request (closed_at) WHERE closed_at IS NOT NULL;
CREATE INDEX privacy_request_hold_ix ON kasl.privacy_request (hold_id) WHERE hold_id IS NOT NULL;
CREATE INDEX privacy_request_subject_ix ON kasl.privacy_request (subject_ref) WHERE subject_ref IS NOT NULL;

-- 탈퇴한 회원이 남긴 글의 삭제 요구. 기본 권한으로 app이 쓰므로 GRANT 없음.
-- 탈퇴하며 남긴 글은 작성자 연결이 지워져 본인이 쓴 글인지 확인할 기록이 없다. 관리자가 정보주체 요구로 받아 처리를 직접 고른다.

-- 요구가 탈퇴 회원이 남긴 글에 관한 것인지(행이 있으면 그렇다)와 관리자가 고른 처리.
-- choice: IDENTIFIABLE(요청자를 알아볼 수 있는 글이라 제36조 삭제 요구로 지움) / UNVERIFIED(본인임을 확인할 수 없지만 지움) / KEEP(지우지 않음).
--   결정 전에는 choice·reason·decided_at이 모두 비어 있다. 요구를 지우면(기록 보존 기간 파기) 함께 지워진다
CREATE TABLE kasl.privacy_request_withdrawn (
    request_id bigint PRIMARY KEY REFERENCES kasl.privacy_request (id) ON DELETE CASCADE,
    choice text,
    reason text,
    decided_at timestamptz,
    CONSTRAINT privacy_request_withdrawn_choice_ck CHECK (choice IN ('IDENTIFIABLE', 'UNVERIFIED', 'KEEP')),
    CONSTRAINT privacy_request_withdrawn_reason_ck CHECK (char_length(reason) BETWEEN 1 AND 500),
    CONSTRAINT privacy_request_withdrawn_decided_ck CHECK ((choice IS NULL) = (reason IS NULL)
        AND (choice IS NULL) = (decided_at IS NULL))
);

-- 결정 때 지정한 글과 결과. 글의 내용·제목은 남기지 않는다(종류와 id만).
-- result: ERASED(지움) / HELD(처리 중인 신고 때문에 내용을 잠가 둠, 신고가 끝나면 지워진다) / KEPT(지우지 않음)
CREATE TABLE kasl.privacy_request_content (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_id bigint NOT NULL REFERENCES kasl.privacy_request_withdrawn (request_id) ON DELETE CASCADE,
    content_type text NOT NULL,
    content_id bigint NOT NULL,
    result text NOT NULL,
    CONSTRAINT privacy_request_content_ux UNIQUE (request_id, content_type, content_id),
    CONSTRAINT privacy_request_content_type_ck CHECK (char_length(content_type) BETWEEN 1 AND 50),
    CONSTRAINT privacy_request_content_result_ck CHECK (result IN ('ERASED', 'HELD', 'KEPT'))
);

-- 유출 사고 ----------
-- 사고 하나에 통지 여럿(시행령 제39조 ②). known_at: 안 때(기한의 기준). known_how: 알게 된 경위(표준지침 제26조 ④).
-- kind: BREACH(제34조 ①) / POSSIBILITY(제34조 ②, 시행령 제39조의2).
-- breach_confirmed_at: 유출 가능성으로 적은 사고에서 유출을 확인한 때. 처음부터 유출이면 비어 있다. 유출 통지의 72시간과
-- 보호위원회 신고의 72시간을 이때부터 센다(시행령 제40조 ①은 유출된 것을 안 때가 기준이다).
-- affected_groups: 유출된 무리. sensitive_or_unique·external_intrusion: YES / NO / UNKNOWN(= 예로 다룬다). 기본값이 없다.
-- report_*: 보호위원회(또는 KISA) 신고(제34조 ④, 시행령 제40조). 유출 가능성만 있는 동안에는 신고 의무가 없어 PENDING인 채로 종결할 수 있다. MITIGATED는 시행령 제40조 ① 단서(한 조치를 report_note에 꼭 적는다).
-- intrusion_*: 침해사고 신고(정보통신망법 제48조의3 ①, 24시간). 외부 불법 접근이 예·모름이면 꼭 고른다(앱이 지킨다).
-- mitigation: 피해 최소화 조치(제34조 ③ 앞부분). 종결할 때 꼭 있다. late_reason: 첫 통지나 신고가 기한을 넘긴 까닭.
CREATE TABLE kasl.privacy_incident (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title text NOT NULL,
    kind text NOT NULL,
    known_at timestamptz NOT NULL,
    breach_confirmed_at timestamptz,
    known_how text NOT NULL,
    occurred_note text,
    affected_groups text[] NOT NULL,
    subject_estimate integer,
    sensitive_or_unique text NOT NULL,
    external_intrusion text NOT NULL,
    report_status text NOT NULL,
    reported_at timestamptz,
    report_note text,
    intrusion_report_status text,
    intrusion_reported_at timestamptz,
    intrusion_report_note text,
    mitigation text,
    late_reason text,
    status text NOT NULL,
    closed_at timestamptz,
    created_by bigint,
    created_by_name text NOT NULL,
    created_at timestamptz NOT NULL,
    updated_by_name text,
    updated_at timestamptz,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT privacy_incident_title_ck CHECK (char_length(title) BETWEEN 1 AND 200),
    CONSTRAINT privacy_incident_kind_ck CHECK (kind IN ('BREACH', 'POSSIBILITY')),
    CONSTRAINT privacy_incident_confirmed_ck CHECK (breach_confirmed_at IS NULL OR (kind = 'BREACH'
        AND breach_confirmed_at >= known_at)),
    CONSTRAINT privacy_incident_known_how_ck CHECK (char_length(known_how) BETWEEN 1 AND 500),
    CONSTRAINT privacy_incident_occurred_ck CHECK (char_length(occurred_note) BETWEEN 1 AND 500),
    CONSTRAINT privacy_incident_groups_ck CHECK (cardinality(affected_groups) BETWEEN 1 AND 6
        AND affected_groups <@ ARRAY['MEMBERS', 'FORM_SUBMITTERS', 'GUEST_COMMENTERS', 'REPORTERS', 'ADMINS',
            'OTHER']::text[]),
    CONSTRAINT privacy_incident_estimate_ck CHECK (subject_estimate >= 0),
    CONSTRAINT privacy_incident_sensitive_ck CHECK (sensitive_or_unique IN ('YES', 'NO', 'UNKNOWN')),
    CONSTRAINT privacy_incident_intrusion_ck CHECK (external_intrusion IN ('YES', 'NO', 'UNKNOWN')),
    CONSTRAINT privacy_incident_report_ck CHECK (report_status IN ('REPORTED', 'PENDING', 'NOT_REQUIRED', 'MITIGATED')
        AND (report_status = 'REPORTED') = (reported_at IS NOT NULL)
        AND (report_status NOT IN ('NOT_REQUIRED', 'MITIGATED') OR report_note IS NOT NULL)),
    CONSTRAINT privacy_incident_report_note_ck CHECK (char_length(report_note) BETWEEN 1 AND 500),
    CONSTRAINT privacy_incident_intrusion_report_ck CHECK (intrusion_report_status IN ('REPORTED', 'PENDING', 'COVERED',
        'NOT_APPLICABLE')
        AND (intrusion_report_status = 'REPORTED') = (intrusion_reported_at IS NOT NULL)
        AND (intrusion_report_status NOT IN ('COVERED', 'NOT_APPLICABLE') OR intrusion_report_note IS NOT NULL)),
    CONSTRAINT privacy_incident_intrusion_note_ck CHECK (char_length(intrusion_report_note) BETWEEN 1 AND 500),
    CONSTRAINT privacy_incident_mitigation_ck CHECK (char_length(mitigation) BETWEEN 1 AND 1000),
    CONSTRAINT privacy_incident_late_ck CHECK (char_length(late_reason) BETWEEN 1 AND 500),
    CONSTRAINT privacy_incident_status_ck CHECK (status IN ('OPEN', 'CLOSED')
        AND (status = 'CLOSED') = (closed_at IS NOT NULL)
        AND (status = 'OPEN' OR mitigation IS NOT NULL))
);

CREATE INDEX privacy_incident_known_ix ON kasl.privacy_incident (known_at DESC, id DESC);
CREATE INDEX privacy_incident_closed_ix ON kasl.privacy_incident (closed_at) WHERE closed_at IS NOT NULL;

-- 사고의 통지 하나. channel: 회원 메일(member-mail, 회원 모듈) / 폼 제출자 메일(form-mail) / 비회원 댓글 메일(comment-mail, 댓글 모듈) /
-- 직접 알림(MANUAL) / 홈페이지 게시(POSTING). kind: 먼저 통지, 가능성 통지, 추가 통지, 유출 아님 통지(시행령 제39조의3 ③).
-- variant: 통지문의 대상(모두 같으면 ALL, 유출 대상마다 다르면 그 이름, 홈페이지 게시문은 POSTING, 다른 글로 알렸으면 OTHER_TEXT).
-- contents: 실제로 알린 글 그대로 {언어: {subject, text}}. 메일은 사이트 이름이 붙은 제목과 고정 안내까지다. 적은 뒤에는 고치지 않는다.
-- content_hash: contents의 SHA-256(감사 로그와 맞춰 본다). answers: 통지문을 만든 답의 사본(다음 추가 통지에서 바뀐 칸을 찾는다).
-- mail_batch_id: 이메일 통지의 전송 결과(전송됨·전송 실패의 수). 직접 알림과 게시는 비어 있다.
-- failed_mails_confirmed: 사고를 종결할 때, 이메일을 받지 못한 사람에게 다른 방법으로 알렸다고 관리자가 확인한 전송 실패의 수. 전송 중인 채
--   종결한 이메일이 뒤에 실패하면 실제 수가 이 값보다 커져 점검 알림이 나온다.
-- purpose: 추가 통지의 목적(더 확인된 내용, 정정). audience: 닿은 무리(채널이 정한 짧은 설명). recipient_count: 메일을 보낸 수.
-- first_noticed_count, first_breach_noticed_count: 이메일 통지에서 앞선 통지와 비교해 센 사람 수(이 경로에서 통지를 처음 받은 사람,
--   개인정보가 유출됐다는 글을 처음 받은 사람. 뒤의 것은 신고 대상인지의 판단에 쓰고 breach_wording이 거짓이면 0이다). 받은 사람의 표는 탈퇴·파기로 줄어들어 보낼 때 센 수만 남긴다.
--   누구인지는 없다. 직접 알림과 게시는 비어 있다.
-- breach_wording: 개인정보가 유출됐다고 알린 글인지. 유출 통지는 늘 참이고, 추가 통지는 글이 유출을 말하면 참, 유출 가능성을 말하면 거짓이다.
-- sent_at: 알린 때. 메일은 보낸 시각이고, 직접 알림은 실제로 알린 때, 게시는 시작한 때다(관리자가 적는다). 72시간의 기한(시행령 제39조 ①)을
--   이때로 따진다. 적은 때는 감사 로그에 남는다.
-- posting_*: 게시 주소와 기간. 시작한 날은 sent_at의 한국 날짜다. 게시는 30일 이상이다(시행령 제39조 ③, 제39조의3 ④, 앱과 표가 함께 지킨다).
CREATE TABLE kasl.privacy_incident_notice (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    incident_id bigint NOT NULL REFERENCES kasl.privacy_incident (id) ON DELETE CASCADE,
    kind text NOT NULL,
    channel text NOT NULL,
    audience text,
    recipient_count integer,
    unknown_contact_count integer,
    first_noticed_count integer,
    first_breach_noticed_count integer,
    breach_wording boolean NOT NULL,
    variant text NOT NULL,
    contents jsonb NOT NULL,
    content_hash text NOT NULL,
    answers jsonb,
    purpose text,
    manual_method text,
    posting_location text,
    posting_from date,
    posting_until date,
    mail_batch_id bigint REFERENCES kasl.mail_batch (id),
    failed_mails_confirmed integer NOT NULL DEFAULT 0,
    sent_at timestamptz NOT NULL,
    created_by bigint,
    created_by_name text NOT NULL,
    CONSTRAINT privacy_incident_notice_failed_ck CHECK (failed_mails_confirmed >= 0),
    CONSTRAINT privacy_incident_notice_batch_ux UNIQUE (mail_batch_id),
    CONSTRAINT privacy_incident_notice_kind_ck CHECK (kind IN ('BREACH', 'POSSIBILITY', 'FOLLOW_UP', 'NOT_LEAKED')),
    CONSTRAINT privacy_incident_notice_channel_ck CHECK (channel ~ '^[a-z][a-z-]*$' OR channel IN ('MANUAL',
        'POSTING')),
    CONSTRAINT privacy_incident_notice_variant_ck CHECK (variant IN ('ALL', 'MEMBERS', 'FORM_SUBMITTERS',
        'GUEST_COMMENTERS', 'REPORTERS', 'ADMINS', 'OTHER', 'POSTING', 'OTHER_TEXT')),
    CONSTRAINT privacy_incident_notice_hash_ck CHECK (content_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT privacy_incident_notice_purpose_ck CHECK (purpose IS NULL OR (kind = 'FOLLOW_UP'
        AND purpose IN ('UPDATE', 'CORRECTION'))),
    CONSTRAINT privacy_incident_notice_audience_ck CHECK (char_length(audience) BETWEEN 1 AND 200),
    CONSTRAINT privacy_incident_notice_count_ck CHECK (recipient_count >= 0 AND unknown_contact_count >= 0),
    CONSTRAINT privacy_incident_notice_wording_ck CHECK (kind = 'FOLLOW_UP' OR breach_wording = (kind = 'BREACH')),
    CONSTRAINT privacy_incident_notice_people_ck CHECK (first_noticed_count BETWEEN 0 AND recipient_count
        AND first_breach_noticed_count BETWEEN 0 AND recipient_count
        AND (breach_wording OR coalesce(first_breach_noticed_count, 0) = 0)
        AND (channel IN ('MANUAL', 'POSTING')) = (first_noticed_count IS NULL)
        AND (first_noticed_count IS NULL) = (first_breach_noticed_count IS NULL)),
    CONSTRAINT privacy_incident_notice_manual_ck CHECK ((channel = 'MANUAL') = (manual_method IS NOT NULL)
        AND (manual_method IS NULL OR char_length(manual_method) BETWEEN 1 AND 500)),
    CONSTRAINT privacy_incident_notice_posting_ck CHECK ((channel = 'POSTING') = (posting_location IS NOT NULL)
        AND (posting_location IS NULL OR (char_length(posting_location) BETWEEN 1 AND 500
            AND posting_from IS NOT NULL AND posting_until IS NOT NULL AND posting_until >= posting_from + 30)))
);

CREATE INDEX privacy_incident_notice_incident_ix ON kasl.privacy_incident_notice (incident_id, sent_at);

-- 사고의 통지문: 작성 중이거나 지금 쓰는 것. 사고에 한 벌만 두고 모든 통지 경로가 함께 쓴다. 이미 보낸 글은 위 표의 contents에 남는다.
-- answers: 질문의 답(개인의 값은 없다). texts: {대상: {언어: {subject, blocks, edited, untranslated}}}. languages: 기본 언어 밖의 언어마다
--   그 언어의 통지문을 쓰는지(WRITE/DEFAULT, 고르지 않은 언어는 없음). posting_built_from: 게시문을 만든 때의 이메일 통지문의 해시.
-- incident_kind: 이 통지문을 시작할 때 사고의 종류. 그 뒤에 사고의 종류가 바뀌어 통지문과 어긋나면 보내지 않는다.
-- basis_notice_id: 이 통지문을 시작할 때 가장 나중에 적힌 통지. 그 뒤에 적힌 것이 이 통지문으로 알린 것이다.
CREATE TABLE kasl.privacy_incident_notice_draft (
    incident_id bigint PRIMARY KEY REFERENCES kasl.privacy_incident (id) ON DELETE CASCADE,
    kind text NOT NULL,
    purpose text,
    incident_kind text NOT NULL,
    answers jsonb NOT NULL,
    texts jsonb NOT NULL,
    languages jsonb NOT NULL,
    posting_built_from text,
    basis_notice_id bigint,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    updated_by bigint,
    updated_by_name text NOT NULL,
    CONSTRAINT privacy_incident_notice_draft_kind_ck CHECK (kind IN ('BREACH', 'POSSIBILITY', 'FOLLOW_UP',
        'NOT_LEAKED')),
    CONSTRAINT privacy_incident_notice_draft_incident_kind_ck CHECK (incident_kind IN ('BREACH', 'POSSIBILITY')),
    CONSTRAINT privacy_incident_notice_draft_purpose_ck CHECK ((kind = 'FOLLOW_UP') = (purpose IS NOT NULL)
        AND (purpose IS NULL OR purpose IN ('UPDATE', 'CORRECTION')))
);

-- 폼 제출자 메일 채널의 받은 사람. 주소는 복사하지 않고 제출 id로만 남긴다. 제출이 파기되면 행만 사라지고 건수는 통지에 남는다.
-- email_field: 주소를 꺼낸 폼 항목의 이름. 앞서 받은 사람을 다음 통지에서 찾을 때 쓴다(이메일 항목이 여럿인 폼에서 다른 사람과 섞이지 않게).
CREATE TABLE kasl.privacy_incident_form_recipient (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    notice_id bigint NOT NULL REFERENCES kasl.privacy_incident_notice (id) ON DELETE CASCADE,
    submission_id bigint NOT NULL REFERENCES kasl.form_submission (id) ON DELETE CASCADE,
    email_field text NOT NULL,
    CONSTRAINT privacy_incident_form_recipient_ux UNIQUE (notice_id, submission_id)
);

CREATE INDEX privacy_incident_form_recipient_submission_ix ON kasl.privacy_incident_form_recipient (submission_id);

-- 제공받는 자 목록 ----------
-- 정기·약정 제공을 한 번 적어 두고 처리방침의 "제3자 제공" 절, 회원 동의 항목, 대장의 회차, 본인 열람이 함께 읽는다. 개인정보가 아닌 약정
-- 수준의 사실이다(받는 자의 담당자 연락처는 목록에만 둔다).
-- revision: 제17조 ② 1~5호(받는 자, 연락처, 목적, 항목, 보유 기간, 거부에 따른 불이익)가 바뀌면 오르고 회원 동의 항목 provision-<id>의
--   버전(r<revision>)이 된다. 버전이 시작된 때를 privacy_recipient_revision에 둔다(과거 기준일의 동의 확인).
-- basis_article·basis_item: 근거 조문과 호.
CREATE TABLE kasl.privacy_recipient (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    revision integer NOT NULL,
    name text NOT NULL,
    contact text,
    purpose text NOT NULL,
    items text NOT NULL,
    recipient_retention text,
    basis_article text NOT NULL,
    basis_item integer,
    legal_basis_note text,
    basis_judgement jsonb,
    basis_reason text NOT NULL,
    consent_source text,
    consent_outside_note text,
    refusal_disadvantage text,
    subject_type text,
    delivery text NOT NULL,
    delivery_reason text NOT NULL,
    overseas boolean NOT NULL,
    access_visibility text NOT NULL,
    hidden_basis text,
    started_on date NOT NULL,
    ended_on date,
    end_reason text,
    created_by_name text NOT NULL,
    created_at timestamptz NOT NULL,
    updated_by_name text,
    updated_at timestamptz,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT privacy_recipient_revision_ck CHECK (revision >= 1),
    CONSTRAINT privacy_recipient_name_ck CHECK (char_length(name) BETWEEN 1 AND 200),
    CONSTRAINT privacy_recipient_contact_ck CHECK (char_length(contact) BETWEEN 1 AND 200),
    CONSTRAINT privacy_recipient_purpose_ck CHECK (char_length(purpose) BETWEEN 1 AND 500),
    CONSTRAINT privacy_recipient_items_ck CHECK (char_length(items) BETWEEN 1 AND 500),
    CONSTRAINT privacy_recipient_retention_ck CHECK (char_length(recipient_retention) BETWEEN 1 AND 200),
    CONSTRAINT privacy_recipient_basis_ck CHECK (
        (basis_article = 'A17_1_1' AND basis_item IS NULL)
        OR (basis_article = 'A17_1_2' AND basis_item IN (2, 3, 5, 6, 7))
        OR (basis_article = 'A17_4' AND basis_item IS NULL)
        OR (basis_article = 'A18_2' AND basis_item IN (1, 2, 3, 5, 6, 7, 8, 9, 10))),
    CONSTRAINT privacy_recipient_basis_note_ck CHECK (char_length(legal_basis_note) BETWEEN 1 AND 500),
    CONSTRAINT privacy_recipient_basis_reason_ck CHECK (char_length(basis_reason) BETWEEN 1 AND 500),
    -- 동의 근거면 동의를 받은 곳, 연락처(표준지침 제7조 ③), 보유 기간(제17조 ② 4호)이 꼭 있다
    CONSTRAINT privacy_recipient_consent_ck CHECK (
        ((basis_article = 'A17_1_1') = (consent_source IS NOT NULL))
        AND (consent_source IS NULL OR consent_source IN ('MEMBER_ITEM', 'OUTSIDE'))
        AND ((consent_source = 'OUTSIDE') = (consent_outside_note IS NOT NULL))
        AND (consent_source IS DISTINCT FROM 'MEMBER_ITEM' OR subject_type IS NOT NULL)
        AND (basis_article <> 'A17_1_1' OR (contact IS NOT NULL AND recipient_retention IS NOT NULL))
        AND (basis_article = 'A17_1_1' OR refusal_disadvantage IS NULL)
        AND (consent_outside_note IS NULL OR char_length(consent_outside_note) BETWEEN 1 AND 500)
        AND (refusal_disadvantage IS NULL OR char_length(refusal_disadvantage) BETWEEN 1 AND 500)),
    CONSTRAINT privacy_recipient_subject_type_ck CHECK (char_length(subject_type) BETWEEN 1 AND 50),
    CONSTRAINT privacy_recipient_delivery_ck CHECK (delivery IN ('PER_ROUND', 'CONTINUOUS')
        AND char_length(delivery_reason) BETWEEN 1 AND 500),
    CONSTRAINT privacy_recipient_visibility_ck CHECK (access_visibility IN ('SHOWN', 'HIDDEN')
        AND (access_visibility = 'HIDDEN') = (hidden_basis IS NOT NULL)
        AND (hidden_basis IS NULL OR char_length(hidden_basis) BETWEEN 1 AND 500)),
    CONSTRAINT privacy_recipient_ended_ck CHECK ((ended_on IS NULL OR ended_on >= started_on)
        AND ((ended_on IS NULL) = (end_reason IS NULL))
        AND (end_reason IS NULL OR char_length(end_reason) BETWEEN 1 AND 500))
);

CREATE INDEX privacy_recipient_list_ix ON kasl.privacy_recipient (ended_on DESC NULLS FIRST, id DESC);

-- 버전이 시작된 시각. 과거 기준일에 그날의 버전에 동의한 상태였는지 볼 때 쓴다. 목록 항목과 함께 지운다.
CREATE TABLE kasl.privacy_recipient_revision (
    recipient_id bigint NOT NULL REFERENCES kasl.privacy_recipient (id) ON DELETE CASCADE,
    revision integer NOT NULL,
    effective_at timestamptz NOT NULL,
    PRIMARY KEY (recipient_id, revision)
);

-- 제공 기록·대장 ----------
-- 수사기관 요청(영장·임의제출, 제공·거절·영장 요구), 개인정보 보호법 제18조 ②의 목적 외 이용·제3자 제공, 제17조의 제공(동의 제공, 수집
-- 목적 범위의 제공, 추가적인 제공). 열은 시행령 제15조 1~8호와 표준지침 별지 제6호의 칸(공공기관만 등록하는 개인정보파일의 명칭은 뺀다),
-- 그리고 수사기관 요청의 종류와 본인 열람에 보일지를 적는 칸(request_type, access_visibility, hidden_basis, choice_reason)이다.
-- basis_article·basis_item: 근거 조문과 호. WARRANT(영장) / A17_1_1·A17_4(호 없음) / A17_1_2(2·3·5~7) /
--   A18_2(제18조 ②의 호 1·2·3·5~10. 5~9는 공공기관만 쓸 수 있어 앱이 받지 않는다). 제공했을 때만 있다: 거절하거나 영장을 요구한
--   행은 근거 셋(legal_basis_note도)이 모두 비어 있다. 제18조 ②의 근거는 제공할 때의 것이고, 근거가 없어 주지 않은 것이기 때문이다.
-- legal_basis_note: 근거 조문. 임의제출이거나 2호면 꼭 있다(앱이 지킨다).
-- limitation_request: 받는 자에게 요청한 제한·안전 조치(제18조 ⑤, 표준지침 제8조 ①). 제18조 ②의 제3자 제공을 했으면 꼭 있고, 제17조
--   제공은 선택 칸이다.
-- basis_judgement: 근거를 판단한 답. recipient_id, recipient_revision: 제공받는 자 목록에서 적은 회차가 가리키는 항목과 그때의 버전. 회차의 값은
--   복사해 두어, 목록 항목이 파기되면(끝난 날 + 기록 보관 해 수, 회차가 남지 않았을 때만) 연결만 비운다.
-- series_of: 정기 제공의 회차 잇기. 첫 회차의 id. 첫 회차가 먼저 파기돼도 남은 회차끼리 묶이도록 외래 키를 두지 않는다.
-- 대상 정보주체는 아래의 구역(privacy_provision_scope)과 고정 명단(privacy_provision_subject)에 둔다.
-- access_visibility: 본인 열람에서 보일지(기본값 없음, 숨기면 hidden_basis가 꼭 있다). 제공했을 때만 있다.
CREATE TABLE kasl.privacy_provision (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    hold_id bigint REFERENCES kasl.retention_hold (id) ON DELETE SET NULL,
    requested_on date,
    requester text,
    use_type text NOT NULL,
    status text NOT NULL,
    request_type text,
    recipient_org text NOT NULL,
    recipient_contact text,
    purpose text NOT NULL,
    legal_basis_note text,
    items text NOT NULL,
    provided_on date,
    period_note text,
    form text,
    limitation_request text,
    access_visibility text,
    hidden_basis text,
    choice_reason text,
    closed_at timestamptz,
    created_by bigint,
    created_by_name text NOT NULL,
    created_at timestamptz NOT NULL,
    updated_by_name text,
    updated_at timestamptz,
    version bigint NOT NULL DEFAULT 0,
    series_of bigint,
    basis_article text,
    basis_item integer,
    basis_judgement jsonb,
    recipient_revision integer,
    recipient_id bigint REFERENCES kasl.privacy_recipient (id) ON DELETE SET NULL,
    CONSTRAINT privacy_provision_requester_ck CHECK (char_length(requester) BETWEEN 1 AND 200),
    CONSTRAINT privacy_provision_use_type_ck CHECK (use_type IN ('PURPOSE_OUT_USE', 'THIRD_PARTY')),
    CONSTRAINT privacy_provision_status_ck CHECK (status IN ('PROVIDED', 'WARRANT_REQUESTED', 'REFUSED')),
    CONSTRAINT privacy_provision_request_type_ck CHECK (request_type IN ('WARRANT', 'VOLUNTARY')),
    -- 영장은 수사기관이 영장 없이 요청했을 때만 요구한다
    CONSTRAINT privacy_provision_warrant_requested_ck CHECK (
    status <> 'WARRANT_REQUESTED' OR (request_type IS NOT NULL AND request_type = 'VOLUNTARY')),
    CONSTRAINT privacy_provision_recipient_ck CHECK (char_length(recipient_org) BETWEEN 1 AND 200),
    CONSTRAINT privacy_provision_recipient_contact_ck CHECK (char_length(recipient_contact) BETWEEN 1 AND 200),
    CONSTRAINT privacy_provision_purpose_ck CHECK (char_length(purpose) BETWEEN 1 AND 500),
    CONSTRAINT privacy_provision_basis_ck CHECK ((status = 'PROVIDED') = (basis_article IS NOT NULL)
    AND (basis_article IS NOT NULL OR (basis_item IS NULL AND legal_basis_note IS NULL)) AND (
    basis_article IS NULL
    OR (basis_article IN ('WARRANT', 'A17_1_1', 'A17_4') AND basis_item IS NULL)
    OR (basis_article = 'A17_1_2' AND basis_item IS NOT NULL AND basis_item IN (2, 3, 5, 6, 7))
    OR (basis_article = 'A18_2' AND basis_item IS NOT NULL AND basis_item IN (1, 2, 3, 5, 6, 7, 8, 9, 10)))),
    -- 제17조 제공은 목록에서만 적고(recipient_id, recipient_revision) 제3자 제공·제공함이다
    CONSTRAINT privacy_provision_article17_ck CHECK (
    basis_article NOT IN ('A17_1_1', 'A17_1_2', 'A17_4')
    OR (recipient_revision IS NOT NULL AND use_type = 'THIRD_PARTY' AND status = 'PROVIDED')),
    CONSTRAINT privacy_provision_basis_note_ck CHECK (char_length(legal_basis_note) BETWEEN 1 AND 500),
    CONSTRAINT privacy_provision_items_ck CHECK (char_length(items) BETWEEN 1 AND 500),
    CONSTRAINT privacy_provision_provided_ck CHECK ((status = 'PROVIDED') = (provided_on IS NOT NULL)),
    CONSTRAINT privacy_provision_period_ck CHECK (char_length(period_note) BETWEEN 1 AND 200),
    CONSTRAINT privacy_provision_form_ck CHECK (char_length(form) BETWEEN 1 AND 200),
    CONSTRAINT privacy_provision_limitation_ck CHECK (
    (limitation_request IS NULL OR char_length(limitation_request) BETWEEN 1 AND 500)
    AND (status <> 'PROVIDED' OR basis_article <> 'A18_2' OR use_type <> 'THIRD_PARTY'
        OR limitation_request IS NOT NULL)),
    CONSTRAINT privacy_provision_visibility_ck CHECK ((access_visibility IN ('SHOWN', 'HIDDEN'))
        = (status = 'PROVIDED')
        AND (access_visibility IS NULL OR access_visibility IN ('SHOWN', 'HIDDEN'))
        AND (access_visibility = 'HIDDEN') = (hidden_basis IS NOT NULL)
        AND (hidden_basis IS NULL OR char_length(hidden_basis) BETWEEN 1 AND 500)),
    CONSTRAINT privacy_provision_choice_reason_ck CHECK (char_length(choice_reason) BETWEEN 1 AND 500)
);

CREATE INDEX privacy_provision_list_ix ON kasl.privacy_provision (created_at DESC, id DESC);
CREATE INDEX privacy_provision_hold_ix ON kasl.privacy_provision (hold_id) WHERE hold_id IS NOT NULL;
CREATE INDEX privacy_provision_recipient_ix ON kasl.privacy_provision (recipient_id) WHERE recipient_id IS NOT NULL;

-- 대장 행의 대상 구역. 한 행에 여럿 둔다. 구역은 정보주체 종류 × 고르는 방법이다:
--   PICKED   고른 사람: 찾기로 고른 기록(회원, 폼 제출, 비회원 댓글, 사이트 종류)
--   GROUP    묶음: 종류가 주는 조건(사람이 읽는 요약과 함께)과 명단 기준일. 그날의 명단을 고정하고 등록 때 인원을 남긴다
--   UNLISTED 사이트 기록 밖의 사람: 누구인지와 원본 명단이 있는 곳만(이름·연락처는 받지 않는다)
-- 연결(privacy_provision_subject)은 이미 처리 중인 기록의 id뿐이고 새 정보를 모으지 않는다. 원천 기록이 파기되면
-- 코어의 밤 작업이 종류의 SubjectExistence로 확인해 연결을 지운다. 인원은 구역에 남는다.
CREATE TABLE kasl.privacy_provision_scope (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    provision_id bigint NOT NULL REFERENCES kasl.privacy_provision (id) ON DELETE CASCADE,
    position integer NOT NULL,
    method text NOT NULL,
    subject_type text,
    condition jsonb,
    condition_summary text,
    as_of date,
    description text,
    source_location text,
    count_at_record integer,
    CONSTRAINT privacy_provision_scope_method_ck CHECK (method IN ('PICKED', 'GROUP', 'UNLISTED')),
    CONSTRAINT privacy_provision_scope_type_ck CHECK ((method = 'UNLISTED') = (subject_type IS NULL)),
    CONSTRAINT privacy_provision_scope_group_ck CHECK ((method = 'GROUP')
        = (condition IS NOT NULL AND condition_summary IS NOT NULL AND as_of IS NOT NULL)),
    CONSTRAINT privacy_provision_scope_unlisted_ck CHECK ((method = 'UNLISTED')
        = (description IS NOT NULL AND source_location IS NOT NULL)),
    CONSTRAINT privacy_provision_scope_count_ck CHECK ((method = 'UNLISTED' OR count_at_record IS NOT NULL)
        AND (count_at_record IS NULL OR count_at_record >= 0)),
    CONSTRAINT privacy_provision_scope_summary_ck CHECK (char_length(condition_summary) BETWEEN 1 AND 1000),
    CONSTRAINT privacy_provision_scope_description_ck CHECK (char_length(description) BETWEEN 1 AND 500),
    CONSTRAINT privacy_provision_scope_source_ck CHECK (char_length(source_location) BETWEEN 1 AND 500)
);

CREATE INDEX privacy_provision_scope_provision_ix ON kasl.privacy_provision_scope (provision_id, position);

-- 고정 명단. 원천 기록을 외래 키로 가리키지 않는다(종류가 코어·모듈·사이트에 걸쳐 있다). 정리는 밤 작업이 한다.
CREATE TABLE kasl.privacy_provision_subject (
    scope_id bigint NOT NULL REFERENCES kasl.privacy_provision_scope (id) ON DELETE CASCADE,
    subject_type text NOT NULL,
    subject_id bigint NOT NULL,
    PRIMARY KEY (scope_id, subject_type, subject_id)
);

CREATE INDEX privacy_provision_subject_ix ON kasl.privacy_provision_subject (subject_type, subject_id);

-- 정보주체 요구의 정보주체 기록: 요구한 사람의 회원, 폼 제출, 비회원 댓글 등을 찾기로 고른다.
-- 열람 요구의 "제3자 제공 현황"이 이 기록들에 이어진 대장 행을 모은다. 원천이 파기되면 밤 작업이 지운다.
CREATE TABLE kasl.privacy_request_subject (
    request_id bigint NOT NULL REFERENCES kasl.privacy_request (id) ON DELETE CASCADE,
    subject_type text NOT NULL,
    subject_id bigint NOT NULL,
    PRIMARY KEY (request_id, subject_type, subject_id)
);

CREATE INDEX privacy_request_subject_type_ix ON kasl.privacy_request_subject (subject_type, subject_id);

-- 열람 요구를 결정할 때 "사이트 기록 밖의 사람" 제공 행마다 원본 명단에서 확인한 결과.
-- 대장 행이 먼저 파기돼도 확인 기록은 요구와 함께 남도록 대장을 외래 키로 가리키지 않고 받은 곳을 함께 적는다.
CREATE TABLE kasl.privacy_request_unlisted_check (
    request_id bigint NOT NULL REFERENCES kasl.privacy_request (id) ON DELETE CASCADE,
    provision_id bigint NOT NULL,
    recipient_org text NOT NULL,
    included boolean NOT NULL,
    checked_at timestamptz NOT NULL,
    checked_by_name text NOT NULL,
    PRIMARY KEY (request_id, provision_id),
    CONSTRAINT privacy_request_unlisted_check_recipient_ck CHECK (char_length(recipient_org) BETWEEN 1 AND 200)
);

-- 열람 요구를 결정할 때 원본에서 확인해야 하는 계속 제공 목록 항목(사이트 밖에서 받은 동의, 대상이 사이트 기록 밖의 사람)마다 확인한 결과
-- (privacy_request_unlisted_check와 같은 방식). 목록 항목이 먼저 파기돼도 남게 외래 키 없이 받는 자를 함께 적는다.
CREATE TABLE kasl.privacy_request_recipient_check (
    request_id bigint NOT NULL REFERENCES kasl.privacy_request (id) ON DELETE CASCADE,
    recipient_id bigint NOT NULL,
    recipient_name text NOT NULL,
    included boolean NOT NULL,
    checked_at timestamptz NOT NULL,
    checked_by_name text NOT NULL,
    PRIMARY KEY (request_id, recipient_id),
    CONSTRAINT privacy_request_recipient_check_name_ck CHECK (char_length(recipient_name) BETWEEN 1 AND 200)
);

-- 화면 안내의 남은 기록 ----------

-- 관리자마다 마지막으로 연 내부 관리계획의 버전 (안전성 확보조치 기준 제4조). 새 버전이 시행되면 그 버전을 아직 열지 않은 관리자에게
-- 대시보드 알림 "새 버전(버전 N)이 시행되었습니다. 읽어 주세요."를 한 번 보이고, 그 관리자가 읽기 화면을 열면 사라진다.
-- 버전 번호와 연 시각만 둔다(계정마다 한 행, 열 때마다 바꿔 쓴다). 계정이 지워지면 함께 지운다.
CREATE TABLE kasl.internal_plan_read (
    admin_user_id bigint NOT NULL,
    version integer NOT NULL,
    read_at timestamptz NOT NULL,
    CONSTRAINT internal_plan_read_pk PRIMARY KEY (admin_user_id),
    CONSTRAINT internal_plan_read_user_fk FOREIGN KEY (admin_user_id)
        REFERENCES kasl.admin_user (id) ON DELETE CASCADE
);

-- 대시보드의 사이트 공개 준비.
-- 단계의 완료는 저장하지 않는다(늘 실제 상태에서 센다). 저장하는 것은 아래 두 가지뿐이다.
-- 기본 권한으로 app이 쓰므로 GRANT 없음.

-- [나중에 하기]로 미룬 단계. 사이트 단위라 모든 최고관리자가 같은 목록을 본다. 법정 단계는 앱이 미루지 못하게 막는다.
-- step: 단계의 고정된 이름(LaunchStep.code). deferred_by: 미룬 관리자(관리자 행이 지워지면 비운다).
-- deferred_by_name: 그때 표시 이름(관리자가 지워져도 "누가 미뤘는지"가 남게). 미루기·되돌리기는 감사 기록(launch.step.*)에 남는다.
-- 끝낸 단계의 행은 다음 미루기·되돌리기 때 앱이 지운다.
CREATE TABLE kasl.launch_step_deferral (
    step text PRIMARY KEY,
    deferred_by bigint REFERENCES kasl.admin_user (id) ON DELETE SET NULL,
    deferred_by_name text NOT NULL,
    deferred_at timestamptz NOT NULL,
    CONSTRAINT launch_step_deferral_step_ck CHECK (step ~ '^[a-z][a-z0-9-]{0,63}$'),
    CONSTRAINT launch_step_deferral_name_ck CHECK (char_length(deferred_by_name) BETWEEN 1 AND 200)
);

COMMENT ON CONSTRAINT launch_step_deferral_deferred_by_fkey ON kasl.launch_step_deferral
    IS 'kasl:no-index 단계마다 한 행이라 스무 행 안팎에서 늘지 않는다';

-- 내부 관리계획을 안전성 확보조치 기준 제4조 ① 단서("1만명 미만의 정보주체에 관하여 개인정보를 처리하는 소상공인ㆍ개인ㆍ단체의
-- 경우에는 생략할 수 있다")로 생략한다는 기록. 사이트에 한 행뿐이다(id = 1).
-- entity: 최고관리자가 고른 구분(SMALL_BUSINESS 소상공인 / INDIVIDUAL 개인 / ORGANIZATION 단체).
-- under_ten_thousand: 1만 명 미만임을 확인함(참일 때만 기록한다).
-- recorded_by·recorded_by_name·recorded_at: 고른 관리자와 그때 표시 이름, 고른 시각. 취소하면 행을 지운다.
-- 기록과 취소는 감사 기록(policy.internal-plan.omit, policy.internal-plan.omit-cancel)에 남는다.
-- 사이트에 한 행뿐인 표라(id = 1) smallint로 넘칠 일이 없다
CREATE TABLE kasl.internal_plan_omission (
    id smallint PRIMARY KEY,
    entity text NOT NULL,
    under_ten_thousand boolean NOT NULL,
    recorded_by bigint REFERENCES kasl.admin_user (id) ON DELETE SET NULL,
    recorded_by_name text NOT NULL,
    recorded_at timestamptz NOT NULL,
    CONSTRAINT internal_plan_omission_single_ck CHECK (id = 1),
    CONSTRAINT internal_plan_omission_entity_ck CHECK (entity IN ('SMALL_BUSINESS', 'INDIVIDUAL', 'ORGANIZATION')),
    CONSTRAINT internal_plan_omission_confirmed_ck CHECK (under_ten_thousand),
    CONSTRAINT internal_plan_omission_name_ck CHECK (char_length(recorded_by_name) BETWEEN 1 AND 200)
);

COMMENT ON CONSTRAINT internal_plan_omission_recorded_by_fkey ON kasl.internal_plan_omission
    IS 'kasl:no-index 사이트에 한 행뿐이다';

-- 개인정보 노출 예방 (개인정보 보호법 제34조의2 ①) ----------
-- 기본 권한으로 app이 쓰므로 GRANT 없음.
-- 찾은 값은 어디에도 저장하지 않는다. 종류·등급·건수·명단 여부와 찾은 자리(필드)만 둔다.

-- "개인정보 노출 점검" 목록의 행. 글(대상) 하나에 한 행이다.
-- label: 목록에 보일 제목. 개인정보 패턴을 가린 뒤 200자까지 둔다. top_grade: 행 안의 가장 높은 등급(CERTAIN 확실 / SUSPECT 의심).
-- content_hash: 검사한 글의 키 있는 해시(서버 키에서 파생). "문제없음"으로 처리한 글의 내용이 바뀌었는지 가른다. 글을 되살릴 수 없다.
-- status: OPEN(처리 전) / HIDDEN(가림) / DISMISSED(문제없음) / AUTHOR_EDITED(작성자가 고침, 다시 확인 필요). origin: SCAN(밤마다의 점검) / WRITE_CONFIRM(경고를 보고 그대로 올림).
-- checked_at: 마지막으로 검사한 시각. 한 바퀴를 다 돈 뒤 그 바퀴에서 보지 못한 행(지워졌거나 공개에서 내려간 글)은 지운다.
-- 가린 행은 대상이 가려져 있는 동안 남는다(작성자가 이유를 보고 고칠 수 있게). 밤마다의 점검이 대상과 맞춰, 대상이 없어졌으면 지우고
-- 다른 경로로 다시 보이면 처리 전으로 돌린다. 문제없음 행은 그 글이 그대로인 동안 남아 다시 올리지 않게 한다.
-- hidden_state: [가리기] 전의 대상 상태(모듈이 돌려준 값, 예: 승인 대기 댓글의 PENDING). [되돌리기]는 이 상태로 돌린다.
-- author_edited_at, recheck: 작성자가 가린 글을 고쳐 저장하면 바로 다시 검사하고 상태를 AUTHOR_EDITED로 둔다. 가린 채로 남고, 관리자가
--   확인한 뒤 숨김을 해제하거나 가린 채로 둔다. exposure_finding_item은 가릴 때 찾은 것(자리·종류·건수) 그대로 두고, 다시 검사한 결과는
--   recheck에 같은 모양으로 둔다(찾은 값은 두지 않는다). 고치기 전 원문은 어디에도 남기지 않는다.
-- handled_at: 처리 기한의 기준. 정보통신망법 제44조의3 제2항이 준용하는 제44조의2 제4항에 따라, 관리자는 처음 숨긴 때부터 30일 안에 글마다
--   삭제, 고친 뒤 공개, 숨김 해제 가운데 하나를 정한다. 작성자가 고치거나 관리자가 숨김을 유지해도 바뀌지 않고, 숨김을 해제했다가
--   다시 숨길 때만 새로 적는다.
-- overdue_recorded_at: 기한을 넘긴 것을 밤마다의 점검이 감사 로그에 한 번 남긴 때(거듭 남기지 않게). 숨김을 해제하거나 처리 전으로 돌리면
--   비운다.
-- note: [문제없음]의 이유. 글이 바뀌어 다시 올라오면 비운다(이유는 감사 로그 exposure.dismiss에 남는다).
CREATE TABLE kasl.exposure_finding (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    target_type text NOT NULL,
    target_id bigint NOT NULL,
    label text,
    top_grade text NOT NULL,
    listed boolean NOT NULL,
    content_hash text NOT NULL,
    status text NOT NULL,
    origin text NOT NULL,
    first_found_at timestamptz NOT NULL,
    checked_at timestamptz NOT NULL,
    handled_by bigint,
    handled_by_name text,
    handled_at timestamptz,
    note text,
    hidden_state text,
    version bigint NOT NULL DEFAULT 0,
    author_edited_at timestamptz,
    recheck jsonb,
    overdue_recorded_at timestamptz,
    CONSTRAINT exposure_finding_target_ux UNIQUE (target_type, target_id),
    CONSTRAINT exposure_finding_type_ck CHECK (char_length(target_type) BETWEEN 1 AND 50),
    CONSTRAINT exposure_finding_label_ck CHECK (char_length(label) <= 200),
    CONSTRAINT exposure_finding_grade_ck CHECK (top_grade IN ('CERTAIN', 'SUSPECT')),
    CONSTRAINT exposure_finding_status_ck CHECK (status IN ('OPEN', 'HIDDEN', 'DISMISSED', 'AUTHOR_EDITED')),
    CONSTRAINT exposure_finding_origin_ck CHECK (origin IN ('SCAN', 'WRITE_CONFIRM')),
    CONSTRAINT exposure_finding_note_ck CHECK (char_length(note) <= 500),
    CONSTRAINT exposure_finding_hidden_state_ck CHECK (char_length(hidden_state) <= 50),
    CONSTRAINT exposure_finding_handled_ck CHECK ((status = 'OPEN') = (handled_at IS NULL)),
    CONSTRAINT exposure_finding_author_edit_ck CHECK (
        (status = 'AUTHOR_EDITED') = (author_edited_at IS NOT NULL)
        AND (recheck IS NULL OR jsonb_typeof(recheck) = 'array')),
    -- 숨긴 행에는 기한의 기준인 숨긴 때가 꼭 있고, 넘긴 기록은 숨긴 행에만 있다
    CONSTRAINT exposure_finding_hide_deadline_ck CHECK (
        CASE WHEN status IN ('HIDDEN', 'AUTHOR_EDITED') THEN handled_at IS NOT NULL
             ELSE overdue_recorded_at IS NULL END)
);

CREATE INDEX exposure_finding_status_ix ON kasl.exposure_finding (status, top_grade, id);

-- 행 하나의 종류별 요약. field: 찾은 자리(title, body 등), kind: ExposureKind, grade: 등급, item_count: 건수, listed: 명단인지.
CREATE TABLE kasl.exposure_finding_item (
    finding_id bigint NOT NULL REFERENCES kasl.exposure_finding (id) ON DELETE CASCADE,
    field text NOT NULL,
    kind text NOT NULL,
    grade text NOT NULL,
    item_count integer NOT NULL,
    listed boolean NOT NULL,
    PRIMARY KEY (finding_id, field, kind, grade),
    CONSTRAINT exposure_finding_item_field_ck CHECK (char_length(field) BETWEEN 1 AND 100),
    CONSTRAINT exposure_finding_item_kind_ck CHECK (kind IN ('RESIDENT_NUMBER', 'FOREIGNER_NUMBER', 'PASSPORT_NUMBER',
        'DRIVER_LICENSE', 'CARD_NUMBER', 'ACCOUNT_NUMBER', 'PHONE', 'EMAIL')),
    CONSTRAINT exposure_finding_item_grade_ck CHECK (grade IN ('CERTAIN', 'SUSPECT')),
    CONSTRAINT exposure_finding_item_count_ck CHECK (item_count > 0)
);

-- 허용 값: 기관 대표번호, 후원 계좌 등 공개해도 되는 값.
-- value_sealed: 숫자만 남긴 형태(이메일은 소문자)를 서버의 마스터 키에서 파생한 키로 암호화한 값. 검사할 때 풀어서 비교하고 화면·감사 로그에는
-- 내보내지 않는다. 같은 값이 이미 있는지는 풀어서 비교한다(암호문은 매번 달라 UNIQUE로 막을 수 없다).
-- display: 화면에 보일 가린 형태(끝 4자리만 남김). 주민·외국인등록번호, 여권·운전면허·카드번호로 보이는 값은 받지 않는다.
CREATE TABLE kasl.exposure_allow_value (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    value_sealed text NOT NULL,
    display text NOT NULL,
    description text NOT NULL,
    created_by bigint NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT exposure_allow_value_sealed_ck CHECK (char_length(value_sealed) BETWEEN 1 AND 2000),
    CONSTRAINT exposure_allow_value_display_ck CHECK (char_length(display) BETWEEN 1 AND 254),
    CONSTRAINT exposure_allow_value_description_ck CHECK (char_length(description) BETWEEN 1 AND 200)
);

-- 밤마다의 점검이 어디까지 봤는지(종류마다). last_id: 이 id까지 봤다(0이면 처음부터). rules_version: 검사 규칙의 버전(바뀌면 처음부터).
-- pass_started_at: 지금 바퀴를 시작한 시각. last_pass_finished_at: 마지막으로 한 바퀴를 다 돈 시각.
-- failed_at: 그 종류의 점검이 오류로 멈춘 시각(점검 알림 exposure-scan-failed). 다음 실행이 끝까지 보면 비운다.
CREATE TABLE kasl.exposure_scan_cursor (
    target_type text PRIMARY KEY,
    last_id bigint NOT NULL,
    rules_version integer NOT NULL,
    pass_started_at timestamptz NOT NULL,
    last_pass_finished_at timestamptz,
    failed_at timestamptz,
    CONSTRAINT exposure_scan_cursor_type_ck CHECK (char_length(target_type) BETWEEN 1 AND 50)
);
