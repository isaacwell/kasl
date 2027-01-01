-- kasl:compatible-with-previous-app: 새 테이블만 추가한다
-- 주문·결제 모듈과 회원 모듈의 연결. 두 모듈이 함께 있을 때만 적용한다.
-- 주문한 회원. 거래 기록은 회원이 탈퇴한 뒤에도 남으므로 주문 행이 아니라 여기에 둔다. 회원을 파기하면 연결만 삭제된다.
CREATE TABLE kasl.commerce_order_member (
    order_id bigint PRIMARY KEY REFERENCES kasl.commerce_order (id) ON DELETE CASCADE,
    member_id bigint NOT NULL REFERENCES kasl.member (id) ON DELETE CASCADE
);

CREATE INDEX commerce_order_member_member_ix ON kasl.commerce_order_member (member_id);
