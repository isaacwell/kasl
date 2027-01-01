import { useQueryClient } from '@tanstack/react-query';
import { useId, useState } from 'react';
import { useNavigate } from 'react-router';
import {
  AdminForm,
  NumberField,
  RadioGroupField,
  TextAreaField,
  TextField,
  useFormGuard,
} from '../../../admin/AdminForm.tsx';
import { ConfirmDialog } from '../../../admin/AdminDialog.tsx';
import { useCan } from '../../../admin/auth/AuthProvider.tsx';
import { Button, LinkButton } from '../../../admin/Button.tsx';
import { useShowFailure } from '../../../admin/Failure.tsx';
import { Notice, useNotify } from '../../../admin/Notice.tsx';
import { useLawBasis } from '../../../admin/legal-basis.ts';
import { PageHeader } from '../../../admin/parts.tsx';
import { TargetPicker } from '../../../admin/TargetPicker.tsx';
import { hasProblemCode, isApiError } from '../../../api/errors.ts';
import { isoDate } from '../../../i18n/format.ts';
import { useCommerceAdminApi } from '../../admin/api.ts';
import { Facts, amountError, useProcessForm, useShown } from '../../admin/parts.tsx';
import { entry } from '../../admin/RefundDialogs.tsx';
import {
  ADMIN_PRICE_CHANGES_URL,
  ADMIN_SUBSCRIPTIONS_URL,
  type AdminSubscriptionSummary,
  COMMERCE_PRICE_CHANGES_PATH,
  COMMERCE_SUBSCRIPTIONS_MENU,
  type NoConsentAction,
  type PriceChangeDraft,
  type PriceChangePreview,
  CONSENT_DAYS,
  RESPONSE_DAYS,
  TARGETS_CHANGED,
  useSubscriptionAdminApi,
} from './api.ts';
import { useSubscriptionAdminT } from './messages/index.ts';

interface AnnounceValues {
  target: 'ids' | 'item';
  /** 고른 정기 결제의 번호를 빈칸으로 이은 것 */
  subscriptionIds: string;
  siteItemReference: string;
  newPriceWon: string;
  effectiveOn: string;
  withoutConsent: NoConsentAction | '';
  reason: string;
}

/** 한 번에 선택할 수 있는 정기 결제의 수. 더 많으면 상품의 참조값으로 지정한다 */
const MAX_SELECTED = 100;

/** 확인하는 중인 예고 */
interface Pending {
  draft: PriceChangeDraft;
  preview: PriceChangePreview;
  /** 처음 확인한 뒤 대상이 달라져 다시 계산했는지 */
  changed: boolean;
}

/**
 * 금액 변경의 예고 등록(`/commerce-subscriptions/price-changes/new`). 여러 구매자에게 이메일을 보내고 결제할 금액을 변경하므로, 서버가 계산한
 * 대상과 적용일을 표시하고 확인받은 뒤에 등록한다(WCAG 3.3.4)
 */
export function CommercePriceChangeCreatePage() {
  const t = useSubscriptionAdminT();
  const lawBasis = useLawBasis();
  const canUpdate = useCan(`${COMMERCE_SUBSCRIPTIONS_MENU}:UPDATE`);
  return (
    <>
      <PageHeader
        title={t('kasl.subscriptionAdmin.announce.title')}
        description={t('kasl.subscriptionAdmin.announce.description')}
        descriptionBasis={lawBasis(
          'ecommerceAct',
          t('kasl.subscriptionAdmin.announce.description.basis.article'),
          t('kasl.subscriptionAdmin.announce.description.basis.summary'),
        )}
        parent={{
          to: COMMERCE_PRICE_CHANGES_PATH,
          label: t('kasl.subscriptionAdmin.changes.title'),
        }}
      />
      {canUpdate ? (
        <AnnounceForm />
      ) : (
        <Notice tone="warning">{t('kasl.subscriptionAdmin.detail.noPermission')}</Notice>
      )}
    </>
  );
}

function AnnounceForm() {
  const t = useSubscriptionAdminT();
  const api = useSubscriptionAdminApi();
  const commerce = useCommerceAdminApi();
  const navigate = useNavigate();
  const notify = useNotify();
  const queryClient = useQueryClient();
  const guard = useFormGuard();
  const showFailure = useShowFailure();
  const [pending, setPending] = useState<Pending | null>(null);
  const [busy, setBusy] = useState(false);
  const name = useId();
  const [today] = useState(() => isoDate(Date.now()));
  // 대상이 없다는 것 같은 거부는 서버의 이유만 알린다. 공통 안내대로 화면을 새로 고치면 입력한 값을 잃는다
  const fail = (error: unknown) => {
    const reason = isApiError(error, 'conflict') ? error.problem.detail : undefined;
    showFailure(reason ?? error);
  };
  const form = useProcessForm<AnnounceValues>({
    initialValues: {
      target: 'ids',
      subscriptionIds: '',
      siteItemReference: '',
      newPriceWon: '',
      effectiveOn: '',
      withoutConsent: '',
      reason: '',
    },
    validate: (values) => ({
      ...entry(
        'subscriptionIds',
        values.target === 'ids' && values.subscriptionIds === ''
          ? t('kasl.subscriptionAdmin.announce.ids.required')
          : undefined,
      ),
      ...entry(
        'siteItemReference',
        values.target === 'item' && values.siteItemReference.trim() === ''
          ? t('kasl.subscriptionAdmin.announce.item.required')
          : undefined,
      ),
      ...entry('newPriceWon', amountError(values.newPriceWon, 0, t)),
      ...entry(
        'effectiveOn',
        !/^\d{4}-\d{2}-\d{2}$/.test(values.effectiveOn)
          ? t('kasl.commerceAdmin.date.required')
          : values.effectiveOn < today
            ? t('kasl.subscriptionAdmin.announce.effectiveOn.past')
            : undefined,
      ),
      ...entry(
        'withoutConsent',
        values.withoutConsent === ''
          ? t('kasl.subscriptionAdmin.announce.withoutConsent.required')
          : undefined,
      ),
      ...entry(
        'reason',
        values.reason.trim() === ''
          ? t('kasl.subscriptionAdmin.announce.reason.required')
          : undefined,
      ),
    }),
    save: async (values) => {
      if (values.withoutConsent === '') return;
      const draft: PriceChangeDraft = {
        ...(values.target === 'ids'
          ? { subscriptionIds: values.subscriptionIds.split(' ').map(Number) }
          : { siteItemReference: values.siteItemReference.trim() }),
        newPriceWon: Number(values.newPriceWon),
        effectiveOn: values.effectiveOn,
        withoutConsent: values.withoutConsent,
        reason: values.reason.trim(),
      };
      try {
        setPending({ draft, preview: await api.previewPriceChange(draft), changed: false });
      } catch (error) {
        if (!isApiError(error, 'conflict')) throw error;
        fail(error);
      }
    },
    onFailed: () => undefined,
  });
  const register = async ({ draft, preview }: Pending) => {
    setBusy(true);
    try {
      const created = await api.createPriceChange(draft, preview.targets);
      guard.saved();
      await queryClient.invalidateQueries({ queryKey: [ADMIN_PRICE_CHANGES_URL] });
      await navigate(COMMERCE_PRICE_CHANGES_PATH);
      notify(t('kasl.subscriptionAdmin.announce.done', { count: created.targets }));
    } catch (error) {
      if (!hasProblemCode(error, TARGETS_CHANGED)) throw error;
      // 확인하는 동안 가입하거나 해지한 구매자가 있다. 다시 계산한 내용을 확인받는다
      setPending({ draft, preview: await api.previewPriceChange(draft), changed: true });
    } finally {
      setBusy(false);
    }
  };
  const byItem = form.values.target === 'item';
  const target = form.field('target');
  const ids = form.field('subscriptionIds');
  const withoutConsent = form.field('withoutConsent');
  return (
    <>
      <AdminForm guardLeave={guard} onSubmit={form.handleSubmit}>
        <RadioGroupField
          {...target}
          name={`${name}-target`}
          onChange={(value) => {
            target.onChange(value === 'item' ? 'item' : 'ids');
          }}
          label={t('kasl.subscriptionAdmin.announce.target')}
          required
          options={[
            { value: 'ids', label: t('kasl.subscriptionAdmin.announce.target.ids') },
            {
              value: 'item',
              label: t('kasl.subscriptionAdmin.announce.target.item'),
              help: t('kasl.subscriptionAdmin.announce.target.item.help'),
            },
          ]}
        />
        {byItem ? (
          <TextField
            {...form.field('siteItemReference')}
            label={t('kasl.subscriptionAdmin.announce.item')}
            help={t('kasl.subscriptionAdmin.announce.item.help')}
            required
            autoComplete="off"
            maxLength={200}
          />
        ) : (
          <TargetPicker
            type="commerce-subscription"
            typeName={t('kasl.subscriptionAdmin.announce.ids.type')}
            label={t('kasl.subscriptionAdmin.announce.ids')}
            help={t('kasl.subscriptionAdmin.announce.ids.help')}
            required
            max={MAX_SELECTED}
            value={ids.value === '' ? [] : ids.value.split(' ')}
            onChange={(next) => {
              ids.onChange(next.join(' '));
            }}
            error={ids.error}
            inputRef={ids.inputRef}
            search={async (q, page, size, signal) => {
              const found = await commerce.list<AdminSubscriptionSummary>(
                ADMIN_SUBSCRIPTIONS_URL,
                { filter: 'ALL', q, page, size },
                { signal },
              );
              return {
                ...found,
                items: found.items.map((row) => ({
                  id: row.id,
                  label: row.firstOrderNumber,
                  author: row.buyerEmailMasked,
                  date: row.currentPeriodStart,
                  status: t(`kasl.subscriptionAdmin.status.${row.status}`),
                  detail: row.name,
                })),
              };
            }}
          />
        )}
        <NumberField
          {...form.field('newPriceWon')}
          label={t('kasl.subscriptionAdmin.announce.amount')}
          help={t('kasl.subscriptionAdmin.announce.amount.help')}
          unit={t('kasl.commerceAdmin.unit.won')}
          width="md"
          maxDigits={12}
          required
        />
        <TextField
          {...form.field('effectiveOn')}
          type="date"
          width="md"
          autoComplete="off"
          label={t('kasl.subscriptionAdmin.announce.effectiveOn')}
          help={t('kasl.subscriptionAdmin.announce.effectiveOn.help', {
            days: CONSENT_DAYS,
          })}
          moreHelp={t('kasl.subscriptionAdmin.announce.effectiveOn.more', { min: RESPONSE_DAYS })}
          min={today}
          required
        />
        <RadioGroupField
          {...withoutConsent}
          name={`${name}-without`}
          onChange={(value) => {
            withoutConsent.onChange(value === 'END' ? 'END' : 'KEEP_PRICE');
          }}
          label={t('kasl.subscriptionAdmin.announce.withoutConsent')}
          lead={t('kasl.subscriptionAdmin.announce.withoutConsent.why')}
          required
          options={(['KEEP_PRICE', 'END'] as const).map((value) => ({
            value,
            label: t(`kasl.subscriptionAdmin.withoutConsent.${value}`),
          }))}
        />
        <TextAreaField
          {...form.field('reason')}
          label={t('kasl.subscriptionAdmin.announce.reason')}
          help={t('kasl.subscriptionAdmin.announce.reason.help')}
          required
          rows={3}
          maxLength={1000}
          autoComplete="off"
        />
        <div className="flex flex-wrap gap-2">
          <Button
            type="submit"
            variant="primary"
            aria-disabled={form.submitting ? true : undefined}
          >
            {t('kasl.subscriptionAdmin.announce.check')}
          </Button>
          <LinkButton to={COMMERCE_PRICE_CHANGES_PATH}>
            {t('kasl.subscriptionAdmin.announce.back')}
          </LinkButton>
        </div>
      </AdminForm>
      <ConfirmDialog
        open={pending !== null}
        title={t('kasl.subscriptionAdmin.confirm.title')}
        description={t('kasl.subscriptionAdmin.confirm.body')}
        confirmLabel={t('kasl.subscriptionAdmin.announce.submit')}
        cancelLabel={t('kasl.subscriptionAdmin.confirm.back')}
        busy={busy}
        onCancel={() => {
          setPending(null);
        }}
        onConfirm={() => {
          if (pending === null) return;
          register(pending).catch((error: unknown) => {
            setPending(null);
            fail(error);
          });
        }}
      >
        {pending !== null && <Summary {...pending} />}
      </ConfirmDialog>
    </>
  );
}

/** 예고하기 전에 확인하는 내용: 대상, 변경 전후의 금액, 적용일, 발송할 이메일, 응답하지 않을 때의 처리 */
function Summary({ draft, preview, changed }: Pending) {
  const t = useSubscriptionAdminT();
  const { won, day } = useShown();
  const { targets, consentRequired, postponed, groups } = preview;
  const excluded = (['ended', 'cancelScheduled', 'sameAmount'] as const)
    .filter((reason) => preview[reason] > 0)
    .map((reason) =>
      t(`kasl.subscriptionAdmin.confirm.excluded.${reason}`, { count: preview[reason] }),
    );
  const lowered = targets - consentRequired;
  const mails = [
    consentRequired > 0 &&
      t('kasl.subscriptionAdmin.confirm.mails.consent', { count: consentRequired }),
    lowered > 0 && t('kasl.subscriptionAdmin.confirm.mails.lowered', { count: lowered }),
  ].filter((mail) => mail !== false);
  return (
    <div className="flex flex-col gap-4">
      <div role="alert">
        {changed && (
          <Notice tone="warning">
            {t('kasl.subscriptionAdmin.confirm.changed', { count: targets })}
          </Notice>
        )}
      </div>
      <Facts
        items={[
          [
            t('kasl.subscriptionAdmin.changes.targets'),
            t('kasl.subscriptionAdmin.changes.targetsValue', { count: targets }),
          ],
          excluded.length > 0
            ? [t('kasl.subscriptionAdmin.confirm.excluded'), excluded.join('\n')]
            : null,
          [t('kasl.subscriptionAdmin.confirm.mails'), mails.join('\n')],
          consentRequired > 0
            ? [
                t('kasl.subscriptionAdmin.confirm.withoutConsent'),
                t(`kasl.subscriptionAdmin.withoutConsent.${draft.withoutConsent}`),
              ]
            : null,
          [t('kasl.subscriptionAdmin.announce.reason'), draft.reason],
        ]}
      />
      <section className="flex flex-col gap-2">
        <h3 className="font-bold">{t('kasl.subscriptionAdmin.confirm.groups')}</h3>
        <ul className="flex list-disc flex-col gap-2 pl-5">
          {groups.map(({ name, oldWon, count, firstAppliesOn, lastAppliesOn }) => (
            <li key={`${oldWon} ${name}`} className="wrap-anywhere">
              {t(
                firstAppliesOn === lastAppliesOn
                  ? 'kasl.subscriptionAdmin.confirm.group'
                  : 'kasl.subscriptionAdmin.confirm.groupRange',
                {
                  name,
                  count,
                  before: won(oldWon),
                  after: won(draft.newPriceWon),
                  from: day(firstAppliesOn),
                  to: day(lastAppliesOn),
                },
              )}
            </li>
          ))}
        </ul>
        {postponed > 0 && (
          <p>
            {t('kasl.subscriptionAdmin.confirm.postponed', {
              count: postponed,
              min: RESPONSE_DAYS,
            })}
          </p>
        )}
      </section>
    </div>
  );
}
