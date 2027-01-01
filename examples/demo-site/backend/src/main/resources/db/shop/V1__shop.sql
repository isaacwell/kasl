-- kasl:compatible-with-previous-app: 새 테이블만 추가한다. 이전 버전의 앱은 이 테이블을 사용하지 않는다
-- 상점 견본 (org.example.demo.shop). 상품은 코드에 있고(ShopProduct), 주문과 결제는 주문·결제 모듈의 테이블에 있다.

-- 맞춤 견적의 요청. 회원이 등록하고 관리자가 금액을 확정하면 이 요청을 대상으로 주문을 만든다.
-- work: ShopQuoteWork 상수의 이름. 주문은 대상(shop-quote:<id>)으로 찾으므로 주문 번호를 저장하지 않는다.
CREATE TABLE site.shop_quote (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint NOT NULL REFERENCES kasl.member (id) ON DELETE CASCADE,
    work text NOT NULL,
    quantity integer NOT NULL CHECK (quantity BETWEEN 1 AND 100),
    requested_at timestamptz NOT NULL
);

CREATE INDEX shop_quote_member_ix ON site.shop_quote (member_id);

-- 디지털 콘텐츠의 이용 권한. 주문이 확정되는 트랜잭션에서 부여하고, 청약철회와 환급으로 주문이 해소되면 회수한다.
-- product: ShopProduct 상수의 이름.
-- order_id, line_seq: 권한을 부여한 주문과 상품. 주문·결제 모듈의 테이블이라 외래 키를 두지 않는다.
-- subscription_id: 정기 결제의 회차 주문이면 그 정기 결제. 정기 결제가 종료되면 함께 회수한다.
-- opened_at: 처음 열람한 때. 이때부터 청약철회가 제한된다.
CREATE TABLE site.shop_entitlement (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id bigint NOT NULL REFERENCES kasl.member (id) ON DELETE CASCADE,
    product text NOT NULL,
    order_id bigint NOT NULL,
    line_seq integer NOT NULL,
    subscription_id bigint,
    granted_at timestamptz NOT NULL,
    opened_at timestamptz,
    revoked_at timestamptz,
    CONSTRAINT shop_entitlement_order_line_uq UNIQUE (order_id, line_seq)
);

CREATE INDEX shop_entitlement_member_ix ON site.shop_entitlement (member_id);
