import type { Tone } from '../ui/tone.ts';
import type { MyOrderSummary } from './api.ts';

/** 구매자에게 표시하는 주문의 상태(문구 `kasl.commerce.state.<이름>`) */
export type OrderStateName =
  | 'pending'
  | 'pendingFree'
  | 'checking'
  | 'processing'
  | 'cancelling'
  | 'confirmed'
  | 'completed'
  | 'void'
  | 'cancelled';

type StateSource = Pick<MyOrderSummary, 'status' | 'payment' | 'totalWon'>;

/** 주문의 상태와 결제의 상태를 하나로 합친다: 결제했지만 처리 중인 주문을 "결제 전"으로 표시하면 구매자가 다시 결제한다 */
export function orderState({ status, payment, totalWon }: StateSource): OrderStateName {
  switch (status) {
    case 'CONFIRMED':
      return payment === 'CANCELLING' ? 'cancelling' : 'confirmed';
    case 'COMPLETED':
      return 'completed';
    case 'CANCELLED':
      return 'cancelled';
    case 'VOID':
      return payment === 'CANCELLING' ? 'cancelling' : 'void';
    case 'PENDING':
      if (payment === 'CHECKING') return 'checking';
      if (payment === 'PROCESSING') return 'processing';
      if (payment === 'CANCELLING') return 'cancelling';
      return totalWon === 0 ? 'pendingFree' : 'pending';
  }
}

export const ORDER_STATE_TONE: Record<OrderStateName, Tone> = {
  pending: 'warning',
  pendingFree: 'warning',
  checking: 'info',
  processing: 'info',
  cancelling: 'info',
  confirmed: 'success',
  completed: 'success',
  void: 'neutral',
  cancelled: 'neutral',
};

/** 구매자가 지금 확인하고 결제할 수 있는 주문인지 */
export function canPay(order: StateSource): boolean {
  const state = orderState(order);
  return state === 'pending' || state === 'pendingFree';
}
