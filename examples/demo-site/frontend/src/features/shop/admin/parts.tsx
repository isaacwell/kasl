import { StatusBadge } from '@isaacwell/kasl/admin';
import { useT } from '@isaacwell/kasl/headless';
import { shopAdminI18n } from './messages.ts';
import type { shopQuoteStatus } from './api.ts';

type QuoteStatus = ReturnType<typeof shopQuoteStatus>;

const TONES = {
  NONE: 'warning',
  PENDING: 'info',
  CONFIRMED: 'success',
  COMPLETED: 'success',
  VOID: 'neutral',
  CANCELLED: 'neutral',
} as const satisfies Record<QuoteStatus, string>;

/** 견적과 그 주문의 상태. 색과 함께 글자로 표시한다 */
export function ShopQuoteStatusBadge({ status }: { status: QuoteStatus }) {
  const t = useT(shopAdminI18n);
  return (
    <StatusBadge tone={TONES[status]}>{t(`site.shop.admin.quote.status.${status}`)}</StatusBadge>
  );
}
