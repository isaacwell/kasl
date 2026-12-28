-- 코어 테스트용 사이트 스키마 변경. 파는 사이트의 거래 기록(TestOrders)의 테이블.
CREATE TABLE site.test_order (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint,
    withdrawn boolean NOT NULL DEFAULT false,
    order_number text NOT NULL,
    product text NOT NULL,
    buyer_name text,
    buyer_email text,
    buyer_phone text,
    buyer_address text,
    completed_at timestamptz
);
