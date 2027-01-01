import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { useFieldErrors } from '../privacy/field-errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey } from '../../api/query.ts';
import type {
  AuditCheckEntry,
  AuditCheckFollowUp,
  AuditCheckHistory,
  AuditCheckVerdict,
} from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { sameValues } from '../../headless/unsaved.tsx';
import { formatLocalDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import {
  AdminForm,
  CheckboxField,
  RadioGroupField,
  TextAreaField,
  TextField,
} from '../AdminForm.tsx';
import { CheckboxGroupError } from '../../ui/form.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { Button } from '../Button.tsx';
import { useUnsavedInput } from '../LeaveGuardScope.tsx';
import { ErrorState, LoadingState } from '../parts.tsx';
import {
  AUDIT_CHECK_FOLLOW_UPS,
  AUDIT_CHECK_VERDICTS,
  AUDIT_LOGS_URL,
  auditChecksUrl,
  useAuditApi,
} from './audit-api.ts';

/** 판단의 이름 */
export const VERDICT_LABEL = {
  LEGITIMATE: 'kasl.auditCheck.verdict.LEGITIMATE',
  MISTAKE: 'kasl.auditCheck.verdict.MISTAKE',
  IMPROPER: 'kasl.auditCheck.verdict.IMPROPER',
  INVESTIGATING: 'kasl.auditCheck.verdict.INVESTIGATING',
} as const satisfies Record<AuditCheckVerdict, string>;

const FOLLOW_UP_LABEL = {
  NONE: 'kasl.auditCheck.followUp.NONE',
  TRAINING: 'kasl.auditCheck.followUp.TRAINING',
  REVOKE_PERMISSION: 'kasl.auditCheck.followUp.REVOKE_PERMISSION',
  SUSPEND_ACCOUNT: 'kasl.auditCheck.followUp.SUSPEND_ACCOUNT',
  REPORT: 'kasl.auditCheck.followUp.REPORT',
  OTHER: 'kasl.auditCheck.followUp.OTHER',
} as const satisfies Record<AuditCheckFollowUp, string>;

/** 소명을 요청할 수 없는 까닭(서버의 `explanationUnavailable`) */
const UNAVAILABLE_LABEL = {
  'not-admin': 'kasl.auditCheck.request.unavailable.notAdmin',
  self: 'kasl.auditCheck.request.unavailable.self',
  'self-alone': 'kasl.auditCheck.request.unavailable.selfAlone',
  'account-missing': 'kasl.auditCheck.request.unavailable.accountMissing',
  'account-inactive': 'kasl.auditCheck.request.unavailable.accountInactive',
} as const;

const isUnavailableReason = (value: string): value is keyof typeof UNAVAILABLE_LABEL =>
  Object.hasOwn(UNAVAILABLE_LABEL, value);

/** 확인 결과의 내용과 소명의 글자 수 상한(서버와 같다) */
const NOTE_MAX = 4000;
const OTHER_MAX = 500;

/**
 * 감사 기록 하나의 확인 결과. 감사 로그의 [자세히] 안에 들어간다.
 *
 * - 이력(확인 결과, 소명 요청, 소명)을 적은 순서대로 보인다. 원래 기록은 바뀌지 않고, 결과는 고치거나 지우지 않고 덧붙인다.
 * - [확인 결과 기록]: 판단, 확인한 내용(필수), 후속 조치. 확인 중이면 후속 조치를 비워 둘 수 있다.
 * - [소명 요청]: 판단이 "확인 중"일 때 그 일을 한 관리자에게 사유 확인을 요청한다. 그 관리자의 대시보드 "할 일"에 뜬다.
 * - 저장하지 않은 입력이 있는지를 `useUnsavedInput`으로 알린다. 폼이 둘이라 대화상자가 모아서 닫기 전에 묻는다.
 * - 이력을 연 것도 감사 로그에 남으므로 창으로 돌아왔다고 다시 부르지 않는다.
 */
export function AuditCheckSection({ auditLogId }: { auditLogId: number }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useAuditApi();
  const history = useQuery({
    queryKey: apiKey(auditChecksUrl(auditLogId)),
    queryFn: ({ signal }) => api.checks(auditLogId, signal),
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  });

  if (history.isPending) return <LoadingState />;
  if (history.isError) return <ErrorState onRetry={() => void history.refetch()} />;
  const data: AuditCheckHistory = history.data;
  const latest = data.entries.filter((entry) => entry.kind === 'RESULT').at(-1);
  const at = (value: string) => formatLocalDateTime(value, locale);

  return (
    <section aria-labelledby="kasl-audit-checks" className="border-line mt-6 border-t pt-4">
      <h3 id="kasl-audit-checks" className="mb-2 text-lg font-bold">
        {t('kasl.auditCheck.title')}
      </h3>
      <p className="text-text-muted mb-3 text-sm">{t('kasl.auditCheck.help')}</p>
      {data.entries.length === 0 ? (
        <p className="mb-4">{t('kasl.auditCheck.none')}</p>
      ) : (
        <ol className="mb-4 flex flex-col gap-3" aria-label={t('kasl.auditCheck.history')}>
          {data.entries.map((entry) => (
            <li key={entry.id} className="border-line rounded-card border p-3">
              <EntryView entry={entry} at={at} />
            </li>
          ))}
        </ol>
      )}
      <ResultForm auditLogId={auditLogId} />
      {latest?.verdict === 'INVESTIGATING' && (
        <ExplanationRequestForm
          auditLogId={auditLogId}
          targetName={data.explanationTarget?.displayName ?? null}
          unavailable={data.explanationUnavailable}
        />
      )}
    </section>
  );
}

function EntryView({ entry, at }: { entry: AuditCheckEntry; at: (value: string) => string }) {
  const t = useKaslAdminT();
  const by = t('kasl.auditCheck.entry.by', {
    name: entry.recordedByName,
    role: entry.recordedByRole,
  });
  if (entry.kind === 'RESULT') {
    const followUps = entry.followUps.map((followUp) => t(FOLLOW_UP_LABEL[followUp]));
    if (entry.followUpOther !== null) followUps.push(entry.followUpOther);
    return (
      <dl className="flex flex-col gap-1">
        <div>
          <dt className="font-bold">
            {t('kasl.auditCheck.entry.result', { at: at(entry.recordedAt) })}
          </dt>
          <dd className="text-text-muted text-sm">{by}</dd>
        </div>
        <div className="flex flex-col sm:flex-row sm:gap-2">
          <dt className="text-text-muted sm:min-w-28">{t('kasl.auditCheck.verdict')}</dt>
          <dd>{entry.verdict === null ? '' : t(VERDICT_LABEL[entry.verdict])}</dd>
        </div>
        <div className="flex flex-col sm:flex-row sm:gap-2">
          <dt className="text-text-muted sm:min-w-28">{t('kasl.auditCheck.note')}</dt>
          <dd className="break-words whitespace-pre-wrap">{entry.note}</dd>
        </div>
        <div className="flex flex-col sm:flex-row sm:gap-2">
          <dt className="text-text-muted sm:min-w-28">{t('kasl.auditCheck.followUps')}</dt>
          <dd>
            {followUps.length === 0 ? t('kasl.auditCheck.followUps.later') : followUps.join(', ')}
          </dd>
        </div>
      </dl>
    );
  }
  if (entry.kind === 'REQUEST') {
    return (
      <dl className="flex flex-col gap-1">
        <div>
          <dt className="font-bold">
            {t('kasl.auditCheck.entry.request', {
              at: at(entry.recordedAt),
              name: entry.subjectAdminName ?? '',
            })}
          </dt>
          <dd className="text-text-muted text-sm">{by}</dd>
        </div>
        <div className="flex flex-col sm:flex-row sm:gap-2">
          <dt className="text-text-muted sm:min-w-28">{t('kasl.auditCheck.request.note')}</dt>
          <dd className="break-words whitespace-pre-wrap">{entry.note}</dd>
        </div>
        <div className="flex flex-col sm:flex-row sm:gap-2">
          <dt className="text-text-muted sm:min-w-28">{t('kasl.auditCheck.request.state')}</dt>
          <dd>
            {entry.answeredAt === null
              ? t('kasl.auditCheck.request.waiting')
              : t('kasl.auditCheck.request.answered', { at: at(entry.answeredAt) })}
          </dd>
        </div>
      </dl>
    );
  }
  return (
    <dl className="flex flex-col gap-1">
      <div>
        <dt className="font-bold">
          {t('kasl.auditCheck.entry.explanation', { at: at(entry.recordedAt) })}
        </dt>
        <dd className="text-text-muted text-sm">{by}</dd>
      </div>
      <div className="flex flex-col sm:flex-row sm:gap-2">
        <dt className="text-text-muted sm:min-w-28">{t('kasl.auditCheck.explanation')}</dt>
        <dd className="break-words whitespace-pre-wrap">{entry.note}</dd>
      </div>
    </dl>
  );
}

interface ResultErrors {
  verdict?: string;
  note?: string;
  followUps?: string;
  followUpOther?: string;
}

/** [확인 결과 기록]. 저장하면 이력에 덧붙고 목록의 "확인 결과" 칸이 바뀐다 */
function ResultForm({ auditLogId }: { auditLogId: number }) {
  const followUpErrorId = useId();
  const t = useKaslAdminT();
  const api = useAuditApi();
  const queryClient = useQueryClient();
  const [verdict, setVerdict] = useState('');
  const [note, setNote] = useState('');
  const [followUps, setFollowUps] = useState<ReadonlySet<AuditCheckFollowUp>>(new Set());
  const [other, setOther] = useState('');
  useUnsavedInput(!sameValues([verdict, note, [...followUps], other], ['', '', [], '']));
  const [errors, setErrors] = useFieldErrors<ResultErrors>({
    verdict,
    note,
    // 조치의 오류는 판단에 따라, "그 밖의 조치"의 오류는 선택한 조치에 따라 달라진다
    followUps: `${verdict} ${[...followUps].sort().join()}`,
    followUpOther: `${String(followUps.has('OTHER'))} ${other}`,
  });
  const [saving, setSaving] = useState(false);
  const status = useActionStatus();
  const verdictRef = useRef<HTMLInputElement>(null);
  const noteRef = useRef<HTMLTextAreaElement>(null);
  const followUpRef = useRef<HTMLInputElement>(null);
  const otherRef = useRef<HTMLInputElement>(null);

  const focusFirst = (found: ResultErrors) => {
    const target =
      found.verdict !== undefined
        ? verdictRef.current
        : found.note !== undefined
          ? noteRef.current
          : found.followUps !== undefined
            ? followUpRef.current
            : otherRef.current;
    if (target !== null) focusByCode(target);
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (saving) return;
    const found: ResultErrors = {};
    if (verdict === '') found.verdict = t('kasl.auditCheck.verdict.required');
    if (note.trim() === '') found.note = t('kasl.auditCheck.note.required');
    if (followUps.size === 0 && verdict !== '' && verdict !== 'INVESTIGATING') {
      found.followUps = t('kasl.auditCheck.followUps.required');
    }
    if (followUps.has('NONE') && followUps.size > 1) {
      found.followUps = t('kasl.auditCheck.followUps.noneAlone');
    }
    if (followUps.has('OTHER') && other.trim() === '') {
      found.followUpOther = t('kasl.auditCheck.followUpOther.required');
    }
    if (Object.keys(found).length > 0) {
      setErrors(found);
      focusFirst(found);
      return;
    }
    setErrors({});
    setSaving(true);
    status.start();
    api
      .recordCheck(auditLogId, {
        verdict: verdict as AuditCheckVerdict,
        note: note.trim(),
        followUps: AUDIT_CHECK_FOLLOW_UPS.filter((followUp) => followUps.has(followUp)),
        ...(followUps.has('OTHER') ? { followUpOther: other.trim() } : {}),
      })
      .then(
        async () => {
          setVerdict('');
          setNote('');
          setFollowUps(new Set());
          setOther('');
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: apiKey(auditChecksUrl(auditLogId)) }),
            queryClient.invalidateQueries({ queryKey: [AUDIT_LOGS_URL] }),
          ]);
          // 같은 화면에 머물므로 버튼 아래 상태 줄만 알린다
          status.succeed((time) => t('kasl.auditCheck.saved', { time }));
        },
        (error: unknown) => {
          const fields = fieldErrorsFromApi<Required<ResultErrors>>(error);
          if (fields !== undefined && Object.keys(fields).length > 0) {
            setErrors(fields);
            focusFirst(fields);
            status.failAtField();
            return;
          }
          status.fail(error);
        },
      )
      .finally(() => {
        setSaving(false);
      });
  };

  return (
    <AdminForm aria-labelledby="kasl-audit-check-record" className="mb-4" onSubmit={submit}>
      <h4 id="kasl-audit-check-record" className="font-bold">
        {t('kasl.auditCheck.record.title')}
      </h4>
      <p className="text-text-muted text-sm">{t('kasl.auditCheck.record.help')}</p>
      <RadioGroupField
        name="kasl-audit-check-verdict"
        label={t('kasl.auditCheck.verdict')}
        required
        value={verdict}
        error={errors.verdict}
        inputRef={verdictRef}
        options={AUDIT_CHECK_VERDICTS.map((value) => ({
          value,
          label: t(VERDICT_LABEL[value]),
        }))}
        onChange={setVerdict}
      />
      <TextAreaField
        label={t('kasl.auditCheck.note')}
        help={t('kasl.auditCheck.note.help')}
        required
        rows={3}
        maxLength={NOTE_MAX}
        value={note}
        error={errors.note}
        inputRef={noteRef}
        onChange={setNote}
      />
      <fieldset className="flex flex-col gap-2">
        <legend className="mb-1 font-bold">{t('kasl.auditCheck.followUps')}</legend>
        <p className="text-text-muted text-sm">{t('kasl.auditCheck.followUps.help')}</p>
        {AUDIT_CHECK_FOLLOW_UPS.map((followUp, index) => (
          <CheckboxField
            key={followUp}
            label={t(FOLLOW_UP_LABEL[followUp])}
            value={followUps.has(followUp)}
            {...(index === 0 ? { inputRef: followUpRef } : {})}
            error={errors.followUps}
            errorAt={followUpErrorId}
            announceError={index === 0}
            onChange={(checked) => {
              setFollowUps((current) => {
                const next = new Set(current);
                if (checked) next.add(followUp);
                else next.delete(followUp);
                return next;
              });
            }}
          />
        ))}
        <CheckboxGroupError id={followUpErrorId} error={errors.followUps} />
      </fieldset>
      {followUps.has('OTHER') && (
        <TextField
          label={t('kasl.auditCheck.followUpOther')}
          help={t('kasl.auditCheck.followUpOther.help')}
          required
          autoComplete="off"
          maxLength={OTHER_MAX}
          value={other}
          error={errors.followUpOther}
          inputRef={otherRef}
          onChange={setOther}
        />
      )}
      <div>
        <Button type="submit" variant="primary" aria-disabled={saving ? true : undefined}>
          {t('kasl.auditCheck.record.action')}
        </Button>
      </div>
      <ActionStatus state={status.state} />
    </AdminForm>
  );
}

interface ExplanationRequestFormProps {
  auditLogId: number;
  /** 소명을 요청할 관리자. 요청할 수 없으면 null */
  targetName: string | null;
  /** 요청할 수 없는 까닭의 코드 */
  unavailable: string | null;
}

/** [소명 요청]: 판단이 "확인 중"일 때 그 일을 한 관리자에게 사유 확인을 요청한다 */
function ExplanationRequestForm({
  auditLogId,
  targetName,
  unavailable,
}: ExplanationRequestFormProps) {
  const t = useKaslAdminT();
  const api = useAuditApi();
  const queryClient = useQueryClient();
  const [note, setNote] = useState('');
  useUnsavedInput(note.trim() !== '');
  const [error, setError] = useState<string | undefined>(undefined);
  const [saving, setSaving] = useState(false);
  const status = useActionStatus();
  const noteRef = useRef<HTMLTextAreaElement>(null);

  if (targetName === null) {
    const reason =
      unavailable !== null && isUnavailableReason(unavailable) ? unavailable : 'not-admin';
    return (
      <p className="text-text-muted">
        {t('kasl.auditCheck.request.title')}: {t(UNAVAILABLE_LABEL[reason])}
      </p>
    );
  }

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (saving) return;
    if (note.trim() === '') {
      setError(t('kasl.auditCheck.request.note.required'));
      if (noteRef.current !== null) focusByCode(noteRef.current);
      return;
    }
    setError(undefined);
    setSaving(true);
    status.start(t('kasl.content.working'));
    api
      .requestExplanation(auditLogId, note.trim())
      .then(
        async () => {
          setNote('');
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: apiKey(auditChecksUrl(auditLogId)) }),
            queryClient.invalidateQueries({ queryKey: [AUDIT_LOGS_URL] }),
          ]);
          status.succeed((time) => t('kasl.auditCheck.request.saved', { name: targetName, time }));
        },
        (failure: unknown) => {
          const fields = fieldErrorsFromApi<{ note: string }>(failure);
          if (fields?.note !== undefined) {
            setError(fields.note);
            if (noteRef.current !== null) focusByCode(noteRef.current);
            status.failAtField({ as: 'action' });
            return;
          }
          status.fail(failure, { as: 'action' });
        },
      )
      .finally(() => {
        setSaving(false);
      });
  };

  return (
    <AdminForm aria-labelledby="kasl-audit-check-request" onSubmit={submit}>
      <h4 id="kasl-audit-check-request" className="font-bold">
        {t('kasl.auditCheck.request.title')}
      </h4>
      <p className="text-text-muted text-sm">
        {t('kasl.auditCheck.request.help', { name: targetName })}
      </p>
      <TextAreaField
        label={t('kasl.auditCheck.request.note')}
        help={t('kasl.auditCheck.request.note.help')}
        required
        rows={3}
        maxLength={NOTE_MAX}
        value={note}
        error={error}
        inputRef={noteRef}
        onChange={(value) => {
          setNote(value);
          setError(undefined);
        }}
      />
      <div>
        <Button type="submit" aria-disabled={saving ? true : undefined}>
          {t('kasl.auditCheck.request.action')}
        </Button>
      </div>
      <ActionStatus state={status.state} />
    </AdminForm>
  );
}
