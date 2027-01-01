import { useQuery } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { ActionStatus, useActionStatus } from '../../../admin/ActionStatus.tsx';
import { AdminForm, RadioGroupField, TextField } from '../../../admin/AdminForm.tsx';
import { useMe } from '../../../admin/auth/AuthProvider.tsx';
import { Button } from '../../../admin/Button.tsx';
import { DataTable } from '../../../admin/DataTable.tsx';
import { useUnsavedInput } from '../../../admin/LeaveGuardScope.tsx';
import { reloadedResultsShown } from '../../../admin/manage/actions.ts';
import { useReasonHelp } from '../../../admin/reason-help.ts';
import { settingHelpProps } from '../../../admin/site/setting-help.tsx';
import { SETTINGS_URL, useSiteApi } from '../../../admin/site/site-api.ts';
import { isConflict } from '../../../api/errors.ts';
import { apiKey } from '../../../api/query.ts';
import type { SettingItem } from '../../../api/types.ts';
import { focusByCode } from '../../../headless/a11y/focus.tsx';
import { useShown } from '../../admin/parts.tsx';
import { useSubscriptionAdminT } from './messages/index.ts';

const CANCEL_DAY_KEY = 'kasl.commerce.recurring-refund.cancel-day';
const ROUNDING_KEY = 'kasl.commerce.recurring-refund.rounding';

/** 이 구역이 다루는 설정 키. 사이트 설정 화면의 일반 카드에서 제외한다 */
export const RECURRING_REFUND_SETTING_KEYS = [CANCEL_DAY_KEY, ROUNDING_KEY] as const;

const UNDECIDED = 'UNDECIDED';
const CANCEL_DAYS = ['USED', 'UNUSED'] as const;
const ROUNDINGS = ['UP', 'DOWN'] as const;

/** 견본: 31일의 기간에 9,900원을 결제하고 11일째 되는 날 해지. 두 선택의 결과가 모두 다른 값이다 */
const EXAMPLE = { paidWon: 9_900, periodDays: 31, day: 11 };

/** 견본의 이용한 일수와 환급액. 서버의 계산(나눗셈은 한 번만 하고 그 결과를 올리거나 버린다)과 같다 */
export function exampleRefund(cancelDay: string, rounding: string) {
  const usedDays = EXAMPLE.day - (cancelDay === 'USED' ? 0 : 1);
  const exact = (EXAMPLE.paidWon * (EXAMPLE.periodDays - usedDays)) / EXAMPLE.periodDays;
  return { usedDays, refundWon: rounding === 'UP' ? Math.ceil(exact) : Math.floor(exact) };
}

/**
 * 사이트 설정의 구역: 정기 결제를 바로 해지할 때의 환급액 계산. 법령이 정하지 않아 기본값이 없고, 선택하기 전에 결과를 비교할 수 있게 견본을 표시한다.
 * 정기 결제를 제공하지 않는 사이트에는 설정 키가 없어 그리지 않는다.
 */
export function RefundSettingsSection() {
  return useMe().superAdmin ? <RefundSettings /> : null;
}

function RefundSettings() {
  const t = useSubscriptionAdminT();
  const api = useSiteApi();
  const heading = useId();
  const settings = useQuery({
    queryKey: apiKey(SETTINGS_URL),
    queryFn: ({ signal }) => api.settings(signal),
  });
  const items = RECURRING_REFUND_SETTING_KEYS.map((key) =>
    settings.data?.find((item) => item.key === key),
  ).filter((item) => item !== undefined);
  if (items.length < RECURRING_REFUND_SETTING_KEYS.length) return null;
  return (
    <section
      aria-labelledby={heading}
      className="border-line rounded-card flex flex-col gap-4 border p-4"
      data-kasl-recurring-refund-settings=""
    >
      <h2 id={heading} className="text-lg font-bold">
        {t('kasl.subscriptionAdmin.settings.title')}
      </h2>
      <p className="text-text-muted">{t('kasl.subscriptionAdmin.settings.body')}</p>
      <RefundSettingsForm items={items} reload={() => settings.refetch()} />
    </section>
  );
}

const storedValue = (item: SettingItem): string => {
  const value = item.values[0]?.value;
  return typeof value === 'string' ? value : UNDECIDED;
};

function RefundSettingsForm({
  items,
  reload,
}: {
  items: readonly SettingItem[];
  reload: () => Promise<unknown>;
}) {
  const t = useSubscriptionAdminT();
  const reasonHelp = useReasonHelp();
  const api = useSiteApi();
  const status = useActionStatus();
  const name = useId();
  const [edited, setEdited] = useState<Readonly<Record<string, string>>>({});
  const [reason, setReason] = useState('');
  const [errors, setErrors] = useState<Readonly<Record<string, string>>>({});
  const [busy, setBusy] = useState(false);
  const fields = useRef(new Map<string, HTMLInputElement>());
  const valueOf = (item: SettingItem) => edited[item.key] ?? storedValue(item);
  const changed = items.filter((item) => valueOf(item) !== storedValue(item));
  useUnsavedInput(changed.length > 0 || reason !== '');

  const save = async () => {
    // 설정마다 버전이 따로 있으므로 하나씩 저장한다. 도중에 실패하면 저장한 것은 그대로 두고 나머지를 다시 저장하게 한다
    for (const item of changed.length > 0 ? changed : items) {
      await api.updateSetting(item.key, {
        value: valueOf(item),
        reason: reason.trim(),
        version: item.values[0]?.version ?? 0,
      });
    }
  };
  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: Record<string, string> = {};
    for (const item of items) {
      if (valueOf(item) === UNDECIDED) {
        found[item.key] = t('kasl.subscriptionAdmin.settings.required');
      }
    }
    if (reason.trim() === '') found['reason'] = t('kasl.settings.reasonRequired');
    setErrors(found);
    const first = [...RECURRING_REFUND_SETTING_KEYS, 'reason'].find((key) => key in found);
    if (first !== undefined) {
      const field = fields.current.get(first);
      if (field !== undefined) focusByCode(field);
      return;
    }
    setBusy(true);
    status.start();
    save()
      .then(
        async () => {
          await reload();
          setEdited({});
          setReason('');
          status.succeed((time) => t('kasl.subscriptionAdmin.settings.saved', { time }));
        },
        async (error: unknown) => {
          // 하나를 저장한 뒤에 실패했을 수도 있으므로 어느 실패든 지금 값과 버전을 다시 받는다
          await reload().catch(() => undefined);
          await reloadedResultsShown();
          status.fail(error, { reloaded: isConflict(error) });
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };
  const edit = (key: string) => {
    setErrors((current) =>
      Object.fromEntries(Object.entries(current).filter(([each]) => each !== key)),
    );
    status.markDirty();
  };
  const keep = (key: string, element: HTMLInputElement | null) => {
    if (element === null) fields.current.delete(key);
    else fields.current.set(key, element);
  };
  const [cancelDay = UNDECIDED, rounding = UNDECIDED] = items.map(valueOf);
  return (
    <AdminForm onSubmit={submit} className="gap-4">
      {items.map((item) => (
        <RadioGroupField
          key={item.key}
          label={item.label}
          {...settingHelpProps(item)}
          required
          name={`${name}-${item.key}`}
          // 선택하기 전에는 아무것도 선택되어 있지 않다: 기본값처럼 보이게 하지 않는다
          value={valueOf(item)}
          error={errors[item.key]}
          inputRef={(element) => {
            keep(item.key, element);
          }}
          onChange={(value) => {
            setEdited((current) => ({ ...current, [item.key]: value }));
            edit(item.key);
          }}
          options={(item.key === CANCEL_DAY_KEY ? CANCEL_DAYS : ROUNDINGS).map((value) => ({
            value,
            label: item.optionLabels[value] ?? value,
          }))}
        />
      ))}
      <Example cancelDay={cancelDay} rounding={rounding} />
      <TextField
        label={t('kasl.reason.label')}
        help={reasonHelp(t('kasl.reason.example.setting'))}
        required
        autoComplete="off"
        maxLength={500}
        value={reason}
        error={errors['reason']}
        inputRef={(element) => {
          keep('reason', element);
        }}
        onChange={(value) => {
          setReason(value);
          edit('reason');
        }}
      />
      <div className="flex flex-col items-start gap-2">
        <Button
          type="submit"
          variant="primary"
          aria-disabled={busy ? true : undefined}
          aria-label={t('kasl.settings.saveOf', {
            label: t('kasl.subscriptionAdmin.settings.title'),
          })}
        >
          {t('kasl.content.save.action')}
        </Button>
        <ActionStatus state={status.state} />
      </div>
    </AdminForm>
  );
}

/** 네 가지 조합의 환급액과, 지금 선택한 조합의 환급액 */
function Example({ cancelDay, rounding }: { cancelDay: string; rounding: string }) {
  const t = useSubscriptionAdminT();
  const { won } = useShown();
  const rows = CANCEL_DAYS.flatMap((day) =>
    ROUNDINGS.map((round) => ({ day, round, ...exampleRefund(day, round) })),
  );
  return (
    <div className="flex flex-col gap-3" data-kasl-refund-example="">
      <h3 className="font-bold">{t('kasl.subscriptionAdmin.settings.example')}</h3>
      <p>{t('kasl.subscriptionAdmin.settings.example.lead')}</p>
      <DataTable
        caption={t('kasl.subscriptionAdmin.settings.example')}
        captionHidden
        columns={[
          {
            id: 'day',
            header: t('kasl.subscriptionAdmin.settings.example.day'),
            rowHeader: true,
            cell: (row) => t(`kasl.subscriptionAdmin.settings.example.${row.day}`),
          },
          {
            id: 'days',
            header: t('kasl.subscriptionAdmin.settings.example.days'),
            cell: (row) =>
              t('kasl.subscriptionAdmin.settings.example.daysValue', { count: row.usedDays }),
          },
          {
            id: 'rounding',
            header: t('kasl.subscriptionAdmin.settings.example.rounding'),
            cell: (row) => t(`kasl.subscriptionAdmin.settings.example.${row.round}`),
          },
          {
            id: 'refund',
            header: t('kasl.subscriptionAdmin.settings.example.refund'),
            align: 'end',
            nowrap: true,
            cell: (row) => won(row.refundWon),
          },
        ]}
        rows={rows}
        getRowId={(row) => `${row.day}-${row.round}`}
        getRowName={(row) => `${row.day} ${row.round}`}
      />
      <p role="status">
        {cancelDay === UNDECIDED || rounding === UNDECIDED
          ? t('kasl.subscriptionAdmin.settings.example.undecided')
          : t('kasl.subscriptionAdmin.settings.example.chosen', {
              amount: won(exampleRefund(cancelDay, rounding).refundWon),
            })}
      </p>
    </div>
  );
}
