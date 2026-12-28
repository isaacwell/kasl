-- AI 모듈 (선택 모듈 kasl-ai).
-- 테이블은 kasl 스키마에 둔다. app·ops의 권한은 부트스트랩의 기본 권한(ALTER DEFAULT PRIVILEGES)이 붙인다.

-- 사용량: 호출 한 번에 한 줄. 보낸 본문과 응답은 두지 않는다: 토큰 수와 프롬프트 버전만 남긴다. 금액은 세지 않는다(한도와 알림은 공급자 콘솔에서 키마다 정한다).
-- status: PENDING(호출 중) → OK / REFUSED(공급자가 거절) / INVALID(출력이 형식에 맞지 않음) / FAILED(호출 실패)
-- profile: 호출이 속한 곳. TASK(단발 작업, 번역 포함) / ADMIN_ASSISTANT / VISITOR_ASSISTANT.
-- continuation: 같은 질문의 도구 호출 반복에서 이어진 호출. 관리자 하루 요청 수에는 질문 하나를 한 번으로 센다.
-- failure: 실패한 호출의 종류(공급자 장애 UNAVAILABLE, 시간 초과 TIMEOUT, 받지 않은 요청 REJECTED, 읽지 못한 응답 MALFORMED,
--          그 키의 사용 한도 QUOTA, 앱 오류 ERROR). 그 키를 쓰는 쪽이 한도에 닿았는지 점검 알림이 이 값을 본다.
CREATE TABLE kasl.ai_usage (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    started_at timestamptz NOT NULL,
    finished_at timestamptz,
    task text NOT NULL,
    prompt_version text NOT NULL,
    provider text NOT NULL,
    model text NOT NULL,
    actor_id bigint,
    status text NOT NULL,
    input_tokens bigint NOT NULL DEFAULT 0,
    output_tokens bigint NOT NULL DEFAULT 0,
    profile text NOT NULL DEFAULT 'TASK',
    continuation boolean NOT NULL DEFAULT false,
    failure text,
    CONSTRAINT ai_usage_profile_ck CHECK (profile IN ('TASK', 'ADMIN_ASSISTANT', 'VISITOR_ASSISTANT')),
    CONSTRAINT ai_usage_status_ck CHECK (status IN ('PENDING', 'OK', 'REFUSED', 'INVALID', 'FAILED')),
    CONSTRAINT ai_usage_tokens_ck CHECK (input_tokens >= 0 AND output_tokens >= 0)
);

CREATE INDEX ai_usage_started_ix ON kasl.ai_usage (started_at);
CREATE INDEX ai_usage_actor_ix ON kasl.ai_usage (actor_id, started_at);
CREATE INDEX ai_usage_profile_ix ON kasl.ai_usage (profile, started_at);

-- 글마다 AI 도움 여부. 글 테이블에 열을 두지 않고 소유자(종류, id)로 잇는다(조회수와 같은 방식).
-- kind: WRITING(작성 보조) / TRANSLATION(AI 번역). 줄이 없으면 도움 없음이다.
CREATE TABLE kasl.ai_assist (
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    kind text NOT NULL,
    marked_at timestamptz NOT NULL,
    PRIMARY KEY (owner_type, owner_id),
    CONSTRAINT ai_assist_kind_ck CHECK (kind IN ('WRITING', 'TRANSLATION'))
);

-- 대화 엔진(관리자 챗봇, 방문자 AI)의 통계. 대화 내용은 개인정보가 섞일 수 있어 저장하지 않는다. 하루·프로필·사건별 횟수만 센다.
-- event: QUESTION(질문을 받음) / LIMIT_VISITOR(방문자별 한도) / LIMIT_CONVERSATION(대화별 한도) /
--        LIMIT_SITE(사이트 한도) / PERSONAL_DATA(개인정보 입력으로 막음) / REFUSED(공급자가 거절) /
--        QUOTA(공급자의 사용 한도) / OFF(꺼져 있음)
CREATE TABLE kasl.ai_assistant_stat (
    day date NOT NULL,
    profile text NOT NULL,
    event text NOT NULL,
    hits bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (day, profile, event),
    CONSTRAINT ai_assistant_stat_profile_ck CHECK (profile IN ('ADMIN_ASSISTANT', 'VISITOR_ASSISTANT')),
    CONSTRAINT ai_assistant_stat_hits_ck CHECK (hits >= 0)
);

-- 관리자 챗봇의 변경 작업 카드에 붙인 일회용 번호. 카드는 서명된 대화 안에 있고, [실행]·[거절]하면 그 번호를 여기에 적어
-- 두 번 쓰지 못하게 한다. 카드의 유효 시간(expires_at)이 지나면 카드 자체를 받지 않으므로 줄은 예약 작업이 지운다.
CREATE TABLE kasl.ai_action_nonce (
    nonce text PRIMARY KEY,
    expires_at timestamptz NOT NULL,
    CONSTRAINT ai_action_nonce_ck CHECK (length(nonce) BETWEEN 16 AND 64)
);

CREATE INDEX ai_action_nonce_expires_ix ON kasl.ai_action_nonce (expires_at);
