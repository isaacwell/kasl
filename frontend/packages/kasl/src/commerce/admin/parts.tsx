import { useQuery } from '@tanstack/react-query';
import { type ReactNode, type Ref, type SyntheticEvent, useId } from 'react';
import { useSearchParams } from 'react-router';
import { AdminForm, SelectField, TextField } from '../../admin/AdminForm.tsx';
import { describeAuthError } from '../../admin/auth/errors.ts';
import { TextLink } from '../../admin/Button.tsx';
import { DataTable, type DataTableColumn } from '../../admin/DataTable.tsx';
import { useShowFailure } from '../../admin/Failure.tsx';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../../admin/FilterBar.tsx';
import { useFilterDraft } from '../../admin/filter-draft.ts';
import { keepSize, paginationOf, usePagingParams } from '../../admin/paging.ts';
import { ErrorState, LoadingState, PageHeader } from '../../admin/parts.tsx';
import { Notice } from '../../admin/Notice.tsx';
import { StatusBadge, type Tone } from '../../admin/StatusBadge.tsx';
import { isReauthRequired } from '../../api/errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { type FormErrors, type FormState, useForm } from '../../headless/form.ts';
import { formatDate, formatDateTime, formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import type { OrderChargeItem, OrderLineItem } from '../api.ts';
import { supplyText } from '../parts.tsx';
import {
  type AdminOrderDetail,
  type AdminOrderSummary,
  type AdminRefund,
  type AdminWithdrawalSummary,
  commerceListUrl,
  commerceOrderPath,
  commerceOrderRefundPath,
  orderRefundAnchor,
  useCommerceAdminApi,
} from './api.ts';
import { useCommerceAdminT } from './messages/index.ts';

type Translate = ReturnType<typeof useCommerceAdminT>;

/** 화면이 함께 사용하는 값의 표시: 금액, 날짜(`YYYY-MM-DD`), 시각. 값이 없으면 "없음" */
export function useShown() {
  const t = useCommerceAdminT();
  const locale = useLocale();
  const none = t('kasl.commerceAdmin.none');
  return {
    none,
    won: (amount: number | null) =>
      amount === null ? none : t('kasl.commerce.won', { amount: formatNumber(amount, locale) }),
    day: (date: string | null) =>
      date === null ? none : formatDate(`${date}T00:00:00+09:00`, locale),
    time: (instant: string | null) => (instant === null ? none : formatDateTime(instant, locale)),
  };
}

/** 처리한 사람. 서버가 준 "종류:번호"를 이름으로 표시한다 */
export function actorText(actor: string | null, t: Translate): string {
  if (actor === null) return t('kasl.commerceAdmin.none');
  const [type = '', id] = actor.split(':');
  if (type === 'admin' && id !== undefined) return t('kasl.commerceAdmin.actor.admin', { id });
  if (type === 'member' && id !== undefined) return t('kasl.commerceAdmin.actor.member', { id });
  if (type === 'system') return t('kasl.commerceAdmin.actor.system');
  return actor;
}

/** 주문의 상태. 결제되었는데 처리하지 못한 주문은 "결제 전"과 구분한다 */
export function orderStatusKey(order: Pick<AdminOrderSummary, 'status' | 'paidWon'>) {
  return order.status === 'PENDING' && order.paidWon > 0 ? 'PAID_PENDING' : order.status;
}

const ORDER_TONE: Record<ReturnType<typeof orderStatusKey>, Tone> = {
  PENDING: 'warning',
  PAID_PENDING: 'danger',
  CONFIRMED: 'info',
  COMPLETED: 'success',
  VOID: 'neutral',
  CANCELLED: 'neutral',
};

export function OrderStatusBadge({
  order,
}: {
  order: Pick<AdminOrderSummary, 'status' | 'paidWon'>;
}) {
  const t = useCommerceAdminT();
  const key = orderStatusKey(order);
  return (
    <StatusBadge tone={ORDER_TONE[key]}>{t(`kasl.commerceAdmin.order.status.${key}`)}</StatusBadge>
  );
}

const WITHDRAWAL_TONE: Record<AdminWithdrawalSummary['status'], Tone> = {
  REQUESTED: 'warning',
  ACCEPTED: 'success',
  REJECTED: 'neutral',
  CANCELLED_BY_BUYER: 'neutral',
};

export function WithdrawalStatusBadge({
  status,
  partlyRejected = false,
}: {
  status: AdminWithdrawalSummary['status'];
  /** 신청한 상품이나 수량의 일부를 거절했는지 */
  partlyRejected?: boolean;
}) {
  const t = useCommerceAdminT();
  return (
    <StatusBadge tone={WITHDRAWAL_TONE[status]}>
      {t(`kasl.commerceAdmin.withdrawal.status.${partlyRejected ? 'PARTLY_ACCEPTED' : status}`)}
    </StatusBadge>
  );
}

const REFUND_TONE: Record<AdminRefund['status'], Tone> = {
  REQUESTED: 'info',
  SUCCEEDED: 'success',
  FAILED: 'danger',
  UNKNOWN: 'warning',
};

export function RefundStatusBadge({ status }: { status: AdminRefund['status'] }) {
  const t = useCommerceAdminT();
  return (
    <StatusBadge tone={REFUND_TONE[status]}>
      {t(`kasl.commerceAdmin.refund.status.${status}`)}
    </StatusBadge>
  );
}

/** 환급 기한과 남은 영업일. 기한이 지났으면 지난 영업일을 글로 표시한다 */
export function DueText({
  due,
  left,
  closed = false,
}: {
  due: string | null;
  left: number | null;
  /** 환급까지 끝났는지. 끝난 처리에는 남은 날을 표시하지 않는다 */
  closed?: boolean;
}) {
  const t = useCommerceAdminT();
  const { day } = useShown();
  if (due === null) return <>{t('kasl.commerceAdmin.due.notStarted')}</>;
  return (
    <span className="flex flex-wrap items-center gap-2">
      <span>{day(due)}</span>
      {left !== null && !closed && (
        <StatusBadge tone={left < 0 ? 'danger' : left <= 1 ? 'warning' : 'neutral'}>
          {left < 0
            ? t('kasl.commerceAdmin.due.passed', { count: -left })
            : t('kasl.commerceAdmin.due.left', { count: left })}
        </StatusBadge>
      )}
    </span>
  );
}

/**
 * 청약철회의 환급 기한. 배송한 물건은 돌려받은 날부터, 그 밖의 상품은 청약철회를 한 날부터 계산한다(전자상거래법 제18조 제2항). 둘이 함께 있으면
 * 서버가 준 날짜는 그 밖의 상품의 기한이므로, 물건의 기한이 지난 것으로 보이지 않게 나누어 표시한다.
 */
export function WithdrawalDue({ withdrawal }: { withdrawal: AdminWithdrawalSummary }) {
  const t = useCommerceAdminT();
  const { day } = useShown();
  const { status, refundDueRule: rule, returnedOn } = withdrawal;
  if (status !== 'REQUESTED' && status !== 'ACCEPTED') {
    return <>{t('kasl.commerceAdmin.due.notApplicable')}</>;
  }
  const dated = withdrawal.refundDueUnknown ? (
    t('kasl.commerceAdmin.due.unknown')
  ) : (
    <DueText
      due={withdrawal.refundDueOn}
      left={withdrawal.businessDaysLeft}
      closed={withdrawal.closedAt !== null}
    />
  );
  const fromReturn =
    returnedOn === null
      ? t('kasl.commerceAdmin.due.fromReturn')
      : t('kasl.commerceAdmin.due.fromReturnedOn', { date: day(returnedOn) });
  if (rule === 'MIXED') {
    return (
      <span className="flex flex-col gap-1" data-kasl-withdrawal-due={rule}>
        <span className="flex flex-wrap items-center gap-x-2">
          <span>{t('kasl.commerceAdmin.due.others')}</span>
          {dated}
        </span>
        <span>
          {t('kasl.commerceAdmin.due.goods')} {fromReturn}
        </span>
      </span>
    );
  }
  return rule === 'FROM_RETURN' && returnedOn === null ? <>{fromReturn}</> : <>{dated}</>;
}

/** 제목이 있는 구역 */
export function Section({
  title,
  anchor,
  headingRef,
  children,
}: {
  title: string;
  /** 주소의 `#`으로 이 구역에 바로 올 때 사용하는 id. 화면을 옮긴 뒤의 초점이 `<h1>`으로 돌아가지 않게 구역에 지정한다 */
  anchor?: string;
  headingRef?: Ref<HTMLHeadingElement>;
  children: ReactNode;
}) {
  const id = useId();
  return (
    <section
      id={anchor}
      aria-labelledby={id}
      className="border-line mb-8 flex flex-col gap-3 border-b pb-8 last:mb-0 last:border-b-0 last:pb-0"
    >
      <h2 id={id} ref={headingRef} className="text-xl font-bold">
        {title}
      </h2>
      {children}
    </section>
  );
}

export type Fact = readonly [name: string, value: ReactNode];

/** 이름과 값의 목록. null인 줄은 그리지 않는다 */
export function Facts({ items, id }: { items: readonly (Fact | null)[]; id?: string }) {
  return (
    <dl id={id} className="flex flex-col gap-2">
      {items
        .filter((item): item is Fact => item !== null)
        .map(([name, value]) => (
          <div key={name} className="flex flex-wrap gap-x-4">
            <dt className="text-text-muted w-48 max-w-full shrink-0">{name}</dt>
            <dd className="min-w-0 wrap-anywhere whitespace-pre-line">{value}</dd>
          </div>
        ))}
    </dl>
  );
}

/** 주문의 상품. 환급할 금액을 정할 때 확인하는 값(금액, 공급을 시작한 때와 마친 때, 청약철회의 제한)을 함께 표시한다 */
export function LineTable({ lines }: { lines: readonly OrderLineItem[] }) {
  const t = useCommerceAdminT();
  const locale = useLocale();
  const { won, time } = useShown();
  return (
    <DataTable
      caption={t('kasl.commerce.lines.title')}
      captionHidden
      columns={[
        {
          id: 'name',
          header: t('kasl.commerceAdmin.line.name'),
          rowHeader: true,
          cell: (line) => (
            <span className="flex flex-col">
              <span>{line.name}</span>
              {line.option !== null && (
                <span className="text-text-muted font-normal">{line.option}</span>
              )}
            </span>
          ),
        },
        {
          id: 'kind',
          nowrap: true,
          header: t('kasl.commerceAdmin.line.kind'),
          cell: (line) => t(`kasl.commerceAdmin.line.kind.${line.kind}`),
        },
        {
          id: 'quantity',
          align: 'end',
          nowrap: true,
          header: t('kasl.commerce.lines.quantity'),
          cell: (line) => (
            <span className="flex flex-col">
              <span>{formatNumber(line.quantity, locale)}</span>
              {line.withdrawnQuantity > 0 && (
                <span className="text-text-muted">
                  {t('kasl.commerceAdmin.line.withdrawn', {
                    count: formatNumber(line.withdrawnQuantity, locale),
                  })}
                </span>
              )}
            </span>
          ),
        },
        {
          id: 'amount',
          align: 'end',
          nowrap: true,
          header: t('kasl.commerce.lines.amount'),
          cell: (line) => won(line.amountWon),
        },
        {
          id: 'supply',
          header: t('kasl.commerce.lines.supply'),
          cell: (line) => (
            <span className="flex flex-col">
              <span>{supplyText(line, t, locale) ?? t('kasl.commerceAdmin.line.noSupply')}</span>
              {line.supplyStartedAt !== null && line.suppliedAt !== null && (
                <span className="text-text-muted">
                  {t('kasl.commerceAdmin.line.startedAt', { time: time(line.supplyStartedAt) })}
                </span>
              )}
            </span>
          ),
        },
        {
          id: 'rule',
          header: t('kasl.commerceAdmin.line.rule'),
          cell: (line) =>
            line.withdrawalRule === 'CONDITIONAL' && line.withdrawalLimit !== null
              ? t(`kasl.commerceAdmin.line.limit.${line.withdrawalLimit}`)
              : t(`kasl.commerceAdmin.line.rule.${line.withdrawalRule}`),
        },
      ]}
      rows={lines}
      getRowId={(line) => String(line.seq)}
      getRowName={(line) => line.name}
    />
  );
}

/** 배송비, 추가 금액, 할인 */
export function chargeFacts(charges: readonly OrderChargeItem[], t: Translate, locale: string) {
  return charges.map((charge, index): Fact => {
    const amount = formatNumber(charge.amountWon, locale);
    const discount = charge.kind === 'DISCOUNT';
    const name = discount
      ? t('kasl.commerce.amounts.discount', { label: charge.label })
      : charge.label;
    // 이름이 같은 항목이 여럿이면 순서로 구분한다
    const repeated = charges.slice(0, index).filter((other) => other.label === charge.label).length;
    return [
      repeated === 0 ? name : `${name} ${String(repeated + 1)}`,
      t(discount ? 'kasl.commerce.minusWon' : 'kasl.commerce.won', { amount }),
    ];
  });
}

/** 환급을 요청할 수 있는 결제와 남은 금액 */
export function refundableOf(order: AdminOrderDetail) {
  const paid = order.payments.find((payment) => payment.status === 'PAID');
  const paidWon = paid?.capturedWon ?? paid?.amountWon ?? 0;
  const refundedWon = paid?.refundedWon ?? 0;
  const pendingWon = paid?.refundPendingWon ?? 0;
  return { paidWon, refundedWon, pendingWon, leftWon: paidWon - refundedWon - pendingWon };
}

/** 불러오지 못한 화면. 재인증을 취소한 것이면 그렇게 표시한다 */
export function QueryFailed({
  title,
  error,
  onRetry,
}: {
  title: string;
  error: unknown;
  onRetry: () => void;
}) {
  const t = useCommerceAdminT();
  return (
    <>
      <PageHeader title={title} />
      <ErrorState
        description={
          isReauthRequired(error) ? t('kasl.manage.reauthNeeded') : describeAuthError(error, t)
        }
        onRetry={onRetry}
      />
    </>
  );
}

export interface ProcessFormOptions<Values extends object> {
  initialValues: Values;
  validate: (values: Values) => FormErrors<Values>;
  /** 서버에 보내고 화면을 정리한다. 실패는 던진다 */
  save: (values: Values) => Promise<void>;
  /** 실패했을 때. 다른 사람이 먼저 처리한 경우를 위해 최신 내용을 다시 받는 데 사용한다 */
  onFailed: (error: unknown) => void;
  /** `onFailed`가 최신 내용을 다시 받는지. 아니면 처리할 수 없는 상태일 때 화면을 새로 고치라고 안내한다 */
  reloaded?: boolean;
}

/**
 * 처리 폼(대화상자와 청약철회의 처리·등록 화면). 서버가 거부한 입력란의 오류는 그 입력란에 표시하고, 나머지는 오류 안내로 표시한다. 처리할 수
 * 없는 상태(409)는 `code`가 대부분 같아 구분할 수 없으므로, 서버의 문구를 표시하고 최신 내용을 다시 받는다.
 */
export function useProcessForm<Values extends object>({
  initialValues,
  validate,
  save,
  onFailed,
  reloaded = false,
}: ProcessFormOptions<Values>): FormState<Values> {
  const showFailure = useShowFailure();
  return useForm<Values>({
    initialValues,
    validate,
    onSubmit: async (values) => {
      try {
        await save(values);
        return undefined;
      } catch (error) {
        const found = fieldErrorsFromApi<Values>(error);
        if (found !== undefined && Object.keys(found).every((name) => name in initialValues)) {
          return found;
        }
        showFailure(error, { reloaded });
        onFailed(error);
        return {};
      }
    },
  });
}

/** 정수 금액인지. 아니면 입력란에 표시할 오류 */
export function amountError(value: string, min: number, t: Translate): string | undefined {
  if (value.trim() === '') return t('kasl.commerceAdmin.amount.required');
  if (!/^\d+$/.test(value) || Number(value) < min) {
    return t('kasl.commerceAdmin.amount.invalid', { min });
  }
  return undefined;
}

export interface CommerceListProps<Row> {
  /** 목록의 API 주소 */
  url: string;
  filters: readonly string[];
  filterLabel: (filter: string) => string;
  formLabel: string;
  searchHelp: string;
  caption: string;
  summary: (total: number, filter: string) => string;
  empty: string;
  columns: readonly DataTableColumn<Row>[];
  getRowId: (row: Row) => string;
  getRowName: (row: Row) => string;
}

/** 주문·청약철회·환급의 목록. 조건과 검색어는 주소에 두고 [적용]을 눌러야 변경된다(KWCAG 7.2.1) */
export function CommerceList<Row>({
  url,
  filters,
  filterLabel,
  formLabel,
  searchHelp,
  caption,
  summary,
  empty,
  columns,
  getRowId,
  getRowName,
}: CommerceListProps<Row>) {
  const t = useCommerceAdminT();
  const api = useCommerceAdminApi();
  const [params, setParams] = useSearchParams();
  const paging = usePagingParams();
  const requested = params.get('filter') ?? 'ALL';
  const filter = filters.includes(requested) ? requested : 'ALL';
  const q = params.get('q') ?? '';
  const { draft, setDraft, willApply } = useFilterDraft({ filter, q }, `${filter}|${q}`);
  const query = { filter, q, page: paging.page, size: paging.size };
  const list = useQuery({
    queryKey: apiKey(commerceListUrl(url, query)),
    queryFn: ({ signal }) => api.list<Row>(url, query, { signal }),
    placeholderData: (previous) => previous,
  });
  const apply = (event: SyntheticEvent) => {
    event.preventDefault();
    const text = draft.q.trim();
    willApply(`${draft.filter}|${text}`);
    setParams({
      ...(draft.filter === 'ALL' ? {} : { filter: draft.filter }),
      ...(text === '' ? {} : { q: text }),
      ...keepSize(params),
    });
  };
  return (
    <>
      <AdminForm role="search" aria-label={formLabel} className="mb-4" onSubmit={apply}>
        <FilterBar>
          <SelectField
            label={t('kasl.commerceAdmin.filter')}
            value={draft.filter}
            onChange={(next) => {
              setDraft((current) => ({ ...current, filter: next }));
            }}
            options={filters.map((value) => ({ value, label: filterLabel(value) }))}
          />
          <TextField
            label={t('kasl.commerceAdmin.search')}
            help={searchHelp}
            type="search"
            autoComplete="off"
            maxLength={100}
            value={draft.q}
            onChange={(next) => {
              setDraft((current) => ({ ...current, q: next }));
            }}
          />
          <FilterBarControls>
            <FilterApplyButton />
          </FilterBarControls>
        </FilterBar>
      </AdminForm>
      {list.isPending ? (
        <LoadingState />
      ) : isLoadFailed(list) ? (
        <ErrorState onRetry={() => void list.refetch()} />
      ) : (
        <DataTable
          busy={list.isPlaceholderData}
          caption={caption}
          summary={summary(list.data.totalItems, filter)}
          columns={columns}
          rows={list.data.items}
          getRowId={getRowId}
          getRowName={getRowName}
          empty={filter === 'ALL' && q === '' ? empty : t('kasl.commerceAdmin.emptyFiltered')}
          pagination={paginationOf(paging, list.data)}
        />
      )}
    </>
  );
}

/** 환급의 목록에 사용하는 열. 주문 상세에서는 주문 번호의 열이 없다 */
export function useRefundColumns(withOrder: boolean): DataTableColumn<AdminRefund>[] {
  const t = useCommerceAdminT();
  const { won, day, time, none } = useShown();
  return [
    {
      id: 'requestedAt',
      header: t('kasl.commerceAdmin.refund.requestedAt'),
      rowHeader: !withOrder,
      nowrap: true,
      cell: (refund) => (
        <span
          className="flex flex-col"
          {...(withOrder ? {} : { id: orderRefundAnchor(refund.id), tabIndex: -1 })}
        >
          <span>{time(refund.requestedAt)}</span>
          <span className="text-text-muted">
            {t('kasl.commerceAdmin.refund.number', { id: refund.id })}
          </span>
        </span>
      ),
    },
    ...(withOrder
      ? [
          {
            id: 'order',
            header: t('kasl.commerce.field.number'),
            rowHeader: true,
            cell: (refund: AdminRefund) => (
              <TextLink to={commerceOrderPath(refund.orderId)}>{refund.orderNumber}</TextLink>
            ),
          },
        ]
      : []),
    {
      id: 'amount',
      header: t('kasl.commerceAdmin.refund.amount'),
      nowrap: true,
      align: 'end',
      cell: (refund) => won(refund.amountWon),
    },
    {
      id: 'status',
      header: t('kasl.commerceAdmin.field.status'),
      cell: (refund) => (
        <span className="flex flex-col items-start gap-1">
          <RefundStatusBadge status={refund.status} />
          {refund.completedAt !== null && (
            <span>
              {t('kasl.commerceAdmin.refund.completedAt', { time: time(refund.completedAt) })}
            </span>
          )}
          {refund.status !== 'SUCCEEDED' &&
            refundDueLines(refund, { won, day }, t).map((text) => <span key={text}>{text}</span>)}
          {refund.restoreMatchedAt !== null && (
            <span>
              {t('kasl.commerceAdmin.refund.restoreMatched', {
                time: time(refund.restoreMatchedAt),
              })}
            </span>
          )}
          {failureText(refund, t) !== null && <span>{failureText(refund, t)}</span>}
          {refund.dismissedAt !== null && (
            <>
              <span>
                {t('kasl.commerceAdmin.refund.dismissedAt', {
                  time: time(refund.dismissedAt),
                  actor: refund.dismissedBy === null ? none : actorText(refund.dismissedBy, t),
                })}
              </span>
              <span className="whitespace-pre-line">
                {t('kasl.commerceAdmin.refund.dismissedReason', {
                  reason: refund.dismissedReason ?? none,
                })}
              </span>
            </>
          )}
          {refund.correctedAt !== null && (
            <>
              <span>
                {t('kasl.commerceAdmin.refund.correctedAt', {
                  time: time(refund.correctedAt),
                  actor: refund.correctedBy === null ? none : actorText(refund.correctedBy, t),
                })}
              </span>
              <span>
                {t('kasl.commerceAdmin.refund.correctedAmount', {
                  before: won(refund.amountWon),
                  after: won(refund.correctedAmountWon),
                })}
              </span>
              {refund.correctedBasis !== null && (
                <span>
                  {t('kasl.commerceAdmin.refund.correctedBasis', {
                    basis: t(`kasl.commerceAdmin.correct.basis.${refund.correctedBasis}`),
                  })}
                </span>
              )}
              <span className="whitespace-pre-line">
                {t('kasl.commerceAdmin.refund.correctedReason', {
                  reason: refund.correctedReason ?? none,
                })}
              </span>
              {refund.correctedSuccessorId !== null && (
                <TextLink to={commerceOrderRefundPath(refund.orderId, refund.correctedSuccessorId)}>
                  {t('kasl.commerceAdmin.refund.successor', {
                    id: refund.correctedSuccessorId,
                    amount: won(refund.correctedAmountWon),
                  })}
                </TextLink>
              )}
            </>
          )}
          {/* 업체가 거절한 환급에만 업체의 응답이 있다. 그 밖의 이유는 서버가 작성한 설명이라 위의 안내와 같은 내용이다 */}
          {refund.failureText !== null &&
            (refund.failureCategory === 'REJECTED' || failureText(refund, t) === null) && (
              <span className="text-text-muted">
                {t('kasl.commerceAdmin.refund.failureText', { text: refund.failureText })}
              </span>
            )}
          {refund.followupError !== null && (
            <span>
              {t('kasl.commerceAdmin.refund.followupError', { error: refund.followupError })}
            </span>
          )}
        </span>
      ),
    },
    {
      id: 'reason',
      header: t('kasl.commerceAdmin.refund.reason'),
      cell: (refund) => (
        <span className="flex flex-col">
          <span>{t(`kasl.commerceAdmin.refund.reason.${refund.reason}`)}</span>
          {refund.reasonText !== null && (
            <span className="text-text-muted">{refund.reasonText}</span>
          )}
        </span>
      ),
    },
    {
      id: 'origin',
      header: t('kasl.commerceAdmin.refund.origin'),
      cell: (refund) => (
        <span className="flex flex-col">
          <span>{originText(refund, t)}</span>
          {providerMatchText(refund, t) !== null && <span>{providerMatchText(refund, t)}</span>}
          {hasDelayInterest(refund) && (
            <span>
              {t(
                delayInterestExpected(refund)
                  ? 'kasl.commerceAdmin.refund.delayInterest.expected'
                  : 'kasl.commerceAdmin.refund.delayInterest',
                { amount: won(refund.delayInterestWon ?? 0) },
              )}
            </span>
          )}
          {refund.delayInterestPaidOn !== null ? (
            <span>
              {t('kasl.commerceAdmin.refund.delayInterest.paid', {
                date: day(refund.delayInterestPaidOn),
                method: refund.delayInterestMethod ?? none,
              })}
            </span>
          ) : (
            owesDelayInterest(refund) && (
              <span>{t('kasl.commerceAdmin.refund.delayInterest.unpaid')}</span>
            )
          )}
          <span className="text-text-muted">
            {t('kasl.commerceAdmin.refund.actor', { actor: actorText(refund.actor, t) })}
          </span>
        </span>
      ),
    },
  ];
}

/**
 * 환급 기한. 배송한 물건과 그 밖의 상품을 함께 청약철회했으면 기한을 계산하는 날이 달라 둘로 나누고, 각각의 대금을 함께 표시한다(전자상거래법
 * 제18조 제2항).
 */
export function refundDueLines(
  refund: Pick<AdminRefund, 'amountWon' | 'dueOn' | 'goodsAmountWon' | 'goodsDueOn'>,
  { won, day }: Pick<ReturnType<typeof useShown>, 'won' | 'day'>,
  t: Translate,
): string[] {
  const { amountWon, dueOn, goodsAmountWon, goodsDueOn } = refund;
  const dated = (date: string) => t('kasl.commerceAdmin.refund.dueOn', { date: day(date) });
  if (goodsAmountWon === null) return dueOn === null ? [] : [dated(dueOn)];
  const others = amountWon - goodsAmountWon;
  return [
    ...(others > 0 && dueOn !== null
      ? [
          t('kasl.commerceAdmin.refund.due.others', {
            amount: won(others),
            due: dated(dueOn),
          }),
        ]
      : []),
    t('kasl.commerceAdmin.refund.due.goods', {
      amount: won(goodsAmountWon),
      due: goodsDueOn === null ? t('kasl.commerceAdmin.refund.due.notReturned') : dated(goodsDueOn),
    }),
  ];
}

/** 환급은 끝났지만 지연배상금을 지급한 기록이 없는지. 이때만 지급한 사실을 기록할 수 있다 */
export function owesDelayInterest(refund: AdminRefund): boolean {
  return (
    refund.status === 'SUCCEEDED' && hasDelayInterest(refund) && refund.delayInterestPaidOn === null
  );
}

function hasDelayInterest({ delayInterestWon }: AdminRefund): boolean {
  return (delayInterestWon ?? 0) > 0;
}

/** 끝나지 않은 환급의 지연배상금은 오늘 환급을 마친다고 가정한 금액이라 날마다 달라진다. 끝난 환급은 확정한 금액이다 */
function delayInterestExpected({ status, retryable }: AdminRefund): boolean {
  return status === 'FAILED' ? retryable : status !== 'SUCCEEDED';
}

/**
 * 지급하지 않은 지연배상금이 있는 환급의 안내. 결제한 금액을 넘는 돈은 결제를 취소해 지급할 수 없으므로 판매자가 따로 지급해야 한다.
 */
export function DelayInterestNotice({ refunds }: { refunds: readonly AdminRefund[] }) {
  const t = useCommerceAdminT();
  if (!refunds.some((refund) => hasDelayInterest(refund) && refund.delayInterestPaidOn === null))
    return null;
  return <Notice tone="warning">{t('kasl.commerceAdmin.refund.delayInterest.separate')}</Notice>;
}

/**
 * 업체의 관리 화면에서 한 환급을 기한이 빠른 환급부터 제외했고 아직 처리하지 않은 환급이 남아 있을 때의 안내. 어느 환급이었는지는 업체가 알려 주지 않아
 * 추정이므로, 관리자가 대조하고 다른 환급이었을 때 처리할 방법을 함께 표시한다.
 */
export function ProviderRefundNotice({ refunds }: { refunds: readonly AdminRefund[] }) {
  const t = useCommerceAdminT();
  const { won } = useShown();
  const ordered = refunds.filter((refund) => refund.providerMatch === 'ORDERED');
  if (ordered.length === 0 || !refunds.some((refund) => refund.manuallyReplaceable)) return null;
  const amount = won(ordered.reduce((sum, refund) => sum + refund.amountWon, 0));
  return (
    <Notice tone="warning">
      <p>{t('kasl.commerceAdmin.refund.providerOrdered', { amount })}</p>
      <ul className="flex list-disc flex-col gap-1 ps-6">
        <li>{t('kasl.commerceAdmin.refund.providerOrdered.check')}</li>
        <li>{t('kasl.commerceAdmin.refund.providerOrdered.other')}</li>
        <li>{t('kasl.commerceAdmin.refund.providerOrdered.none')}</li>
      </ul>
    </Notice>
  );
}

/** 업체의 관리 화면에서 한 환급을 어느 환급에서 제외했는지. 그런 환급이 아니면 null */
function providerMatchText({ providerMatch }: AdminRefund, t: Translate): string | null {
  switch (providerMatch) {
    case 'SINGLE':
    case 'ORDERED':
    case 'CONFIRMED':
    case 'UNMATCHED':
      return t(`kasl.commerceAdmin.refund.providerMatch.${providerMatch}`);
    default:
      return null;
  }
}

/** 환급에 실패한 이유. 서버가 새 구분을 추가하면 문구를 추가할 때까지 업체의 응답만 표시한다 */
function failureText({ status, failureCategory }: AdminRefund, t: Translate): string | null {
  if (status !== 'FAILED') return null;
  switch (failureCategory) {
    case 'REJECTED':
    case 'REFUNDED_AT_PROVIDER':
    case 'REPLACED_BY_MANUAL':
    case 'DISMISSED':
    case 'CORRECTED':
    case 'AMOUNT_CHANGED':
    case 'EXCEEDED':
    case 'PARTIAL_UNSUPPORTED':
    case 'PAYMENT_MISMATCH':
    case 'FOUND_AFTER_RESTORE':
    case 'PROVIDER_REFUND_FOUND':
      return t(`kasl.commerceAdmin.refund.failure.${failureCategory}`);
    default:
      return null;
  }
}

function originText({ origin, manualMethod }: AdminRefund, t: Translate): string {
  switch (origin) {
    case 'module':
      return t('kasl.commerceAdmin.refund.origin.module');
    case 'provider-side':
      return t('kasl.commerceAdmin.refund.origin.providerSide');
    case 'manual':
      return t('kasl.commerceAdmin.refund.origin.manual', {
        method: manualMethod ?? t('kasl.commerceAdmin.none'),
      });
    case 'auto-cancel':
      return t('kasl.commerceAdmin.refund.origin.autoCancel');
    default:
      return t('kasl.commerceAdmin.unnamed');
  }
}
