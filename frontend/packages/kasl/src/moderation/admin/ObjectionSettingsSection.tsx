import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { ActionStatus, useActionStatus } from '../../admin/ActionStatus.tsx';
import { AdminForm, NumberField, RadioGroupField, TextField } from '../../admin/AdminForm.tsx';
import { useMe } from '../../admin/auth/AuthProvider.tsx';
import { Button } from '../../admin/Button.tsx';
import { useUnsavedInput } from '../../admin/LeaveGuardScope.tsx';
import { useLawBasis } from '../../admin/legal-basis.ts';
import { reloadedResultsShown } from '../../admin/manage/actions.ts';
import { useReasonHelp } from '../../admin/reason-help.ts';
import { SETTINGS_URL, useSiteApi } from '../../admin/site/site-api.ts';
import { isConflict } from '../../api/errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey } from '../../api/query.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import {
  REPORT_OBJECTION_SETTINGS_URL,
  type ReportObjectionSettings,
  useReportsAdminApi,
} from './api.ts';
import { useReportsAdminT } from './messages/index.ts';

const CHANNEL_KEY = 'kasl.report.objection.channel';
const DAYS_KEY = 'kasl.report.objection.removal-days';

/** 이 구역이 다루는 설정 키. 사이트 설정 화면의 일반 카드에서 제외한다 */
export const OBJECTION_SETTING_KEYS = [CHANNEL_KEY, DAYS_KEY] as const;

type Channel = ReportObjectionSettings['channel'];

interface Errors {
  channel?: string | undefined;
  removalDays?: string | undefined;
  reason?: string | undefined;
}

/**
 * 사이트 설정 "신고 처리" 탭의 구역: 조치에 대한 게시자의 의견을 문의처로 받을지 의견 제출 화면으로 받을지, 삭제한 글에 대한 의견을 며칠 동안
 * 받을지. 두 값을 함께 저장한다. 법이 기간을 정하지 않아 기본값을 채우지 않는다. 최고관리자만 본다.
 */
export function ObjectionSettingsSection() {
  return useMe().superAdmin ? <ObjectionSettings /> : null;
}

function ObjectionSettings() {
  const t = useReportsAdminT();
  const api = useReportsAdminApi();
  const siteApi = useSiteApi();
  const heading = useId();
  const stored = useQuery({
    queryKey: apiKey(REPORT_OBJECTION_SETTINGS_URL),
    queryFn: ({ signal }) => api.objectionSettings({ signal }),
  });
  // 입력란과 선택지의 이름은 설정 목록의 서버 문구다(같은 화면이 이미 읽은 것)
  const settings = useQuery({
    queryKey: apiKey(SETTINGS_URL),
    queryFn: ({ signal }) => siteApi.settings(signal),
  });
  if (stored.data === undefined || settings.data === undefined) return null;
  const item = (key: string) => settings.data.find((each) => each.key === key);
  return (
    <section
      aria-labelledby={heading}
      className="border-line rounded-card flex flex-col gap-3 border p-4"
      data-kasl-report-objection-settings=""
    >
      <h2 id={heading} className="text-lg font-bold">
        {t('kasl.reports.objection.settings.title')}
      </h2>
      <p className="text-text-muted">{t('kasl.reports.objection.settings.body')}</p>
      <ObjectionSettingsForm
        view={stored.data}
        channelLabel={item(CHANNEL_KEY)?.label ?? CHANNEL_KEY}
        channelLabels={item(CHANNEL_KEY)?.optionLabels ?? {}}
        daysLabel={item(DAYS_KEY)?.label ?? DAYS_KEY}
        onConflict={() => stored.refetch()}
      />
    </section>
  );
}

function ObjectionSettingsForm({
  view,
  channelLabel,
  channelLabels,
  daysLabel,
  onConflict,
}: {
  view: ReportObjectionSettings;
  channelLabel: string;
  channelLabels: Readonly<Record<string, string>>;
  daysLabel: string;
  onConflict: () => Promise<unknown>;
}) {
  const t = useReportsAdminT();
  const reasonHelp = useReasonHelp();
  const lawBasis = useLawBasis();
  const api = useReportsAdminApi();
  const queryClient = useQueryClient();
  const status = useActionStatus();
  const name = useId();
  const [channel, setChannel] = useState<Channel>(view.channel);
  const [days, setDays] = useState(view.removalDays === null ? '' : String(view.removalDays));
  const [reason, setReason] = useState('');
  const [errors, setErrors] = useState<Errors>({});
  const [busy, setBusy] = useState(false);
  // 다른 관리자가 먼저 변경했으면(409) 새로 읽은 값으로 다시 시작한다
  const [seen, setSeen] = useState(view.version);
  if (seen !== view.version) {
    setSeen(view.version);
    setChannel(view.channel);
    setDays(view.removalDays === null ? '' : String(view.removalDays));
    setErrors({});
  }
  const channelRef = useRef<HTMLInputElement>(null);
  const daysRef = useRef<HTMLInputElement>(null);
  const reasonRef = useRef<HTMLInputElement>(null);
  const savedDays = view.removalDays === null ? '' : String(view.removalDays);
  useUnsavedInput(channel !== view.channel || days !== savedDays || reason !== '');

  const showErrors = (found: Errors) => {
    setErrors(found);
    const first =
      found.channel !== undefined
        ? channelRef
        : found.removalDays !== undefined
          ? daysRef
          : reasonRef;
    if (first.current !== null) focusByCode(first.current);
  };
  const changed = (field: keyof Errors) => {
    setErrors((current) => ({ ...current, [field]: undefined }));
    status.markDirty();
  };

  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: Errors = {};
    const count = Number(days);
    const form = channel === 'FORM';
    if (form && !(/^[0-9]+$/.test(days.trim()) && count >= 1 && count <= view.maxDays)) {
      found.removalDays = t('kasl.reports.objection.settings.days.error', { max: view.maxDays });
    }
    if (reason.trim() === '') found.reason = t('kasl.settings.reasonRequired');
    if (Object.keys(found).length > 0) {
      showErrors(found);
      return;
    }
    setErrors({});
    setBusy(true);
    status.start();
    api
      .updateObjectionSettings({
        channel,
        ...(form ? { removalDays: count } : {}),
        reason: reason.trim(),
        version: view.version,
      })
      .then(
        (saved) => {
          onSaved(saved);
        },
        async (error: unknown) => {
          const fields = fieldErrorsFromApi<Required<Errors>>(error);
          if (fields !== undefined && Object.keys(fields).length > 0) {
            showErrors(fields);
            status.failAtField();
            return;
          }
          const reloaded = isConflict(error);
          if (reloaded) {
            await onConflict().catch(() => undefined);
            await reloadedResultsShown();
          }
          status.fail(error, { reloaded });
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };
  const onSaved = (saved: ReportObjectionSettings) => {
    queryClient.setQueryData(apiKey(REPORT_OBJECTION_SETTINGS_URL), saved);
    void queryClient.invalidateQueries({ queryKey: apiKey(SETTINGS_URL) });
    setReason('');
    status.succeed((time) => t('kasl.reports.objection.settings.saved', { time }));
  };

  return (
    <AdminForm onSubmit={save} className="gap-4">
      <RadioGroupField
        label={channelLabel}
        required
        name={name}
        value={channel}
        error={errors.channel}
        inputRef={channelRef}
        onChange={(value) => {
          setChannel(value as Channel);
          changed('channel');
        }}
        options={[
          {
            value: 'CONTACT',
            label: channelLabels['CONTACT'] ?? 'CONTACT',
            help: t('kasl.reports.objection.settings.contact.help'),
          },
          {
            value: 'FORM',
            label: channelLabels['FORM'] ?? 'FORM',
            help: t(
              view.pagePath === null
                ? 'kasl.reports.objection.settings.noPage'
                : 'kasl.reports.objection.settings.form.help',
            ),
            disabled: view.pagePath === null,
          },
        ]}
      />
      {channel === 'FORM' && (
        <NumberField
          label={daysLabel}
          unit={t('kasl.unit.days')}
          help={t('kasl.reports.objection.settings.days.help', {
            months: view.recordMonths,
            max: view.maxDays,
          })}
          basis={lawBasis(
            'networkAct',
            t('kasl.reports.objection.settings.days.basis.article'),
            t('kasl.reports.objection.settings.days.basis.summary'),
          )}
          maxDigits={3}
          required
          value={days}
          error={errors.removalDays}
          inputRef={daysRef}
          onChange={(value) => {
            setDays(value);
            changed('removalDays');
          }}
        />
      )}
      <TextField
        label={t('kasl.reason.label')}
        help={reasonHelp(t('kasl.reason.example.setting'))}
        required
        autoComplete="off"
        maxLength={500}
        value={reason}
        error={errors.reason}
        inputRef={reasonRef}
        onChange={(value) => {
          setReason(value);
          changed('reason');
        }}
      />
      <div className="flex flex-col items-start gap-2">
        <Button
          type="submit"
          variant="primary"
          aria-disabled={busy ? true : undefined}
          aria-label={t('kasl.settings.saveOf', {
            label: t('kasl.reports.objection.settings.title'),
          })}
        >
          {t('kasl.content.save.action')}
        </Button>
        <ActionStatus state={status.state} />
      </div>
    </AdminForm>
  );
}
