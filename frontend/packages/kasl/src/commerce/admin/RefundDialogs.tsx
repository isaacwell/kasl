import { useState } from 'react';
import { NumberField, SelectField, TextAreaField, TextField } from '../../admin/AdminForm.tsx';
import { ConfirmDialog } from '../../admin/AdminDialog.tsx';
import { Button } from '../../admin/Button.tsx';
import { useShowFailure } from '../../admin/Failure.tsx';
import { FormDialog } from '../../admin/FormDialog.tsx';
import { Notice } from '../../admin/Notice.tsx';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import type { FormErrors, FormState } from '../../headless/form.ts';
import { isoDate } from '../../i18n/format.ts';
import { AmountField, refundAmountError } from './AmountField.tsx';
import {
  type AdminOrderDetail,
  type AdminRefund,
  REFUND_REASONS,
  type RefundReason,
  useCommerceAdminApi,
} from './api.ts';
import { useCommerceAdminT } from './messages/index.ts';
import {
  Facts,
  amountError,
  refundDueLines,
  refundableOf,
  useProcessForm,
  useShown,
} from './parts.tsx';

interface ReasonValues {
  reason: RefundReason | '';
  reasonText: string;
}
interface RefundValues extends ReasonValues {
  amountWon: string;
}
interface ManualValues extends RefundValues {
  refundedOn: string;
  method: string;
  delayInterestWon: string;
}

/** 결제를 취소해 환급하는 것이 원칙인 결제 방법. 방법을 알 수 없는 결제도 카드일 수 있어 같은 안내를 표시한다 */
const CARD_METHODS: readonly string[] = ['CARD'];

export interface RefundDialogProps {
  order: AdminOrderDetail;
  onClose: () => void;
  onDone: () => Promise<void>;
  onFailed: () => void;
  /** 대화상자를 닫고 환급 내역으로 초점을 옮긴다 */
  onShowRefunds: () => void;
}

/**
 * 실패한 환급이 남아 있다는 안내. 그 환급을 두고 새로 환급하면 환급 기한과 지연배상금을 이어받지 못하거나 두 번 환급할 수 있어 서버가 거부할 수
 * 있다. 거부된 뒤에도 같은 자리에서 그 환급으로 이동할 수 있다.
 */
function FailedRemains({
  order,
  onShowRefunds,
}: Pick<RefundDialogProps, 'order' | 'onShowRefunds'>) {
  const t = useCommerceAdminT();
  if (!order.refunds.some((refund) => refund.retryable || refund.manuallyReplaceable)) return null;
  return (
    <Notice
      tone="warning"
      title={t('kasl.commerceAdmin.refund.failedRemains.title')}
      actions={
        <Button onClick={onShowRefunds}>{t('kasl.commerceAdmin.refund.failedRemains.link')}</Button>
      }
    >
      {t('kasl.commerceAdmin.refund.failedRemains.body')}
    </Notice>
  );
}

/** 환급할 금액을 정할 때 확인하는 값 */
function Reference({ order }: { order: AdminOrderDetail }) {
  const t = useCommerceAdminT();
  const { won } = useShown();
  const { paidWon, refundedWon, pendingWon } = refundableOf(order);
  return (
    <Facts
      items={[
        [t('kasl.commerce.paid.amount'), won(paidWon)],
        [t('kasl.commerce.field.refunded'), won(refundedWon)],
        [t('kasl.commerceAdmin.amount.pending'), won(pendingWon)],
      ]}
    />
  );
}

/** 환급하는 이유. 청약철회의 환급은 청약철회를 수락해 처리하므로 선택지에 없다 */
function ReasonFields({ form }: { form: Pick<FormState<ReasonValues>, 'field' | 'values'> }) {
  const t = useCommerceAdminT();
  const reason = form.field('reason');
  const other = form.values.reason === 'OTHER';
  return (
    <>
      <SelectField
        {...reason}
        onChange={(value) => {
          reason.onChange(value as ReasonValues['reason']);
        }}
        label={t('kasl.commerceAdmin.refund.reason')}
        help={t('kasl.commerceAdmin.refund.reason.help')}
        required
        options={[
          { value: '', label: t('kasl.commerceAdmin.choose') },
          ...REFUND_REASONS.map((value) => ({
            value,
            label: t(`kasl.commerceAdmin.refund.reason.${value}`),
          })),
        ]}
      />
      {/* 선택에 따라 나타나는 안내를 화면 낭독기가 읽도록 자리를 미리 둔다 */}
      <div role="status">
        {(form.values.reason === 'SUPPLY_IMPOSSIBLE' || form.values.reason === 'MINOR_CANCEL') && (
          <Notice>{t(`kasl.commerceAdmin.refund.law.${form.values.reason}`)}</Notice>
        )}
      </div>
      <TextAreaField
        {...form.field('reasonText')}
        label={t('kasl.commerceAdmin.refund.reasonText')}
        help={t('kasl.commerceAdmin.refund.reasonText.help')}
        required={other}
        optional={!other}
        rows={3}
        maxLength={1000}
        autoComplete="off"
      />
    </>
  );
}

/** 결제대행 업체에 환급을 요청한다. 재인증이 필요하다 */
export function RefundDialog({
  order,
  onClose,
  onDone,
  onFailed,
  onShowRefunds,
}: RefundDialogProps) {
  const t = useCommerceAdminT();
  const api = useCommerceAdminApi();
  const { won } = useShown();
  const { leftWon } = refundableOf(order);
  const paid = order.payments.find((payment) => payment.status === 'PAID');
  const limits = { min: 1, leftWon, partiallyRefundable: paid?.partiallyRefundable !== false };
  const form = useProcessForm<RefundValues>({
    initialValues: { amountWon: '', reason: '', reasonText: '' },
    validate: (values) => ({
      ...entry('amountWon', refundAmountError(values.amountWon, limits, won, t)),
      ...reasonErrors(values, t),
    }),
    save: async ({ amountWon, reason, reasonText }) => {
      await api.refund({
        orderId: order.id,
        amountWon: Number(amountWon),
        reason: reason === '' ? 'OTHER' : reason,
        reasonText: reasonText.trim() === '' ? null : reasonText.trim(),
      });
      await onDone();
    },
    reloaded: true,
    onFailed,
  });
  return (
    <FormDialog
      title={t('kasl.commerceAdmin.refund.create')}
      description={t('kasl.commerceAdmin.refund.create.body')}
      submitLabel={t('kasl.commerceAdmin.refund.create')}
      busy={form.submitting}
      onSubmit={form.handleSubmit}
      onClose={onClose}
    >
      <FailedRemains order={order} onShowRefunds={onShowRefunds} />
      <Reference order={order} />
      <AmountField field={form.field('amountWon')} leftWon={leftWon} />
      <ReasonFields form={form} />
    </FormDialog>
  );
}

/** 결제대행 업체를 거치지 않고 이미 환급한 사실의 기록. 이 화면은 대금을 보내지 않는다 */
export function ManualRefundDialog({
  order,
  onClose,
  onDone,
  onFailed,
  onShowRefunds,
}: RefundDialogProps) {
  const t = useCommerceAdminT();
  const api = useCommerceAdminApi();
  const { won } = useShown();
  const { leftWon } = refundableOf(order);
  const [today] = useState(() => isoDate(Date.now()));
  const maybeCard = order.payments.some(
    ({ status, method }) => status === 'PAID' && CARD_METHODS.includes(method ?? 'CARD'),
  );
  const limits = { min: 1, leftWon, partiallyRefundable: true };
  const form = useProcessForm<ManualValues>({
    initialValues: {
      amountWon: '',
      refundedOn: '',
      method: '',
      delayInterestWon: '',
      reason: '',
      reasonText: '',
    },
    validate: (values) => ({
      ...entry('amountWon', refundAmountError(values.amountWon, limits, won, t)),
      ...entry('refundedOn', pastDateError(values.refundedOn, today, t)),
      ...entry(
        'method',
        values.method.trim() === '' ? t('kasl.commerceAdmin.manual.method.required') : undefined,
      ),
      ...entry(
        'delayInterestWon',
        values.delayInterestWon === '' ? undefined : amountError(values.delayInterestWon, 0, t),
      ),
      ...reasonErrors(values, t),
    }),
    save: async (values) => {
      await api.recordManualRefund({
        orderId: order.id,
        amountWon: Number(values.amountWon),
        refundedOn: values.refundedOn,
        method: values.method.trim(),
        delayInterestWon: values.delayInterestWon === '' ? null : Number(values.delayInterestWon),
        reason: values.reason === '' ? 'OTHER' : values.reason,
        reasonText: values.reasonText.trim() === '' ? null : values.reasonText.trim(),
      });
      await onDone();
    },
    reloaded: true,
    onFailed,
  });
  return (
    <FormDialog
      title={t('kasl.commerceAdmin.manual.title')}
      description={t('kasl.commerceAdmin.manual.body')}
      submitLabel={t('kasl.commerceAdmin.manual.submit')}
      busy={form.submitting}
      onSubmit={form.handleSubmit}
      onClose={onClose}
    >
      {maybeCard && <Notice tone="warning">{t('kasl.commerceAdmin.manual.card')}</Notice>}
      <FailedRemains order={order} onShowRefunds={onShowRefunds} />
      <Reference order={order} />
      <AmountField field={form.field('amountWon')} leftWon={leftWon} />
      <TextField
        {...form.field('refundedOn')}
        type="date"
        width="sm"
        autoComplete="off"
        label={t('kasl.commerceAdmin.manual.refundedOn')}
        max={today}
        required
      />
      <TextField
        {...form.field('method')}
        autoComplete="off"
        maxLength={200}
        label={t('kasl.commerceAdmin.manual.method')}
        help={t('kasl.commerceAdmin.manual.method.help')}
        required
      />
      <NumberField
        {...form.field('delayInterestWon')}
        label={t('kasl.commerceAdmin.manual.delayInterest')}
        help={t('kasl.commerceAdmin.manual.delayInterest.help')}
        unit={t('kasl.commerceAdmin.unit.won')}
        width="md"
        maxDigits={12}
        optional
      />
      <ReasonFields form={form} />
    </FormDialog>
  );
}

interface RecordProps {
  refund: AdminRefund;
  onClose: () => void;
  onDone: (message: string) => Promise<void>;
  onFailed: () => void;
}

/**
 * 실패한 환급을 판매자가 직접 환급한 사실의 기록. 이유와 환급 기한은 실패한 환급에서 이어받으므로 묻지 않고, 금액은 서버가 정한 남은 금액이라
 * 입력하지 않고 표시한다.
 */
export function ManualReplacementDialog({ refund, onClose, onDone, onFailed }: RecordProps) {
  const t = useCommerceAdminT();
  const api = useCommerceAdminApi();
  const { won, day, time } = useShown();
  const dueLines =
    refund.goodsAmountWon === null && refund.dueOn !== null
      ? [day(refund.dueOn)]
      : refundDueLines(refund, { won, day }, t);
  const [today] = useState(() => isoDate(Date.now()));
  // 다른 사람이 먼저 기록하면 금액이 없어진다. 오류를 읽는 동안 금액이 사라지지 않게 환급한 금액을 대신 표시한다
  const amountWon = refund.manualAmountWon ?? refund.amountWon;
  const form = useProcessForm<Pick<ManualValues, 'refundedOn' | 'method' | 'delayInterestWon'>>({
    initialValues: { refundedOn: '', method: '', delayInterestWon: '' },
    validate: (values) => ({
      ...entry('refundedOn', pastDateError(values.refundedOn, today, t)),
      ...entry(
        'method',
        values.method.trim() === '' ? t('kasl.commerceAdmin.manual.method.required') : undefined,
      ),
      ...entry(
        'delayInterestWon',
        values.delayInterestWon === '' ? undefined : amountError(values.delayInterestWon, 0, t),
      ),
    }),
    save: async ({ refundedOn, method, delayInterestWon }) => {
      await api.replaceByManual(refund.id, {
        amountWon,
        refundedOn,
        method: method.trim(),
        delayInterestWon: delayInterestWon === '' ? null : Number(delayInterestWon),
      });
      await onDone(t('kasl.commerceAdmin.manual.done'));
    },
    reloaded: true,
    onFailed,
  });
  return (
    <FormDialog
      title={t('kasl.commerceAdmin.replace.title')}
      description={t('kasl.commerceAdmin.replace.body')}
      submitLabel={t('kasl.commerceAdmin.manual.submit')}
      busy={form.submitting}
      onSubmit={form.handleSubmit}
      onClose={onClose}
    >
      <Facts
        items={[
          [t('kasl.commerceAdmin.refund.requestedAt'), time(refund.requestedAt)],
          [t('kasl.commerceAdmin.replace.amount'), won(amountWon)],
          dueLines.length === 0
            ? null
            : [t('kasl.commerceAdmin.withdrawal.dueOn'), dueLines.join('\n')],
        ]}
      />
      <Notice>
        <ul className="flex list-disc flex-col gap-1 ps-6">
          {amountWon !== refund.amountWon && (
            <li>{t('kasl.commerceAdmin.replace.remaining', { amount: won(refund.amountWon) })}</li>
          )}
          <li>{t('kasl.commerceAdmin.replace.divided')}</li>
        </ul>
      </Notice>
      <TextField
        {...form.field('refundedOn')}
        type="date"
        width="sm"
        autoComplete="off"
        label={t('kasl.commerceAdmin.manual.refundedOn')}
        max={today}
        required
      />
      <TextField
        {...form.field('method')}
        autoComplete="off"
        maxLength={200}
        label={t('kasl.commerceAdmin.manual.method')}
        help={t('kasl.commerceAdmin.manual.method.help')}
        required
      />
      <NumberField
        {...form.field('delayInterestWon')}
        label={t('kasl.commerceAdmin.manual.delayInterest')}
        help={t('kasl.commerceAdmin.replace.delayInterest.help')}
        unit={t('kasl.commerceAdmin.unit.won')}
        width="md"
        maxDigits={12}
        optional
      />
    </FormDialog>
  );
}

/** 되돌릴 수 없는 기록의 폼. 입력을 검사한 뒤 바로 보내지 않고, 입력한 내용을 확인한 다음에 보낸다 */
export function useConfirmedForm<Values extends object>({
  initialValues,
  validate,
  send,
  onFailed,
  fieldName = (name) => name,
}: {
  initialValues: Values;
  validate: (values: Values) => Partial<Record<keyof Values & string, string>>;
  send: (values: Values) => Promise<void>;
  /** 최신 내용을 다시 받는다 */
  onFailed: () => void;
  /** 서버가 거부한 항목의 이름을 입력란의 이름으로 바꾼다 */
  fieldName?: (name: string) => string;
}) {
  const showFailure = useShowFailure();
  const [confirming, setConfirming] = useState<Values | null>(null);
  const [busy, setBusy] = useState(false);
  const form = useProcessForm<Values>({
    initialValues,
    validate,
    save: (values) => {
      setConfirming(values);
      return Promise.resolve();
    },
    reloaded: true,
    onFailed,
  });
  return {
    form,
    confirming,
    busy,
    cancel: () => {
      setConfirming(null);
    },
    confirm: () => {
      if (confirming === null) return;
      setBusy(true);
      send(confirming)
        .catch((error: unknown) => {
          setConfirming(null);
          const errors = fieldErrorsFromApi<Values>(error);
          if (errors !== undefined) {
            form.showErrors(
              Object.fromEntries(
                Object.entries(errors).map(([name, message]) => [fieldName(name), message]),
              ) as FormErrors<Values>,
            );
            return;
          }
          showFailure(error, { reloaded: true });
          onFailed();
        })
        .finally(() => {
          setBusy(false);
        });
    },
  };
}

/** 환급과 별도로 지연배상금을 지급한 사실의 기록. 기록한 뒤에는 변경할 수 없으므로 보내기 전에 입력한 내용을 다시 보여 준다 */
export function DelayInterestDialog({ refund, onClose, onDone, onFailed }: RecordProps) {
  const t = useCommerceAdminT();
  const api = useCommerceAdminApi();
  const { won, day } = useShown();
  const [today] = useState(() => isoDate(Date.now()));
  const amount = won(refund.delayInterestWon);
  const { form, confirming, busy, cancel, confirm } = useConfirmedForm({
    initialValues: { paidOn: '', method: '' },
    validate: ({ paidOn, method }) => ({
      ...entry('paidOn', pastDateError(paidOn, today, t)),
      ...entry(
        'method',
        method.trim() === '' ? t('kasl.commerceAdmin.interest.method.required') : undefined,
      ),
    }),
    send: async ({ paidOn, method }) => {
      await api.recordDelayInterest(refund.id, { paidOn, method: method.trim() });
      await onDone(t('kasl.commerceAdmin.interest.done'));
    },
    onFailed,
  });
  return (
    <>
      <FormDialog
        title={t('kasl.commerceAdmin.interest.title')}
        description={t('kasl.commerceAdmin.interest.body')}
        submitLabel={t('kasl.commerceAdmin.interest.submit')}
        busy={form.submitting || busy}
        confirming={confirming !== null}
        onSubmit={form.handleSubmit}
        onClose={onClose}
      >
        <Facts items={[[t('kasl.commerceAdmin.interest.amount'), amount]]} />
        <TextField
          {...form.field('paidOn')}
          type="date"
          width="sm"
          autoComplete="off"
          label={t('kasl.commerceAdmin.interest.paidOn')}
          max={today}
          required
        />
        <TextField
          {...form.field('method')}
          autoComplete="off"
          maxLength={50}
          label={t('kasl.commerceAdmin.interest.method')}
          help={t('kasl.commerceAdmin.interest.method.help')}
          required
        />
      </FormDialog>
      <ConfirmDialog
        open={confirming !== null}
        title={t('kasl.commerceAdmin.interest.confirm.title')}
        description={t('kasl.commerceAdmin.interest.confirm.body')}
        confirmLabel={t('kasl.commerceAdmin.manual.submit')}
        cancelLabel={t('kasl.commerceAdmin.interest.confirm.back')}
        busy={busy}
        onCancel={cancel}
        onConfirm={confirm}
      >
        <Facts
          items={[
            [t('kasl.commerceAdmin.interest.amount'), amount],
            [t('kasl.commerceAdmin.interest.paidOn'), day(confirming?.paidOn ?? null)],
            [t('kasl.commerceAdmin.interest.method'), confirming?.method ?? ''],
          ]}
        />
      </ConfirmDialog>
    </>
  );
}

/** 실패한 환급을 환급하지 않기로 하고 끝내는 대화상자. 되돌릴 수 없으므로 금액과 이유를 다시 보여 준 뒤에 보낸다 */
export function RefundDismissalDialog({ refund, onClose, onDone, onFailed }: RecordProps) {
  const t = useCommerceAdminT();
  const api = useCommerceAdminApi();
  const { won, time } = useShown();
  // 다른 사람이 먼저 끝내면 남은 금액이 없어진다
  const amount = won(refund.manualAmountWon ?? refund.amountWon);
  const { form, confirming, busy, cancel, confirm } = useConfirmedForm({
    initialValues: { reason: '' },
    validate: ({ reason }) =>
      entry(
        'reason',
        reason.trim() === '' ? t('kasl.commerceAdmin.dismiss.reason.required') : undefined,
      ),
    send: async ({ reason }) => {
      await api.dismissRefund(refund.id, { reason: reason.trim() });
      await onDone(t('kasl.commerceAdmin.dismiss.done'));
    },
    onFailed,
  });
  return (
    <>
      <FormDialog
        title={t('kasl.commerceAdmin.dismiss.title')}
        description={t('kasl.commerceAdmin.dismiss.body')}
        submitLabel={t('kasl.commerceAdmin.interest.submit')}
        busy={form.submitting || busy}
        confirming={confirming !== null}
        onSubmit={form.handleSubmit}
        onClose={onClose}
      >
        <Facts
          items={[
            [t('kasl.commerceAdmin.refund.requestedAt'), time(refund.requestedAt)],
            [t('kasl.commerceAdmin.dismiss.amount'), amount],
          ]}
        />
        <Notice tone="warning">
          <ul className="flex list-disc flex-col gap-1 ps-6">
            <li>{t('kasl.commerceAdmin.dismiss.final')}</li>
            <li>{t('kasl.commerceAdmin.dismiss.mandatory')}</li>
          </ul>
        </Notice>
        <TextAreaField
          {...form.field('reason')}
          label={t('kasl.commerceAdmin.dismiss.reason')}
          help={t('kasl.commerceAdmin.dismiss.reason.help')}
          required
          rows={3}
          maxLength={500}
          autoComplete="off"
        />
      </FormDialog>
      <ConfirmDialog
        open={confirming !== null}
        title={t('kasl.commerceAdmin.dismiss.confirm.title')}
        description={t('kasl.commerceAdmin.dismiss.final')}
        confirmLabel={t('kasl.commerceAdmin.dismiss.confirm.submit')}
        cancelLabel={t('kasl.commerceAdmin.interest.confirm.back')}
        danger
        busy={busy}
        onCancel={cancel}
        onConfirm={confirm}
      >
        <Facts
          items={[
            [t('kasl.commerceAdmin.dismiss.amount'), amount],
            [t('kasl.commerceAdmin.dismiss.reason'), confirming?.reason.trim() ?? ''],
          ]}
        />
      </ConfirmDialog>
    </>
  );
}

type Translate = ReturnType<typeof useCommerceAdminT>;

/** 오류가 있을 때만 그 입력란의 이름으로 넣는다 */
export function entry<Name extends string>(
  name: Name,
  error: string | undefined,
): Partial<Record<Name, string>> {
  return error === undefined ? {} : ({ [name]: error } as Record<Name, string>);
}

/** 오늘까지의 날짜인지. 아니면 입력란에 표시할 오류 */
export function pastDateError(value: string, today: string, t: Translate): string | undefined {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return t('kasl.commerceAdmin.date.required');
  return value > today ? t('kasl.commerceAdmin.date.future') : undefined;
}

function reasonErrors({ reason, reasonText }: ReasonValues, t: Translate) {
  return {
    ...entry('reason', reason === '' ? t('kasl.commerceAdmin.refund.reason.required') : undefined),
    ...entry(
      'reasonText',
      reason === 'OTHER' && reasonText.trim() === ''
        ? t('kasl.commerceAdmin.refund.reasonText.required')
        : undefined,
    ),
  };
}
