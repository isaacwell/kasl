import { useMemo, useState } from 'react';
import { announce } from '../headless/a11y/live-region.tsx';
import { useHeadingFocus } from '../headless/a11y/focus.tsx';
import { formatDate, formatNumber } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { ConfirmDialog } from '../site-ui/ConfirmDialog.tsx';
import { subtleButtonClass } from '../site-ui/parts.tsx';
import { StatusBadge } from '../ui/StatusBadge.tsx';
import type { Tone } from '../ui/tone.ts';
import {
  type MyOrderDetail,
  type MyWithdrawal,
  type OrderReturnCost,
  type WithdrawalItem,
  createCommerceApi,
} from './api.ts';
import { useCommerceT } from './messages/index.ts';
import { type CommercePageProps, describeFailure, useDay } from './parts.tsx';
import { itemName, returnCostText } from './withdrawal-items.tsx';

type Translate = ReturnType<typeof useCommerceT>;

const STATUS_TONE: Record<MyWithdrawal['status'], Tone> = {
  REQUESTED: 'info',
  ACCEPTED: 'success',
  REJECTED: 'warning',
  CANCELLED_BY_BUYER: 'neutral',
};

/** 청약철회를 언제까지 신청할 수 있는지 */
export function WithdrawalPeriod({ order }: { order: MyOrderDetail }) {
  const t = useCommerceT();
  const day = useDay();
  const info = order.withdrawal;
  if (info === null) return null;
  const restricted = order.lines
    .filter((line) => info.restrictedLines.includes(line.seq))
    .map((line) => line.name);
  return (
    <>
      <p>
        {info.until === null
          ? t('kasl.commerce.withdrawal.untilNotStarted')
          : t('kasl.commerce.withdrawal.until', { date: day(info.until) })}
      </p>
      {info.untilNotAsAgreed !== null && (
        <p>
          {t('kasl.commerce.withdrawal.untilNotAsAgreed', { date: day(info.untilNotAsAgreed) })}
        </p>
      )}
      {restricted.length > 0 && (
        <p>{t('kasl.commerce.withdrawal.restricted', { names: restricted.join(', ') })}</p>
      )}
    </>
  );
}

/** 판매자가 환급할 금액을 정정한 기록. 정정할 때 구매자에게 이메일로 알린 내용과 같다 */
export function RefundCorrections({ corrections }: { corrections: MyWithdrawal['corrections'] }) {
  const t = useCommerceT();
  const locale = useLocale();
  const won = (amount: number) => formatNumber(amount, locale);
  if (corrections.length === 0) return null;
  return (
    <ul className="flex list-disc flex-col gap-3 ps-6" data-kasl-refund-corrections="">
      {corrections.map((correction) => (
        <li key={correction.correctedAt}>
          <p>
            {t('kasl.commerce.refunds.correction', {
              date: formatDate(correction.correctedAt, locale),
            })}
          </p>
          <p>
            {t('kasl.commerce.refunds.correction.amounts', {
              before: won(correction.beforeWon),
              after: won(correction.totalWon),
              refunded: won(correction.refundedWon),
            })}
          </p>
          <p>
            {t('kasl.commerce.refunds.correction.basis', {
              basis: t(`kasl.commerce.refunds.correction.basis.${correction.basis}`),
            })}
          </p>
          <p className="wrap-anywhere whitespace-pre-line">
            {t('kasl.commerce.refunds.correction.reason', { reason: correction.reason })}
          </p>
          {correction.totalWon === correction.refundedWon && (
            <p>{t('kasl.commerce.refunds.correction.ended')}</p>
          )}
        </li>
      ))}
    </ul>
  );
}

/**
 * 판매자가 수락한 상품의 대금보다 적게 환급하는 근거와, 환급할 금액을 정정한 기록. 이메일을 받지 못한 구매자도 이유를 확인하고 이의를 제기할 수 있게 한다.
 */
function RefundAmountReasons({ request }: { request: MyWithdrawal }) {
  const t = useCommerceT();
  const { shortfallBasis, shortfallReason, corrections } = request;
  // 공제의 근거로 정정하면 적게 환급하는 근거도 그 내용으로 달라진다. 같은 내용을 두 번 표시하지 않는다
  const repeated = corrections.some(
    ({ basis, reason }) => basis === shortfallBasis && reason === shortfallReason,
  );
  if (shortfallBasis === null && corrections.length === 0) return null;
  return (
    <>
      {shortfallBasis !== null && !repeated && (
        <>
          <p>
            {t('kasl.commerce.withdrawal.shortfallBasis', {
              basis: t(`kasl.commerce.withdrawal.shortfallBasis.${shortfallBasis}`),
            })}
          </p>
          {shortfallReason !== null && (
            <p className="wrap-anywhere whitespace-pre-line">
              {t('kasl.commerce.withdrawal.shortfallReason', { reason: shortfallReason })}
            </p>
          )}
        </>
      )}
      <RefundCorrections corrections={corrections} />
      <p>{t('kasl.commerce.refunds.amountHelp')}</p>
    </>
  );
}

/** 물건을 돌려보내는 비용. 물건이 없거나 주문할 때 표시하지 않았으면 그리지 않는다 */
export function ReturnCost({ order }: { order: MyOrderDetail }) {
  const t = useCommerceT();
  const locale = useLocale();
  if (order.returnCost === null) return null;
  return <p data-kasl-return-cost="">{returnCostText(order.returnCost, t, locale)}</p>;
}

/** 신청한 상품과 수량. 하루에 여러 번 신청할 수 있어 신청한 날과 함께 신청을 구분하는 이름으로도 사용한다 */
function itemsText(items: readonly WithdrawalItem[], t: Translate, locale: string): string {
  return items
    .map((item) =>
      t('kasl.commerce.withdrawal.items.one', {
        name: itemName(item),
        count: formatNumber(item.quantity, locale),
      }),
    )
    .join(', ');
}

/**
 * 대금을 환급하는 기한. 배송한 물건은 판매자가 돌려받은 날부터, 그 밖의 상품은 청약철회를 한 날부터 계산하므로 함께 신청했으면 둘을
 * 나누어 표시한다(전자상거래법 제18조 제2항).
 */
export function refundDueTexts(
  request: MyWithdrawal,
  t: Translate,
  day: (date: string) => string,
): string[] {
  const settled =
    request.closedAt !== null ||
    request.acceptedRefundWon === 0 ||
    (request.status !== 'REQUESTED' && request.status !== 'ACCEPTED') ||
    request.items.every((item) => item.unitPriceWon === 0);
  if (settled) return [];
  const { refundDueRule: rule, refundDueOn: due, returnedOn } = request;
  if (rule === 'MIXED') {
    return [
      due === null
        ? t('kasl.commerce.withdrawal.due.othersFrom', { date: day(request.declaredOn) })
        : t('kasl.commerce.withdrawal.due.others', { date: day(due) }),
      returnedOn === null
        ? t('kasl.commerce.withdrawal.due.goods')
        : t('kasl.commerce.withdrawal.due.goodsFrom', { date: day(returnedOn) }),
    ];
  }
  if (due !== null) return [t('kasl.commerce.withdrawal.refundDueOn', { date: day(due) })];
  if (rule === 'FROM_DECLARATION') {
    return [t('kasl.commerce.withdrawal.due.from', { date: day(request.declaredOn) })];
  }
  return [
    returnedOn === null
      ? t('kasl.commerce.withdrawal.due.goods')
      : t('kasl.commerce.withdrawal.due.goodsFrom', { date: day(returnedOn) }),
  ];
}

/** 상품 하나의 처리 결과: 수락한 수량, 거절한 수량, 거절한 근거와 이유 */
function ItemResult({ item }: { item: WithdrawalItem }) {
  const t = useCommerceT();
  const locale = useLocale();
  return (
    <li data-kasl-withdrawal-item={item.lineSeq}>
      {/* 목록 표시가 사라지지 않게 배치는 안쪽 요소가 맡는다 */}
      <span className="flex flex-col gap-1">
        <span className="font-bold wrap-anywhere">{itemName(item)}</span>
        <span>
          {t('kasl.commerce.withdrawal.items.result', {
            requested: formatNumber(item.quantity, locale),
            accepted: formatNumber(item.acceptedQuantity, locale),
            rejected: formatNumber(item.rejectedQuantity, locale),
          })}
        </span>
        {item.rejectionBasis !== null && (
          <span>
            {t('kasl.commerce.withdrawal.rejectionBasis', {
              basis: t(`kasl.commerce.withdrawal.rejectionBasis.${item.rejectionBasis}`),
            })}
          </span>
        )}
        {item.rejectionReason !== null && (
          <span className="whitespace-pre-line">
            {t('kasl.commerce.withdrawal.rejection', { reason: item.rejectionReason })}
          </span>
        )}
        {item.ordinaryRejectionBasis !== null && (
          <span>
            {t('kasl.commerce.withdrawal.ordinaryRejectionBasis', {
              basis: t(`kasl.commerce.withdrawal.rejectionBasis.${item.ordinaryRejectionBasis}`),
            })}
          </span>
        )}
        {item.ordinaryRejectionReason !== null && (
          <span className="whitespace-pre-line">
            {t('kasl.commerce.withdrawal.ordinaryRejection', {
              reason: item.ordinaryRejectionReason,
            })}
          </span>
        )}
      </span>
    </li>
  );
}

/** 지금까지의 신청과 판매자의 처리. 처리하기 전의 신청은 구매자가 취소할 수 있다 */
export function WithdrawalRequests({
  requests,
  returnCost = null,
  heading: Heading = 'h3',
  title,
  page,
  onChanged,
}: {
  requests: readonly MyWithdrawal[];
  /** 주문할 때 표시한 반환 비용. 일반 청약철회로 수락한 때에 누가 부담하는지 알리는 데 사용한다 */
  returnCost?: OrderReturnCost | null;
  heading?: 'h2' | 'h3';
  title?: string;
  page: CommercePageProps;
  onChanged: () => Promise<unknown>;
}) {
  const t = useCommerceT();
  const locale = useLocale();
  const day = useDay();
  const commerce = useMemo(() => createCommerceApi(page.client), [page.client]);
  const [cancelling, setCancelling] = useState<MyWithdrawal | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [headingRef, focusHeading] = useHeadingFocus();
  if (requests.length === 0) return null;
  const cancel = (request: MyWithdrawal) => {
    setBusy(true);
    setError(null);
    commerce
      .cancelWithdrawal(request.id)
      .then(async () => {
        await onChanged();
        setCancelling(null);
        // 누른 버튼이 사라진다
        focusHeading();
        announce(t('kasl.commerce.withdrawal.cancelled'));
      })
      .catch((reason: unknown) => {
        setError(describeFailure(reason, t));
      })
      .finally(() => {
        setBusy(false);
      });
  };
  return (
    <div className="flex flex-col gap-3">
      <Heading ref={headingRef} className={Heading === 'h2' ? 'text-xl font-bold' : 'font-bold'}>
        {title ?? t('kasl.commerce.withdrawal.requests')}
      </Heading>
      <ul className="flex flex-col gap-3">
        {requests.map((request) => {
          const declared = formatDate(`${request.declaredOn}T00:00:00+09:00`, locale);
          const items = itemsText(request.items, t, locale);
          const decided = request.status === 'ACCEPTED' || request.status === 'REJECTED';
          const status = request.partlyRejected ? 'PARTLY_ACCEPTED' : request.status;
          return (
            <li
              key={request.id}
              className="border-line rounded-card flex flex-col items-start gap-2 border p-4"
              data-kasl-withdrawal={request.status}
            >
              <p className="font-bold wrap-anywhere">
                {t('kasl.commerce.withdrawal.request', { date: declared, items })}
              </p>
              <StatusBadge
                tone={request.partlyRejected ? 'warning' : STATUS_TONE[request.status]}
                wrap
              >
                {t(`kasl.commerce.withdrawal.status.${status}`)}
              </StatusBadge>
              <p>
                {t('kasl.commerce.withdrawal.requestedGround', {
                  ground: t(`kasl.commerce.withdrawal.ground.${request.ground}`),
                })}
              </p>
              {(request.acceptedGround ?? null) !== null && (
                <p>
                  {t('kasl.commerce.withdrawal.acceptedGround', {
                    ground: t(
                      request.acceptedGround === 'CHANGE_OF_MIND' && returnCost?.kind === 'SELLER'
                        ? 'kasl.commerce.withdrawal.acceptedGround.CHANGE_OF_MIND.sellerBears'
                        : `kasl.commerce.withdrawal.acceptedGround.${request.acceptedGround as MyWithdrawal['ground']}`,
                    ),
                  })}
                </p>
              )}
              {(request.acceptedGroundReason ?? null) !== null && (
                <p className="whitespace-pre-line">
                  {t('kasl.commerce.withdrawal.acceptedGroundReason', {
                    reason: request.acceptedGroundReason ?? '',
                  })}
                </p>
              )}
              {request.acceptedRefundWon !== null && (
                <p>
                  {t('kasl.commerce.withdrawal.acceptedRefund', {
                    amount: formatNumber(request.acceptedRefundWon, locale),
                  })}
                </p>
              )}
              <RefundAmountReasons request={request} />
              {refundDueTexts(request, t, day).map((text) => (
                <p key={text}>{text}</p>
              ))}
              {decided && (
                <ul className="flex list-disc flex-col gap-3 ps-6">
                  {request.items.map((item) => (
                    <ItemResult key={item.lineSeq} item={item} />
                  ))}
                </ul>
              )}
              {request.items.some((item) => item.rejectedQuantity > 0) && (
                <p>{t('kasl.commerce.withdrawal.rejectionHelp')}</p>
              )}
              {request.status === 'REQUESTED' && (
                <button
                  type="button"
                  className={`${subtleButtonClass} max-w-full print:hidden`}
                  onClick={() => {
                    setError(null);
                    setCancelling(request);
                  }}
                >
                  {t('kasl.commerce.withdrawal.cancel', { date: declared, items })}
                </button>
              )}
            </li>
          );
        })}
      </ul>
      <ConfirmDialog
        open={cancelling !== null}
        title={t('kasl.commerce.withdrawal.cancelTitle')}
        description={t('kasl.commerce.withdrawal.cancelBody')}
        confirmLabel={t('kasl.commerce.withdrawal.cancelConfirm')}
        cancelLabel={t('kasl.commerce.withdrawal.cancelStay')}
        busy={busy}
        error={error}
        onConfirm={() => {
          if (cancelling !== null) cancel(cancelling);
        }}
        onCancel={() => {
          setCancelling(null);
        }}
      />
    </div>
  );
}
