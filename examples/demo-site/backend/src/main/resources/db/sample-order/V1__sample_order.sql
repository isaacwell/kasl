-- 주문 견본. 거래 기록(TradeRecordSource)을 연결하는 방법을 보이는 표이고, 주문을 받는 화면은 없다.
-- member_id는 kasl.member (id)를 참조한다: 회원 파기 검사가 이 참조를 카탈로그에서 찾는다. 탈퇴하면 비운다.
--   가입하지 않은 사람의 주문은 처음부터 비어 있고 withdrawn이 false다.
-- completed_at: 거래가 끝난 때(공급이 끝난 때, 환급했으면 환급이 끝난 때). 보존 기간을 이때부터 센다. 끝나지 않았으면 NULL이다.
-- withdrawn: 주문한 회원이 탈퇴한 주문. 끝나지 않은 거래는 끝난 뒤에 매일 작업이 분리해 보관한다.
-- 구매자 정보(buyer_*)는 분리해 보관하면서 비운다. 비운 행에는 상품과 금액만 남는다.
CREATE TABLE site.sample_order (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint REFERENCES kasl.member (id),
    order_number text NOT NULL,
    product text NOT NULL,
    amount bigint NOT NULL,
    buyer_name text,
    buyer_email text,
    buyer_phone text,
    buyer_address text,
    ordered_at timestamptz NOT NULL,
    completed_at timestamptz,
    withdrawn boolean NOT NULL DEFAULT false,
    CONSTRAINT sample_order_number_uq UNIQUE (order_number)
);

CREATE INDEX sample_order_member_ix ON site.sample_order (member_id);
CREATE INDEX sample_order_completed_ix ON site.sample_order (completed_at);
