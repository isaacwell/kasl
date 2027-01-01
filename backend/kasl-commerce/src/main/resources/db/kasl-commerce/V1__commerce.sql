-- kasl:compatible-with-previous-app: 새 테이블과 함수만 추가한다
-- 주문·결제 선택 모듈 (kasl-commerce). 기본 권한으로 app이 사용하므로 GRANT 없음.
-- 금액은 원 단위의 bigint다. 돈의 정확성(금액의 불변, 대상마다 유효한 주문 하나, 환급의 상한, 동의 없는 인상의 거부)은 앱의 검사와 별도로
-- 이 파일의 제약과 트리거가 보장한다.
-- 잠금의 순서는 주문 → 결제 → 환급이다.
-- 메일의 번호(mail_id)는 외래 키를 두지 않는다: 발송함의 행은 30일 뒤 삭제된다.

-- 삭제와 불변 열의 변경은 보존 기간이 지난 기록을 파기하는 트랜잭션에서만 허용한다. 그 트랜잭션이 SET LOCAL kasl.commerce_purge = 'on'을 실행한다.
CREATE FUNCTION kasl.commerce_purging() RETURNS boolean
    LANGUAGE sql STABLE
    SET search_path = ''
AS $$
    SELECT coalesce(pg_catalog.current_setting('kasl.commerce_purge', true), '') = 'on'
$$;

CREATE FUNCTION kasl.commerce_reject_delete() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = ''
AS $$
BEGIN
    IF NOT kasl.commerce_purging() THEN
        RAISE EXCEPTION '% 행은 보존 기간이 지난 기록의 파기에서만 삭제할 수 있습니다', TG_TABLE_NAME USING ERRCODE = '23001';
    END IF;
    RETURN OLD;
END
$$;

-- 주문. 금액과 내용은 만든 뒤 변경할 수 없고, 수정하려면 이전 주문을 무효로 하고 새 주문으로 대체한다(replaces_order_id).
-- status: PENDING(구매자의 확인·결제 전) / CONFIRMED(확인됨) / COMPLETED(공급이 끝남) / VOID(확인 전에 끝남)
--   / CANCELLED(확인된 뒤 계약이 해소됨: 주문 전체의 청약철회, 전액 환급)
-- buyer_*·recipient_*: 거래의 상대방과 배송에 필요한 값. 이름과 전화번호는 법령이 요구하지 않아 비어 있을 수 있다. VOID가 되면 계약이 성립하지
--   않았으므로 비우고, 거래 기록을 분리 보관하면(separated_at) 분리한 기록에만 남기고 비운다
-- subject_*: 사이트가 정한 대상(작업, 신청 등). 유효한 주문(PENDING, CONFIRMED, COMPLETED)은 대상마다 하나다. subject_active는 트리거가 상태에서
--   계산한다
-- payable_until: 구매자의 확인·결제를 기다리는 기한. NULL이면 모듈이 기한으로 무효로 하지 않는다
-- subscription_id·cycle_no: 정기 결제의 회차. 첫 주문은 확인할 때 1회차로 연결한다
-- completed_at: 끝난 때(COMPLETED, CANCELLED)
-- followup_*: 확인한 결제를 주문에 반영하는 처리(사이트의 처리 포함)가 실패한 횟수, 마지막 시각과 이유(개인정보 없음)
-- guard_*: 구매자가 결제를 시작할 때 사이트의 확인(OrderGuard)이 끝나지 못한 마지막 시각과 이유. 통과하면 비운다
-- withdrawn: 주문한 회원이 탈퇴함
-- return_cost_*: 구매자가 청약철회로 물건을 반환할 때의 비용(전자상거래법 시행령 제20조 제1호). 청약철회할 수 있는 물건이 있는 주문에는 반드시 있다
--   kind: BUYER_AMOUNT(구매자가 부담하는 금액) / BUYER_METHOD(금액을 미리 정할 수 없어 산정 방법) / SELLER(판매자가 부담)
-- terms_*: 주문에 적용되는 이용약관의 버전과 시행한 때(전자상거래법 제13조 제2항 제9호). 구매자가 주문을 확인할 때 시행 중인 버전이고,
--   회차 주문은 첫 주문의 버전이다. 시행 중인 이용약관이 없었으면 NULL이다
CREATE TABLE kasl.commerce_order (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_number text NOT NULL,
    status text NOT NULL,
    total_amount bigint NOT NULL,
    buyer_name text,
    buyer_email text,
    buyer_phone text,
    recipient_name text,
    recipient_phone text,
    recipient_address text,
    locale text NOT NULL,
    subject_type text,
    subject_ref text,
    subject_active boolean NOT NULL DEFAULT false,
    replaces_order_id bigint REFERENCES kasl.commerce_order (id) ON DELETE SET NULL,
    void_cause text,
    void_reason text,
    voided_by text,
    voided_at timestamptz,
    site_reference text,
    payable_until timestamptz,
    subscription_id bigint,
    cycle_no integer,
    placed_at timestamptz NOT NULL,
    placed_by text NOT NULL,
    confirmed_at timestamptz,
    completed_at timestamptz,
    followup_failures integer NOT NULL DEFAULT 0,
    followup_failed_at timestamptz,
    followup_error text,
    guard_failed_at timestamptz,
    guard_error text,
    withdrawn boolean NOT NULL DEFAULT false,
    separated_at timestamptz,
    return_cost_kind text,
    return_cost_amount bigint,
    return_cost_method text,
    terms_version integer,
    terms_effective_from timestamptz,
    CONSTRAINT commerce_order_number_ux UNIQUE (order_number),
    CONSTRAINT commerce_order_replaces_ux UNIQUE (replaces_order_id),
    CONSTRAINT commerce_order_cycle_ux UNIQUE (subscription_id, cycle_no),
    CONSTRAINT commerce_order_status_ck
        CHECK (status IN ('PENDING', 'CONFIRMED', 'COMPLETED', 'VOID', 'CANCELLED')),
    CONSTRAINT commerce_order_total_ck CHECK (total_amount >= 0),
    CONSTRAINT commerce_order_return_cost_ck
        CHECK (return_cost_kind IN ('BUYER_AMOUNT', 'BUYER_METHOD', 'SELLER')
            AND (return_cost_kind IS NOT DISTINCT FROM 'BUYER_AMOUNT') = (return_cost_amount IS NOT NULL)
            AND (return_cost_kind IS NOT DISTINCT FROM 'BUYER_METHOD') = (return_cost_method IS NOT NULL)
            AND return_cost_amount > 0),
    CONSTRAINT commerce_order_terms_ck CHECK ((terms_version IS NULL) = (terms_effective_from IS NULL)),
    CONSTRAINT commerce_order_subject_ck CHECK ((subject_type IS NULL) = (subject_ref IS NULL)),
    CONSTRAINT commerce_order_subject_length_ck
        CHECK (char_length(subject_type) <= 30 AND char_length(subject_ref) <= 100),
    CONSTRAINT commerce_order_void_ck
        CHECK ((status = 'VOID') = (void_cause IS NOT NULL) AND (status = 'VOID') = (voided_at IS NOT NULL)),
    CONSTRAINT commerce_order_void_cause_ck
        CHECK (void_cause IN ('BY_SITE', 'REPLACED', 'EXPIRED', 'PAYMENT_CANCELLED', 'PAYMENT_FAILED', 'BUYER_LEFT')),
    CONSTRAINT commerce_order_void_person_ck
        CHECK (status <> 'VOID' OR num_nonnulls(buyer_name, buyer_email, buyer_phone, recipient_name,
            recipient_phone, recipient_address) = 0),
    CONSTRAINT commerce_order_buyer_ck
        CHECK (buyer_email IS NOT NULL OR status = 'VOID' OR separated_at IS NOT NULL),
    CONSTRAINT commerce_order_confirmed_ck
        CHECK ((confirmed_at IS NOT NULL) = (status IN ('CONFIRMED', 'COMPLETED', 'CANCELLED'))),
    CONSTRAINT commerce_order_completed_ck
        CHECK ((completed_at IS NOT NULL) = (status IN ('COMPLETED', 'CANCELLED'))),
    CONSTRAINT commerce_order_cycle_ck CHECK (cycle_no >= 1 AND (subscription_id IS NULL OR cycle_no IS NOT NULL)),
    CONSTRAINT commerce_order_followup_ck CHECK (followup_failures >= 0 AND char_length(followup_error) <= 200
        AND char_length(guard_error) <= 200)
);

CREATE UNIQUE INDEX commerce_order_subject_active_ux ON kasl.commerce_order (subject_type, subject_ref)
    WHERE subject_active;
CREATE INDEX commerce_order_subject_ix ON kasl.commerce_order (subject_type, subject_ref)
    WHERE subject_type IS NOT NULL;
CREATE INDEX commerce_order_status_ix ON kasl.commerce_order (status, placed_at);
CREATE INDEX commerce_order_placed_ix ON kasl.commerce_order (placed_at);
CREATE INDEX commerce_order_payable_ix ON kasl.commerce_order (payable_until)
    WHERE status = 'PENDING' AND payable_until IS NOT NULL;

-- 정기 결제로 받은 첫 주문의 조건. 정기 결제 행은 첫 주문을 확인할 때 만들므로 그때까지 여기에 있는 값을 사용한다.
-- regular_amount: 정상 금액. intro_cycles: 첫 주문의 금액(할인, 0원)이 적용되는 회차 수(0이면 첫 주문의 금액이 정상 금액)
-- intro_no_consent: 정상 금액으로 변경하는 데 구매자가 동의하지 않을 때의 처리. END(종료) / KEEP_PRICE(종전 금액을 유지)
CREATE TABLE kasl.commerce_order_recurring (
    order_id bigint PRIMARY KEY REFERENCES kasl.commerce_order (id) ON DELETE CASCADE,
    cycle_unit text NOT NULL,
    cycle_count integer NOT NULL,
    regular_amount bigint NOT NULL,
    intro_cycles integer NOT NULL,
    intro_no_consent text NOT NULL,
    CONSTRAINT commerce_order_recurring_unit_ck CHECK (cycle_unit IN ('MONTH', 'YEAR') AND cycle_count >= 1),
    CONSTRAINT commerce_order_recurring_amount_ck CHECK (regular_amount >= 0 AND intro_cycles >= 0),
    CONSTRAINT commerce_order_recurring_consent_ck CHECK (intro_no_consent IN ('END', 'KEEP_PRICE'))
);

-- 주문의 상품. 내용은 주문할 때의 값을 복사한 것이라 변경할 수 없고, 공급의 시작과 끝, 청약철회를 수락한 수량만 기록한다.
-- supply_terms: 공급 방법과 시기, 용역의 제공 기간. info: [{"labelKey", "value"}] 계약 내용을 적은 문서에 기재하는 상품 정보
-- withdrawal_*: 청약철회를 제한하는 근거(전자상거래법 제17조 제2항)와 구매자에게 알린 문구의 키. withdrawal_days는 약정한 기간(7일 이상)
--   withdrawal_harm_key: 주문 제작 상품에서 회복할 수 없는 중대한 피해가 예상되는 이유(시행령 제21조)
CREATE TABLE kasl.commerce_order_line (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id bigint NOT NULL REFERENCES kasl.commerce_order (id) ON DELETE CASCADE,
    seq integer NOT NULL,
    sales_kind text NOT NULL,
    name text NOT NULL,
    option_text text,
    quantity integer NOT NULL,
    unit_amount bigint NOT NULL,
    site_item_reference text,
    supply_terms text,
    info jsonb NOT NULL DEFAULT '[]',
    withdrawal_rule text NOT NULL,
    withdrawal_limit text,
    withdrawal_notice_key text,
    withdrawal_harm_key text,
    trial_method text,
    withdrawal_days integer NOT NULL,
    supply_started_at timestamptz,
    supplied_at timestamptz,
    withdrawn_quantity integer NOT NULL DEFAULT 0,
    CONSTRAINT commerce_order_line_seq_ux UNIQUE (order_id, seq),
    CONSTRAINT commerce_order_line_kind_ck CHECK (sales_kind IN ('GOODS', 'DIGITAL', 'SERVICE')),
    CONSTRAINT commerce_order_line_amount_ck CHECK (seq >= 1 AND quantity >= 1 AND unit_amount >= 0),
    CONSTRAINT commerce_order_line_withdrawn_ck CHECK (withdrawn_quantity BETWEEN 0 AND quantity),
    CONSTRAINT commerce_order_line_days_ck CHECK (withdrawal_days >= 7),
    CONSTRAINT commerce_order_line_rule_ck CHECK (withdrawal_rule IN ('UNRESTRICTED', 'MADE_TO_ORDER',
        'SERVICE_ONCE_STARTED', 'DIGITAL_ONCE_STARTED', 'CONDITIONAL')),
    CONSTRAINT commerce_order_line_notice_ck
        CHECK ((withdrawal_rule = 'UNRESTRICTED') = (withdrawal_notice_key IS NULL)),
    CONSTRAINT commerce_order_line_harm_ck
        CHECK ((withdrawal_rule = 'MADE_TO_ORDER') = (withdrawal_harm_key IS NOT NULL)),
    CONSTRAINT commerce_order_line_trial_ck
        CHECK ((withdrawal_rule = 'DIGITAL_ONCE_STARTED') = (trial_method IS NOT NULL)),
    CONSTRAINT commerce_order_line_limit_ck
        CHECK ((withdrawal_rule = 'CONDITIONAL') = (withdrawal_limit IS NOT NULL)),
    CONSTRAINT commerce_order_line_supply_ck CHECK (supplied_at >= supply_started_at)
);

-- 배송비, 그 밖의 비용, 할인. amount는 할인도 양수다(합계에서 뺀다)
CREATE TABLE kasl.commerce_order_charge (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id bigint NOT NULL REFERENCES kasl.commerce_order (id) ON DELETE CASCADE,
    seq integer NOT NULL,
    kind text NOT NULL,
    label_key text NOT NULL,
    amount bigint NOT NULL,
    CONSTRAINT commerce_order_charge_seq_ux UNIQUE (order_id, seq),
    CONSTRAINT commerce_order_charge_kind_ck CHECK (kind IN ('SHIPPING', 'EXTRA', 'DISCOUNT')),
    CONSTRAINT commerce_order_charge_amount_ck CHECK (amount >= 0)
);

-- 구매자가 주문 확인 화면에서 확인한 항목과 그때 서버가 내려 준 문구(키, 언어, 해시). 결제에 실패해 다시 확인하면 다시 기록한다.
CREATE TABLE kasl.commerce_order_confirmation (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id bigint NOT NULL REFERENCES kasl.commerce_order (id) ON DELETE CASCADE,
    item text NOT NULL,
    line_id bigint REFERENCES kasl.commerce_order_line (id) ON DELETE CASCADE,
    message_key text NOT NULL,
    text_hash text NOT NULL,
    locale text NOT NULL,
    confirmed_at timestamptz NOT NULL
);

CREATE INDEX commerce_order_confirmation_order_ix ON kasl.commerce_order_confirmation (order_id);
CREATE INDEX commerce_order_confirmation_line_ix ON kasl.commerce_order_confirmation (line_id)
    WHERE line_id IS NOT NULL;

-- 계약 내용을 적은 문서(전자상거래법 제13조 제2항)의 사본. sent_at은 처음 발송된 때이고 청약철회 기간을 계산하는 기준이다.
-- body_text: 구매자의 정보가 있어 거래 기록을 분리 보관하면 비운다. 주문의 separated_at을 먼저 기록해야 비울 수 있다. body_hash는 남긴다
-- seller_address_included: 판매자의 주소가 있는 문서인지. 없으면 청약철회 기간이 시작하지 않는다(제17조 제1항 제2호)
-- 주소가 없는 문서는 사업자 정보를 입력한 뒤 다시 보낼 때 새 문서를 작성하고, 이전 문서는 이력으로 남긴다. 그래서 주문마다
-- 주소가 없는 문서와 주소가 있는 문서가 하나씩까지 있다. 동시에 요청해도 새 문서는 하나다.
-- body_template: 주소가 없는 문서에만 있다. 판매자의 정보가 들어갈 자리를 비워 둔 본문으로, 새 문서의 나머지 내용을 계약한 때와 같게 한다
CREATE TABLE kasl.commerce_contract_document (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id bigint NOT NULL REFERENCES kasl.commerce_order (id) ON DELETE CASCADE,
    body_text text,
    body_template text,
    body_hash text NOT NULL,
    locale text NOT NULL,
    seller_address_included boolean NOT NULL,
    mail_id bigint,
    created_at timestamptz NOT NULL,
    sent_at timestamptz,
    delivery_failed_at timestamptz,
    CONSTRAINT commerce_contract_document_order_uq UNIQUE (order_id, seller_address_included),
    CONSTRAINT commerce_contract_document_template_ck CHECK (body_template IS NULL
        OR (body_text IS NOT NULL AND NOT seller_address_included))
);

CREATE INDEX commerce_contract_document_unsent_ix ON kasl.commerce_contract_document (created_at)
    WHERE sent_at IS NULL;

-- 정기 결제. 첫 주문을 확인할 때 만든다. 기간은 늘 anchor_on에서 계산한다(월말이 밀리지 않게).
-- amount: 지금 적용되는 금액. next_charge_on: 다음 회차를 결제할 날(결제하는 중이거나 끝났으면 NULL)
-- 첫 주문부터 마지막 회차 주문까지는 하나의 계속되는 계약이므로, 파기는 정기 결제가 끝난 뒤 주문 전체를 함께 한다.
-- charge_seed: 회차의 결제마다 업체에 보내는 참조 번호를 계산하는 값. 백업에서 복원한 DB도 같은 회차에 같은 번호를 사용하므로 이미 결제한 회차를 업체의
--   기록으로 구분한다. 복원하면 번호의 순번도 되돌아가므로 id로 계산하면 다른 정기 결제의 결제를 자기 결제로 인정할 수 있다
-- restore_review: 업체에서 발견한 결제를 자동으로 반영할 수 없어 관리자가 확인해야 하는 이유. AMOUNT_MISMATCH(금액이 다름) / REFUNDED(환급한 금액이
--   있음) / MULTIPLE(둘 이상) / ATTEMPTS_EXHAUSTED(회차에 사용할 참조 번호가 남지 않음). restore_review_found는 기록의 금액과 발견한 결제다
-- restore_cleared_cycle_no: 발견한 결제를 업체에서 모두 환급한 것을 확인해 새로 결제하기로 한 회차
-- inquiry_failed_at: 결제하기 전에 업체에 조회하지 못해 결제를 미루기 시작한 때. 조회하면 비운다
-- refund_check_since: 복원 뒤의 다시 적용으로 종료해, 종료할 때의 환급이 실제로 처리되었는지 관리자가 확인해야 하는 때. refund_checked_*: 확인한 때,
--   확인한 사람, 결정(REQUESTED 환급을 요청함 / CONFIRMED 환급할 것이 없음을 확인함)
--   백업할 때 결제 중이던 회차가 있으면 종료한 이유와 관계없이 기록해, 그 결제를 자동으로 취소하지 않고 관리자가 확인하게 한다
-- refund_check_found: 관리자가 확인을 끝낸 회차에서, 종료한 뒤에도 업체에 남아 있는 결제(기록의 금액과 발견한 결제)
CREATE TABLE kasl.commerce_subscription (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    first_order_id bigint NOT NULL REFERENCES kasl.commerce_order (id) ON DELETE CASCADE,
    status text NOT NULL,
    cycle_unit text NOT NULL,
    cycle_count integer NOT NULL,
    amount bigint NOT NULL,
    regular_amount bigint NOT NULL,
    intro_cycles integer NOT NULL,
    intro_no_consent text NOT NULL,
    anchor_on date NOT NULL,
    current_cycle_no integer NOT NULL,
    current_period_start date NOT NULL,
    current_period_end date NOT NULL,
    next_charge_on date,
    charge_failures integer NOT NULL DEFAULT 0,
    next_retry_on date,
    credential_id bigint,
    cancel_choice text,
    cancel_requested_at timestamptz,
    cancel_requested_by text,
    cancel_reason text,
    ended_at timestamptz,
    end_reason text,
    charge_seed text NOT NULL,
    restore_review text,
    restore_review_cycle_no integer,
    restore_review_found jsonb,
    restore_cleared_cycle_no integer,
    inquiry_failed_at timestamptz,
    refund_check_since timestamptz,
    refund_checked_at timestamptz,
    refund_checked_by text,
    refund_check_decision text,
    refund_check_found jsonb,
    created_at timestamptz NOT NULL,
    CONSTRAINT commerce_subscription_first_order_ux UNIQUE (first_order_id),
    CONSTRAINT commerce_subscription_status_ck
        CHECK (status IN ('ACTIVE', 'PAYMENT_FAILED', 'CANCEL_SCHEDULED', 'ENDED')),
    CONSTRAINT commerce_subscription_cycle_ck
        CHECK (cycle_unit IN ('MONTH', 'YEAR') AND cycle_count >= 1 AND current_cycle_no >= 1),
    CONSTRAINT commerce_subscription_amount_ck
        CHECK (amount >= 0 AND regular_amount >= 0 AND intro_cycles >= 0 AND charge_failures >= 0),
    CONSTRAINT commerce_subscription_consent_ck CHECK (intro_no_consent IN ('END', 'KEEP_PRICE')),
    CONSTRAINT commerce_subscription_period_ck CHECK (current_period_end >= current_period_start),
    CONSTRAINT commerce_subscription_cancel_ck CHECK (cancel_choice IN ('PERIOD_END', 'IMMEDIATE_REFUND')),
    CONSTRAINT commerce_subscription_ended_ck CHECK ((status = 'ENDED') = (ended_at IS NOT NULL)
        AND (status = 'ENDED') = (end_reason IS NOT NULL)),
    CONSTRAINT commerce_subscription_end_reason_ck CHECK (end_reason IN ('BUYER_PERIOD_END', 'BUYER_REFUND', 'SELLER',
        'PAYMENT_FAILED', 'NO_CONSENT', 'MEMBER_LEFT', 'WITHDRAWAL')),
    CONSTRAINT commerce_subscription_seed_ck CHECK (char_length(charge_seed) >= 32),
    CONSTRAINT commerce_subscription_review_ck CHECK (
        restore_review IN ('AMOUNT_MISMATCH', 'REFUNDED', 'MULTIPLE', 'ATTEMPTS_EXHAUSTED')
        AND num_nulls(restore_review, restore_review_cycle_no, restore_review_found) IN (0, 3)),
    CONSTRAINT commerce_subscription_refund_check_ck CHECK (
        (refund_check_since IS NULL OR status = 'ENDED')
        AND num_nulls(refund_checked_at, refund_checked_by, refund_check_decision) IN (0, 3)
        AND (refund_checked_at IS NULL OR refund_check_since IS NOT NULL)
        AND (refund_check_found IS NULL OR refund_check_since IS NOT NULL)
        AND refund_check_decision IN ('REQUESTED', 'CONFIRMED'))
);

CREATE INDEX commerce_subscription_credential_ix ON kasl.commerce_subscription (credential_id)
    WHERE credential_id IS NOT NULL;
CREATE INDEX commerce_subscription_charge_ix ON kasl.commerce_subscription (next_charge_on)
    WHERE next_charge_on IS NOT NULL;
CREATE INDEX commerce_subscription_status_ix ON kasl.commerce_subscription (status, id);

-- 백업에서 복원한 것을 감지하고 정기 결제의 자동 결제를 보류하는 상태. 행은 하나다.
-- mark: 다시 적용 기록 파일에 함께 남기는 번호. 파일의 번호와 다르면 DB나 기록 폴더가 과거로 돌아갔거나 없어진 것이다. 이 행은 트랜잭션에서 가장 마지막에
--   잠근다: 정기 결제, 주문, 결제를 잠근 뒤에 잠그므로 서로 기다리지 않는다
-- source: REPLAY(복원 뒤의 다시 적용을 실행함) / MARK(표시가 다름) / PROVIDER(DB에 없는 결제를 업체에서 발견함)
-- lost_since: 복원을 감지하기 직전에 DB에 있던 표시의 시각(marked_at). DB에서 사라진 기록은 이 시각 뒤의 것이다. 알 수 없으면 NULL이다
-- log_until: 다시 적용한 기록 가운데 가장 늦은 시각. adopted_count: 업체의 결제를 반영한 회차의 수
-- detected_at이 있고 released_at이 없으면 보류하는 중이다
CREATE TABLE kasl.commerce_restore_state (
    id boolean PRIMARY KEY DEFAULT true,
    mark bigint NOT NULL DEFAULT 0,
    marked_at timestamptz,
    detected_at timestamptz,
    source text,
    lost_since timestamptz,
    log_until timestamptz,
    adopted_count integer NOT NULL DEFAULT 0,
    released_at timestamptz,
    released_by text,
    CONSTRAINT commerce_restore_state_single_ck CHECK (id),
    CONSTRAINT commerce_restore_state_count_ck CHECK (mark >= 0 AND adopted_count >= 0),
    CONSTRAINT commerce_restore_state_source_ck CHECK (source IN ('REPLAY', 'MARK', 'PROVIDER')),
    CONSTRAINT commerce_restore_state_detected_ck CHECK ((detected_at IS NULL) = (source IS NULL)
        AND (lost_since IS NULL OR detected_at IS NOT NULL)),
    CONSTRAINT commerce_restore_state_released_ck CHECK ((released_at IS NULL) = (released_by IS NULL)
        AND (released_at IS NULL OR detected_at IS NOT NULL))
);

ALTER TABLE kasl.commerce_order ADD CONSTRAINT commerce_order_subscription_fk
    FOREIGN KEY (subscription_id) REFERENCES kasl.commerce_subscription (id) ON DELETE SET NULL;

-- 정기 결제에 다시 사용하는 결제 수단의 식별값(결제대행 업체가 발급한 값. 카드 번호가 아니다). sealed_value는 서버 키로 암호화한 값이고 폐기하면
-- 표시용 이름(display_label)과 함께 비운다.
-- 첫 주문의 결제 전에는 subscription_id가 비어 있다. launch_token_hash: 등록 창으로 가는 주소와 복귀 주소의 토큰의 해시
-- status: PENDING(등록 창으로 이동) / COMPLETING(업체에 식별값의 발급을 요청하는 중) / ACTIVE / FAILED / REVOKED
-- completing_at: 발급을 요청한 때. 같은 등록의 복귀가 동시에 도착해도 COMPLETING으로 변경한 요청만 업체를 호출하고, 앱이 종료되어 끝나지 않은 요청을
--   이 시각으로 구분한다
CREATE TABLE kasl.commerce_payment_credential (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    provider text NOT NULL,
    owner_order_id bigint NOT NULL REFERENCES kasl.commerce_order (id) ON DELETE CASCADE,
    subscription_id bigint REFERENCES kasl.commerce_subscription (id) ON DELETE CASCADE,
    enroll_ref text NOT NULL,
    launch_token_hash text,
    status text NOT NULL,
    sealed_value text,
    display_label text,
    failure_category text,
    failure_code text,
    failure_text text,
    created_at timestamptz NOT NULL,
    completing_at timestamptz,
    activated_at timestamptz,
    revoke_requested_at timestamptz,
    revoked_at timestamptz,
    revoke_failures integer NOT NULL DEFAULT 0,
    CONSTRAINT commerce_payment_credential_enroll_ux UNIQUE (enroll_ref),
    CONSTRAINT commerce_payment_credential_token_ux UNIQUE (launch_token_hash),
    CONSTRAINT commerce_payment_credential_status_ck CHECK (status IN ('PENDING', 'COMPLETING', 'ACTIVE', 'FAILED', 'REVOKED')),
    CONSTRAINT commerce_payment_credential_completing_ck CHECK (status <> 'COMPLETING' OR completing_at IS NOT NULL),
    CONSTRAINT commerce_payment_credential_value_ck CHECK (status <> 'ACTIVE' OR sealed_value IS NOT NULL),
    CONSTRAINT commerce_payment_credential_revoked_ck
        CHECK ((status = 'REVOKED') = (revoked_at IS NOT NULL) AND (status <> 'REVOKED'
            OR (sealed_value IS NULL AND display_label IS NULL))),
    CONSTRAINT commerce_payment_credential_failures_ck CHECK (revoke_failures >= 0)
);

-- 정기 결제마다 결제에 사용하는 식별값은 하나다. 폐기를 요청한 값은 결제에 사용하지 않으므로 세지 않는다.
CREATE UNIQUE INDEX commerce_payment_credential_active_ux ON kasl.commerce_payment_credential (subscription_id)
    WHERE status = 'ACTIVE' AND revoke_requested_at IS NULL;
-- 첫 주문을 확인하기 전에는 정기 결제가 없으므로 주문마다 하나다.
CREATE UNIQUE INDEX commerce_payment_credential_order_active_ux ON kasl.commerce_payment_credential (owner_order_id)
    WHERE status = 'ACTIVE' AND subscription_id IS NULL AND revoke_requested_at IS NULL;
CREATE INDEX commerce_payment_credential_subscription_ix ON kasl.commerce_payment_credential (subscription_id)
    WHERE subscription_id IS NOT NULL;
CREATE INDEX commerce_payment_credential_order_ix ON kasl.commerce_payment_credential (owner_order_id);
CREATE INDEX commerce_payment_credential_revoke_ix ON kasl.commerce_payment_credential (revoke_requested_at)
    WHERE revoke_requested_at IS NOT NULL AND revoked_at IS NULL;

ALTER TABLE kasl.commerce_subscription ADD CONSTRAINT commerce_subscription_credential_fk
    FOREIGN KEY (credential_id) REFERENCES kasl.commerce_payment_credential (id) ON DELETE SET NULL;

-- 결제 시도. 금액은 만들 때 주문의 총금액을 복사하고 변경할 수 없다. 0원 주문에는 행이 없다. 나누어 결제하지 않으므로 part_no는 항상 1이다.
-- origin: CHECKOUT(구매자가 결제창에서) / RECURRING(저장한 결제 수단으로 서버가)
-- status: READY(결제창으로 이동) / CONFIRMING(확정을 요청함) / PAID / FAILED / UNKNOWN(결과를 알 수 없음) / EXPIRED(주문의 대체·무효)
-- captured_amount: 업체에서 확인한 결제 금액. 시도의 금액과 다르거나 끝난 시도에서 발견한 결제를 전액 취소할 때 환급의 상한이다. 그런 결제의 상태는
--   PAID가 아니다
-- refunded_amount·refund_pending_amount: 환급한 금액과 요청 중인 금액의 합. 환급 행의 트리거만 변경한다
-- provider_payment_id: 업체가 발급한 번호. 형식을 해석하지 않고 대소문자를 구분한다. 업체에서 확인하기 전의 값은 복귀 요청에서 읽은 것이라 다른 결제의
--   번호와 같을 수 있다
-- settles_by: 이 시각이 지나면 이 시도로 대금이 새로 확정될 수 없다. closed_at: 그 뒤의 조회로 결제가 없음을 확인해 닫은 때
-- next_check_at: 업체에 다시 조회할 시각. NULL이면 조회할 일이 없다
-- failure_text: 구매자에게 표시할 수 있는 이유(일반 텍스트)
-- cycle_attempt_no: 정기 결제의 회차에서 몇 번째 참조 번호를 사용한 시도인지. 한 번 사용한 번호는 다시 사용하지 않는다. 회차의 결제가 아니면 NULL이다
-- restored_at: 백업에서 복원한 뒤 업체에서 발견해 반영한 때. 구매자가 이미 받은 결제 완료 이메일을 다시 보내지 않는 데 사용한다
CREATE TABLE kasl.commerce_payment (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id bigint NOT NULL REFERENCES kasl.commerce_order (id) ON DELETE CASCADE,
    part_no integer NOT NULL DEFAULT 1,
    origin text NOT NULL,
    provider text NOT NULL,
    attempt_ref text NOT NULL,
    launch_token_hash text,
    status text NOT NULL,
    amount bigint NOT NULL,
    captured_amount bigint,
    refunded_amount bigint NOT NULL DEFAULT 0,
    refund_pending_amount bigint NOT NULL DEFAULT 0,
    partially_refundable boolean,
    method_kind text,
    installment_months integer,
    provider_payment_id text,
    approved_at timestamptz,
    approval_number text,
    failure_category text,
    failure_code text,
    failure_text text,
    credential_id bigint REFERENCES kasl.commerce_payment_credential (id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL,
    confirm_started_at timestamptz,
    settles_by timestamptz NOT NULL,
    closed_at timestamptz,
    next_check_at timestamptz,
    last_checked_at timestamptz,
    check_count integer NOT NULL DEFAULT 0,
    cycle_attempt_no integer,
    restored_at timestamptz,
    CONSTRAINT commerce_payment_attempt_ux UNIQUE (attempt_ref),
    CONSTRAINT commerce_payment_cycle_attempt_ck
        CHECK (cycle_attempt_no BETWEEN 1 AND 10 AND (cycle_attempt_no IS NULL OR origin = 'RECURRING')),
    CONSTRAINT commerce_payment_token_ux UNIQUE (launch_token_hash),
    CONSTRAINT commerce_payment_id_order_ux UNIQUE (id, order_id),
    CONSTRAINT commerce_payment_origin_ck CHECK (origin IN ('CHECKOUT', 'RECURRING')),
    CONSTRAINT commerce_payment_status_ck
        CHECK (status IN ('READY', 'CONFIRMING', 'PAID', 'FAILED', 'UNKNOWN', 'EXPIRED')),
    CONSTRAINT commerce_payment_amount_ck CHECK (amount > 0 AND captured_amount > 0 AND part_no = 1),
    CONSTRAINT commerce_payment_paid_amount_ck
        CHECK (status <> 'PAID' OR captured_amount IS NULL OR captured_amount = amount),
    CONSTRAINT commerce_payment_refund_ck CHECK (refunded_amount >= 0 AND refund_pending_amount >= 0
        AND refunded_amount + refund_pending_amount <= coalesce(captured_amount, amount)),
    CONSTRAINT commerce_payment_refund_paid_ck CHECK (refunded_amount + refund_pending_amount = 0 OR status = 'PAID'
        OR captured_amount IS NOT NULL),
    CONSTRAINT commerce_payment_check_ck CHECK (check_count >= 0)
);

-- 주문마다 확정하는 중이거나 결제된 시도는 하나다: 두 탭에서 결제해도 두 번째는 확정을 시작하지 못한다.
CREATE UNIQUE INDEX commerce_payment_live_ux ON kasl.commerce_payment (order_id, part_no)
    WHERE status IN ('CONFIRMING', 'UNKNOWN', 'PAID');
-- 업체의 결제 하나는 결제 하나로만 인정한다. 확인하기 전의 번호까지 고유하게 하면, 다른 결제의 번호를 넣은 복귀 요청이 그 결제의 저장을 방해할 수 있다.
CREATE UNIQUE INDEX commerce_payment_provider_id_ux ON kasl.commerce_payment (provider, provider_payment_id)
    WHERE provider_payment_id IS NOT NULL AND (status = 'PAID' OR captured_amount IS NOT NULL);
CREATE INDEX commerce_payment_provider_id_ix ON kasl.commerce_payment (provider, provider_payment_id)
    WHERE provider_payment_id IS NOT NULL;
CREATE INDEX commerce_payment_order_ix ON kasl.commerce_payment (order_id);
CREATE INDEX commerce_payment_credential_ix ON kasl.commerce_payment (credential_id) WHERE credential_id IS NOT NULL;
CREATE INDEX commerce_payment_check_ix ON kasl.commerce_payment (next_check_at) WHERE next_check_at IS NOT NULL;

-- 청약철회의 신청. declared_on: 청약철회를 한 날(화면은 신청한 날, 서면은 보낸 날. 전자상거래법 제17조 제4항). refund_due_on: 환급 기한(제18조 제2항)
-- ground: CHANGE_OF_MIND(단순 변심) / NOT_AS_AGREED(표시·광고나 계약과 다름, 제17조 제3항). known_on: 다른 사실을 안 날
-- contact_*: 거래 기록을 분리 보관한 뒤의 신청에서 처리 결과를 알릴 연락처
-- 철회한 상품과 수량, 상품마다의 결과는 commerce_withdrawal_item에 있다. ACCEPTED는 하나라도 수락한 것이고, 모두 거절하면 REJECTED이다
-- refund_due_on: 물건과 그 밖의 상품을 함께 철회하면 그 밖의 상품의 기한(이른 쪽)이다. 물건은 돌려받은 날부터 따로 계산한다
-- accepted_refund_amount: 수락한 환급액. 환급이 실패한 뒤 금액을 정정하면 정정한 총액
-- shortfall_*: 수락한 상품의 대금보다 적게 환급할 때의 근거와 이유(제18조 제8항·제9항). 금액을 정정하면서 새 근거를 선택하면 함께 변경한다
-- accepted_ground: 수락한 근거. 다르다는 신청을 일반 청약철회로 수락하면 ground와 다르고, 그 이유가 accepted_ground_reason이다(반환 비용을 부담하는 사람이
--   제18조 제9항과 제10항으로 다르다)
-- request_notified_at·cancel_notified_at: 접수와 신청 취소를 사이트의 처리에 전달한 때. followup_*: 그 전달이 실패한 횟수, 시각, 이유
-- closed_at: 환급까지 끝난 때
CREATE TABLE kasl.commerce_withdrawal (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id bigint NOT NULL REFERENCES kasl.commerce_order (id) ON DELETE CASCADE,
    ground text NOT NULL,
    detail text,
    channel text NOT NULL,
    registered_by text NOT NULL,
    declared_on date NOT NULL,
    known_on date,
    received_at timestamptz NOT NULL,
    status text NOT NULL,
    returned_on date,
    refund_due_on date,
    accepted_refund_amount bigint,
    accepted_ground text,
    accepted_ground_reason text,
    shortfall_basis text,
    shortfall_reason text,
    decided_by text,
    decided_at timestamptz,
    closed_at timestamptz,
    contact_name text,
    contact_email text,
    request_notified_at timestamptz,
    cancel_notified_at timestamptz,
    followup_failures integer NOT NULL DEFAULT 0,
    followup_failed_at timestamptz,
    followup_error text,
    CONSTRAINT commerce_withdrawal_ground_ck CHECK (ground IN ('CHANGE_OF_MIND', 'NOT_AS_AGREED')),
    CONSTRAINT commerce_withdrawal_channel_ck CHECK (channel IN ('SCREEN', 'EMAIL', 'POST', 'PHONE', 'OTHER')),
    CONSTRAINT commerce_withdrawal_status_ck
        CHECK (status IN ('REQUESTED', 'ACCEPTED', 'REJECTED', 'CANCELLED_BY_BUYER')),
    CONSTRAINT commerce_withdrawal_amount_ck
        CHECK (accepted_refund_amount >= 0 AND (status = 'ACCEPTED') = (accepted_refund_amount IS NOT NULL)),
    CONSTRAINT commerce_withdrawal_accepted_ground_ck
        CHECK (accepted_ground IN ('CHANGE_OF_MIND', 'NOT_AS_AGREED')
            AND (status = 'ACCEPTED') = (accepted_ground IS NOT NULL)
            AND (ground = 'NOT_AS_AGREED' OR accepted_ground IS DISTINCT FROM 'NOT_AS_AGREED')
            AND (accepted_ground_reason IS NOT NULL)
                = (ground = 'NOT_AS_AGREED' AND accepted_ground IS NOT DISTINCT FROM 'CHANGE_OF_MIND')),
    CONSTRAINT commerce_withdrawal_shortfall_ck CHECK (shortfall_basis IN ('PARTIAL_USE', 'RETURN_COST_AGREED',
        'INITIAL_SHIPPING', 'OTHER') AND (shortfall_basis <> 'OTHER' OR shortfall_reason IS NOT NULL)),
    CONSTRAINT commerce_withdrawal_decided_ck
        CHECK (status = 'REQUESTED' OR status = 'CANCELLED_BY_BUYER' OR decided_at IS NOT NULL),
    CONSTRAINT commerce_withdrawal_followup_ck CHECK (followup_failures >= 0 AND char_length(followup_error) <= 200)
);

CREATE INDEX commerce_withdrawal_order_ix ON kasl.commerce_withdrawal (order_id);
CREATE INDEX commerce_withdrawal_status_ix ON kasl.commerce_withdrawal (status, received_at);

-- 청약철회한 상품과 수량, 처리한 결과. quantity: 신청한 수량. accepted_quantity: 수락한 수량(처리하기 전과 신청을 취소한 뒤에는 비어 있다). 나머지는 거절한 수량이다
-- reject_*: 거절한 근거와 이유. 상품마다 근거를 확인한다(전자상거래법 제17조 제2항)
-- reject_ordinary_*: 표시·계약과 다르지 않다고 거절(AS_AGREED)할 때, 일반 청약철회도 할 수 없는 근거와 이유. 기간이 지난 신청이면 이유가 없을 수 있다
-- 처리하는 중인 수량과 수락한 수량의 합계는 주문한 수량을 넘지 않는다(주문 행을 잠그고 확인하고, 추가할 때 트리거가 다시 확인한다)
CREATE TABLE kasl.commerce_withdrawal_item (
    withdrawal_id bigint NOT NULL REFERENCES kasl.commerce_withdrawal (id) ON DELETE CASCADE,
    line_id bigint NOT NULL REFERENCES kasl.commerce_order_line (id) ON DELETE CASCADE,
    quantity integer NOT NULL,
    accepted_quantity integer,
    reject_basis text,
    reject_reason text,
    reject_ordinary_basis text,
    reject_ordinary_reason text,
    PRIMARY KEY (withdrawal_id, line_id),
    CONSTRAINT commerce_withdrawal_item_quantity_ck
        CHECK (quantity >= 1 AND (accepted_quantity IS NULL OR accepted_quantity BETWEEN 0 AND quantity)),
    CONSTRAINT commerce_withdrawal_item_reject_ck
        CHECK ((accepted_quantity IS NOT NULL AND accepted_quantity < quantity) = (reject_basis IS NOT NULL)
            AND (reject_basis IS NULL) = (reject_reason IS NULL)),
    CONSTRAINT commerce_withdrawal_item_reject_basis_ck CHECK (reject_basis IN ('PERIOD_PASSED', 'DAMAGED_BY_BUYER',
        'USED', 'TIME_PASSED', 'PACKAGE_OPENED', 'SUPPLY_STARTED', 'MADE_TO_ORDER', 'AS_AGREED')),
    CONSTRAINT commerce_withdrawal_item_ordinary_ck
        CHECK ((reject_basis IS NOT DISTINCT FROM 'AS_AGREED') = (reject_ordinary_basis IS NOT NULL)
            AND (reject_ordinary_basis IS NOT DISTINCT FROM 'PERIOD_PASSED'
                OR (reject_ordinary_basis IS NULL) = (reject_ordinary_reason IS NULL))),
    CONSTRAINT commerce_withdrawal_item_ordinary_basis_ck CHECK (reject_ordinary_basis IN ('PERIOD_PASSED',
        'DAMAGED_BY_BUYER', 'USED', 'TIME_PASSED', 'PACKAGE_OPENED', 'SUPPLY_STARTED', 'MADE_TO_ORDER'))
);

CREATE INDEX commerce_withdrawal_item_line_ix ON kasl.commerce_withdrawal_item (line_id);

-- 환급. 업체를 거치지 않은 환급의 기록도 어느 결제의 환급인지 가리킨다: 상한을 결제 행이 보장한다.
-- request_key: 업체에 보내는 중복 방지 키. 같은 환급을 다시 요청할 때 변경하지 않는다
-- origin: module(이 모듈이 요청) / provider-side(업체의 관리 화면에서 직접 취소) / manual(업체를 거치지 않음) / auto-cancel(인정하지 않는 결제의 자동 취소)
-- completed_at: 환급한 때. applied_at: 주문에 반영하고 사이트의 처리를 호출한 때. followup_*: 그 반영이 실패한 횟수, 시각, 이유
-- delay_interest: 기한이 지나 환급 금액과 별도로 지급해야 하는 지연배상금. 누적 환급액에 포함하지 않는다. delay_interest_paid_on·delay_interest_method: 지급한
--   날과 방법(계좌번호는 저장하지 않는다). 지급한 사실을 기록한 뒤에는 변경하지 않는다. 거래 기록을 분리하면
--   지급한 방법은 분리한 기록에만 남긴다
-- due_on: 법정 기한. goods_amount·goods_due_on: 물건과 그 밖의 상품을 함께 철회한 환급에서 물건의 대금과 그 기한(돌려받은 날부터 센다. 돌려받지
--   않았으면 NULL). 이때 due_on은 나머지 금액의 기한이다
-- dismissed_*: 실패한 환급을 환급하지 않기로 하고 끝낸 때, 처리한 사람, 이유. 끝낸 환급은 다시 요청하지 않는다
-- corrected_*: 법에 따라 돌려주어야 하는 환급이 실패해 금액을 정정한 때, 처리한 사람, 금액, 근거, 이유. 정정하기 전의 금액은 amount이고
--   corrected_amount는 정정한 뒤 더 환급하기로 한 금액이다(서로 대신하는 실패한 환급을 함께 닫으면 모두 같은 값이므로 amount보다 적지 않을 수 있다).
--   더 환급할 금액은 새 환급이 이어받고, corrected_successor_id가 그 환급이다(더 환급할 금액이 없으면 NULL). corrected_from은 정정하기 전의 환급
--   총액이고 corrected_refunded는 그때까지 환급한 금액이므로, 정정한 총액은 corrected_refunded와 corrected_amount의 합이다
-- calculation: 정기 결제를 바로 종료할 때의 환급액 계산(기간의 일수, 이용한 일수, 적용한 선택)
-- provider_match: 업체의 관리 화면에서 한 환급을 어느 실패한 환급에서 제외했는지. SINGLE(실패한 환급이 하나뿐임) / ORDERED(여러 환급이 실패해 기한이 빠른
--   것부터 제외함. 추정이다) / CONFIRMED(관리자가 같은 환급으로 확인함) / UNMATCHED(제외할 환급이 없었음). 한 금액은 한 환급에서만 제외한다
-- provider_first_id: 업체의 환급 한 건을 여러 행으로 나누어 기록했으면 그 첫 행. 첫 행은 NULL이다. 구매자에게는 나누기 전의 금액으로 한 번만 알린다
-- provider_confirmed_for: 관리자가 같은 환급으로 확인한 실패한 환급. 그 환급보다 먼저 기록한 행이어도 그 환급에서 제외한다
-- restore_matched_at: 백업에서 복원한 뒤, 같은 금액의 환급이 업체에 이미 있어 복원 전에 처리한 환급으로 확인하고 다시 요청하지 않은 때
CREATE TABLE kasl.commerce_refund (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id bigint NOT NULL,
    order_id bigint NOT NULL REFERENCES kasl.commerce_order (id) ON DELETE CASCADE,
    withdrawal_id bigint REFERENCES kasl.commerce_withdrawal (id) ON DELETE CASCADE,
    reason_kind text NOT NULL,
    reason_text text,
    amount bigint NOT NULL,
    status text NOT NULL,
    request_key text NOT NULL,
    provider_refund_id text,
    origin text NOT NULL,
    manual_method text,
    actor text NOT NULL,
    due_on date,
    goods_amount bigint,
    goods_due_on date,
    delay_interest bigint,
    delay_interest_paid_on date,
    delay_interest_method text,
    calculation jsonb,
    requested_at timestamptz NOT NULL,
    completed_at timestamptz,
    applied_at timestamptz,
    failure_category text,
    failure_text text,
    dismissed_at timestamptz,
    dismissed_by text,
    dismissed_reason text,
    corrected_at timestamptz,
    corrected_by text,
    corrected_amount bigint,
    corrected_basis text,
    corrected_reason text,
    corrected_from bigint,
    corrected_refunded bigint,
    corrected_successor_id bigint REFERENCES kasl.commerce_refund (id),
    next_check_at timestamptz,
    check_count integer NOT NULL DEFAULT 0,
    followup_failures integer NOT NULL DEFAULT 0,
    followup_failed_at timestamptz,
    followup_error text,
    restore_matched_at timestamptz,
    provider_match text,
    provider_first_id bigint REFERENCES kasl.commerce_refund (id),
    provider_confirmed_for bigint REFERENCES kasl.commerce_refund (id),
    CONSTRAINT commerce_refund_provider_match_ck CHECK (
        provider_match IN ('SINGLE', 'ORDERED', 'CONFIRMED', 'UNMATCHED')
        AND (origin = 'provider-side') = (provider_match IS NOT NULL)
        AND (provider_first_id IS NULL OR provider_match IS NOT NULL)
        AND (provider_match IS NOT DISTINCT FROM 'CONFIRMED') = (provider_confirmed_for IS NOT NULL)),
    CONSTRAINT commerce_refund_matched_ck CHECK (restore_matched_at IS NULL OR status = 'SUCCEEDED'),
    CONSTRAINT commerce_refund_payment_fk FOREIGN KEY (payment_id, order_id)
        REFERENCES kasl.commerce_payment (id, order_id) ON DELETE CASCADE,
    CONSTRAINT commerce_refund_request_ux UNIQUE (request_key),
    CONSTRAINT commerce_refund_reason_ck CHECK (reason_kind IN ('WITHDRAWAL', 'MISMATCH', 'SUPPLY_IMPOSSIBLE',
        'MINOR_CANCEL', 'AGREEMENT', 'AUTO_CANCEL', 'PAYMENT_CANCEL', 'SUBSCRIPTION_CANCEL', 'OTHER')),
    CONSTRAINT commerce_refund_amount_ck CHECK (amount > 0 AND delay_interest >= 0),
    CONSTRAINT commerce_refund_goods_ck CHECK (goods_amount BETWEEN 1 AND amount
        AND (goods_due_on IS NULL OR goods_amount IS NOT NULL)),
    CONSTRAINT commerce_refund_corrected_ck CHECK (
        (corrected_at IS NOT NULL) = (status = 'FAILED' AND failure_category IS NOT DISTINCT FROM 'CORRECTED')
        AND num_nulls(corrected_at, corrected_by, corrected_amount, corrected_basis, corrected_reason, corrected_from,
            corrected_refunded) IN (0, 7)
        AND corrected_amount >= 0 AND corrected_refunded >= 0 AND corrected_from > corrected_refunded + corrected_amount
        AND (corrected_successor_id IS NULL OR (corrected_at IS NOT NULL AND corrected_amount > 0)) AND char_length(corrected_reason) <= 500
        AND corrected_basis IN ('ENTRY_MISTAKE', 'PARTIAL_USE', 'RETURN_COST_AGREED', 'INITIAL_SHIPPING', 'OTHER',
            'SUPPLIED', 'AGREED_WITH_BUYER', 'REFUNDED_BEFORE_RESTORE')),
    CONSTRAINT commerce_refund_dismissed_ck CHECK (
        (dismissed_at IS NOT NULL) = (status = 'FAILED' AND failure_category IS NOT DISTINCT FROM 'DISMISSED')
        AND (dismissed_at IS NULL) = (dismissed_by IS NULL) AND (dismissed_at IS NULL) = (dismissed_reason IS NULL)
        AND char_length(dismissed_reason) <= 500),
    CONSTRAINT commerce_refund_status_ck CHECK (status IN ('REQUESTED', 'SUCCEEDED', 'FAILED', 'UNKNOWN')),
    CONSTRAINT commerce_refund_origin_ck CHECK (origin IN ('module', 'provider-side', 'manual', 'auto-cancel')),
    CONSTRAINT commerce_refund_manual_ck CHECK ((origin = 'manual') = (manual_method IS NOT NULL)
        AND (origin NOT IN ('manual', 'provider-side') OR status = 'SUCCEEDED')),
    CONSTRAINT commerce_refund_completed_ck CHECK ((status = 'SUCCEEDED') = (completed_at IS NOT NULL)),
    CONSTRAINT commerce_refund_delay_paid_ck CHECK ((delay_interest_paid_on IS NULL) = (delay_interest_method IS NULL)
        AND (delay_interest_paid_on IS NULL OR (status = 'SUCCEEDED' AND coalesce(delay_interest, 0) > 0))
        AND char_length(delay_interest_method) <= 200),
    CONSTRAINT commerce_refund_applied_ck CHECK (applied_at IS NULL OR status = 'SUCCEEDED'),
    CONSTRAINT commerce_refund_followup_ck
        CHECK (check_count >= 0 AND followup_failures >= 0 AND char_length(followup_error) <= 200)
);

-- 결제마다 진행 중인 환급은 하나다: 응답을 받지 못한 환급이 처리되었는지를 업체의 누적 환급액으로 판별할 수 있다.
CREATE UNIQUE INDEX commerce_refund_open_ux ON kasl.commerce_refund (payment_id)
    WHERE status IN ('REQUESTED', 'UNKNOWN');
CREATE INDEX commerce_refund_payment_ix ON kasl.commerce_refund (payment_id);
CREATE INDEX commerce_refund_order_ix ON kasl.commerce_refund (order_id);
CREATE INDEX commerce_refund_withdrawal_ix ON kasl.commerce_refund (withdrawal_id) WHERE withdrawal_id IS NOT NULL;
CREATE INDEX commerce_refund_successor_ix ON kasl.commerce_refund (corrected_successor_id)
    WHERE corrected_successor_id IS NOT NULL;
CREATE INDEX commerce_refund_provider_first_ix ON kasl.commerce_refund (provider_first_id)
    WHERE provider_first_id IS NOT NULL;
CREATE INDEX commerce_refund_provider_confirmed_ix ON kasl.commerce_refund (provider_confirmed_for)
    WHERE provider_confirmed_for IS NOT NULL;
CREATE INDEX commerce_refund_check_ix ON kasl.commerce_refund (next_check_at) WHERE next_check_at IS NOT NULL;
CREATE INDEX commerce_refund_unapplied_ix ON kasl.commerce_refund (completed_at)
    WHERE status = 'SUCCEEDED' AND applied_at IS NULL;

-- 백업 뒤에 기록한 직접 환급 가운데, 복원한 DB에 아직 적용하지 못한 것. 결제가 확인되지 않았거나 DB에 없다. 결제가 확인되면 환급으로 추가하고 삭제한다.
-- 대응하는 결제를 찾지 못한 것은 관리자가 확인한 뒤 삭제한다. 확인하기 전에 삭제하면 같은 금액을 다시 환급할 수 있다.
-- attempt_ref: 결제를 찾는 값. 복원한 뒤에는 결제와 주문의 번호가 달라질 수 있지만 업체에 보낸 참조 번호는 같다
CREATE TABLE kasl.commerce_unapplied_refund (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_key text NOT NULL,
    attempt_ref text NOT NULL,
    order_number text NOT NULL,
    amount bigint NOT NULL,
    reason_kind text NOT NULL,
    completed_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT commerce_unapplied_refund_request_ux UNIQUE (request_key),
    CONSTRAINT commerce_unapplied_refund_amount_ck CHECK (amount > 0)
);

CREATE INDEX commerce_unapplied_refund_attempt_ix ON kasl.commerce_unapplied_refund (attempt_ref);

-- 정기 결제의 금액 변경. ANNOUNCED(운영 주체가 예고함) / INTRO_END(처음 약정한 할인·무료 기간이 끝남)
-- site_item_reference: 대상을 상품으로 지정한 예고. NULL이면 번호로 지정했고, 어느 쪽이든 대상마다 동의 행이 있다
CREATE TABLE kasl.commerce_price_change (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    kind text NOT NULL,
    new_amount bigint NOT NULL,
    effective_on date NOT NULL,
    no_consent_action text NOT NULL,
    site_item_reference text,
    reason text,
    announced_by text,
    announced_at timestamptz NOT NULL,
    CONSTRAINT commerce_price_change_kind_ck CHECK (kind IN ('ANNOUNCED', 'INTRO_END')),
    CONSTRAINT commerce_price_change_amount_ck CHECK (new_amount >= 0),
    CONSTRAINT commerce_price_change_action_ck CHECK (no_consent_action IN ('END', 'KEEP_PRICE'))
);

-- 정기 결제마다의 동의(전자상거래법 제13조 제6항). applies_on은 변경한 금액으로 처음 결제하는 예정일이다.
-- old_amount·new_amount: 구매자에게 표시하고 동의받은 변경 전과 후의 금액. 회차 주문의 금액을 new_amount와 비교한다
-- status: PENDING(응답 전) / CONSENTED / DECLINED / LAPSED(응답 없이 그 회차를 결제하거나 종료함) / NOT_REQUIRED(금액을 내리는 변경)
-- credential_id: 동의하면서 다시 등록한 결제 수단
-- postponed_from: 구매자가 응답할 시간이 모자라 뒤의 회차로 옮긴 인상이면 처음의 적용 예정일
CREATE TABLE kasl.commerce_price_change_consent (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    price_change_id bigint NOT NULL REFERENCES kasl.commerce_price_change (id) ON DELETE CASCADE,
    subscription_id bigint NOT NULL REFERENCES kasl.commerce_subscription (id) ON DELETE CASCADE,
    applies_cycle_no integer NOT NULL,
    applies_on date NOT NULL,
    postponed_from date,
    old_amount bigint NOT NULL,
    new_amount bigint NOT NULL,
    status text NOT NULL,
    message_key text,
    text_hash text,
    locale text,
    responded_at timestamptz,
    credential_id bigint REFERENCES kasl.commerce_payment_credential (id) ON DELETE SET NULL,
    CONSTRAINT commerce_price_change_consent_cycle_ux UNIQUE (subscription_id, applies_cycle_no),
    CONSTRAINT commerce_price_change_consent_cycle_ck CHECK (applies_cycle_no >= 2),
    CONSTRAINT commerce_price_change_consent_amount_ck CHECK (old_amount >= 0 AND new_amount >= 0),
    CONSTRAINT commerce_price_change_consent_status_ck
        CHECK (status IN ('PENDING', 'CONSENTED', 'DECLINED', 'LAPSED', 'NOT_REQUIRED')
            AND (status <> 'NOT_REQUIRED' OR new_amount <= old_amount)),
    CONSTRAINT commerce_price_change_consent_evidence_ck CHECK (status <> 'CONSENTED'
        OR (responded_at IS NOT NULL AND message_key IS NOT NULL AND text_hash IS NOT NULL AND locale IS NOT NULL))
);

CREATE INDEX commerce_price_change_consent_change_ix ON kasl.commerce_price_change_consent (price_change_id);
CREATE INDEX commerce_price_change_consent_credential_ix ON kasl.commerce_price_change_consent (credential_id)
    WHERE credential_id IS NOT NULL;

-- 정기 결제의 통지. 행을 먼저 만들고 같은 트랜잭션에서 메일을 발송함에 넣어 같은 통지를 두 번 보내지 않는다.
-- attempt_no: 같은 회차에 여러 번 보내는 통지(결제 실패의 시도, 동의 요청의 두 번째)의 순서
CREATE TABLE kasl.commerce_subscription_notice (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    subscription_id bigint NOT NULL REFERENCES kasl.commerce_subscription (id) ON DELETE CASCADE,
    kind text NOT NULL,
    cycle_no integer NOT NULL,
    attempt_no integer NOT NULL DEFAULT 1,
    mail_id bigint,
    created_at timestamptz NOT NULL,
    sent_at timestamptz,
    delivery_failed_at timestamptz,
    CONSTRAINT commerce_subscription_notice_ux UNIQUE (subscription_id, kind, cycle_no, attempt_no),
    CONSTRAINT commerce_subscription_notice_kind_ck
        CHECK (kind IN ('PRE_CHARGE', 'END_DATE', 'CONSENT_REQUEST', 'CHARGE_FAILED', 'ENDED'))
);

-- 주문: 유효한 대상의 계산, 상태의 전이, 금액·번호·대상·대체 관계의 불변
CREATE FUNCTION kasl.commerce_order_guard() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = ''
AS $$
DECLARE
    v_previous bigint;
BEGIN
    NEW.subject_active := NEW.subject_type IS NOT NULL AND NEW.status IN ('PENDING', 'CONFIRMED', 'COMPLETED');
    IF TG_OP = 'INSERT' THEN
        IF NEW.status <> 'PENDING' THEN
            RAISE EXCEPTION '주문은 PENDING 상태로만 만들 수 있습니다' USING ERRCODE = '23514';
        END IF;
        IF NEW.subscription_id IS NOT NULL THEN
            -- 구매자의 동의 없이 직전 회차보다 큰 금액으로 결제하지 못하게 한다(전자상거래법 제13조 제6항: 인상하기 전 30일 안의 동의)
            SELECT o.total_amount INTO v_previous
              FROM kasl.commerce_order o
             WHERE o.subscription_id = NEW.subscription_id AND o.cycle_no < NEW.cycle_no
             ORDER BY o.cycle_no DESC
             LIMIT 1;
            IF v_previous IS NULL THEN
                RAISE EXCEPTION '정기 결제의 첫 주문은 확인할 때 연결합니다' USING ERRCODE = '23514';
            END IF;
            IF NEW.total_amount > v_previous THEN
                -- 회차를 만드는 동안 동의 행이 변경되지 않게 잠근다
                PERFORM 1
                   FROM kasl.commerce_price_change_consent c
                  WHERE c.subscription_id = NEW.subscription_id
                    AND c.applies_cycle_no = NEW.cycle_no
                    AND c.status = 'CONSENTED'
                    AND c.new_amount = NEW.total_amount
                    AND c.responded_at >= ((c.applies_on - 30)::timestamp AT TIME ZONE 'Asia/Seoul')
                    FOR SHARE;
                IF NOT FOUND THEN
                    RAISE EXCEPTION '구매자가 동의하지 않은 금액으로 정기 결제의 회차를 만들 수 없습니다' USING ERRCODE = '23514';
                END IF;
            END IF;
        END IF;
        RETURN NEW;
    END IF;
    IF kasl.commerce_purging() THEN
        RETURN NEW;
    END IF;
    IF (NEW.order_number, NEW.total_amount, NEW.placed_at)
            IS DISTINCT FROM (OLD.order_number, OLD.total_amount, OLD.placed_at)
        OR (NEW.return_cost_kind, NEW.return_cost_amount, NEW.return_cost_method)
            IS DISTINCT FROM (OLD.return_cost_kind, OLD.return_cost_amount, OLD.return_cost_method)
        OR (NEW.subject_type, NEW.subject_ref, NEW.replaces_order_id)
            IS DISTINCT FROM (OLD.subject_type, OLD.subject_ref, OLD.replaces_order_id) THEN
        RAISE EXCEPTION '주문의 번호, 총금액, 대상, 대체 관계는 변경할 수 없습니다' USING ERRCODE = '23001';
    END IF;
    IF OLD.status <> 'PENDING' AND (NEW.terms_version, NEW.terms_effective_from)
        IS DISTINCT FROM (OLD.terms_version, OLD.terms_effective_from) THEN
        RAISE EXCEPTION '확인한 주문에 적용되는 이용약관의 버전은 변경할 수 없습니다' USING ERRCODE = '23001';
    END IF;
    IF (NEW.subscription_id, NEW.cycle_no) IS DISTINCT FROM (OLD.subscription_id, OLD.cycle_no)
        AND (OLD.subscription_id IS NOT NULL OR NEW.cycle_no <> 1) THEN
        RAISE EXCEPTION '정기 결제의 회차는 변경할 수 없습니다' USING ERRCODE = '23001';
    END IF;
    IF NEW.status <> OLD.status AND (OLD.status, NEW.status) NOT IN (('PENDING', 'CONFIRMED'), ('PENDING', 'VOID'),
        ('CONFIRMED', 'COMPLETED'), ('CONFIRMED', 'CANCELLED'), ('COMPLETED', 'CANCELLED')) THEN
        RAISE EXCEPTION '주문의 상태를 %에서 %로 변경할 수 없습니다', OLD.status, NEW.status USING ERRCODE = '23514';
    END IF;
    IF OLD.status = 'PENDING' AND NEW.status = 'CONFIRMED' AND NEW.total_amount > 0 AND NOT EXISTS (
        SELECT 1 FROM kasl.commerce_payment p WHERE p.order_id = NEW.id AND p.status = 'PAID') THEN
        RAISE EXCEPTION '결제되지 않은 주문을 확인한 상태로 변경할 수 없습니다' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END
$$;

CREATE TRIGGER commerce_order_guard_tr BEFORE INSERT OR UPDATE ON kasl.commerce_order
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_order_guard();
CREATE TRIGGER commerce_order_delete_tr BEFORE DELETE ON kasl.commerce_order
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_delete();

-- 상품: 공급의 시작과 끝, 청약철회를 수락한 수량 말고는 변경할 수 없다. 수락한 수량은 줄어들지 않는다
CREATE FUNCTION kasl.commerce_order_line_guard() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = ''
AS $$
BEGIN
    IF pg_catalog.to_jsonb(NEW) - ARRAY['supply_started_at', 'supplied_at', 'withdrawn_quantity']
        IS DISTINCT FROM pg_catalog.to_jsonb(OLD) - ARRAY['supply_started_at', 'supplied_at', 'withdrawn_quantity'] THEN
        RAISE EXCEPTION '주문한 상품의 내용은 변경할 수 없습니다' USING ERRCODE = '23001';
    END IF;
    IF NEW.withdrawn_quantity < OLD.withdrawn_quantity THEN
        RAISE EXCEPTION '청약철회를 수락한 수량은 줄일 수 없습니다' USING ERRCODE = '23001';
    END IF;
    RETURN NEW;
END
$$;

CREATE TRIGGER commerce_order_line_guard_tr BEFORE UPDATE ON kasl.commerce_order_line
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_order_line_guard();
CREATE TRIGGER commerce_order_line_delete_tr BEFORE DELETE ON kasl.commerce_order_line
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_delete();

-- 비용, 정기 결제의 조건, 확인 기록: 만든 뒤 변경할 수 없다
CREATE FUNCTION kasl.commerce_reject_update() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = ''
AS $$
BEGIN
    RAISE EXCEPTION '% 행은 만든 뒤 변경할 수 없습니다', TG_TABLE_NAME USING ERRCODE = '23001';
END
$$;

CREATE TRIGGER commerce_order_charge_update_tr BEFORE UPDATE ON kasl.commerce_order_charge
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_update();
CREATE TRIGGER commerce_order_charge_delete_tr BEFORE DELETE ON kasl.commerce_order_charge
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_delete();
CREATE TRIGGER commerce_order_recurring_update_tr BEFORE UPDATE ON kasl.commerce_order_recurring
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_update();
CREATE TRIGGER commerce_order_recurring_delete_tr BEFORE DELETE ON kasl.commerce_order_recurring
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_delete();
CREATE TRIGGER commerce_order_confirmation_update_tr BEFORE UPDATE ON kasl.commerce_order_confirmation
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_update();
CREATE TRIGGER commerce_order_confirmation_delete_tr BEFORE DELETE ON kasl.commerce_order_confirmation
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_delete();
CREATE TRIGGER commerce_contract_document_delete_tr BEFORE DELETE ON kasl.commerce_contract_document
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_delete();
CREATE TRIGGER commerce_withdrawal_delete_tr BEFORE DELETE ON kasl.commerce_withdrawal
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_delete();
CREATE TRIGGER commerce_subscription_delete_tr BEFORE DELETE ON kasl.commerce_subscription
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_delete();

-- 계약 문서: 구매자에게 보낸 내용은 변경할 수 없다. 본문은 주문의 거래 기록을 분리 보관한 뒤에 비울 수만 있다
CREATE FUNCTION kasl.commerce_contract_document_guard() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = ''
AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.body_text IS NULL THEN
            RAISE EXCEPTION '계약 문서의 본문이 없습니다' USING ERRCODE = '23502';
        END IF;
        RETURN NEW;
    END IF;
    IF (NEW.order_id, NEW.body_hash, NEW.locale, NEW.seller_address_included, NEW.created_at)
        IS DISTINCT FROM (OLD.order_id, OLD.body_hash, OLD.locale, OLD.seller_address_included, OLD.created_at)
        OR (NEW.body_text IS NOT NULL AND (NEW.body_text, NEW.body_template)
            IS DISTINCT FROM (OLD.body_text, OLD.body_template)) THEN
        RAISE EXCEPTION '계약 문서의 내용은 변경할 수 없습니다' USING ERRCODE = '23001';
    END IF;
    IF NEW.body_text IS NULL AND OLD.body_text IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM kasl.commerce_order o WHERE o.id = NEW.order_id AND o.separated_at IS NOT NULL) THEN
        RAISE EXCEPTION '계약 문서의 본문은 거래 기록을 분리 보관한 뒤에만 비울 수 있습니다' USING ERRCODE = '23001';
    END IF;
    RETURN NEW;
END
$$;

CREATE TRIGGER commerce_contract_document_guard_tr BEFORE INSERT OR UPDATE ON kasl.commerce_contract_document
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_contract_document_guard();

-- 청약철회: 끝난 처리를 되돌리지 않고, 환급 기한의 기준인 날은 변경할 수 없다
CREATE FUNCTION kasl.commerce_withdrawal_guard() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = ''
AS $$
BEGIN
    IF (NEW.order_id, NEW.declared_on, NEW.received_at)
        IS DISTINCT FROM (OLD.order_id, OLD.declared_on, OLD.received_at) THEN
        RAISE EXCEPTION '청약철회의 주문, 청약철회를 한 날, 접수한 때는 변경할 수 없습니다' USING ERRCODE = '23001';
    END IF;
    IF NEW.status <> OLD.status AND OLD.status <> 'REQUESTED' THEN
        RAISE EXCEPTION '처리가 끝난 청약철회의 상태는 변경할 수 없습니다' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END
$$;

CREATE TRIGGER commerce_withdrawal_guard_tr BEFORE UPDATE ON kasl.commerce_withdrawal
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_withdrawal_guard();

-- 청약철회한 상품: 신청한 수량은 변경할 수 없고, 처리한 결과는 되돌리지 않는다
CREATE FUNCTION kasl.commerce_withdrawal_item_guard() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = ''
AS $$
BEGIN
    IF (NEW.withdrawal_id, NEW.line_id, NEW.quantity) IS DISTINCT FROM (OLD.withdrawal_id, OLD.line_id, OLD.quantity) THEN
        RAISE EXCEPTION '청약철회한 상품과 수량은 변경할 수 없습니다' USING ERRCODE = '23001';
    END IF;
    IF OLD.accepted_quantity IS NOT NULL AND (NEW.accepted_quantity, NEW.reject_basis, NEW.reject_ordinary_basis)
        IS DISTINCT FROM (OLD.accepted_quantity, OLD.reject_basis, OLD.reject_ordinary_basis) THEN
        RAISE EXCEPTION '처리가 끝난 상품의 결과는 변경할 수 없습니다' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END
$$;

-- 신청 여러 건이 처리하는 중이어도 합계가 주문한 수량을 넘지 않게 한다. 상품 행을 잠그므로 동시에 추가해도 차례로 확인한다
CREATE FUNCTION kasl.commerce_withdrawal_item_limit() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = ''
AS $$
DECLARE
    v_order bigint;
    v_left bigint;
BEGIN
    SELECT l.order_id, l.quantity - l.withdrawn_quantity INTO v_order, v_left
      FROM kasl.commerce_order_line l WHERE l.id = NEW.line_id FOR NO KEY UPDATE;
    IF NOT EXISTS (SELECT 1 FROM kasl.commerce_withdrawal w WHERE w.id = NEW.withdrawal_id AND w.order_id = v_order) THEN
        RAISE EXCEPTION '청약철회한 주문의 상품이 아닙니다' USING ERRCODE = '23514';
    END IF;
    SELECT v_left - COALESCE(SUM(i.quantity), 0) INTO v_left
      FROM kasl.commerce_withdrawal_item i
      JOIN kasl.commerce_withdrawal w ON w.id = i.withdrawal_id
     WHERE i.line_id = NEW.line_id AND w.status = 'REQUESTED';
    IF NEW.quantity > v_left THEN
        RAISE EXCEPTION '청약철회를 신청한 수량이 남은 수량을 넘습니다' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END
$$;

CREATE TRIGGER commerce_withdrawal_item_limit_tr BEFORE INSERT ON kasl.commerce_withdrawal_item
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_withdrawal_item_limit();
CREATE TRIGGER commerce_withdrawal_item_guard_tr BEFORE UPDATE ON kasl.commerce_withdrawal_item
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_withdrawal_item_guard();
CREATE TRIGGER commerce_withdrawal_item_delete_tr BEFORE DELETE ON kasl.commerce_withdrawal_item
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_delete();

-- 금액 변경의 예고는 구매자에게 알린 내용이라 변경할 수 없고, 동의한 기록은 동의의 증거라 변경할 수 없다(다시 등록한 결제 수단이 파기되면 연결만 비운다)
CREATE FUNCTION kasl.commerce_price_change_consent_guard() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = ''
AS $$
BEGIN
    IF OLD.status = 'CONSENTED' AND (pg_catalog.to_jsonb(NEW) - 'credential_id'
            IS DISTINCT FROM pg_catalog.to_jsonb(OLD) - 'credential_id'
        OR (NEW.credential_id IS NOT NULL AND NEW.credential_id IS DISTINCT FROM OLD.credential_id)) THEN
        RAISE EXCEPTION '구매자가 동의한 기록은 변경할 수 없습니다' USING ERRCODE = '23001';
    END IF;
    RETURN NEW;
END
$$;

CREATE TRIGGER commerce_price_change_update_tr BEFORE UPDATE ON kasl.commerce_price_change
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_update();
CREATE TRIGGER commerce_price_change_delete_tr BEFORE DELETE ON kasl.commerce_price_change
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_delete();
CREATE TRIGGER commerce_price_change_consent_guard_tr BEFORE UPDATE ON kasl.commerce_price_change_consent
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_price_change_consent_guard();
CREATE TRIGGER commerce_price_change_consent_delete_tr BEFORE DELETE ON kasl.commerce_price_change_consent
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_delete();

-- 정기 결제: 참조 번호를 계산하는 값이 달라지면 이미 결제한 회차를 업체에서 찾을 수 없다
CREATE FUNCTION kasl.commerce_subscription_guard() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = ''
AS $$
BEGIN
    IF NEW.charge_seed IS DISTINCT FROM OLD.charge_seed THEN
        RAISE EXCEPTION '정기 결제의 참조 번호를 계산하는 값은 변경할 수 없습니다' USING ERRCODE = '23001';
    END IF;
    RETURN NEW;
END
$$;

CREATE TRIGGER commerce_subscription_guard_tr BEFORE UPDATE ON kasl.commerce_subscription
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_subscription_guard();

-- 결제: 금액은 주문의 총금액이고 참조 번호와 함께 변경할 수 없다. 확인 전인 주문만 결제된 것으로 하고, 결제된 사실은 되돌리지 않는다
CREATE FUNCTION kasl.commerce_payment_guard() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = ''
AS $$
DECLARE
    v_status text;
    v_total bigint;
BEGIN
    IF NEW.status = 'PAID' AND (TG_OP = 'INSERT' OR OLD.status <> 'PAID') THEN
        -- 같은 때에 주문이 무효로 변경되지 않게 잠근다. 무효인 주문에서 뒤늦게 발견한 결제는 captured_amount에 기록하고 전액 취소한다
        SELECT o.status INTO v_status FROM kasl.commerce_order o WHERE o.id = NEW.order_id FOR SHARE;
        IF v_status IS DISTINCT FROM 'PENDING' THEN
            RAISE EXCEPTION '확인 전인 주문만 결제된 것으로 할 수 있습니다: %', v_status USING ERRCODE = '23514';
        END IF;
    END IF;
    IF TG_OP = 'INSERT' THEN
        SELECT o.total_amount INTO v_total FROM kasl.commerce_order o WHERE o.id = NEW.order_id;
        IF NEW.amount IS DISTINCT FROM v_total THEN
            RAISE EXCEPTION '결제의 금액은 주문의 총금액과 같아야 합니다' USING ERRCODE = '23514';
        END IF;
        IF NEW.refunded_amount <> 0 OR NEW.refund_pending_amount <> 0 THEN
            RAISE EXCEPTION '누적 환급액은 환급 행으로만 변경합니다' USING ERRCODE = '23001';
        END IF;
        RETURN NEW;
    END IF;
    IF (NEW.refunded_amount, NEW.refund_pending_amount) IS DISTINCT FROM (OLD.refunded_amount, OLD.refund_pending_amount)
        AND pg_catalog.pg_trigger_depth() < 2 THEN
        RAISE EXCEPTION '누적 환급액은 환급 행으로만 변경합니다' USING ERRCODE = '23001';
    END IF;
    IF (NEW.order_id, NEW.part_no, NEW.origin, NEW.provider, NEW.attempt_ref, NEW.amount, NEW.cycle_attempt_no)
        IS DISTINCT FROM (OLD.order_id, OLD.part_no, OLD.origin, OLD.provider, OLD.attempt_ref, OLD.amount,
            OLD.cycle_attempt_no) THEN
        RAISE EXCEPTION '결제의 주문, 금액, 참조 번호는 변경할 수 없습니다' USING ERRCODE = '23001';
    END IF;
    IF OLD.status = 'PAID' AND NEW.status <> 'PAID' THEN
        RAISE EXCEPTION '결제된 시도의 상태는 변경할 수 없습니다' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END
$$;

CREATE TRIGGER commerce_payment_guard_tr BEFORE INSERT OR UPDATE ON kasl.commerce_payment
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_payment_guard();
CREATE TRIGGER commerce_payment_delete_tr BEFORE DELETE ON kasl.commerce_payment
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_delete();

-- 환급: 금액과 요청 키는 변경할 수 없고, 환급한 사실은 되돌리지 않는다. 실패한 환급은 같은 요청 키로 다시 요청할 수만 있다.
-- 업체의 관리 화면에서 한 환급만, 일부를 실패한 환급과 같은 것으로 확인할 때 그 금액을 새 행으로 나눈다. 합계는 달라지지 않는다
CREATE FUNCTION kasl.commerce_refund_guard() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = ''
AS $$
BEGIN
    IF (NEW.payment_id, NEW.order_id, NEW.request_key, NEW.origin)
            IS DISTINCT FROM (OLD.payment_id, OLD.order_id, OLD.request_key, OLD.origin)
        OR (NEW.amount <> OLD.amount AND NOT (NEW.amount < OLD.amount AND OLD.provider_match IS NOT DISTINCT FROM 'UNMATCHED')) THEN
        RAISE EXCEPTION '환급의 결제, 금액, 요청 키는 변경할 수 없습니다' USING ERRCODE = '23001';
    END IF;
    IF NEW.provider_match IS DISTINCT FROM OLD.provider_match AND OLD.provider_match IS DISTINCT FROM 'UNMATCHED' THEN
        RAISE EXCEPTION '업체의 환급을 제외한 기록은 변경할 수 없습니다' USING ERRCODE = '23001';
    END IF;
    IF NEW.status <> OLD.status
        AND (OLD.status = 'SUCCEEDED' OR (OLD.status = 'FAILED' AND NEW.status <> 'REQUESTED')) THEN
        RAISE EXCEPTION '환급의 상태를 %에서 %로 변경할 수 없습니다', OLD.status, NEW.status USING ERRCODE = '23514';
    END IF;
    IF OLD.dismissed_at IS NOT NULL AND (NEW.dismissed_at, NEW.dismissed_by, NEW.failure_category)
        IS DISTINCT FROM (OLD.dismissed_at, OLD.dismissed_by, OLD.failure_category) THEN
        RAISE EXCEPTION '환급하지 않기로 한 기록은 변경할 수 없습니다' USING ERRCODE = '23001';
    END IF;
    IF OLD.corrected_at IS NOT NULL
        AND ((NEW.corrected_at, NEW.corrected_by, NEW.corrected_amount, NEW.corrected_basis, NEW.corrected_from,
                NEW.corrected_refunded, NEW.failure_category)
            IS DISTINCT FROM (OLD.corrected_at, OLD.corrected_by, OLD.corrected_amount, OLD.corrected_basis, OLD.corrected_from,
                OLD.corrected_refunded, OLD.failure_category)
            OR (OLD.corrected_successor_id IS NOT NULL
                AND NEW.corrected_successor_id IS DISTINCT FROM OLD.corrected_successor_id)
            OR (NEW.corrected_reason IS DISTINCT FROM OLD.corrected_reason AND NOT EXISTS (
                SELECT 1 FROM kasl.commerce_order o WHERE o.id = NEW.order_id AND o.separated_at IS NOT NULL))) THEN
        RAISE EXCEPTION '금액을 정정한 기록은 변경할 수 없습니다' USING ERRCODE = '23001';
    END IF;
    IF OLD.delay_interest_paid_on IS NOT NULL
        AND ((NEW.delay_interest, NEW.delay_interest_paid_on) IS DISTINCT FROM (OLD.delay_interest, OLD.delay_interest_paid_on)
            OR (NEW.delay_interest_method IS DISTINCT FROM OLD.delay_interest_method AND NOT EXISTS (
                SELECT 1 FROM kasl.commerce_order o WHERE o.id = NEW.order_id AND o.separated_at IS NOT NULL))) THEN
        RAISE EXCEPTION '지급한 지연배상금의 기록은 변경할 수 없습니다' USING ERRCODE = '23001';
    END IF;
    RETURN NEW;
END
$$;

CREATE TRIGGER commerce_refund_guard_tr BEFORE UPDATE ON kasl.commerce_refund
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_refund_guard();
-- 결제의 누적 환급액. 환급 행의 변화만큼 결제 행을 증감한다: 결제 행의 잠금이 동시에 만든 환급을 순서대로 처리하므로 상한(commerce_payment_refund_ck)을
-- 넘는 환급이 거부된다. 합계를 다시 계산하면 아직 커밋하지 않은 다른 환급을 빠뜨린다.
CREATE FUNCTION kasl.commerce_refund_totals() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = ''
AS $$
DECLARE
    v_pending bigint := CASE WHEN NEW.status IN ('REQUESTED', 'UNKNOWN') THEN NEW.amount ELSE 0 END;
    v_refunded bigint := CASE WHEN NEW.status = 'SUCCEEDED' THEN NEW.amount ELSE 0 END;
BEGIN
    IF TG_OP = 'UPDATE' THEN
        v_pending := v_pending - CASE WHEN OLD.status IN ('REQUESTED', 'UNKNOWN') THEN OLD.amount ELSE 0 END;
        v_refunded := v_refunded - CASE WHEN OLD.status = 'SUCCEEDED' THEN OLD.amount ELSE 0 END;
    END IF;
    IF v_pending <> 0 OR v_refunded <> 0 THEN
        UPDATE kasl.commerce_payment
           SET refund_pending_amount = refund_pending_amount + v_pending,
               refunded_amount = refunded_amount + v_refunded
         WHERE id = NEW.payment_id;
    END IF;
    RETURN NULL;
END
$$;

CREATE TRIGGER commerce_refund_totals_tr AFTER INSERT OR UPDATE OF status, amount ON kasl.commerce_refund
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_refund_totals();
CREATE TRIGGER commerce_refund_delete_tr BEFORE DELETE ON kasl.commerce_refund
    FOR EACH ROW EXECUTE FUNCTION kasl.commerce_reject_delete();
