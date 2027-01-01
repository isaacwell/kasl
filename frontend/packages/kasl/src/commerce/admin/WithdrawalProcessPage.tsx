import { useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useNavigate } from 'react-router';
import {
  AdminForm,
  NumberField,
  RadioGroupField,
  TextAreaField,
  useFormGuard,
} from '../../admin/AdminForm.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { Button, LinkButton } from '../../admin/Button.tsx';
import { Notice, useNotify } from '../../admin/Notice.tsx';
import { BackLink, PageHeader } from '../../admin/parts.tsx';
import { PersonalDataNotice } from '../../admin/PersonalDataNotice.tsx';
import { isApiError } from '../../api/errors.ts';
import type { FormState } from '../../headless/form.ts';
import { numberErrorText, numberRangeText } from '../../headless/number.ts';
import { formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { itemName } from '../withdrawal-items.tsx';
import { AmountField, refundAmountError } from './AmountField.tsx';
import {
  ADMIN_COMMERCE_URL,
  COMMERCE_ORDERS_MENU,
  type AdminWithdrawalDetail,
  type AdminWithdrawalItem,
  type RejectionBasis,
  type RejectionOption,
  type ShortfallBasis,
  type WithdrawalItemRejection,
  commerceOrderRefundsPath,
  commerceRefundsPathFor,
  commerceWithdrawalPath,
  useCommerceAdminApi,
} from './api.ts';
import { useCommerceAdminT } from './messages/index.ts';
import { Facts, Section, useProcessForm, useShown } from './parts.tsx';
import { entry } from './RefundDialogs.tsx';
import {
  RefundLaw,
  WithdrawalReference,
  WithdrawalScreen,
  basisText,
  shortfallText,
  useWithdrawalOrder,
  withdrawnLines,
} from './withdrawal-parts.tsx';

/**
 * 청약철회의 처리(`/commerce-refunds/withdrawals/:id/process`). 상품마다 수락하거나 법령이 정한 근거로 거절하고, 수락한 상품의 환급할 금액을 입력한다.
 * 확인할 값과 법령의 안내가 많아 대화상자가 아니라 화면으로 만든다.
 */
export function CommerceWithdrawalProcessPage() {
  const t = useCommerceAdminT();
  return (
    <WithdrawalScreen>
      {(withdrawal, reload) =>
        withdrawal.summary.status === 'REQUESTED' ? (
          <Process withdrawal={withdrawal} reload={reload} />
        ) : (
          <>
            <PageHeader
              title={t('kasl.commerceAdmin.process.title')}
              description={t('kasl.commerceAdmin.withdrawal.decided')}
            />
            <BackLink
              to={commerceWithdrawalPath(withdrawal.summary.id)}
              label={t('kasl.commerceAdmin.withdrawal.title')}
            />
          </>
        )
      }
    </WithdrawalScreen>
  );
}

/** 상품마다 정하는 값. 이름의 끝은 상품의 순서다 */
interface ItemValues {
  [decision: `decision:${number}`]: '' | 'accept' | 'reject';
  [rejected: `rejected:${number}`]: string;
  [basis: `basis:${number}`]: RejectionBasis | '';
  [reason: `reason:${number}`]: string;
  [ordinaryBasis: `ordinaryBasis:${number}`]: RejectionBasis | '';
  [ordinaryReason: `ordinaryReason:${number}`]: string;
}

interface ProcessValues extends ItemValues {
  /** 표시·계약과 다르다는 신청을 어느 근거로 수락하는지. 그 밖의 신청에서는 묻지 않는다 */
  as: '' | 'requested' | 'changeOfMind';
  asChangeOfMindReason: string;
  refundWon: string;
  /** `NONE`은 근거를 기록하지 않는다는 선택이다. 할인을 나누어 적용한 범위에서만 선택할 수 있다 */
  shortfallBasis: ShortfallBasis | 'NONE' | '';
  shortfallReason: string;
}

const rejectable = ({ rejectionOptions }: AdminWithdrawalItem) =>
  rejectionOptions.some(({ selectable }) => selectable);

const rejects = (values: ItemValues, { item }: AdminWithdrawalItem) =>
  values[`decision:${item.lineSeq}`] === 'reject';

const undecided = (values: ItemValues, { item }: AdminWithdrawalItem) =>
  (values[`decision:${item.lineSeq}`] ?? '') === '';

function rejectedQuantity(values: ItemValues, each: AdminWithdrawalItem): number {
  if (!rejects(values, each)) return 0;
  const { lineSeq, quantity } = each.item;
  return quantity === 1 ? 1 : Number(values[`rejected:${lineSeq}`]);
}

const acceptedQuantity = (values: ItemValues, each: AdminWithdrawalItem) =>
  undecided(values, each) ? 0 : each.item.quantity - rejectedQuantity(values, each);

/** 표시·계약과 다르지 않다고 거절하는 상품은 일반 청약철회도 할 수 없는 근거를 함께 정한다. 기간이 지났으면 서버가 정한다 */
const asksOrdinary = (values: ItemValues, { item, ordinaryRejection }: AdminWithdrawalItem) =>
  values[`basis:${item.lineSeq}`] === 'AS_AGREED' &&
  ordinaryRejection !== null &&
  ordinaryRejection.decided === null;

/** 거절할 수 있는 근거가 없는 상품만 수락으로 정하고, 나머지는 관리자가 선택할 때까지 비워 둔다 */
function initialItemValues(items: readonly AdminWithdrawalItem[]): ItemValues {
  const values: ItemValues = {};
  for (const each of items) {
    const { lineSeq, quantity } = each.item;
    values[`decision:${lineSeq}`] = rejectable(each) ? '' : 'accept';
    values[`rejected:${lineSeq}`] = String(quantity);
    values[`basis:${lineSeq}`] = '';
    values[`reason:${lineSeq}`] = '';
    values[`ordinaryBasis:${lineSeq}`] = '';
    values[`ordinaryReason:${lineSeq}`] = '';
  }
  return values;
}

/**
 * 수락한 상품의 대금과, 근거를 기록하지 않고 환급할 수 있는 가장 적은 금액. 서버가 같은 규칙으로 검사한다: 이 수락으로 주문의 상품이 모두 철회되면
 * 남은 금액 전액이고, 일부만 철회되면 주문의 할인을 나누어 적용할 수 있어 할인만큼 적게 환급할 수 있다.
 */
function acceptedAmounts(withdrawal: AdminWithdrawalDetail, values: ItemValues) {
  const { items, lines, charges, refundableWon } = withdrawal;
  const accepted = new Map(
    items.map((each) => [each.item.lineSeq, acceptedQuantity(values, each)] as const),
  );
  const whole = lines.every(
    (line) => line.quantity - line.withdrawnQuantity === (accepted.get(line.seq) ?? 0),
  );
  if (whole) return { whole, full: refundableWon, least: refundableWon };
  const price = items.reduce(
    (sum, { item }) => sum + item.unitPriceWon * (accepted.get(item.lineSeq) ?? 0),
    0,
  );
  const discount = charges
    .filter(({ kind }) => kind === 'DISCOUNT')
    .reduce((sum, { amountWon }) => sum + amountWon, 0);
  return {
    whole,
    full: Math.min(refundableWon, price),
    least: Math.max(0, Math.min(refundableWon, price - discount)),
  };
}

function Process({
  withdrawal,
  reload,
}: {
  withdrawal: AdminWithdrawalDetail;
  reload: () => Promise<unknown>;
}) {
  const t = useCommerceAdminT();
  const locale = useLocale();
  const api = useCommerceAdminApi();
  const { won } = useShown();
  const navigate = useNavigate();
  const notify = useNotify();
  const queryClient = useQueryClient();
  const guard = useFormGuard();
  const canViewOrder = useCan(`${COMMERCE_ORDERS_MENU}:VIEW`);
  const order = useWithdrawalOrder(withdrawal.summary.orderId);
  const { summary, items, refundableWon: leftWon } = withdrawal;
  // 앞의 환급이 끝나지 않았으면 서버가 수락을 거부한다
  const blocked =
    withdrawal.refundPendingWon > 0 ||
    order?.withdrawals.some(
      ({ status, closedAt }) => status === 'ACCEPTED' && closedAt === null,
    ) === true;
  // 주문을 조회할 권한이 없으면 실패한 앞의 환급이 있는지 알 수 없다. 서버가 거부한 뒤에 그 문구와 함께 환급을 확인하는 링크를 표시한다
  const [refused, setRefused] = useState(false);
  const toRefunds = (
    <LinkButton
      to={
        canViewOrder
          ? commerceOrderRefundsPath(summary.orderId)
          : commerceRefundsPathFor(summary.orderNumber)
      }
    >
      {t('kasl.commerceAdmin.process.refundPending.link')}
    </LinkButton>
  );
  const back = commerceWithdrawalPath(summary.id);
  // 결제할 금액이 없는 주문이거나 이미 모두 환급했다
  const nothing = leftWon === 0;
  const paid = order?.payments.find((payment) => payment.status === 'PAID');
  const limits = { min: 0, leftWon, partiallyRefundable: paid?.partiallyRefundable !== false };

  const accepts = (values: ProcessValues) =>
    items.some((each) => acceptedQuantity(values, each) > 0);
  const asksGround = (values: ProcessValues) =>
    summary.ground === 'NOT_AS_AGREED' && accepts(values);
  /** 근거가 필요한지. 입력한 금액이 수락한 상품의 대금 이상이면 `no`이고, 할인의 범위이면 선택이다 */
  const shortfall = (values: ProcessValues): 'no' | 'optional' | 'required' => {
    if (nothing || !accepts(values) || !/^\d+$/.test(values.refundWon)) return 'no';
    const { full, least } = acceptedAmounts(withdrawal, values);
    const refund = Number(values.refundWon);
    if (refund >= full) return 'no';
    return refund < least || refund === 0 ? 'required' : 'optional';
  };
  // 표시·계약과 달라 수락하면 판매자가 부담하는 비용은 환급액에서 제외할 수 없다(전자상거래법 제18조 제10항)
  const shortfallOptions = (values: ProcessValues) =>
    withdrawal.shortfallOptions.filter(
      ({ basis, forNotAsAgreed }) =>
        (forNotAsAgreed || !(asksGround(values) && values.as === 'requested')) &&
        !(basis === 'RETURN_COST_AGREED' && withdrawal.returnCost?.kind === 'SELLER'),
    );
  const basisOf = (values: ProcessValues): ShortfallBasis | null =>
    shortfallOptions(values).find(({ basis }) => basis === values.shortfallBasis)?.basis ?? null;

  const form = useProcessForm<ProcessValues>({
    initialValues: {
      as: '',
      asChangeOfMindReason: '',
      refundWon: '',
      shortfallBasis: '',
      shortfallReason: '',
      ...initialItemValues(items),
    },
    validate: (values) => ({
      ...Object.fromEntries(
        items.flatMap((each) => Object.entries(itemErrors(values, each, t, locale))),
      ),
      ...(asksGround(values)
        ? {
            ...entry(
              'as',
              values.as === '' ? t('kasl.commerceAdmin.accept.as.required') : undefined,
            ),
            ...entry(
              'asChangeOfMindReason',
              values.as === 'changeOfMind' && values.asChangeOfMindReason.trim() === ''
                ? t('kasl.commerceAdmin.accept.asReason.required')
                : undefined,
            ),
          }
        : {}),
      ...entry(
        'refundWon',
        nothing || !accepts(values)
          ? undefined
          : refundAmountError(values.refundWon, limits, won, t),
      ),
      ...entry(
        'shortfallBasis',
        shortfall(values) === 'required' && basisOf(values) === null
          ? t('kasl.commerceAdmin.accept.shortfall.required')
          : undefined,
      ),
      ...entry(
        'shortfallReason',
        shortfall(values) !== 'no' &&
          basisOf(values) === 'OTHER' &&
          values.shortfallReason.trim() === ''
          ? t('kasl.commerceAdmin.accept.shortfallReason.required')
          : undefined,
      ),
    }),
    save: async (values) => {
      const accepting = accepts(values);
      const rejections = items
        .filter((each) => rejects(values, each))
        // 모두 거절할 때는 수량을 보내지 않는다
        .map((each) => rejectionOf(values, each, accepting));
      if (accepting) {
        const changeOfMind = asksGround(values) && values.as === 'changeOfMind';
        const basis = shortfall(values) === 'no' ? null : basisOf(values);
        await api.acceptWithdrawal(summary.id, {
          refundWon: nothing ? 0 : Number(values.refundWon),
          rejections,
          shortfallBasis: basis,
          shortfallReason:
            basis !== null && values.shortfallReason.trim() !== ''
              ? values.shortfallReason.trim()
              : null,
          ...(asksGround(values)
            ? {
                asChangeOfMind: changeOfMind,
                asChangeOfMindReason: changeOfMind ? values.asChangeOfMindReason.trim() : null,
              }
            : {}),
        });
      } else {
        await api.rejectWithdrawal(summary.id, { rejections });
      }
      guard.saved();
      await queryClient.invalidateQueries({
        predicate: ({ queryKey: [url] }) =>
          typeof url === 'string' && url.startsWith(ADMIN_COMMERCE_URL),
      });
      notify(
        t(
          !accepting
            ? 'kasl.commerceAdmin.reject.done'
            : rejections.length > 0
              ? 'kasl.commerceAdmin.process.donePartly'
              : 'kasl.commerceAdmin.accept.done',
        ),
        { keepOnNavigate: true },
      );
      await navigate(back);
    },
    reloaded: true,
    onFailed: (error) => {
      if (isApiError(error, 'conflict')) setRefused(true);
      void reload();
    },
  });

  const { values } = form;
  const accepting = accepts(values);
  const decided = !items.some((each) => undecided(values, each));
  const short = shortfall(values);
  const amounts = acceptedAmounts(withdrawal, values);
  const acceptedPrice = items.reduce(
    (sum, each) => sum + each.item.unitPriceWon * (acceptedQuantity(values, each) || 0),
    0,
  );
  const asField = form.field('as');
  const basisField = form.field('shortfallBasis');
  const unreturned =
    summary.returnedOn === null &&
    withdrawnLines(withdrawal).some(
      (line) => line.kind === 'GOODS' && line.supplyStartedAt !== null,
    );
  return (
    <>
      <PageHeader
        title={t('kasl.commerceAdmin.process.title')}
        description={t('kasl.commerceAdmin.process.description', { number: summary.orderNumber })}
        parent={{ to: back, label: t('kasl.commerceAdmin.withdrawal.title') }}
      />
      <PersonalDataNotice />
      <WithdrawalReference withdrawal={withdrawal} order={order} />
      <AdminForm guardLeave={guard} onSubmit={form.handleSubmit}>
        <Section title={t('kasl.commerceAdmin.process.items')}>
          <p>{t('kasl.commerceAdmin.process.items.body')}</p>
          <Notice>
            <ul className="flex list-disc flex-col gap-1 ps-6">
              <li>{t('kasl.commerceAdmin.reject.body')}</li>
              <li>{t('kasl.commerceAdmin.reject.burden')}</li>
              {summary.ground === 'NOT_AS_AGREED' && (
                <li>{t('kasl.commerceAdmin.reject.notAsAgreed')}</li>
              )}
            </ul>
          </Notice>
          {items.map((each) => (
            <ItemDecision
              key={each.item.lineSeq}
              each={each}
              form={form}
              several={items.length > 1}
            />
          ))}
        </Section>

        {accepting && (
          <Section title={t('kasl.commerceAdmin.accept.form')}>
            {blocked && (
              <Notice
                tone="warning"
                title={t('kasl.commerceAdmin.process.refundPending.title')}
                actions={toRefunds}
              >
                {t('kasl.commerceAdmin.process.refundPending.body')}
              </Notice>
            )}
            {refused && !blocked && !canViewOrder && <p>{toRefunds}</p>}
            {unreturned && !nothing && (
              <Notice tone="warning">{t('kasl.commerceAdmin.accept.unreturned')}</Notice>
            )}
            {nothing ? (
              <Notice>{t('kasl.commerceAdmin.accept.nothing')}</Notice>
            ) : (
              <RefundLaw withdrawal={withdrawal} order={order} />
            )}
            {asksGround(values) && (
              <RadioGroupField
                {...asField}
                onChange={(value) => {
                  asField.onChange(value as ProcessValues['as']);
                }}
                label={t('kasl.commerceAdmin.accept.as')}
                lead={t('kasl.commerceAdmin.accept.as.why')}
                required
                options={(['requested', 'changeOfMind'] as const).map((value) => ({
                  value,
                  label: t(`kasl.commerceAdmin.accept.as.${value}`),
                  help: t(
                    value === 'changeOfMind' && withdrawal.returnCost?.kind === 'SELLER'
                      ? 'kasl.commerceAdmin.accept.as.changeOfMind.sellerBears'
                      : `kasl.commerceAdmin.accept.as.${value}.help`,
                  ),
                }))}
              />
            )}
            {asksGround(values) && values.as === 'changeOfMind' && (
              <TextAreaField
                {...form.field('asChangeOfMindReason')}
                label={t('kasl.commerceAdmin.accept.asReason')}
                help={t('kasl.commerceAdmin.accept.asReason.help')}
                required
                rows={3}
                maxLength={1000}
                autoComplete="off"
              />
            )}
            {!nothing && (
              <AmountField
                field={form.field('refundWon')}
                leftWon={leftWon}
                note={t('kasl.commerceAdmin.accept.price', { amount: won(acceptedPrice) })}
                fillAll={decided && amounts.whole}
              />
            )}
            {/* 입력한 금액에 따라 나타나는 안내를 화면 낭독기가 읽도록 자리를 미리 둔다 */}
            <div role="status" data-kasl-shortfall="">
              {short !== 'no' && (
                <Notice tone="warning" title={t('kasl.commerceAdmin.accept.shortfall.title')}>
                  {t(
                    short === 'required'
                      ? 'kasl.commerceAdmin.accept.shortfall.body'
                      : 'kasl.commerceAdmin.accept.shortfall.discount',
                    { amount: won(amounts.full) },
                  )}
                </Notice>
              )}
            </div>
            {short !== 'no' && (
              <>
                <RadioGroupField
                  {...basisField}
                  value={
                    basisOf(values) ??
                    (short === 'optional' && values.shortfallBasis === 'NONE' ? 'NONE' : '')
                  }
                  onChange={(value) => {
                    basisField.onChange(value as ProcessValues['shortfallBasis']);
                  }}
                  label={t('kasl.commerceAdmin.accept.shortfall')}
                  lead={t(
                    asksGround(values) && values.as === 'requested'
                      ? 'kasl.commerceAdmin.accept.shortfall.whySellerBears'
                      : 'kasl.commerceAdmin.accept.shortfall.why',
                  )}
                  {...(short === 'required' ? { required: true } : { optional: true })}
                  options={[
                    ...(short === 'optional'
                      ? [{ value: 'NONE', label: t('kasl.commerceAdmin.accept.shortfall.NONE') }]
                      : []),
                    ...shortfallOptions(values).map(({ basis, guide }) => ({
                      value: basis,
                      label: shortfallText(basis, t),
                      help: guide,
                    })),
                  ]}
                />
                {basisOf(values) !== null && (
                  <TextAreaField
                    {...form.field('shortfallReason')}
                    label={t('kasl.commerceAdmin.accept.shortfallReason')}
                    help={t('kasl.commerceAdmin.accept.shortfallReason.help')}
                    {...(basisOf(values) === 'OTHER' ? { required: true } : { optional: true })}
                    rows={3}
                    maxLength={1000}
                    autoComplete="off"
                  />
                )}
              </>
            )}
          </Section>
        )}

        <div className="flex flex-wrap items-center gap-2">
          <Button
            type="submit"
            variant="primary"
            aria-disabled={form.submitting ? true : undefined}
          >
            {t(
              !decided
                ? 'kasl.commerceAdmin.process.submit'
                : !accepting
                  ? 'kasl.commerceAdmin.reject.title'
                  : nothing
                    ? 'kasl.commerceAdmin.accept.submitNothing'
                    : 'kasl.commerceAdmin.accept.submit',
            )}
          </Button>
          <LinkButton to={back}>{t('kasl.commerceAdmin.process.back')}</LinkButton>
        </div>
        <p role="status">{form.submitting ? t('kasl.content.working') : ''}</p>
      </AdminForm>
    </>
  );
}

type Translate = ReturnType<typeof useCommerceAdminT>;

/** 상품 하나의 오류 */
function itemErrors(
  values: ItemValues,
  each: AdminWithdrawalItem,
  t: Translate,
  locale: string,
): Record<string, string> {
  const { lineSeq: seq, quantity } = each.item;
  const blank = (value: string | undefined) => (value ?? '').trim() === '';
  if (undecided(values, each)) {
    return { [`decision:${seq}`]: t('kasl.commerceAdmin.process.decision.required') };
  }
  if (!rejects(values, each)) return {};
  const rejected = values[`rejected:${seq}`] ?? '';
  const ordinary = asksOrdinary(values, each);
  return {
    ...entry(
      `rejected:${seq}`,
      quantity === 1
        ? undefined
        : rejected === ''
          ? t('kasl.commerceAdmin.process.rejected.required')
          : numberErrorText(rejected, { min: 1, max: quantity }, locale),
    ),
    ...entry(
      `basis:${seq}`,
      blank(values[`basis:${seq}`]) ? t('kasl.commerceAdmin.reject.basis.required') : undefined,
    ),
    ...entry(
      `reason:${seq}`,
      blank(values[`reason:${seq}`]) ? t('kasl.commerceAdmin.reject.reason.required') : undefined,
    ),
    ...entry(
      `ordinaryBasis:${seq}`,
      ordinary && blank(values[`ordinaryBasis:${seq}`])
        ? t('kasl.commerceAdmin.reject.ordinary.required')
        : undefined,
    ),
    ...entry(
      `ordinaryReason:${seq}`,
      ordinary && blank(values[`ordinaryReason:${seq}`])
        ? t('kasl.commerceAdmin.reject.ordinaryReason.required')
        : undefined,
    ),
  };
}

function rejectionOf(
  values: ItemValues,
  each: AdminWithdrawalItem,
  withQuantity: boolean,
): WithdrawalItemRejection {
  const { lineSeq } = each.item;
  const basis = values[`basis:${lineSeq}`];
  const ordinary = asksOrdinary(values, each) ? values[`ordinaryBasis:${lineSeq}`] || null : null;
  // 근거는 보내기 전에 검사했다
  if (basis === undefined || basis === '') throw new Error('거절하는 근거가 없습니다');
  return {
    lineSeq,
    quantity: withQuantity ? rejectedQuantity(values, each) : null,
    basis,
    reason: (values[`reason:${lineSeq}`] ?? '').trim(),
    ordinaryBasis: ordinary,
    ordinaryReason: ordinary === null ? null : (values[`ordinaryReason:${lineSeq}`] ?? '').trim(),
  };
}

/**
 * 상품 하나의 수락 또는 거절. 선택할 수 있는 근거와 선택할 수 없는 이유는 서버가 정한다. 비활성화한 라디오는 초점이 가지 않아 이유를 읽을 수
 * 없으므로 선택할 수 없는 근거는 이유와 함께 별도의 목록으로 표시한다. 선택할 수 있는 근거가 없는 상품은 묻지 않고 수락한다.
 */
function ItemDecision({
  each,
  form,
  several,
}: {
  each: AdminWithdrawalItem;
  form: Pick<FormState<ItemValues>, 'field' | 'values'>;
  /** 상품이 여럿인지. 여럿이면 입력란의 이름에 상품을 함께 적어 구분한다 */
  several: boolean;
}) {
  const t = useCommerceAdminT();
  const locale = useLocale();
  const { won } = useShown();
  const { item, rejectionOptions, ordinaryRejection } = each;
  const seq = item.lineSeq;
  const name = itemName(item);
  const labelOf = (label: string) =>
    several ? t('kasl.commerceAdmin.process.labelOf', { name, label }) : label;
  const { values } = form;
  const decision = form.field(`decision:${seq}`);
  const basis = form.field(`basis:${seq}`);
  const ordinary = form.field(`ordinaryBasis:${seq}`);
  const rejecting = rejects(values, each);
  const withOrdinary = rejecting && asksOrdinary(values, each);
  const madeToOrder =
    (rejecting && basis.value === 'MADE_TO_ORDER') ||
    (withOrdinary && ordinary.value === 'MADE_TO_ORDER');
  return (
    <section
      className="border-line rounded-card flex min-w-0 flex-col gap-4 border p-4"
      data-kasl-withdrawal-item={seq}
    >
      <h3 className="font-bold wrap-anywhere">{name}</h3>
      <Facts
        items={[
          [t('kasl.commerceAdmin.withdrawal.item.requested'), formatNumber(item.quantity, locale)],
          [t('kasl.commerce.lines.unitPrice'), won(item.unitPriceWon)],
        ]}
      />
      {rejectable(each) ? (
        <RadioGroupField
          {...decision}
          onChange={(value) => {
            decision.onChange(value as 'accept' | 'reject');
          }}
          label={labelOf(t('kasl.commerceAdmin.process.decision'))}
          required
          inline
          options={(['accept', 'reject'] as const).map((value) => ({
            value,
            label: t(`kasl.commerceAdmin.process.decision.${value}`),
          }))}
        />
      ) : (
        <>
          <p>{t('kasl.commerceAdmin.reject.none')}</p>
          <ExcludedBases
            title={t('kasl.commerceAdmin.reject.excluded')}
            options={rejectionOptions}
          />
        </>
      )}
      {rejecting && (
        <>
          {item.quantity > 1 && (
            <NumberField
              {...form.field(`rejected:${seq}`)}
              label={labelOf(t('kasl.commerceAdmin.process.rejected'))}
              help={`${t('kasl.commerceAdmin.process.rejected.help')} ${
                numberRangeText({ min: 1, max: item.quantity }, locale) ?? ''
              }`}
              unit={t('kasl.commerce.withdrawal.items.unit')}
              width="md"
              maxDigits={6}
              required
            />
          )}
          <RadioGroupField
            {...basis}
            onChange={(value) => {
              basis.onChange(value as RejectionBasis);
            }}
            label={labelOf(t('kasl.commerceAdmin.reject.basis'))}
            lead={t('kasl.commerceAdmin.reject.basis.why')}
            required
            options={basisOptions(rejectionOptions, t)}
          />
          <ExcludedBases
            title={t('kasl.commerceAdmin.reject.excluded')}
            options={rejectionOptions}
          />
          <TextAreaField
            {...form.field(`reason:${seq}`)}
            label={labelOf(t('kasl.commerceAdmin.reject.reason'))}
            help={t('kasl.commerceAdmin.reject.reason.help')}
            required
            rows={4}
            maxLength={1000}
            autoComplete="off"
          />
        </>
      )}
      {withOrdinary && ordinaryRejection !== null && (
        <>
          <RadioGroupField
            {...ordinary}
            onChange={(value) => {
              ordinary.onChange(value as RejectionBasis);
            }}
            label={labelOf(t('kasl.commerceAdmin.reject.ordinary'))}
            lead={t('kasl.commerceAdmin.reject.ordinary.why')}
            required
            options={basisOptions(ordinaryRejection.options, t)}
          />
          <ExcludedBases
            title={t('kasl.commerceAdmin.reject.ordinary.excluded')}
            options={ordinaryRejection.options}
          />
          <TextAreaField
            {...form.field(`ordinaryReason:${seq}`)}
            label={labelOf(t('kasl.commerceAdmin.reject.ordinaryReason'))}
            help={t('kasl.commerceAdmin.reject.ordinaryReason.help')}
            required
            rows={4}
            maxLength={1000}
            autoComplete="off"
          />
        </>
      )}
      {/* 선택한 근거에 따라 나타나는 안내를 화면 낭독기가 읽도록 자리를 미리 둔다 */}
      <div role="status" className="flex flex-col gap-3">
        {rejecting &&
          basis.value === 'AS_AGREED' &&
          ordinaryRejection !== null &&
          ordinaryRejection.decided !== null && (
            <Notice>{t('kasl.commerceAdmin.reject.ordinary.passed')}</Notice>
          )}
        {madeToOrder && (
          <Notice tone="warning">{t('kasl.commerceAdmin.reject.madeToOrder')}</Notice>
        )}
      </div>
    </section>
  );
}

/** 선택할 수 있는 거절의 근거. 근거마다 지켜야 할 조건은 선택하기 전에 읽도록 항목 아래에 표시한다 */
function basisOptions(options: readonly RejectionOption[], t: Translate) {
  return options
    .filter((option) => option.selectable)
    .map(({ basis, guide }) => ({
      value: basis,
      label: basisText(basis, t),
      ...(guide === null ? {} : { help: guide }),
    }));
}

/** 선택할 수 없는 거절의 근거와 이유. 이유의 문구는 서버가 준다 */
function ExcludedBases({ title, options }: { title: string; options: readonly RejectionOption[] }) {
  const t = useCommerceAdminT();
  const excluded = options.filter((option) => !option.selectable);
  if (excluded.length === 0) return null;
  return (
    <section className="flex flex-col gap-2" data-kasl-excluded-bases="">
      <h4 className="font-bold">{title}</h4>
      <ul className="flex list-disc flex-col gap-2 ps-6">
        {excluded.map((option) => (
          <li key={option.basis}>
            {basisText(option.basis, t)}
            {option.reason !== null && (
              <p>{t('kasl.commerceAdmin.reject.excluded.reason', { reason: option.reason })}</p>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}
