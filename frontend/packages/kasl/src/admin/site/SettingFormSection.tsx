import { useKaslAdminT } from '../messages/index.ts';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { isApiError, isConflict } from '../../api/errors.ts';
import type { SettingFormItem, SettingItem } from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminForm, RadioGroupField, SelectField, NumberField, TextField } from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { useUnsavedInput } from '../LeaveGuardScope.tsx';
import { sameValues } from '../../headless/unsaved.tsx';
import { ConflictNotice, useReloadLatest } from '../content/edit.tsx';
import { useHeldDraft, useHeldForms } from '../held-forms.ts';
import { reloadedResultsShown } from '../manage/actions.ts';
import { useSiteApi } from './site-api.ts';
import { settingHelpProps } from './setting-help.tsx';
import { useReasonHelp } from '../reason-help.ts';

type T = ReturnType<typeof useKaslAdminT>;

/** 설정 값을 칸의 글로: 글·수·참거짓만 그대로 쓰고 나머지는 빈 글 */
function textOf(value: unknown): string {
  return typeof value === 'string' || typeof value === 'number' || typeof value === 'boolean'
    ? String(value)
    : '';
}

/** 키 하나를 뺀 새 오류 목록 */
function without(errors: Record<string, string>, key: string): Record<string, string> {
  return Object.fromEntries(Object.entries(errors).filter(([each]) => each !== key));
}

/** 기간 칸의 단위 */
export type PeriodUnit = 'Y' | 'M' | 'D';

/** 기간 칸의 상태: 고르지 않음(`P0D`) 또는 [숫자][단위] */
export interface PeriodDraft {
  set: boolean;
  amount: string;
  unit: PeriodUnit;
}

/**
 * 서버의 기간 값(`P1Y`, `P6M`, `P90D`, 고르지 않음은 `P0D`)을 칸의 상태로 바꾼다. 화면은 단위 하나로만 적으므로 해와 달이 섞인 값은
 * 개월로 바꾼다. 날이 다른 단위와 섞인 값(화면이 만들지 않는다)은 숫자를 비워 다시 고르게 한다.
 */
export function periodToDraft(value: unknown): PeriodDraft {
  const match = /^P(?:(\d+)Y)?(?:(\d+)M)?(?:(\d+)W)?(?:(\d+)D)?$/i.exec(textOf(value));
  if (match === null) return { set: false, amount: '', unit: 'M' };
  const years = Number(match[1] ?? 0);
  const months = Number(match[2] ?? 0);
  const days = Number(match[3] ?? 0) * 7 + Number(match[4] ?? 0);
  if (years === 0 && months === 0 && days === 0) return { set: false, amount: '', unit: 'M' };
  if (days === 0) {
    return months === 0
      ? { set: true, amount: String(years), unit: 'Y' }
      : { set: true, amount: String(years * 12 + months), unit: 'M' };
  }
  if (years === 0 && months === 0) return { set: true, amount: String(days), unit: 'D' };
  return { set: true, amount: '', unit: 'M' };
}

/** 칸의 상태를 서버의 기간 값으로 바꾼다. 숫자가 틀렸으면 null */
export function draftToPeriod(draft: PeriodDraft): string | null {
  if (!draft.set) return 'P0D';
  const amount = draft.amount.trim();
  if (!/^\d{1,5}$/.test(amount) || Number(amount) < 1) return null;
  return `P${Number(amount)}${draft.unit}`;
}

/** 정수 칸의 범위·단위 안내(서버가 준 `min`·`max`·`unit`). 범용 카드도 쓴다 */
export function integerHelp(item: SettingItem, t: T, locale: string): string | undefined {
  if (item.min === null || item.max === null) return undefined;
  const min = formatNumber(item.min, locale);
  const max = formatNumber(item.max, locale);
  return item.unit === null
    ? t('kasl.settings.form.range', { min, max })
    : t('kasl.settings.form.rangeUnit', { min, max, unit: item.unit });
}

/** 정수 칸의 단위와, 음수를 받을지(서버가 준 최솟값이 0 이상이면 받지 않는다). 범용 카드도 쓴다 */
export function integerFieldProps(item: SettingItem): { unit?: string; negative: boolean } {
  return {
    ...(item.unit === null ? {} : { unit: item.unit }),
    negative: item.min === null || item.min < 0,
  };
}

/** 최신 설정 목록을 다시 불러온다(조회의 `refetch`) */
export type ReloadSettings = (options?: {
  throwOnError?: boolean;
}) => Promise<{ data?: SettingItem[] | undefined }>;

export interface SettingFormSectionProps {
  form: SettingFormItem;
  /** 이 폼의 키(서버가 준 순서) */
  items: readonly SettingItem[];
  onSaved: (items: readonly SettingItem[]) => void;
  /** 409: 최신 설정 목록을 다시 불러온다 */
  onConflict: ReloadSettings;
}

/**
 * 여러 키를 사유 하나로 함께 저장하는 묶음 폼. 서버의 `form`이 같은 키를 한 구역에 모은다.
 *
 * - 정수 칸은 범위와 단위를 도움말로 보인다. 기간 칸은 "아직 고르지 않음 / 기간 정함"과 [숫자][년·개월·일]이다.
 * - 긴 근거는 요약 아래의 접히는 목록에 둔다. 폼이 지금 쓰이지 않으면(`inactive`) 칸 대신 그 한 줄만 보인다.
 * - 거부된 칸은 서버의 `errors[].field`(키 이름)로 그 칸에 잇는다. 감사 기록은 서버가 키마다 남긴다.
 */
export function SettingFormSection({ form, items, onSaved, onConflict }: SettingFormSectionProps) {
  const t = useKaslAdminT();
  const headingId = useId();
  return (
    <section
      aria-labelledby={headingId}
      className="border-line rounded-card flex flex-col gap-3 border p-4"
      data-kasl-setting-form={form.id}
    >
      <h2 id={headingId} className="text-lg font-bold">
        {form.title}
      </h2>
      {form.help !== null && <p className="text-text-muted">{form.help}</p>}
      {form.basis.length > 0 && (
        <details className="flex flex-col gap-2">
          <summary className="cursor-pointer font-medium">{t('kasl.settings.form.basis')}</summary>
          <ul className="text-text-muted mt-2 flex list-disc flex-col gap-1 ps-5">
            {form.basis.map((line) => (
              <li key={line}>{line}</li>
            ))}
          </ul>
        </details>
      )}
      {form.inactive !== null ? (
        <p data-kasl-setting-form-inactive="">{form.inactive}</p>
      ) : (
        <SettingFormBody form={form} items={items} onSaved={onSaved} onConflict={onConflict} />
      )}
    </section>
  );
}

function initialDrafts(items: readonly SettingItem[]): Record<string, string | PeriodDraft> {
  const drafts: Record<string, string | PeriodDraft> = {};
  for (const item of items) {
    const value = item.values[0]?.value;
    drafts[item.key] = item.format === 'period' ? periodToDraft(value) : textOf(value);
  }
  return drafts;
}

/** 묶음의 버전: 칸마다의 버전을 모은 글 */
const stampOf = (items: readonly SettingItem[]) =>
  items.map((item) => `${item.values[0]?.version ?? 0}`).join('.');

function SettingFormBody({ form, items, onSaved, onConflict }: SettingFormSectionProps) {
  const t = useKaslAdminT();
  const reasonHelp = useReasonHelp();
  const locale = useLocale();
  const api = useSiteApi();
  const status = useActionStatus();
  const reloadLatest = useReloadLatest();
  // 값이 바뀌면(저장, 다시 불러오기) 칸도 따라간다. 고치던 칸은 그대로 두고 안내의 버튼을 누를 때만 다시 채운다
  const forms = useHeldForms(items, stampOf);
  const held = forms.form('edit');
  const {
    values: { drafts, reason },
    change: edit,
  } = useHeldDraft(held, { drafts: initialDrafts(held.data), reason: '' });
  useUnsavedInput(!sameValues([drafts, reason], [initialDrafts(held.data), '']));
  const [failed, setFailed] = useState<{ key: string; errors: Record<string, string> }>({
    key: held.key,
    errors: {},
  });
  const errors = failed.key === held.key ? failed.errors : {};
  const setErrors = (next: Record<string, string>) => {
    setFailed({ key: held.key, errors: next });
  };
  const [busy, setBusy] = useState(false);
  const fields = useRef(new Map<string, HTMLElement>());
  const reasonRef = useRef<HTMLInputElement>(null);
  const requiresReason = items.some((item) => item.requiresReason);

  const refFor = (key: string) => (element: HTMLElement | null) => {
    if (element === null) fields.current.delete(key);
    else fields.current.set(key, element);
  };

  const showErrors = (next: Record<string, string>) => {
    setErrors(next);
    const order = [...items.map((item) => item.key), 'reason'];
    const first = order.find((key) => next[key] !== undefined);
    if (first === undefined) return;
    announce(next[first] ?? '', 'assertive');
    const target = first === 'reason' ? reasonRef.current : fields.current.get(first);
    if (target !== null && target !== undefined) focusByCode(target);
  };

  const change = (key: string, next: string | PeriodDraft) => {
    edit({ drafts: { ...drafts, [key]: next } });
    setErrors(without(errors, key));
    status.markDirty();
  };

  const rejected = async (error: unknown) => {
    if (isApiError(error, 'validation')) {
      const next: Record<string, string> = {};
      for (const each of error.fieldErrors) {
        const field = each.field === 'reason' ? 'reason' : each.field;
        if (field === 'reason' || items.some((item) => item.key === field)) {
          next[field] ??= each.message;
        }
      }
      if (Object.keys(next).length > 0) {
        showErrors(next);
        status.failAtField();
        return;
      }
    }
    const reloaded = isConflict(error);
    let kept = false;
    if (reloaded) {
      const load = async () => {
        const { data } = await onConflict();
        const keys = new Set(items.map((item) => item.key));
        return { data: data?.filter((item) => keys.has(item.key)) };
      };
      kept = (await forms.conflict(load).catch(() => undefined)) === 'kept';
      await reloadedResultsShown();
    }
    status.fail(error, { reloaded, kept });
  };

  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const values: Record<string, unknown> = {};
    const versions: Record<string, number> = {};
    const found: Record<string, string> = {};
    for (const item of held.data) {
      const draft = drafts[item.key];
      versions[item.key] = item.values[0]?.version ?? 0;
      if (typeof draft === 'object') {
        const period = draftToPeriod(draft);
        if (period === null) found[item.key] = t('kasl.settings.form.period.amountError');
        else values[item.key] = period;
      } else if (item.format === 'integer') {
        const text = (draft ?? '').trim();
        if (!/^-?\d{1,15}$/.test(text)) found[item.key] = t('kasl.settings.error.integer');
        else values[item.key] = Number(text);
      } else {
        values[item.key] = draft ?? '';
      }
    }
    if (requiresReason && reason.trim() === '') found['reason'] = t('kasl.settings.reasonRequired');
    if (Object.keys(found).length > 0) {
      showErrors(found);
      return;
    }
    setErrors({});
    setBusy(true);
    status.start();
    api
      .updateSettingForm(form.id, {
        values,
        versions,
        ...(reason.trim() === '' ? {} : { reason: reason.trim() }),
      })
      .then((saved) => {
        held.edit(false);
        status.succeed((time) => t('kasl.settings.saved', { label: form.title, time }));
        onSaved(saved);
      }, rejected)
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <AdminForm onSubmit={save} className="gap-4">
      {forms.stale && (
        <ConflictNotice
          onReload={() => {
            reloadLatest({ refetch: onConflict }, () => {
              forms.discard();
              status.reset();
            });
          }}
        />
      )}
      {items.map((item) => {
        const draft = drafts[item.key];
        if (typeof draft === 'object') {
          return (
            <PeriodField
              key={item.key}
              item={item}
              draft={draft}
              error={errors[item.key]}
              inputRef={refFor(item.key)}
              onChange={(next) => {
                change(item.key, next);
              }}
            />
          );
        }
        const help =
          item.format === 'integer'
            ? [item.help, integerHelp(item, t, locale)]
                .filter((each): each is string => each !== null && each !== undefined)
                .join(' ')
            : item.help;
        const common = {
          label: item.label,
          ...settingHelpProps(item, help === '' ? null : help),
          required: true,
          value: draft ?? '',
          error: errors[item.key],
          inputRef: refFor(item.key),
          onChange: (next: string) => {
            change(item.key, next);
          },
        };
        return item.format === 'integer' ? (
          <NumberField key={item.key} {...common} {...integerFieldProps(item)} />
        ) : (
          <TextField key={item.key} {...common} autoComplete="off" />
        );
      })}
      {requiresReason && (
        <TextField
          label={t('kasl.reason.label')}
          help={reasonHelp(t('kasl.reason.example.setting'))}
          required
          autoComplete="off"
          value={reason}
          error={errors['reason']}
          inputRef={reasonRef}
          onChange={(next) => {
            edit({ reason: next });
            setErrors(without(errors, 'reason'));
            status.markDirty();
          }}
        />
      )}
      <div className="flex flex-col items-start gap-2">
        <Button
          type="submit"
          variant="primary"
          aria-disabled={busy ? true : undefined}
          aria-label={t('kasl.settings.saveOf', { label: form.title })}
        >
          {t('kasl.content.save.action')}
        </Button>
        <ActionStatus state={status.state} />
      </div>
    </AdminForm>
  );
}

interface PeriodFieldProps {
  item: SettingItem;
  draft: PeriodDraft;
  error: string | undefined;
  inputRef: (element: HTMLElement | null) => void;
  onChange: (next: PeriodDraft) => void;
}

/** 기간 하나: "아직 고르지 않음 / 기간 정함"과, 정하면 [숫자][년·개월·일] */
function PeriodField({ item, draft, error, inputRef, onChange }: PeriodFieldProps) {
  const t = useKaslAdminT();
  const name = useId();
  return (
    <div className="flex flex-col gap-3" data-kasl-setting={item.key}>
      <RadioGroupField
        label={item.label}
        {...settingHelpProps(item)}
        name={name}
        value={draft.set ? 'set' : 'unset'}
        {...(draft.set ? {} : { inputRef })}
        onChange={(value) => {
          onChange({ ...draft, set: value === 'set' });
        }}
        options={[
          { value: 'unset', label: t('kasl.settings.form.period.unset') },
          { value: 'set', label: t('kasl.settings.form.period.set') },
        ]}
      />
      {draft.set && (
        <div className="flex flex-wrap items-start gap-2">
          <NumberField
            label={t('kasl.settings.form.period.amount', { label: item.label })}
            maxDigits={5}
            required
            value={draft.amount}
            error={error}
            inputRef={inputRef}
            onChange={(amount) => {
              onChange({ ...draft, amount });
            }}
          />
          <SelectField
            label={t('kasl.settings.form.period.unit', { label: item.label })}
            value={draft.unit}
            onChange={(unit) => {
              onChange({ ...draft, unit: unit === 'Y' ? 'Y' : unit === 'D' ? 'D' : 'M' });
            }}
            options={[
              { value: 'Y', label: t('kasl.settings.form.period.years') },
              { value: 'M', label: t('kasl.settings.form.period.months') },
              { value: 'D', label: t('kasl.settings.form.period.days') },
            ]}
          />
        </div>
      )}
    </div>
  );
}
