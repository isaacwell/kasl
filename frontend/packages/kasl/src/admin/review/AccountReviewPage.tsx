import { useKaslAdminT } from '../messages/index.ts';
import { type UseQueryResult, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  type ReactNode,
  type SyntheticEvent,
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { useFieldErrors } from '../privacy/field-errors.ts';
import { ProblemCode, isApiError, isReauthRequired } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import type {
  AccountDecision,
  AccountReviewCurrent,
  AccountReviewRecord,
  AccountReviewSchedule,
  AdminRole,
  ReviewAccount,
} from '../../api/types.ts';
import { focusByCode, useFocusAfterRender, useRemountFocus } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { sameValues } from '../../headless/unsaved.tsx';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { formatDate, formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ActionStatus, type ActionStatusControl, useActionStatus } from '../ActionStatus.tsx';
import { CloseGuardConfirm, useCloseGuard } from '../AdminDialog.tsx';
import {
  AdminForm,
  RadioGroupField,
  SelectField,
  TextAreaField,
  TextField,
} from '../AdminForm.tsx';
import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { useMe } from '../auth/AuthProvider.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button, TextLink } from '../Button.tsx';
import { ConflictNotice, useReloadLatest } from '../content/edit.tsx';
import { LeaveGuardScope, useUnsavedInput } from '../LeaveGuardScope.tsx';
import { DataTable } from '../DataTable.tsx';
import { useHeldForms } from '../held-forms.ts';
import { useManageAction } from '../manage/actions.ts';
import {
  ACCOUNTS_URL,
  REAUTH_QUERY,
  ROLES_URL,
  ROLE_MENUS_URL,
  useManageApi,
} from '../manage/manage-api.ts';
import { PermissionGrid } from '../manage/PermissionGrid.tsx';
import { Notice } from '../Notice.tsx';
import { BackLink, ErrorState, PageHeader, type ParentPage, WhenSettled } from '../parts.tsx';
import { adminPersonLabel } from '../person-label.ts';
import { useLawBasis } from '../legal-basis.ts';
import { MonthDayListInput, parseMonthDays } from '../site/setting-inputs.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import {
  ACCOUNT_REVIEWS_URL,
  ACCOUNT_REVIEW_CURRENT_URL,
  ACCOUNT_REVIEW_SCHEDULE_URL,
  REVIEWS_PATH,
  REVIEW_ALERTS_URL,
  useReviewApi,
} from './review-api.ts';
import { useReasonHelp } from '../reason-help.ts';

interface Choice {
  decision: AccountDecision | '';
  roleId: string;
  reason: string;
}

interface ChoiceError {
  decision?: string;
  roleId?: string;
  reason?: string;
}

const EMPTY_CHOICE: Choice = { decision: '', roleId: '', reason: '' };
const MONTH_DAY = /^(\d{2})-(\d{2})$/;
/** 점검 날짜로 둘 수 있는 수 (서버 `ReviewSettingKeys.MAX_ACCOUNT_REVIEW_DATES`) */
const MAX_REVIEW_DATES = 12;

/** `03-01` → 그 언어의 "3월 1일". 해를 빼고 적는다 */
function monthDay(value: string, locale: string): string {
  const match = MONTH_DAY.exec(value);
  if (match === null) return value;
  return new Intl.DateTimeFormat(locale, { month: 'long', day: 'numeric', timeZone: 'UTC' }).format(
    new Date(Date.UTC(2001, Number(match[1]) - 1, Number(match[2]))),
  );
}

/**
 * 정기 권한 점검 (`/reviews/accounts`, 최고관리자 전용 + 재인증).
 *
 * 정지되지 않은 모든 계정에 [유지 / 권한 변경 / 정지] 가운데 하나와 사유를 적어야 저장된다(유지에도 사유).
 * 권한 변경과 정지는 저장과 함께 적용되고, 하나라도 거부되면(자기 자신, 마지막 최고관리자) 아무것도 저장되지 않는다.
 * 빠진 결정이나 사유가 있으면 그 계정의 칸 옆에 글로 알리고 첫 오류 칸으로 초점을 옮긴다. 입력한 값은 지우지 않는다.
 */
export function AccountReviewPage() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const api = useReviewApi();
  const manageApi = useManageApi();
  const queryClient = useQueryClient();
  /** 이 화면에서 방금 저장한 점검의 시각. 안내의 "마지막 점검"이 이것을 보인다 */
  const [savedAt, setSavedAt] = useState<string | null>(null);
  // 저장한 뒤 바로 점검 대상을 다시 받으면 새 점검의 빈 폼이 결과 표를 지운다. 이 화면을 떠날 때 낡은 것으로 표시한다
  useEffect(() => {
    if (savedAt === null) return undefined;
    return () => {
      void queryClient.invalidateQueries({ queryKey: apiKey(ACCOUNT_REVIEW_CURRENT_URL) });
    };
  }, [savedAt, queryClient]);
  const current = useQuery({
    queryKey: apiKey(ACCOUNT_REVIEW_CURRENT_URL),
    queryFn: ({ signal }) => api.accountReviewCurrent(signal),
    ...REAUTH_QUERY,
  });
  const roles = useQuery({
    queryKey: apiKey(ROLES_URL),
    queryFn: ({ signal }) => manageApi.roles(signal),
    enabled: current.data !== undefined,
    ...REAUTH_QUERY,
  });
  const schedule = useQuery({
    queryKey: apiKey(ACCOUNT_REVIEW_SCHEDULE_URL),
    queryFn: ({ signal }) => api.accountReviewSchedule(signal),
  });
  // 역할(점검 대상이 온 뒤에 묻는다)·권한 표·점검 날짜가 늦게 오면 결정 라디오 위가 늘어난다: 모두 온 뒤 보인다
  const settled = useFirstLoadsSettled(!current.isPending);

  const back: ParentPage = { to: REVIEWS_PATH, label: t('kasl.review.title') };
  if (current.isPending) return <WhenSettled settled={false} />;
  if (isLoadFailed(current)) {
    return (
      <>
        <PageHeader title={t('kasl.review.accounts.title')} parent={back} />
        <ErrorState
          description={
            isReauthRequired(current.error)
              ? t('kasl.manage.reauthNeeded')
              : describeAuthError(current.error, t)
          }
          onRetry={() => void current.refetch()}
        />
      </>
    );
  }
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.review.accounts.title')}
        description={t('kasl.review.accounts.description')}
        descriptionBasis={lawBasis(
          'safetyStandard',
          t('kasl.review.accounts.description.basis.article'),
          t('kasl.review.accounts.description.basis.summary'),
        )}
        parent={back}
      />
      <DueNotice
        current={
          savedAt === null
            ? current.data
            : { ...current.data, due: false, dueReason: null, lastReviewedAt: savedAt }
        }
      />
      <LeaveGuardScope>
        {schedule.data !== undefined && (
          <ScheduleEditor schedule={schedule.data} query={schedule} />
        )}
        <ReviewEditor
          current={current.data}
          query={current}
          roles={roles.data ?? []}
          onSaved={setSavedAt}
        />
      </LeaveGuardScope>
    </WhenSettled>
  );
}

function DueNotice({ current }: { current: AccountReviewCurrent }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const last =
    current.lastReviewedAt === null
      ? t('kasl.review.accounts.last.none')
      : t('kasl.review.accounts.last', { at: formatDateTime(current.lastReviewedAt, locale) });
  const dueOn = current.dueOn === null ? '' : formatDate(`${current.dueOn}T00:00:00+09:00`, locale);
  return (
    <div className="mb-6">
      <Notice tone={current.due ? 'warning' : 'info'}>
        {current.due
          ? current.dueReason === 'MAX_INTERVAL'
            ? t('kasl.review.accounts.due.maxInterval', { date: dueOn })
            : t('kasl.review.accounts.due.datePassed', { date: dueOn })
          : t('kasl.review.accounts.notDue')}{' '}
        {last}
      </Notice>
    </div>
  );
}

/**
 * 점검 날짜 설정: 지금 날짜를 보이고, [점검 날짜 변경]으로 연 폼에서 월-일 목록과 사유를 받아 저장한다(재인증).
 * 고치는 동안 일정의 바탕을 붙들어 둔다(`useHeldForms`): 다른 관리자가 먼저 고쳐도 쓰던 칸을 지우지 않는다
 */
function ScheduleEditor({
  schedule,
  query,
}: {
  schedule: AccountReviewSchedule;
  query: UseQueryResult<AccountReviewSchedule>;
}) {
  const forms = useHeldForms(schedule, (each) => each.version);
  const reloadLatest = useReloadLatest();
  const form = forms.form('edit');
  // 저장하면 폼이 닫히고 구역을 새로 그린다: 결과의 상태와 초점은 남아 있는 여기서 맡는다
  const status = useActionStatus();
  const areaRef = useRemountFocus<HTMLDivElement>(schedule.version, ADMIN_MAIN_ID);
  return (
    <div ref={areaRef} className="contents">
      {forms.stale && (
        <div className="mb-4">
          <ConflictNotice
            onReload={() => {
              reloadLatest(query, forms.discard);
            }}
          />
        </div>
      )}
      <ScheduleSection
        key={form.key}
        schedule={form.data}
        onEdit={form.edit}
        onConflict={() => forms.conflict(() => query.refetch())}
        status={status}
        result={<ActionStatus state={status.state} className="mt-2" />}
      />
    </div>
  );
}

function ScheduleSection({
  schedule,
  onEdit,
  onConflict,
  status,
  result,
}: {
  schedule: AccountReviewSchedule;
  /** 고치기 폼을 열었거나(참) 저장·취소로 닫았다(거짓) */
  onEdit: (edited: boolean) => void;
  onConflict: () => Promise<unknown>;
  status: ActionStatusControl;
  /** 저장 결과의 상태 줄. 폼의 버튼 아래(닫히면 [점검 날짜 변경] 아래)에 보인다 */
  result: ReactNode;
}) {
  const t = useKaslAdminT();
  const reasonHelp = useReasonHelp();
  const locale = useLocale();
  const api = useReviewApi();
  const queryClient = useQueryClient();
  const [editing, setEditing] = useState(false);
  // 월-일 목록(한 줄에 하나). 칸은 [월][일]을 고르는 줄이다
  const [dates, setDates] = useState(schedule.dates.join('\n'));
  const [reason, setReason] = useState('');
  useUnsavedInput(!sameValues([dates, reason], [schedule.dates.join('\n'), '']));
  const [errors, setErrors] = useFieldErrors<{ dates?: string; reason?: string }>({
    dates,
    reason,
  });
  const [busy, setBusy] = useState(false);
  const datesRef = useRef<HTMLElement | null>(null);
  const reasonRef = useRef<HTMLInputElement>(null);
  const editRef = useRef<HTMLButtonElement>(null);
  const focusAfterRender = useFocusAfterRender();
  const guard = useCloseGuard(busy, () => {
    setEditing(false);
    onEdit(false);
    setDates(schedule.dates.join('\n'));
    setReason('');
    setErrors({});
    status.reset();
    announce(t('kasl.review.schedule.cancelled'));
    // 누른 [취소]가 사라진다. 폼을 연 버튼으로 돌아간다
    focusAfterRender(editRef);
  });

  // 폼을 열면 첫 날짜의 월 칸(날짜가 없으면 [날짜 추가])으로 초점을 옮긴다(사용자가 버튼을 눌러 연 폼이다)
  useLayoutEffect(() => {
    if (editing && datesRef.current !== null) datesRef.current.focus();
  }, [editing]);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    // 칸이 고르는 값만 만들므로(2월은 28일까지) 날짜의 모양은 맞다. 날짜 수와 겹침은 서버가 본다
    const list = parseMonthDays(dates) ?? [];
    if (reason.trim() === '') {
      setErrors({ reason: t('kasl.reason.required') });
      if (reasonRef.current !== null) focusByCode(reasonRef.current);
      return;
    }
    setErrors({});
    setBusy(true);
    status.reset();
    api
      .saveAccountReviewSchedule({ dates: list, reason: reason.trim(), version: schedule.version })
      .then(
        async (saved) => {
          onEdit(false);
          queryClient.setQueryData(apiKey(ACCOUNT_REVIEW_SCHEDULE_URL), saved);
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: apiKey(ACCOUNT_REVIEW_CURRENT_URL) }),
            queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
          ]);
          status.finish(t('kasl.review.schedule.saved'));
        },
        async (error: unknown) => {
          const fields = fieldErrorsFromApi<{ dates: string; reason: string }>(error);
          if (fields?.dates !== undefined || fields?.reason !== undefined) {
            setErrors(fields);
            const target = fields.dates !== undefined ? datesRef.current : reasonRef.current;
            if (target !== null) focusByCode(target);
            status.failAtField();
            return;
          }
          const reloaded = isApiError(error, 'conflict');
          const kept = reloaded && (await onConflict().catch(() => undefined)) === 'kept';
          status.fail(error, { reloaded, kept });
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <section aria-labelledby="kasl-review-schedule" className="border-line mb-8 border-b pb-6">
      <h2 id="kasl-review-schedule" className="mb-2 text-xl font-bold">
        {t('kasl.review.schedule.title')}
      </h2>
      <p>
        {t('kasl.review.schedule.current', {
          dates: schedule.dates.map((value) => monthDay(value, locale)).join(', '),
        })}{' '}
        {schedule.customized
          ? t('kasl.review.schedule.customized', {
              dates: schedule.defaultDates.map((value) => monthDay(value, locale)).join(', '),
            })
          : t('kasl.review.schedule.default')}
      </p>
      {!editing && (
        <p className="mt-2">
          <Button
            ref={editRef}
            aria-expanded={false}
            onClick={() => {
              guard.reset();
              setEditing(true);
              onEdit(true);
              status.reset();
            }}
          >
            {t('kasl.review.schedule.edit')}
          </Button>
        </p>
      )}
      {editing && (
        <AdminForm
          className="mt-4 max-w-xl"
          aria-label={t('kasl.review.schedule.edit')}
          onEdit={guard.edited}
          onSubmit={submit}
        >
          <MonthDayListInput
            label={t('kasl.review.schedule.dates')}
            help={t('kasl.review.schedule.dates.help')}
            value={dates}
            error={errors.dates}
            max={MAX_REVIEW_DATES}
            inputRef={(element) => {
              datesRef.current = element;
            }}
            onChange={(next) => {
              // [날짜 추가]와 삭제 버튼은 입력 이벤트를 내지 않는다
              guard.edited();
              setDates(next);
            }}
          />
          <TextField
            label={t('kasl.reason.label')}
            help={reasonHelp(t('kasl.reason.example.reviewDates'))}
            required
            autoComplete="off"
            maxLength={500}
            value={reason}
            error={errors.reason}
            inputRef={reasonRef}
            onChange={setReason}
          />
          <div className="flex flex-wrap gap-2">
            <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
              {t('kasl.review.schedule.save')}
            </Button>
            <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
              {t('kasl.confirm.cancel')}
            </Button>
          </div>
          <p role="status">{busy ? t('kasl.content.working') : ''}</p>
          <CloseGuardConfirm guard={guard} />
        </AdminForm>
      )}
      {result}
    </section>
  );
}

/**
 * 역할별 메뉴×동작 표.
 * 점검 대상 계정이 가진 역할마다 접어 둔 표 하나다. 역할 편집 화면과 같은 표를 읽기 전용으로 쓴다.
 * 최고관리자는 표 대신 "모든 메뉴의 모든 권한"이라고 적는다.
 */
function RolePermissions({
  targets,
  roles,
}: {
  targets: readonly ReviewAccount[];
  roles: readonly AdminRole[];
}) {
  const t = useKaslAdminT();
  const manageApi = useManageApi();
  const catalog = useQuery({
    queryKey: apiKey(ROLE_MENUS_URL),
    queryFn: ({ signal }) => manageApi.roleMenus({ signal }),
    ...REAUTH_QUERY,
  });
  const held = roles
    .map((role) => ({
      role,
      count: targets.filter((account) => account.roleId === role.id).length,
    }))
    .filter((entry) => entry.count > 0);
  if (catalog.data === undefined || held.length === 0) {
    return (
      <p className="mb-4">
        <TextLink to="/roles">{t('kasl.review.accounts.rolesLink')}</TextLink>
      </p>
    );
  }
  const { menus } = catalog.data;
  return (
    <section aria-labelledby="kasl-account-review-roles" className="mb-6 flex flex-col gap-2">
      <h3 id="kasl-account-review-roles" className="text-lg font-bold">
        {t('kasl.review.accounts.roles.title')}
      </h3>
      <p>
        {t('kasl.review.accounts.roles.help')}{' '}
        <TextLink to="/roles">{t('kasl.review.accounts.rolesLink')}</TextLink>
      </p>
      {held.map(({ role, count }) => (
        <details key={role.id} className="border-line rounded-card border p-4">
          <summary className="cursor-pointer font-medium">
            {t('kasl.review.accounts.roles.summary', { role: role.name, count })}
          </summary>
          <div className="mt-3">
            {role.system ? (
              <p>{t('kasl.roles.system.all')}</p>
            ) : (
              <PermissionGrid
                readOnly
                caption={t('kasl.review.accounts.roles.caption', { role: role.name })}
                menus={menus}
                selection={new Set(role.permissions)}
              />
            )}
          </div>
        </details>
      ))}
    </section>
  );
}

interface ReviewFormProps {
  current: AccountReviewCurrent;
  roles: readonly AdminRole[];
  /** 결정을 적었거나(참) 저장했다(거짓) */
  onEdit: (edited: boolean) => void;
  /** 저장했다. 점검한 시각을 준다 */
  onSaved: (reviewedAt: string) => void;
}

interface ReviewEditorProps extends Omit<ReviewFormProps, 'onEdit'> {
  query: UseQueryResult<AccountReviewCurrent>;
}

/** 점검을 적는 동안 바탕을 붙들어 둔다(`useHeldForms`): 그 사이 다른 관리자가 점검을 마쳐도 적던 결정을 지우지 않는다 */
function ReviewEditor({ current, roles, query, onSaved }: ReviewEditorProps) {
  // 저장한 뒤 다시 불러오면 새 점검을 빈 칸으로 시작한다
  const forms = useHeldForms(current, (each) => each.lastReviewedAt);
  const reloadLatest = useReloadLatest();
  const form = forms.form('edit');
  return (
    <>
      {forms.stale && (
        <div className="mb-4">
          <ConflictNotice
            onReload={() => {
              reloadLatest(query, forms.discard);
            }}
          />
        </div>
      )}
      {/* 계정 목록은 늘 최신이다: 결정은 계정마다 기억하므로 목록이 바뀌어도 남는다 */}
      <ReviewForm
        key={form.key}
        current={current}
        roles={roles}
        onEdit={form.edit}
        onSaved={onSaved}
      />
    </>
  );
}

function ReviewForm({ current, roles, onEdit, onSaved }: ReviewFormProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const me = useMe();
  const api = useReviewApi();
  const queryClient = useQueryClient();
  /** 결정을 받아야 하는 계정: 정지되지 않은 모든 계정 */
  const targets = current.accounts.filter((account) => account.status !== 'DISABLED');
  const suspended = current.accounts.length - targets.length;
  const [choices, setChoices] = useState<ReadonlyMap<number, Choice>>(new Map());
  const [errors, setErrors] = useState<ReadonlyMap<number, ChoiceError>>(new Map());
  const [opinion, setOpinion] = useState('');
  const [saved, setSaved] = useState<AccountReviewRecord | null>(null);
  useUnsavedInput(
    saved === null &&
      (opinion.trim() !== '' ||
        [...choices.values()].some((choice) => !sameValues(choice, EMPTY_CHOICE))),
  );
  const [failure, setFailure] = useState<string | null>(null);
  const inputs = useRef(new Map<string, HTMLElement>());
  const { busy, run } = useManageAction();

  const choiceOf = (id: number) => choices.get(id) ?? EMPTY_CHOICE;
  const change = (id: number, patch: Partial<Choice>) => {
    setChoices((before) =>
      new Map(before).set(id, { ...(before.get(id) ?? EMPTY_CHOICE), ...patch }),
    );
    // 고친 칸의 오류만 지운다. 결정을 바꾸면 결정에 따라 묻는 역할의 오류도 지운다
    setErrors((before) => {
      const error = before.get(id);
      if (error === undefined) return before;
      const left: ChoiceError = { ...error };
      if (patch.decision !== undefined) {
        delete left.decision;
        delete left.roleId;
      }
      if (patch.roleId !== undefined) delete left.roleId;
      if (patch.reason !== undefined) delete left.reason;
      const next = new Map(before);
      if (Object.keys(left).length === 0) next.delete(id);
      else next.set(id, left);
      return next;
    });
  };
  const bind = (name: string) => (element: HTMLElement | null) => {
    if (element === null) inputs.current.delete(name);
    else inputs.current.set(name, element);
  };
  const focusFirst = (found: ReadonlyMap<number, ChoiceError>) => {
    for (const account of targets) {
      const error = found.get(account.id);
      if (error === undefined) continue;
      const part =
        error.decision !== undefined ? 'decision' : error.roleId !== undefined ? 'role' : 'reason';
      const target = inputs.current.get(`${account.id}:${part}`);
      if (target !== undefined) focusByCode(target);
      return;
    }
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found = new Map<number, ChoiceError>();
    for (const account of targets) {
      const choice = choiceOf(account.id);
      const error: ChoiceError = {};
      if (choice.decision === '') error.decision = t('kasl.review.accounts.decision.required');
      if (choice.decision === 'CHANGE_ROLE' && choice.roleId === '') {
        error.roleId = t('kasl.review.accounts.role.required');
      }
      if (choice.reason.trim() === '') error.reason = t('kasl.reason.required');
      if (Object.keys(error).length > 0) found.set(account.id, error);
    }
    setErrors(found);
    setFailure(null);
    if (found.size > 0) {
      // 코어의 폼 상태(`useForm`)와 같이 오류 수를 바로 읽히게 알린다
      announce(t('kasl.form.errorSummary', { count: found.size }), 'assertive');
      focusFirst(found);
      return;
    }
    run(async () => {
      try {
        const record = await api.saveAccountReview({
          ...(opinion.trim() === '' ? {} : { opinion: opinion.trim() }),
          decisions: targets.map((account) => {
            const choice = choiceOf(account.id);
            return {
              accountId: account.id,
              decision: choice.decision as AccountDecision,
              ...(choice.decision === 'CHANGE_ROLE' ? { roleId: Number(choice.roleId) } : {}),
              reason: choice.reason.trim(),
            };
          }),
        });
        setSaved(record);
        onSaved(record.reviewedAt);
        onEdit(false);
        await Promise.all([
          queryClient.invalidateQueries({ queryKey: [ACCOUNT_REVIEWS_URL] }),
          // 역할을 바꿨거나 정지했다: 계정 목록과 상세(`…/accounts/3`)를 함께 낡은 것으로 표시한다
          queryClient.invalidateQueries({
            predicate: ({ queryKey: [path] }) =>
              typeof path === 'string' && path.startsWith(ACCOUNTS_URL),
          }),
          queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
        ]);
        const main = document.getElementById(ADMIN_MAIN_ID);
        if (main !== null) focusByCode(main);
        return t('kasl.review.accounts.saved', {
          kept: record.keptCount,
          changed: record.changedCount,
          suspended: record.suspendedCount,
        });
      } catch (error) {
        // `decisions[n].reason`처럼 계정마다 온 오류는 그 계정의 칸 옆에 보인다
        if (isApiError(error, 'validation')) {
          const byAccount = new Map<number, ChoiceError>();
          let general: string | null = null;
          for (const fieldError of error.fieldErrors) {
            const match = /^decisions\[(\d+)\]\.(\w+)$/.exec(fieldError.field);
            const account = match === null ? undefined : targets[Number(match[1])];
            if (match === null || account === undefined) {
              // 목록에 없는 계정(`decisions`): 서버가 말한 이유에 화면이 할 일을 붙인다
              general ??=
                fieldError.field === 'decisions'
                  ? `${fieldError.message} ${t('kasl.manage.conflict.refresh')}`
                  : fieldError.message;
              continue;
            }
            const part =
              match[2] === 'roleId' ? 'roleId' : match[2] === 'decision' ? 'decision' : 'reason';
            byAccount.set(account.id, { ...byAccount.get(account.id), [part]: fieldError.message });
          }
          setErrors(byAccount);
          setFailure(general);
          if (byAccount.size > 0) {
            focusFirst(byAccount);
            return null;
          }
          if (general !== null) return null;
        }
        const rejected = isApiError(error) ? error : null;
        if (
          rejected !== null &&
          (rejected.kind === 'forbidden' || rejected.kind === 'conflict') &&
          // 재인증 취소는 공통 안내로 알린다
          rejected.code !== ProblemCode.reauthRequired &&
          rejected.detail !== undefined
        ) {
          // 자기 자신 정지·역할 변경(403), 마지막 최고관리자(409): 아무것도 저장되지 않았다
          setFailure(t('kasl.review.accounts.rejected', { detail: rejected.detail }));
          return null;
        }
        throw error;
      }
    });
  };

  const never = t('kasl.accounts.never');
  const roleOptions = (account: ReviewAccount) => [
    { value: '', label: t('kasl.review.accounts.role.choose') },
    ...roles
      .filter((role) => role.id !== account.roleId)
      .map((role) => ({ value: String(role.id), label: role.name })),
  ];

  if (saved !== null) {
    return (
      <section aria-labelledby="kasl-account-review-done">
        <h2 id="kasl-account-review-done" className="mb-3 text-xl font-bold">
          {t('kasl.review.accounts.done.title')}
        </h2>
        <DataTable
          caption={t('kasl.review.accounts.done.caption', {
            at: formatDateTime(saved.reviewedAt, locale),
          })}
          columns={[
            {
              id: 'name',
              header: t('kasl.review.column.account'),
              rowHeader: true,
              cell: (item) => adminPersonLabel(item.displayName, item.username),
            },
            { id: 'role', header: t('kasl.account.role'), cell: (item) => item.roleName },
            {
              id: 'decision',
              header: t('kasl.review.column.decision'),
              cell: (item) =>
                item.decision === 'CHANGE_ROLE'
                  ? t('kasl.review.accounts.decision.changedTo', { role: item.newRoleName ?? '' })
                  : t(DECISION_LABEL[item.decision]),
            },
            { id: 'reason', header: t('kasl.reason.label'), cell: (item) => item.reason },
          ]}
          rows={saved.items}
          getRowId={(item) => String(item.accountId)}
          getRowName={(item) => item.displayName}
        />
        <p className="mt-4">
          <BackLink to={REVIEWS_PATH} label={t('kasl.review.title')} />
        </p>
      </section>
    );
  }

  return (
    <section aria-labelledby="kasl-account-review-form">
      <h2 id="kasl-account-review-form" className="mb-2 text-xl font-bold">
        {t('kasl.review.accounts.form.title')}
      </h2>
      <p className="mb-4">
        {t('kasl.review.accounts.form.help', { count: targets.length })}{' '}
        {suspended > 0 && t('kasl.review.accounts.form.suspended', { count: suspended })}
      </p>
      <RolePermissions targets={targets} roles={roles} />
      <AdminForm
        onEdit={() => {
          onEdit(true);
        }}
        onSubmit={submit}
      >
        <ul className="flex flex-col gap-4">
          {targets.map((account) => {
            const choice = choiceOf(account.id);
            const error = errors.get(account.id) ?? {};
            const self = account.id === me.id;
            return (
              <li key={account.id} className="border-line-strong rounded-card border p-4">
                <div
                  role="group"
                  aria-label={t('kasl.review.accounts.group', { name: account.displayName })}
                  className="flex flex-col gap-3"
                >
                  <div className="flex flex-wrap items-center gap-2">
                    <strong className="text-lg">{account.displayName}</strong>
                    <span className="text-text-muted">{account.username}</span>
                    <StatusBadge tone={account.superAdmin ? 'warning' : 'neutral'}>
                      {account.roleName}
                    </StatusBadge>
                    {account.status === 'PENDING' && (
                      <StatusBadge tone="info">{t('kasl.review.accounts.pending')}</StatusBadge>
                    )}
                  </div>
                  <p className="text-text-muted">
                    {t('kasl.review.accounts.facts', {
                      lastLogin:
                        account.lastLoginAt === null
                          ? never
                          : formatDateTime(account.lastLoginAt, locale),
                      created: formatDate(account.createdAt, locale),
                      expires:
                        account.expiresOn === null
                          ? t('kasl.accounts.noExpiry')
                          : formatDate(`${account.expiresOn}T00:00:00+09:00`, locale),
                      passkeys: account.passkeyCount,
                    })}
                  </p>
                  <RadioGroupField
                    label={t('kasl.review.column.decision')}
                    name={`decision-${account.id}`}
                    required
                    value={choice.decision}
                    error={error.decision}
                    inputRef={bind(`${account.id}:decision`)}
                    help={self ? t('kasl.review.accounts.self') : undefined}
                    onChange={(decision) => {
                      change(account.id, { decision: decision as AccountDecision });
                    }}
                    options={[
                      { value: 'KEEP', label: t(DECISION_LABEL.KEEP) },
                      {
                        value: 'CHANGE_ROLE',
                        label: t(DECISION_LABEL.CHANGE_ROLE),
                        disabled: self,
                      },
                      { value: 'SUSPEND', label: t(DECISION_LABEL.SUSPEND), disabled: self },
                    ]}
                  />
                  {choice.decision === 'CHANGE_ROLE' && (
                    <SelectField
                      label={t('kasl.review.accounts.role')}
                      required
                      value={choice.roleId}
                      error={error.roleId}
                      inputRef={bind(`${account.id}:role`)}
                      onChange={(roleId) => {
                        change(account.id, { roleId });
                      }}
                      options={roleOptions(account)}
                    />
                  )}
                  <TextField
                    label={t('kasl.reason.label')}
                    help={t('kasl.review.accounts.reason.help')}
                    required
                    autoComplete="off"
                    maxLength={500}
                    value={choice.reason}
                    error={error.reason}
                    inputRef={bind(`${account.id}:reason`)}
                    onChange={(reason) => {
                      change(account.id, { reason });
                    }}
                  />
                </div>
              </li>
            );
          })}
        </ul>
        <TextAreaField
          label={t('kasl.review.accounts.opinion')}
          help={t('kasl.review.accounts.opinion.help')}
          maxLength={2000}
          value={opinion}
          onChange={setOpinion}
        />
        {failure !== null && (
          <div role="alert">
            <Notice tone="danger">{failure}</Notice>
          </div>
        )}
        <div>
          <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
            {t('kasl.review.accounts.save')}
          </Button>
        </div>
        <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      </AdminForm>
    </section>
  );
}

const DECISION_LABEL = {
  KEEP: 'kasl.review.accounts.decision.keep',
  CHANGE_ROLE: 'kasl.review.accounts.decision.changeRole',
  SUSPEND: 'kasl.review.accounts.decision.suspend',
} as const satisfies Record<AccountDecision, string>;
