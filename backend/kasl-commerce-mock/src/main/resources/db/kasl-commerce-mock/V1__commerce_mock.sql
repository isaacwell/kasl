-- kasl:compatible-with-previous-app: 새 테이블만 추가한다
-- 모의 결제(kasl-commerce-mock)가 기억하는 결제. 개발·테스트 환경에서만 사용한다. 기본 권한으로 app이 사용하므로 GRANT 없음.
-- status: READY(결제창을 염) / AUTHENTICATED(구매자가 결제창에서 승인을 선택함) / PAID(대금이 확정됨) / DECLINED(거절됨)
-- next_refund: 다음 환급 한 번의 결과. NORMAL / REJECTED(거절) / LOST(처리하고 응답을 보내지 않음)
-- refunds: 처리한 환급의 목록. 요청 키, 번호, 금액, 시각
CREATE TABLE kasl.commerce_mock_payment (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    attempt_ref text NOT NULL,
    payment_key text NOT NULL,
    window_key text NOT NULL,
    title text NOT NULL,
    amount bigint NOT NULL,
    return_url text NOT NULL,
    cancel_url text NOT NULL,
    status text NOT NULL,
    scenario text,
    captured_amount bigint,
    installment_months integer,
    approval_number text,
    approved_at timestamptz,
    next_refund text NOT NULL DEFAULT 'NORMAL',
    refunds jsonb NOT NULL DEFAULT '[]'::jsonb,
    site_failure boolean NOT NULL DEFAULT false,
    notice_delay_seconds integer NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL,
    CONSTRAINT commerce_mock_payment_attempt_ux UNIQUE (attempt_ref),
    CONSTRAINT commerce_mock_payment_key_ux UNIQUE (payment_key),
    CONSTRAINT commerce_mock_payment_window_ux UNIQUE (window_key),
    CONSTRAINT commerce_mock_payment_status_ck CHECK (status IN ('READY', 'AUTHENTICATED', 'PAID', 'DECLINED')),
    CONSTRAINT commerce_mock_payment_refund_ck CHECK (next_refund IN ('NORMAL', 'REJECTED', 'LOST')),
    CONSTRAINT commerce_mock_payment_amount_ck
        CHECK (amount > 0 AND (status = 'PAID') = (captured_amount IS NOT NULL) AND captured_amount > 0)
);

-- 모의 결제의 등록 창에서 등록한 결제 수단. 등록마다 행 하나다.
-- status: READY(등록 창을 염) / APPROVED(구매자가 등록함) / DECLINED(등록이 거절됨) / REVOKED(식별값을 폐기함)
-- scenario: 구매자가 선택한 결과. scenario_used: 한 번만 적용하는 결과를 적용했는지
-- skip_charges: 선택한 결과를 적용하기 전에 정상으로 처리할 결제의 수
CREATE TABLE kasl.commerce_mock_enrollment (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    enroll_ref text NOT NULL,
    enroll_key text NOT NULL,
    window_key text NOT NULL,
    credential text NOT NULL,
    title text NOT NULL,
    amount bigint NOT NULL,
    cycle_unit text NOT NULL,
    cycle_count integer NOT NULL,
    return_url text NOT NULL,
    cancel_url text NOT NULL,
    status text NOT NULL,
    scenario text,
    skip_charges integer NOT NULL DEFAULT 0,
    scenario_used boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL,
    CONSTRAINT commerce_mock_enrollment_ref_ux UNIQUE (enroll_ref),
    CONSTRAINT commerce_mock_enrollment_key_ux UNIQUE (enroll_key),
    CONSTRAINT commerce_mock_enrollment_window_ux UNIQUE (window_key),
    CONSTRAINT commerce_mock_enrollment_credential_ux UNIQUE (credential),
    CONSTRAINT commerce_mock_enrollment_status_ck CHECK (status IN ('READY', 'APPROVED', 'DECLINED', 'REVOKED')),
    CONSTRAINT commerce_mock_enrollment_skip_ck CHECK (skip_charges >= 0)
);
