import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import {
  AdminForm,
  RadioGroupField,
  SelectField,
  TextAreaField,
  TextField,
  useFormGuard,
} from '../../admin/AdminForm.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { Button, LinkButton } from '../../admin/Button.tsx';
import { useLawBasis } from '../../admin/legal-basis.ts';
import { Notice, useNotify } from '../../admin/Notice.tsx';
import { PageHeader } from '../../admin/parts.tsx';
import { TargetPicker } from '../../admin/TargetPicker.tsx';
import { ErrorState, LoadingState } from '../../admin/parts.tsx';
import { isApiError } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import type { WithdrawalGround } from '../api.ts';
import {
  type WithdrawalChoice,
  WithdrawalItemFields,
  type WithdrawalItemValues,
  itemErrors,
  itemName,
  selectedItems,
} from '../withdrawal-items.tsx';
import {
  ADMIN_COMMERCE_URL,
  ADMIN_ORDERS_URL,
  type AdminOrderDetail,
  type AdminOrderSummary,
  COMMERCE_ORDERS_MENU,
  COMMERCE_WITHDRAWALS_PATH,
  type OrderCandidate,
  REGISTER_CHANNELS,
  adminOrderUrl,
  commerceWithdrawalPath,
  useCommerceAdminApi,
} from './api.ts';
import { useCommerceAdminT } from './messages/index.ts';
import { orderStatusKey, useProcessForm } from './parts.tsx';
import { entry, pastDateError } from './RefundDialogs.tsx';

interface RegisterValues extends WithdrawalItemValues {
  orderId: string;
  channel: (typeof REGISTER_CHANNELS)[number] | '';
  declaredOn: string;
  ground: WithdrawalGround | '';
  knownOn: string;
  detail: string;
  contactName: string;
  contactEmail: string;
}

const EMAIL = /^[^\s@]+@[^\s@]+$/;

/**
 * 구매자가 전화, 이메일, 우편 등 화면 밖에서 한 청약철회의 등록(`/commerce-refunds/withdrawals/new`). 등록하지 않으면 환급 기한을 관리하지 못한다.
 */
export function CommerceWithdrawalRegisterPage() {
  const t = useCommerceAdminT();
  const canFind = useCan(`${COMMERCE_ORDERS_MENU}:VIEW`);
  return (
    <>
      <PageHeader
        title={t('kasl.commerceAdmin.register.title')}
        description={t('kasl.commerceAdmin.register.description')}
        parent={{
          to: COMMERCE_WITHDRAWALS_PATH,
          label: t('kasl.commerceAdmin.withdrawals.title'),
        }}
      />
      {canFind ? (
        <RegisterForm />
      ) : (
        <Notice tone="warning">{t('kasl.commerceAdmin.register.noOrders')}</Notice>
      )}
    </>
  );
}

/**
 * 선택한 주문에서 아직 청약철회하지 않은 상품. 처리하는 중인 다른 신청의 수량은 주문의 응답에 없으므로 서버가 검사한다. 이름에 주문을 함께 적어,
 * 다른 주문을 선택하면 앞서 선택한 상품이 남지 않게 한다.
 */
function choicesOf(order: AdminOrderDetail): WithdrawalChoice[] {
  return order.lines
    .map((line) => ({
      key: `${String(order.id)}-${String(line.seq)}`,
      lineSeq: line.seq,
      name: itemName(line),
      max: line.quantity - line.withdrawnQuantity,
    }))
    .filter(({ max }) => max > 0);
}

function RegisterForm() {
  const t = useCommerceAdminT();
  const locale = useLocale();
  const lawBasis = useLawBasis();
  const api = useCommerceAdminApi();
  const navigate = useNavigate();
  const notify = useNotify();
  const queryClient = useQueryClient();
  const guard = useFormGuard();
  const [today] = useState(() => isoDate(Date.now()));
  const requested = useSearchParams()[0].get('order') ?? '';
  const orderQuery = (id: number) => ({
    queryKey: apiKey(adminOrderUrl(id)),
    queryFn: ({ signal }: { signal: AbortSignal }) => api.order(id, { signal }),
    retry: false,
    staleTime: 60_000,
    // 받을 때마다 열람 기록이 남으므로 저절로 다시 받지 않는다
    refetchOnWindowFocus: false,
  });
  const [orderId, setOrderId] = useState(/^[1-9]\d{0,14}$/.test(requested) ? requested : '');
  const order = useQuery({ ...orderQuery(Number(orderId)), enabled: orderId !== '' });
  const choices = order.data === undefined ? [] : choicesOf(order.data);
  const form = useProcessForm<RegisterValues>({
    initialValues: {
      orderId,
      channel: '',
      declaredOn: '',
      ground: '',
      knownOn: '',
      detail: '',
      contactName: '',
      contactEmail: '',
    },
    validate: (values) => ({
      ...entry(
        'orderId',
        values.orderId === ''
          ? t('kasl.commerceAdmin.register.order.required')
          : order.data === undefined
            ? t('kasl.commerceAdmin.register.items.notLoaded')
            : choices.length === 0
              ? t('kasl.commerceAdmin.register.items.none')
              : undefined,
      ),
      ...itemErrors(values, choices, t, locale),
      ...entry(
        'channel',
        values.channel === '' ? t('kasl.commerceAdmin.register.channel.required') : undefined,
      ),
      ...entry('declaredOn', pastDateError(values.declaredOn, today, t)),
      ...entry(
        'ground',
        values.ground === '' ? t('kasl.commerceAdmin.register.ground.required') : undefined,
      ),
      ...entry(
        'knownOn',
        values.ground !== 'NOT_AS_AGREED' || values.knownOn === ''
          ? undefined
          : values.declaredOn !== '' && values.knownOn > values.declaredOn
            ? t('kasl.commerceAdmin.register.knownOn.after')
            : pastDateError(values.knownOn, today, t),
      ),
      ...entry(
        'contactEmail',
        values.contactEmail.trim() !== '' && !EMAIL.test(values.contactEmail.trim())
          ? t('kasl.commerceAdmin.register.contactEmail.invalid')
          : values.contactEmail.trim() === '' && values.contactName.trim() !== ''
            ? t('kasl.commerceAdmin.register.contactEmail.required')
            : undefined,
      ),
    }),
    save: async (values) => {
      if (values.channel === '' || values.ground === '') return;
      const text = (value: string) => (value.trim() === '' ? null : value.trim());
      const registered = await api.registerWithdrawal({
        orderId: Number(values.orderId),
        channel: values.channel,
        declaredOn: values.declaredOn,
        ground: values.ground,
        knownOn: values.ground === 'NOT_AS_AGREED' ? text(values.knownOn) : null,
        detail: text(values.detail),
        contactName: text(values.contactName),
        contactEmail: text(values.contactEmail),
        items: selectedItems(values, choices),
      });
      guard.saved();
      await queryClient.invalidateQueries({
        predicate: ({ queryKey: [url] }) =>
          typeof url === 'string' && url.startsWith(ADMIN_COMMERCE_URL),
      });
      notify(t('kasl.commerceAdmin.register.done'), { keepOnNavigate: true });
      await navigate(commerceWithdrawalPath(registered.summary.id));
    },
    // 다른 사람이 먼저 등록했으면 남은 상품이 달라진다
    reloaded: true,
    onFailed: () => void order.refetch(),
  });
  const orderField = form.field('orderId');
  const channelField = form.field('channel');
  const groundField = form.field('ground');
  const candidate = (order: AdminOrderSummary, detail: string | null): OrderCandidate => ({
    id: order.id,
    label: order.orderNumber,
    author: order.buyerEmailMasked,
    date: isoDate(order.placedAt),
    status: t(`kasl.commerceAdmin.order.status.${orderStatusKey(order)}`),
    detail,
  });
  return (
    <AdminForm guardLeave={guard} onSubmit={form.handleSubmit}>
      <TargetPicker
        type="commerce-order"
        typeName={t('kasl.commerceAdmin.register.order')}
        label={t('kasl.commerceAdmin.register.order')}
        help={t('kasl.commerceAdmin.register.order.help')}
        required
        value={orderField.value === '' ? [] : [orderField.value]}
        onChange={(ids) => {
          orderField.onChange(ids[0] ?? '');
          setOrderId(ids[0] ?? '');
        }}
        error={orderField.error}
        inputRef={orderField.inputRef}
        search={async (q, page, size, signal) => {
          const found = await api.list<AdminOrderSummary>(
            ADMIN_ORDERS_URL,
            { filter: 'ALL', q, page, size },
            { signal },
          );
          return { ...found, items: found.items.map((order) => candidate(order, order.firstItem)) };
        }}
        describe={async (id) => {
          try {
            // 아래의 상품 조회와 같은 응답을 사용한다: 따로 받으면 열람 기록이 두 번 남는다
            const found = await queryClient.query(orderQuery(Number(id)));
            return {
              id: found.id,
              label: found.orderNumber,
              author: found.buyer.email,
              date: isoDate(found.placedAt),
              status: t(`kasl.commerceAdmin.order.status.${orderStatusKey(found)}`),
              detail: found.lines[0]?.name ?? null,
            };
          } catch (error) {
            if (isApiError(error, 'not-found')) return null;
            throw error;
          }
        }}
      />
      {orderField.value !== '' &&
        (order.isPending ? (
          <LoadingState />
        ) : isLoadFailed(order) ? (
          <ErrorState onRetry={() => void order.refetch()} />
        ) : choices.length === 0 ? (
          <Notice tone="warning">{t('kasl.commerceAdmin.register.items.none')}</Notice>
        ) : (
          <WithdrawalItemFields
            form={form}
            choices={choices}
            legend={t('kasl.commerceAdmin.register.items')}
            help={t('kasl.commerceAdmin.register.items.why')}
            t={t}
          />
        ))}
      <SelectField
        {...channelField}
        onChange={(value) => {
          channelField.onChange(value as RegisterValues['channel']);
        }}
        label={t('kasl.commerceAdmin.register.channel')}
        help={t('kasl.commerceAdmin.register.channel.help')}
        required
        options={[
          { value: '', label: t('kasl.commerceAdmin.choose') },
          ...REGISTER_CHANNELS.map((value) => ({
            value,
            label: t(`kasl.commerceAdmin.withdrawal.channel.${value}`),
          })),
        ]}
      />
      <TextField
        {...form.field('declaredOn')}
        type="date"
        width="md"
        autoComplete="off"
        label={t('kasl.commerceAdmin.withdrawal.declaredOn')}
        help={t('kasl.commerceAdmin.register.declaredOn.help')}
        basis={lawBasis(
          'ecommerceAct',
          t('kasl.commerceAdmin.register.declaredOn.help.basis.article'),
          t('kasl.commerceAdmin.register.declaredOn.help.basis.summary'),
        )}
        max={today}
        required
      />
      <RadioGroupField
        {...groundField}
        onChange={(value) => {
          groundField.onChange(value as WithdrawalGround);
        }}
        label={t('kasl.commerce.withdrawal.ground')}
        lead={t('kasl.commerceAdmin.register.ground.why')}
        required
        options={(['CHANGE_OF_MIND', 'NOT_AS_AGREED'] as const).map((value) => ({
          value,
          label: t(`kasl.commerceAdmin.withdrawal.ground.${value}`),
        }))}
      />
      {groundField.value === 'NOT_AS_AGREED' && (
        <TextField
          {...form.field('knownOn')}
          type="date"
          width="md"
          autoComplete="off"
          label={t('kasl.commerceAdmin.withdrawal.knownOn')}
          help={t('kasl.commerceAdmin.register.knownOn.help')}
          max={today}
          optional
        />
      )}
      <TextAreaField
        {...form.field('detail')}
        label={t('kasl.commerceAdmin.withdrawal.detail')}
        help={t('kasl.commerceAdmin.register.detail.help')}
        rows={4}
        maxLength={2000}
        autoComplete="off"
        optional
      />
      <fieldset className="flex flex-col gap-4">
        <legend className="mb-2 font-bold">{t('kasl.commerceAdmin.register.contact')}</legend>
        <p>{t('kasl.commerceAdmin.register.contact.help')}</p>
        <TextField
          {...form.field('contactName')}
          autoComplete="off"
          maxLength={100}
          label={t('kasl.commerceAdmin.withdrawal.contactName')}
          optional
        />
        <TextField
          {...form.field('contactEmail')}
          type="email"
          autoComplete="off"
          maxLength={254}
          label={t('kasl.commerceAdmin.withdrawal.contactEmail')}
          optional
        />
      </fieldset>
      <div className="flex flex-wrap items-center gap-2">
        <Button type="submit" variant="primary" aria-disabled={form.submitting ? true : undefined}>
          {t('kasl.commerceAdmin.register.submit')}
        </Button>
        <LinkButton to={COMMERCE_WITHDRAWALS_PATH}>
          {t('kasl.commerceAdmin.register.back')}
        </LinkButton>
      </div>
      <p role="status">{form.submitting ? t('kasl.content.working') : ''}</p>
    </AdminForm>
  );
}
