import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useId, useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import {
  AdminForm,
  NumberField,
  RadioGroupField,
  TextAreaField,
  TextField,
  useFormGuard,
} from '../../admin/AdminForm.tsx';
import { ConfirmDialog } from '../../admin/AdminDialog.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { describeAuthError } from '../../admin/auth/errors.ts';
import { Button, LinkButton } from '../../admin/Button.tsx';
import { Notice, useNotify } from '../../admin/Notice.tsx';
import { BackLink, LoadingState, PageHeader } from '../../admin/parts.tsx';
import { PersonalDataNotice } from '../../admin/PersonalDataNotice.tsx';
import { isApiError } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { isoDate } from '../../i18n/format.ts';
import {
  ADMIN_COMMERCE_URL,
  COMMERCE_ORDERS_MENU,
  COMMERCE_REFUNDS_MENU,
  COMMERCE_REFUNDS_PATH,
  type CorrectionBasis,
  type CorrectionOptions,
  type CorrectionRequest,
  type CorrectionResult,
  type CorrectionSettlement,
  adminRefundCorrectionUrl,
  commerceOrderRefundsPath,
  useCommerceAdminApi,
} from './api.ts';
import { useCommerceAdminT } from './messages/index.ts';
import {
  type Fact,
  Facts,
  QueryFailed,
  Section,
  amountError,
  refundDueLines,
  useShown,
} from './parts.tsx';
import { entry, pastDateError, useConfirmedForm } from './RefundDialogs.tsx';
import { shortfallText, useWithdrawalOrder } from './withdrawal-parts.tsx';

type Translate = ReturnType<typeof useCommerceAdminT>;

interface CorrectionValues {
  /** 앞으로 더 환급할 금액 */
  amountWon: string;
  basis: CorrectionBasis | '';
  reason: string;
  settlement: CorrectionSettlement | '';
  refundedOn: string;
  method: string;
  delayInterestWon: string;
}

/**
 * 법에 따라 돌려주어야 하는 환급이 실패했을 때 금액의 정정(`/commerce-refunds/refunds/:id/correction`). 확인할 값과 근거의 안내가 많아
 * 대화상자가 아니라 화면으로 만든다.
 */
export function CommerceRefundCorrectionPage() {
  const t = useCommerceAdminT();
  const api = useCommerceAdminApi();
  const id = Number(useParams()['id']);
  const valid = Number.isSafeInteger(id) && id > 0;
  const options = useQuery({
    queryKey: apiKey(adminRefundCorrectionUrl(id)),
    queryFn: ({ signal }) => api.correctionOptions(id, { signal }),
    enabled: valid,
    retry: false,
    // 열 때마다 열람 기록이 남고, 입력하는 동안 금액이 달라지면 안 되므로 저절로 다시 받지 않는다
    refetchOnWindowFocus: false,
  });
  const missing = !valid || isApiError(options.error, 'not-found');
  // 이미 처리했거나 정정할 수 없는 환급이다. 이유와 할 일은 서버의 문구가 알린다
  const refused = options.data === undefined && isApiError(options.error, 'conflict');
  if (missing || refused) {
    return (
      <>
        <PageHeader
          title={t(
            missing ? 'kasl.commerceAdmin.correct.notFound' : 'kasl.commerceAdmin.correct.title',
          )}
          description={
            missing
              ? t('kasl.commerceAdmin.correct.notFound.body')
              : describeAuthError(options.error, t)
          }
        />
        <BackLink to={COMMERCE_REFUNDS_PATH} label={t('kasl.commerceAdmin.refunds.title')} />
      </>
    );
  }
  if (options.isPending) return <LoadingState />;
  if (isLoadFailed(options)) {
    return (
      <QueryFailed
        title={t('kasl.commerceAdmin.correct.title')}
        error={options.error}
        onRetry={() => void options.refetch()}
      />
    );
  }
  return <Correction key={id} options={options.data} reload={() => options.refetch()} />;
}

function Correction({
  options,
  reload,
}: {
  options: CorrectionOptions;
  reload: () => Promise<unknown>;
}) {
  const t = useCommerceAdminT();
  const canUpdate = useCan(`${COMMERCE_REFUNDS_MENU}:UPDATE`);
  const canViewOrder = useCan(`${COMMERCE_ORDERS_MENU}:VIEW`);
  const back = canViewOrder ? commerceOrderRefundsPath(options.orderId) : COMMERCE_REFUNDS_PATH;
  return (
    <>
      <PageHeader
        title={t('kasl.commerceAdmin.correct.title')}
        description={t('kasl.commerceAdmin.correct.description')}
        parent={{ to: back, label: t('kasl.commerceAdmin.refunds.title') }}
      />
      <PersonalDataNotice />
      <Reference options={options} />
      {canUpdate ? (
        <CorrectionForm options={options} back={back} reload={reload} />
      ) : (
        <Notice>{t('kasl.commerceAdmin.correct.noPermission')}</Notice>
      )}
    </>
  );
}

/** 정정하기 전에 확인하는 값과, 정정해도 달라지지 않는 것의 안내 */
function Reference({ options }: { options: CorrectionOptions }) {
  const t = useCommerceAdminT();
  const { won, day, none } = useShown();
  const { withdrawal, dueOn, goodsAmountWon, goodsDueOn, owedWon, delayInterestWon } = options;
  const dueLines =
    goodsAmountWon === null
      ? [day(dueOn)]
      : refundDueLines({ amountWon: owedWon, dueOn, goodsAmountWon, goodsDueOn }, { won, day }, t);
  return (
    <Section title={t('kasl.commerceAdmin.correct.values')}>
      <Facts
        items={[
          [t('kasl.commerce.paid.amount'), won(options.paidWon)],
          [t('kasl.commerceAdmin.correct.refunded'), won(options.refundedWon)],
          [t('kasl.commerceAdmin.correct.owed'), won(owedWon)],
          [t('kasl.commerceAdmin.withdrawal.dueOn'), dueLines.join('\n')],
          delayInterestWon === null || delayInterestWon === 0
            ? null
            : [t('kasl.commerceAdmin.correct.interest'), won(delayInterestWon)],
          ...(withdrawal === null
            ? []
            : ([
                [t('kasl.commerceAdmin.correct.accepted'), won(withdrawal.acceptedRefundWon)],
                [
                  t('kasl.commerceAdmin.correct.ground'),
                  t(`kasl.commerceAdmin.withdrawal.ground.${withdrawal.acceptedGround}`),
                ],
                [t('kasl.commerceAdmin.correct.least'), won(withdrawal.leastWon)],
                withdrawal.shortfallBasis === null
                  ? null
                  : [
                      t('kasl.commerceAdmin.correct.shortfall'),
                      [
                        shortfallText(withdrawal.shortfallBasis, t),
                        withdrawal.shortfallReason ?? none,
                      ].join('\n'),
                    ],
              ] satisfies (Fact | null)[])),
        ]}
      />
      <Notice>
        <ul className="flex list-disc flex-col gap-1 ps-6">
          <li>{t('kasl.commerceAdmin.correct.due')}</li>
          {withdrawal !== null && <li>{t('kasl.commerceAdmin.correct.withdrawal')}</li>}
        </ul>
      </Notice>
      <Closing options={options} />
    </Section>
  );
}

/** 함께 끝나는 환급의 이름. 주문을 조회할 권한이 없으면 번호만 안다 */
function useClosingNames({ orderId, closingRefundIds }: CorrectionOptions): string[] {
  const t = useCommerceAdminT();
  const { won, time } = useShown();
  const order = useWithdrawalOrder(orderId);
  return closingRefundIds.map((id) => {
    const refund = order?.refunds.find((each) => each.id === id);
    return refund === undefined
      ? t('kasl.commerceAdmin.correct.closing.number', { id })
      : t('kasl.commerceAdmin.correct.closing.one', {
          time: time(refund.requestedAt),
          amount: won(refund.amountWon),
        });
  });
}

/** 같은 대금을 환급하려다 실패한 환급이 여러 건이면 정정할 때 함께 끝난다 */
function Closing({ options }: { options: CorrectionOptions }) {
  const t = useCommerceAdminT();
  const names = useClosingNames(options);
  if (names.length < 2) return null;
  return (
    <Notice
      tone="warning"
      title={t('kasl.commerceAdmin.correct.closing.title', { count: names.length })}
    >
      <p>{t('kasl.commerceAdmin.correct.closing.body')}</p>
      <ul className="flex list-disc flex-col gap-1 ps-6">
        {names.map((name, index) => (
          <li key={options.closingRefundIds[index]}>{name}</li>
        ))}
      </ul>
    </Notice>
  );
}

const amountOf = ({ amountWon }: CorrectionValues) =>
  /^\d+$/.test(amountWon) ? Number(amountWon) : null;

/** 입력의 검사. 서버가 같은 규칙으로 다시 검사한다 */
function errorsOf(
  values: CorrectionValues,
  options: CorrectionOptions,
  today: string,
  won: (amount: number) => string,
  t: Translate,
) {
  const amount = amountOf(values);
  const basis = options.bases.find((each) => each.basis === values.basis);
  const least = options.withdrawal?.leastWon ?? 0;
  const amountProblem = () => {
    const invalid = amountError(values.amountWon, 0, t);
    if (invalid !== undefined || amount === null) return invalid;
    if (amount >= options.owedWon) {
      return t('kasl.commerceAdmin.correct.amount.tooMuch', { amount: won(options.owedWon) });
    }
    // 0원을 입력했는데 사용할 수 없는 근거이면 이유를 근거의 입력란에 표시한다
    if (
      values.basis === 'ENTRY_MISTAKE' &&
      options.refundedWon + amount < least &&
      (amount > 0 || basis?.zeroAllowed === true)
    ) {
      return t('kasl.commerceAdmin.correct.amount.least', { amount: won(least) });
    }
    return undefined;
  };
  const basisProblem = () => {
    if (basis === undefined) return t('kasl.commerceAdmin.correct.basis.required');
    if (!basis.selectable) return basis.refusal ?? t('kasl.commerceAdmin.correct.basis.required');
    return amount === 0 && !basis.zeroAllowed
      ? (basis.zeroRefusal ?? t('kasl.commerceAdmin.correct.basis.zero'))
      : undefined;
  };
  const settles = amount !== null && amount > 0;
  const manual = settles && values.settlement === 'MANUAL';
  return {
    ...entry('amountWon', amountProblem()),
    ...entry('basis', basisProblem()),
    ...entry(
      'reason',
      values.reason.trim() === '' ? t('kasl.commerceAdmin.correct.reason.required') : undefined,
    ),
    ...entry(
      'settlement',
      settles && values.settlement === ''
        ? t('kasl.commerceAdmin.correct.settlement.required')
        : undefined,
    ),
    ...(manual
      ? {
          ...entry('refundedOn', pastDateError(values.refundedOn, today, t)),
          ...entry(
            'method',
            values.method.trim() === ''
              ? t('kasl.commerceAdmin.manual.method.required')
              : undefined,
          ),
          ...entry(
            'delayInterestWon',
            values.delayInterestWon === '' ? undefined : amountError(values.delayInterestWon, 0, t),
          ),
        }
      : {}),
  };
}

function requestOf(values: CorrectionValues, owedWon: number): Required<CorrectionRequest> {
  const amountWon = Number(values.amountWon);
  const settlement = amountWon === 0 || values.settlement === '' ? null : values.settlement;
  return {
    owedWon,
    amountWon,
    basis: values.basis === '' ? 'ENTRY_MISTAKE' : values.basis,
    reason: values.reason.trim(),
    settlement,
    manual:
      settlement === 'MANUAL'
        ? {
            refundedOn: values.refundedOn,
            method: values.method.trim(),
            delayInterestWon:
              values.delayInterestWon === '' ? null : Number(values.delayInterestWon),
          }
        : null,
  };
}

/** 정정한 결과. 새 환급도 실패했거나 구매자에게 알리지 못했으면 이어서 할 일을 알린다 */
function resultText({ successor, buyerNotified }: CorrectionResult, t: Translate): string {
  const result =
    successor === null
      ? t('kasl.commerceAdmin.correct.done.zero')
      : successor.status === 'FAILED'
        ? t('kasl.commerceAdmin.correct.done.failed')
        : successor.origin === 'manual'
          ? t('kasl.commerceAdmin.correct.done.manual')
          : t('kasl.commerceAdmin.correct.done.request');
  return buyerNotified ? result : `${result} ${t('kasl.commerceAdmin.correct.done.tellBuyer')}`;
}

function CorrectionForm({
  options,
  back,
  reload,
}: {
  options: CorrectionOptions;
  back: string;
  reload: () => Promise<unknown>;
}) {
  const t = useCommerceAdminT();
  const api = useCommerceAdminApi();
  const { won, day } = useShown();
  const navigate = useNavigate();
  const notify = useNotify();
  const queryClient = useQueryClient();
  const guard = useFormGuard();
  const sumId = useId();
  const closing = useClosingNames(options);
  const [today] = useState(() => isoDate(Date.now()));
  // 서버가 금액이 달라졌다고 거부하면 다시 받은 금액과 비교해 알린다
  const [openedOwedWon] = useState(options.owedWon);
  const { owedWon, refundedWon } = options;

  const { form, confirming, busy, cancel, confirm } = useConfirmedForm<CorrectionValues>({
    initialValues: {
      amountWon: '',
      basis: '',
      reason: '',
      settlement: '',
      refundedOn: '',
      method: '',
      delayInterestWon: '',
    },
    validate: (values) => errorsOf(values, options, today, won, t),
    // 직접 환급한 내용은 요청의 안쪽에 있다
    fieldName: (name) => name.replace(/^manual\./, ''),
    send: async (values) => {
      const result = await api.correctRefund(options.refundId, requestOf(values, owedWon));
      guard.saved();
      await queryClient.invalidateQueries({
        predicate: ({ queryKey: [url] }) =>
          typeof url === 'string' &&
          url.startsWith(ADMIN_COMMERCE_URL) &&
          // 끝낸 환급은 정정할 값을 조회할 수 없다
          url !== adminRefundCorrectionUrl(options.refundId),
      });
      const text = resultText(result, t);
      notify(
        text,
        result.buyerNotified && result.successor?.status !== 'FAILED'
          ? { keepOnNavigate: true }
          : { tone: 'warning', keepOnNavigate: true },
      );
      await navigate(back);
    },
    onFailed: () => void reload(),
  });

  const { values } = form;
  const amount = amountOf(values);
  const settles = amount !== null && amount > 0;
  const basisField = form.field('basis');
  const settlementField = form.field('settlement');
  const sum = (next: number) => won(refundedWon + next);
  const checked = confirming === null ? null : requestOf(confirming, owedWon);
  const basisLabel = options.bases.find((each) => each.basis === checked?.basis)?.label ?? '';
  return (
    <>
      <AdminForm guardLeave={guard} onSubmit={form.handleSubmit}>
        <Section title={t('kasl.commerceAdmin.correct.form')}>
          {/* 다시 받은 금액이 달라졌을 때의 안내를 화면 낭독기가 읽도록 자리를 미리 둔다 */}
          <div role="status" data-kasl-correction-changed="">
            {options.beforeWon > refundedWon + owedWon && (
              <Notice tone="info" title={t('kasl.commerceAdmin.correct.capped.title')}>
                {t('kasl.commerceAdmin.correct.capped.body', {
                  before: won(options.beforeWon),
                  refunded: won(refundedWon),
                  owed: won(owedWon),
                })}
              </Notice>
            )}
            {owedWon !== openedOwedWon && (
              <Notice tone="warning" title={t('kasl.commerceAdmin.correct.changed.title')}>
                {t('kasl.commerceAdmin.correct.changed.body', {
                  before: won(openedOwedWon),
                  after: won(owedWon),
                })}
              </Notice>
            )}
          </div>
          <div className="flex flex-col gap-2">
            <NumberField
              {...form.field('amountWon')}
              label={t('kasl.commerceAdmin.correct.amount')}
              help={t('kasl.commerceAdmin.correct.amount.help')}
              unit={t('kasl.commerceAdmin.unit.won')}
              width="md"
              maxDigits={12}
              describedBy={sumId}
              required
            />
            <div id={sumId} className="font-bold" data-kasl-correction-sum="">
              <p>{t('kasl.commerceAdmin.correct.before', { amount: won(options.beforeWon) })}</p>
              <p>
                {amount === null
                  ? t('kasl.commerceAdmin.correct.sum.empty', { refunded: won(refundedWon) })
                  : t('kasl.commerceAdmin.correct.sum', {
                      refunded: won(refundedWon),
                      amount: won(amount),
                      total: sum(amount),
                    })}
              </p>
            </div>
          </div>
          <div role="status">
            {amount === 0 && <Notice tone="warning">{t('kasl.commerceAdmin.correct.zero')}</Notice>}
          </div>
          <RadioGroupField
            {...basisField}
            onChange={(value) => {
              basisField.onChange(value as CorrectionValues['basis']);
            }}
            label={t('kasl.commerceAdmin.correct.basis')}
            lead={t('kasl.commerceAdmin.correct.basis.why')}
            required
            options={options.bases.map(({ basis, label, guide, selectable, refusal }) => ({
              value: basis,
              label,
              ...(selectable
                ? { help: guide }
                : {
                    disabled: true,
                    help: t('kasl.commerceAdmin.correct.basis.refused', {
                      reason: refusal ?? guide,
                    }),
                  }),
            }))}
          />
          <TextAreaField
            {...form.field('reason')}
            label={t('kasl.commerceAdmin.correct.reason')}
            help={t('kasl.commerceAdmin.correct.reason.help')}
            required
            rows={3}
            maxLength={500}
            autoComplete="off"
          />
          {settles && (
            <RadioGroupField
              {...settlementField}
              onChange={(value) => {
                settlementField.onChange(value as CorrectionValues['settlement']);
              }}
              label={t('kasl.commerceAdmin.correct.settlement')}
              lead={t('kasl.commerceAdmin.correct.settlement.why')}
              required
              options={[
                {
                  value: 'REQUEST',
                  label: t('kasl.commerceAdmin.correct.settlement.REQUEST'),
                  help: t(
                    options.requestSupported
                      ? 'kasl.commerceAdmin.correct.settlement.REQUEST.help'
                      : 'kasl.commerceAdmin.correct.settlement.REQUEST.unsupported',
                  ),
                  disabled: !options.requestSupported,
                },
                {
                  value: 'MANUAL',
                  label: t('kasl.commerceAdmin.correct.settlement.MANUAL'),
                  help: t('kasl.commerceAdmin.correct.settlement.MANUAL.help'),
                },
              ]}
            />
          )}
          <div role="status">
            {settles && values.settlement === 'MANUAL' && options.cardPaid && (
              <Notice tone="warning">{t('kasl.commerceAdmin.manual.card')}</Notice>
            )}
          </div>
          {settles && values.settlement === 'MANUAL' && (
            <>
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
            </>
          )}
        </Section>
        <Notice tone={options.buyerEmailKnown ? 'info' : 'warning'}>
          {t(
            options.buyerEmailKnown
              ? 'kasl.commerceAdmin.correct.mail'
              : 'kasl.commerceAdmin.correct.noMail',
          )}
        </Notice>
        <div className="flex flex-wrap items-center gap-2">
          <Button
            type="submit"
            variant="primary"
            aria-disabled={form.submitting || busy ? true : undefined}
          >
            {t('kasl.commerceAdmin.interest.submit')}
          </Button>
          <LinkButton to={back}>{t('kasl.commerceAdmin.correct.back')}</LinkButton>
        </div>
      </AdminForm>
      <ConfirmDialog
        open={checked !== null}
        title={t('kasl.commerceAdmin.correct.confirm.title')}
        description={t(
          checked?.amountWon === 0
            ? 'kasl.commerceAdmin.correct.confirm.zero'
            : 'kasl.commerceAdmin.correct.confirm.body',
        )}
        confirmLabel={t(
          checked?.amountWon === 0
            ? 'kasl.commerceAdmin.correct.confirm.submitZero'
            : 'kasl.commerceAdmin.correct.confirm.submit',
        )}
        cancelLabel={t('kasl.commerceAdmin.interest.confirm.back')}
        danger={checked?.amountWon === 0}
        busy={busy}
        onCancel={cancel}
        onConfirm={confirm}
      >
        {checked !== null && (
          <Facts
            items={[
              [t('kasl.commerceAdmin.correct.owed'), won(owedWon)],
              [t('kasl.commerceAdmin.correct.amount'), won(checked.amountWon)],
              [t('kasl.commerceAdmin.correct.refunded'), won(refundedWon)],
              [t('kasl.commerceAdmin.correct.total'), sum(checked.amountWon)],
              [t('kasl.commerceAdmin.correct.basis'), basisLabel],
              [t('kasl.commerceAdmin.correct.reason'), checked.reason],
              checked.settlement === null
                ? null
                : [
                    t('kasl.commerceAdmin.correct.settlement'),
                    t(`kasl.commerceAdmin.correct.settlement.${checked.settlement}`),
                  ],
              ...(checked.manual === null
                ? []
                : ([
                    [t('kasl.commerceAdmin.manual.refundedOn'), day(checked.manual.refundedOn)],
                    [t('kasl.commerceAdmin.manual.method'), checked.manual.method],
                    checked.manual.delayInterestWon === null
                      ? null
                      : [
                          t('kasl.commerceAdmin.manual.delayInterest'),
                          won(checked.manual.delayInterestWon),
                        ],
                  ] satisfies (Fact | null)[])),
              closing.length < 2
                ? null
                : [t('kasl.commerceAdmin.correct.closing'), closing.join('\n')],
            ]}
          />
        )}
      </ConfirmDialog>
    </>
  );
}
