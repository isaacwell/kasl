import { useMemo, useState } from 'react';
import { Link, useParams } from 'react-router';
import { fieldErrorsFromApi } from '../api/form-errors.ts';
import { useHeadingFocus } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { dateErrorText } from '../headless/date.ts';
import { useForm } from '../headless/form.ts';
import { formatNumber, koreanToday } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { useLocalePath } from '../routing/RouterShell.tsx';
import { useLeaveConfirm } from '../site/leave-confirm.ts';
import { PageTitle, primaryButtonClass, standaloneLinkClass } from '../site-ui/parts.tsx';
import { Notice } from '../ui/Alert.tsx';
import { DateField } from '../ui/DateField.tsx';
import { Form, RadioGroupField, TextAreaField } from '../ui/form.tsx';
import {
  type MyOrderDetail,
  type MyWithdrawal,
  createCommerceApi,
  memberOrderUrl,
  orderPath,
} from './api.ts';
import { useCommerceT } from './messages/index.ts';
import {
  type CommercePageProps,
  Facts,
  Section,
  SellerHelp,
  actionsClass,
  describeFailure,
  pageClass,
  useDay,
  useMemberData,
  useWon,
} from './parts.tsx';
import {
  type WithdrawalChoice,
  WithdrawalItemFields,
  type WithdrawalItemValues,
  itemErrors,
  itemName,
  selectedItems,
} from './withdrawal-items.tsx';
import {
  ReturnCost,
  WithdrawalPeriod,
  WithdrawalRequests,
  refundDueTexts,
} from './withdrawal-parts.tsx';

/** 상세 내용의 길이 상한(서버의 `WithdrawalCreateRequest.detail`) */
const DETAIL_MAX = 2000;

/**
 * 청약철회 신청(`/orders/:orderNumber/withdrawal`, 전자상거래법 제17조).
 *
 * - 반드시 묻는 것은 반환 비용의 부담과 신청 기간이 달라지는 이유 하나뿐이고, 왜 묻는지 함께 표시한다. 처음에는 아무것도 선택하지 않은 상태다.
 * - 상품이 여러 개이거나 수량이 2 이상이면 청약철회할 상품과 수량을 선택한다. 처음에는 모두 선택한 상태이고, 처리하는 중인 신청이 있어도 남은
 *   상품은 따로 신청할 수 있다.
 * - 신청을 말리는 단계, 반복 확인, 추가 인증을 두지 않는다. 화면 하나에서 끝난다.
 */
export function OrderWithdrawalPage(page: CommercePageProps) {
  const { orderNumber = '' } = useParams();
  const t = useCommerceT();
  const to = useLocalePath();
  const day = useDay();
  const order = useMemberData<MyOrderDetail>(memberOrderUrl(orderNumber), page);
  const [done, setDone] = useState<MyWithdrawal | null>(null);
  const [doneRef, focusDone] = useHeadingFocus();
  const [cancelled, setCancelled] = useState(false);
  const [cancelledRef, focusCancelled] = useHeadingFocus();
  if (order.data === undefined) return order.view;
  const { data, refetch } = order;
  const info = data.withdrawal;
  const pending = info?.requests.filter((request) => request.status === 'REQUESTED') ?? [];
  const onCancelled = async () => {
    await refetch();
    // 하나뿐인 신청을 취소하면 신청 내역이 제목까지 사라지므로 초점을 받을 제목을 이 화면이 표시한다
    setCancelled(true);
    focusCancelled();
  };
  const toDetail = (
    <Link to={to(orderPath(orderNumber))} className={standaloneLinkClass}>
      {t('kasl.commerce.toDetail')}
    </Link>
  );
  return (
    <div className={pageClass} data-kasl-order-withdrawal="">
      <PageTitle>{t('kasl.commerce.withdrawal.title')}</PageTitle>
      {cancelled && done === null && (
        <h2 ref={cancelledRef} className="text-xl font-bold">
          {t('kasl.commerce.withdrawal.cancelled')}
        </h2>
      )}
      {done !== null ? (
        <>
          <div className="flex flex-col gap-3" data-kasl-withdrawal-done="">
            <h2 ref={doneRef} className="text-xl font-bold">
              {t('kasl.commerce.withdrawal.done.title')}
            </h2>
            <p>{t('kasl.commerce.withdrawal.done.body', { date: day(done.declaredOn) })}</p>
            {refundDueTexts(done, t, day).map((text) => (
              <p key={text}>{text}</p>
            ))}
          </div>
          <RefundGuide order={data} seqs={done.items.map((item) => item.lineSeq)} />
          <SellerHelp />
          {toDetail}
        </>
      ) : info?.open === true ? (
        <>
          {pending.length > 0 && (
            <>
              <Notice tone="info">{t('kasl.commerce.withdrawal.pending.more')}</Notice>
              <WithdrawalRequests
                requests={pending}
                returnCost={data.returnCost}
                heading="h2"
                title={t('kasl.commerce.withdrawal.pending.requests')}
                page={page}
                onChanged={onCancelled}
              />
            </>
          )}
          <WithdrawalForm
            order={data}
            choices={choicesOf(data)}
            page={page}
            onFailed={() => void refetch()}
            onDone={(created) => {
              setDone(created);
              focusDone();
              announce(t('kasl.commerce.withdrawal.done.title'));
              void refetch();
            }}
          />
        </>
      ) : pending.length > 0 ? (
        <>
          <Notice tone="info" title={t('kasl.commerce.withdrawal.pending.title')}>
            {t('kasl.commerce.withdrawal.pending.body')}
          </Notice>
          <WithdrawalRequests
            requests={pending}
            returnCost={data.returnCost}
            heading="h2"
            title={t('kasl.commerce.withdrawal.pending.requests')}
            page={page}
            onChanged={onCancelled}
          />
          <RefundGuide
            order={data}
            seqs={pending.flatMap((request) => request.items.map((item) => item.lineSeq))}
          />
          <SellerHelp />
          {toDetail}
        </>
      ) : (
        <>
          <Notice tone="warning" title={t('kasl.commerce.withdrawal.closed.title')}>
            <p>{t('kasl.commerce.withdrawal.closed.body')}</p>
            <SellerHelp />
          </Notice>
          {toDetail}
        </>
      )}
    </div>
  );
}

/** 환급의 기한과 상품을 돌려보내는 방법. 상품의 종류에 따라 기한을 세는 날이 다르다(제18조 ②) */
function RefundGuide({ order, seqs }: { order: MyOrderDetail; seqs: readonly number[] }) {
  const t = useCommerceT();
  const lines = order.lines.filter((line) => seqs.includes(line.seq));
  const shipped = lines.some((line) => line.kind === 'GOODS' && line.supplyStartedAt !== null);
  const others = lines.some((line) => line.kind !== 'GOODS' || line.supplyStartedAt === null);
  if (order.totalWon === 0 && !shipped) return null;
  return (
    <Section title={t('kasl.commerce.withdrawal.refund.title')}>
      <ul className="flex list-disc flex-col gap-1 ps-6">
        {shipped && <li>{t('kasl.commerce.withdrawal.refund.goods')}</li>}
        {others && <li>{t('kasl.commerce.withdrawal.refund.others')}</li>}
        {order.totalWon > 0 && <li>{t('kasl.commerce.withdrawal.refund.amount')}</li>}
      </ul>
      {lines.some((line) => line.kind === 'GOODS') && <ReturnCost order={order} />}
    </Section>
  );
}

/** 신청할 수 있는 상품과 남은 수량. 이미 수락했거나 처리하는 중인 수량은 서버가 제외한다 */
function choicesOf(order: MyOrderDetail): WithdrawalChoice[] {
  return (order.withdrawal?.available ?? []).flatMap(({ lineSeq, quantity }) => {
    const line = order.lines.find(({ seq }) => seq === lineSeq);
    return line === undefined
      ? []
      : [{ key: String(lineSeq), lineSeq, name: itemName(line), max: quantity }];
  });
}

interface WithdrawalValues extends WithdrawalItemValues {
  ground: MyWithdrawal['ground'] | '';
  knownOn: string;
  detail: string;
}

function WithdrawalForm({
  order,
  choices,
  page,
  onFailed,
  onDone,
}: {
  order: MyOrderDetail;
  choices: readonly WithdrawalChoice[];
  page: CommercePageProps;
  /** 접수하지 못했을 때. 다른 창에서 먼저 신청했으면 남은 상품이 달라진다 */
  onFailed: () => void;
  onDone: (created: MyWithdrawal) => void;
}) {
  const t = useCommerceT();
  const locale = useLocale();
  const to = useLocalePath();
  const won = useWon();
  const commerce = useMemo(() => createCommerceApi(page.client), [page.client]);
  const today = koreanToday();
  const offered = order.lines.filter((line) => choices.some(({ lineSeq }) => lineSeq === line.seq));
  const goods = offered.some((line) => line.kind === 'GOODS');
  const form = useForm<WithdrawalValues>({
    initialValues: { ground: '', knownOn: '', detail: '' },
    validate: (values) => {
      const { ground, knownOn } = values;
      const date =
        ground === 'NOT_AS_AGREED' ? dateErrorText(knownOn, { max: today }, locale) : undefined;
      return {
        ...itemErrors(values, choices, t, locale),
        ...(ground === '' ? { ground: t('kasl.commerce.withdrawal.groundRequired') } : {}),
        ...(date === undefined ? {} : { knownOn: date }),
      };
    },
    onSubmit: async (values) => {
      const { ground, knownOn, detail } = values;
      if (ground === '') return {};
      try {
        const created = await commerce.requestWithdrawal(order.orderNumber, {
          ground,
          knownOn: ground === 'NOT_AS_AGREED' && knownOn !== '' ? knownOn : null,
          detail: detail.trim() === '' ? null : detail.trim(),
          items: selectedItems(values, choices),
        });
        allowNext();
        onDone(created);
        return undefined;
      } catch (error) {
        const errors = fieldErrorsFromApi<WithdrawalValues>(error);
        if (errors === undefined) {
          onFailed();
          throw error;
        }
        return errors;
      }
    },
  });
  const { allowNext } = useLeaveConfirm(form.changed, t('kasl.commerce.withdrawal.leave'));
  const options = (['CHANGE_OF_MIND', 'NOT_AS_AGREED'] as const).map((ground) => ({
    value: ground,
    label: t(`kasl.commerce.withdrawal.ground.${ground}`),
    ...(goods
      ? {
          help: t(
            ground === 'CHANGE_OF_MIND' && order.returnCost?.kind === 'SELLER'
              ? 'kasl.commerce.withdrawal.ground.CHANGE_OF_MIND.sellerBears'
              : `kasl.commerce.withdrawal.ground.${ground}.goodsHelp`,
          ),
        }
      : {}),
  }));
  const ground = form.field('ground');
  return (
    <>
      <div className="flex flex-col gap-3">
        <Facts
          items={[
            [t('kasl.commerce.field.number'), order.orderNumber],
            [
              t('kasl.commerce.lines.title'),
              choices
                .map(({ name, max }) =>
                  t('kasl.commerce.withdrawal.items.one', {
                    name,
                    count: formatNumber(max, locale),
                  }),
                )
                .join('\n'),
            ],
            [t('kasl.commerce.amounts.total'), won(order.totalWon)],
          ]}
        />
        <p>{t('kasl.commerce.withdrawal.lead')}</p>
        <WithdrawalPeriod order={order} />
      </div>
      <RefundGuide order={order} seqs={offered.map((line) => line.seq)} />
      <Form onSubmit={form.handleSubmit}>
        <WithdrawalItemFields
          form={form}
          choices={choices}
          legend={t('kasl.commerce.withdrawal.items.legend')}
          help={t('kasl.commerce.withdrawal.items.why')}
          t={t}
        />
        <RadioGroupField
          {...ground}
          onChange={(value) => {
            ground.onChange(value as MyWithdrawal['ground']);
          }}
          label={t('kasl.commerce.withdrawal.ground')}
          lead={t('kasl.commerce.withdrawal.groundWhy')}
          options={options}
          required
        />
        {form.values.ground === 'NOT_AS_AGREED' && (
          <DateField
            {...form.field('knownOn')}
            label={t('kasl.commerce.withdrawal.knownOn')}
            help={t('kasl.commerce.withdrawal.knownOnHelp')}
            max={today}
            optional
          />
        )}
        <TextAreaField
          {...form.field('detail')}
          label={t('kasl.commerce.withdrawal.detail')}
          help={t('kasl.commerce.withdrawal.detailHelp')}
          maxLength={DETAIL_MAX}
          autoComplete="off"
          rows={4}
          optional
        />
        <div className="flex flex-col gap-3">
          <div role="alert">
            {form.submitError !== null && (
              <Notice tone="danger">{describeFailure(form.submitError, t)}</Notice>
            )}
          </div>
          <div className={actionsClass}>
            <button
              type="submit"
              className={primaryButtonClass}
              aria-disabled={form.submitting ? true : undefined}
            >
              {t('kasl.commerce.withdrawal.submit')}
            </button>
            <Link to={to(orderPath(order.orderNumber))} className={standaloneLinkClass}>
              {t('kasl.commerce.withdrawal.back')}
            </Link>
          </div>
        </div>
      </Form>
    </>
  );
}
