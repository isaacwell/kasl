import { useClearFailure, useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { useSearchParams } from 'react-router';
import { hasProblemCode, isApiError, isReauthRequired } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { IpAccessStatusView, IpRuleKind, IpRuleScope, IpRuleView } from '../../api/types.ts';
import {
  focusByCode,
  useFocusAfterRender,
  useRemovedRowFocus,
} from '../../headless/a11y/focus.tsx';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { formatDate, formatDateTime, formatLocalDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminDialog, ReasonDialog, useCloseGuard } from '../AdminDialog.tsx';
import { AdminForm, CheckboxField, SelectField, TextAreaField, TextField } from '../AdminForm.tsx';
import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { OptionalDateField, type OptionalDateMode } from '../OptionalDateField.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../FilterBar.tsx';
import { keepSize, paginationOf, usePagingParams } from '../paging.ts';
import { useFilterDraft } from '../filter-draft.ts';
import { useManageAction } from '../manage/actions.ts';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { Notice } from '../Notice.tsx';
import { ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import { StatusBadge, type Tone } from '../StatusBadge.tsx';
import { kstDayStart, lastDayOf } from '../review/review-api.ts';
import {
  ACCESS_RULES_URL,
  ACCESS_STATUS_URL,
  SELF_LOCKOUT,
  accessRulesUrl,
  useAccessApi,
} from './access-api.ts';
import { useReasonHelp } from '../reason-help.ts';

/**
 * 규칙을 적용하는 마지막 날이나 시각("까지"를 붙여 쓴다). 만료일을 날짜로 정한 규칙은 그날이 끝나는 자정에 만료되므로, 만료 시각을
 * 그대로 적으면 다음 날로 보인다: 정한 날짜만 적는다. 서버 명령으로 시각까지 정한 규칙은 시각까지 적는다
 */
function lastDayOrTime(
  expiresAt: string,
  locale: string,
  formatAt: (value: string, locale: string) => string,
): string {
  const day = lastDayOf(expiresAt);
  return day === null ? formatAt(expiresAt, locale) : formatDate(day, locale);
}

/** 좁은 표 칸에서 날짜와 시각 사이에서만 줄을 바꾸게 하는 표기. 날짜 안과 시각 안의 띄어쓰기는 줄을 바꾸지 않는 공백이다 */
function dateTimeForCell(value: string, locale: string): string {
  const full = formatLocalDateTime(value, locale);
  const date = formatDate(value, locale);
  const rest = full.slice(date.length);
  const gap = rest.search(/\s/);
  if (!full.startsWith(date) || gap < 0) return full;
  const joined = (text: string) => text.replace(/\s/g, '\u00a0');
  return `${joined(date)}${rest.slice(0, gap)} ${joined(rest.slice(gap + 1))}`;
}

export const RULE_KIND = {
  ALLOW_ONLY: { tone: 'success', label: 'kasl.access.kind.allowOnly' },
  ALLOW_EXCEPTION: { tone: 'info', label: 'kasl.access.kind.allowException' },
  BLOCK: { tone: 'danger', label: 'kasl.access.kind.block' },
} as const satisfies Record<IpRuleKind, { tone: Tone; label: string }>;

const KINDS = ['ALLOW_ONLY', 'ALLOW_EXCEPTION', 'BLOCK'] as const;
const SCOPE_LABEL = {
  ADMIN: 'kasl.access.scope.admin',
  SITE: 'kasl.access.scope.site',
} as const satisfies Record<IpRuleScope, string>;
const ALL = '';

type Pending = { action: 'remove'; rule: IpRuleView } | { action: 'domestic'; enabled: boolean };

/**
 * IP 접근 제어 (`/access-rules`, 최고관리자 전용 + 재인증).
 *
 * 지금 상태(접속한 IP, "관리자 접속은 국내 IP만", 국내 IP 목록) → 규칙 목록의 순서다. 규칙은 목록 위의 [규칙 추가]로 여는 대화상자에서 추가한다.
 * - 변경은 모두 사유가 필수다.
 * - 지금 접속한 IP가 막히는 변경은 서버가 저장하지 않고 409 `ip-self-lockout`으로 거부한다. 그 글을 그대로 보인다.
 * - "국내만"이 켜져 있어도 국내 IP 목록을 쓸 수 없으면 적용되지 않는다. 조용히 열려 있지 않게 상태에 경고를 보인다.
 */
export function AccessRulesPage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useAccessApi();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const [params, setParams] = useSearchParams();
  const requested = params.get('kind') ?? ALL;
  const kind = (KINDS as readonly string[]).includes(requested) ? requested : ALL;
  const includeExpired = params.get('expired') === '1';
  const paging = usePagingParams();
  const { draft, setDraft, willApply } = useFilterDraft(
    { kind, includeExpired },
    `${kind}|${String(includeExpired)}`,
  );
  const [pending, setPending] = useState<Pending | null>(null);
  const [adding, setAdding] = useState(false);
  /** 규칙을 추가한 결과. 대화상자가 닫힌 뒤 [규칙 추가] 아래에 보인다 */
  const added = useActionStatus();
  // 지운 행의 버튼은 사라진다. 초점이 갈 곳을 잃었으면 목록 제목으로 옮긴다
  const [listRef, focusList] = useRemovedRowFocus<HTMLTableCaptionElement>(ADMIN_MAIN_ID);

  const status = useQuery({
    queryKey: apiKey(ACCESS_STATUS_URL),
    queryFn: ({ signal }) => api.status(signal),
    ...REAUTH_QUERY,
  });
  const rules = useQuery({
    queryKey: apiKey(accessRulesUrl(kind, includeExpired, paging.page, paging.size)),
    queryFn: ({ signal }) => api.rules(kind, includeExpired, paging.page, paging.size, signal),
    enabled: status.data !== undefined,
    placeholderData: (previous) => previous,
    ...REAUTH_QUERY,
  });
  const { busy, run } = useManageAction();

  // 규칙 목록은 상태가 온 뒤에 묻는다. 늦게 오면 표가 뒤늦게 생긴다: 첫 응답이 모두 온 뒤 한 번에 보인다
  const settled = useFirstLoadsSettled(!status.isPending);

  if (status.isPending) return <WhenSettled settled={false} />;
  if (isLoadFailed(status)) {
    return (
      <>
        <PageHeader title={t('kasl.access.title')} />
        <ErrorState
          description={
            isReauthRequired(status.error)
              ? t('kasl.manage.reauthNeeded')
              : describeAuthError(status.error, t)
          }
          onRetry={() => void status.refetch()}
        />
      </>
    );
  }
  const refresh = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: [ACCESS_RULES_URL] }),
      queryClient.invalidateQueries({ queryKey: apiKey(ACCESS_STATUS_URL) }),
    ]);

  const confirm = (reason: string) => {
    const chosen = pending;
    if (chosen === null) return;
    run(async () => {
      try {
        if (chosen.action === 'remove') {
          await api.removeRule(chosen.rule.id, reason);
          await refresh();
          setPending(null);
          focusList();
          return t('kasl.access.remove.done', { range: chosen.rule.range });
        }
        const next = await api.setDomesticOnly(chosen.enabled, reason);
        queryClient.setQueryData(apiKey(ACCESS_STATUS_URL), next);
        setPending(null);
        return t(chosen.enabled ? 'kasl.access.domestic.enabled' : 'kasl.access.domestic.disabled');
      } catch (error) {
        if (hasProblemCode(error, SELF_LOCKOUT)) {
          // 저장되지 않았다. 다시 불러올 것이 없으므로 대화상자를 열어 둔 채 그 안에 서버의 글을 보인다
          showFailure(error.detail ?? t('kasl.access.selfLockout'));
          return null;
        }
        throw error;
      }
    });
  };

  const applyFilter = (event: SyntheticEvent) => {
    event.preventDefault();
    willApply(`${draft.kind}|${String(draft.includeExpired)}`);
    setParams({
      ...(draft.kind === ALL ? {} : { kind: draft.kind }),
      ...(draft.includeExpired ? { expired: '1' } : {}),
      ...keepSize(params),
    });
  };

  const data = rules.data;
  return (
    <WhenSettled settled={settled}>
      <PageHeader title={t('kasl.access.title')} description={t('kasl.access.description')} />
      <StatusSection
        status={status.data}
        onToggle={(enabled) => {
          setPending({ action: 'domestic', enabled });
        }}
      />

      <section aria-labelledby="kasl-access-rules" className="mb-8">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
          <h2 id="kasl-access-rules" className="text-xl font-bold">
            {t('kasl.access.rules.title')}
          </h2>
          <Button
            variant="primary"
            onClick={() => {
              added.reset();
              setAdding(true);
            }}
          >
            {t('kasl.access.add.action')}
          </Button>
        </div>
        <ActionStatus state={added.state} className="mb-3" />
        <AdminForm role="search" className="mb-4" onSubmit={applyFilter}>
          <FilterBar>
            <SelectField
              label={t('kasl.access.field.kind')}
              value={draft.kind}
              onChange={(next) => {
                setDraft((current) => ({ ...current, kind: next }));
              }}
              options={[
                { value: ALL, label: t('kasl.access.filter.all') },
                ...KINDS.map((value) => ({ value, label: t(RULE_KIND[value].label) })),
              ]}
            />
            <FilterBarControls checkbox>
              <CheckboxField
                label={t('kasl.access.filter.includeExpired')}
                value={draft.includeExpired}
                onChange={(next) => {
                  setDraft((current) => ({ ...current, includeExpired: next }));
                }}
              />
            </FilterBarControls>
            <FilterBarControls>
              <FilterApplyButton />
            </FilterBarControls>
          </FilterBar>
        </AdminForm>
        {rules.isError && <ErrorState onRetry={() => void rules.refetch()} />}
        {data !== undefined && (
          <DataTable
            busy={rules.isPlaceholderData}
            captionRef={listRef}
            caption={t('kasl.access.rules.caption')}
            summary={t('kasl.access.rules.summary', { total: data.totalItems })}
            empty={t('kasl.access.rules.empty')}
            columns={[
              {
                id: 'range',
                nowrap: true,
                header: t('kasl.access.field.range'),
                rowHeader: true,
                cell: (rule) => rule.range,
              },
              {
                id: 'kind',
                nowrap: true,
                align: 'center',
                header: t('kasl.access.field.kind'),
                cell: (rule) => (
                  <StatusBadge tone={RULE_KIND[rule.kind].tone}>
                    {t(RULE_KIND[rule.kind].label)}
                  </StatusBadge>
                ),
              },
              {
                id: 'scope',
                nowrap: true,
                header: t('kasl.access.field.scope'),
                cell: (rule) => t(SCOPE_LABEL[rule.scope]),
              },
              {
                id: 'expiresAt',
                // 시각까지 정한 규칙은 글이 길어, 표가 넘치지 않게 날짜와 시각 사이에서 줄을 바꿀 수 있게 한다
                header: t('kasl.access.column.expiresAt'),
                cell: (rule) => (
                  <span className="flex flex-wrap items-center gap-2">
                    {rule.expiresAt === null
                      ? t('kasl.access.noExpiry')
                      : t('kasl.access.until', {
                          at: lastDayOrTime(rule.expiresAt, locale, dateTimeForCell),
                        })}
                    {rule.expired && <StatusBadge>{t('kasl.access.expired')}</StatusBadge>}
                  </span>
                ),
              },
              { id: 'reason', header: t('kasl.reason.label'), cell: (rule) => rule.reason },
              {
                id: 'createdAt',
                nowrap: true,
                header: t('kasl.access.column.createdAt'),
                // 칸에서 KST를 뺀다. 한국 시간은 영어 등의 열 머리에만 밝힌다
                cell: (rule) => formatLocalDateTime(rule.createdAt, locale),
              },
            ]}
            rows={data.items}
            getRowId={(rule) => String(rule.id)}
            getRowName={(rule) => `${t(RULE_KIND[rule.kind].label)} ${rule.range}`}
            rowActions={(rule) => [
              {
                id: 'remove',
                label: t('kasl.access.remove.action'),
                onSelect: () => {
                  setPending({ action: 'remove', rule });
                },
              },
            ]}
            pagination={paginationOf(paging, data)}
          />
        )}
      </section>

      {adding && (
        <AddRuleDialog
          currentIp={status.data.currentIp}
          onAdded={async (rule) => {
            setAdding(false);
            await refresh();
            added.succeed((time) =>
              t('kasl.access.add.done', {
                kind: t(RULE_KIND[rule.kind].label),
                range: rule.range,
                time,
              }),
            );
          }}
          onClose={() => {
            setAdding(false);
          }}
        />
      )}
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>

      <ReasonDialog
        open={pending !== null}
        danger={pending?.action === 'remove'}
        title={
          pending === null
            ? ''
            : pending.action === 'remove'
              ? t('kasl.access.remove.action')
              : t(pending.enabled ? 'kasl.access.domestic.enable' : 'kasl.access.domestic.disable')
        }
        reasonExample={t(
          pending?.action === 'domestic'
            ? pending.enabled
              ? 'kasl.reason.example.domesticOn'
              : 'kasl.reason.example.domesticOff'
            : 'kasl.reason.example.ipRemove',
        )}
        description={
          pending === null
            ? ''
            : pending.action === 'remove'
              ? `${t('kasl.access.remove.body', {
                  kind: t(RULE_KIND[pending.rule.kind].label),
                  range: pending.rule.range,
                })}${
                  // 마지막 전용 허용을 지우면 제한이 풀린다. 지우기 전에 알린다
                  pending.rule.kind === 'ALLOW_ONLY' &&
                  !pending.rule.expired &&
                  status.data.allowOnlyRules === 1
                    ? ` ${t('kasl.access.remove.lastAllowOnly')}`
                    : ''
                }`
              : t(
                  pending.enabled
                    ? 'kasl.access.domestic.enable.body'
                    : 'kasl.access.domestic.disable.body',
                )
        }
        confirmLabel={
          pending === null
            ? ''
            : pending.action === 'remove'
              ? t('kasl.access.remove.action')
              : t(pending.enabled ? 'kasl.access.domestic.enable' : 'kasl.access.domestic.disable')
        }
        onCancel={() => {
          setPending(null);
        }}
        busy={busy}
        onConfirm={confirm}
      />
    </WhenSettled>
  );
}

const PROBLEM_LABEL = {
  NOT_CONFIGURED: 'kasl.access.krList.problem.notConfigured',
  MISSING: 'kasl.access.krList.problem.missing',
  EMPTY: 'kasl.access.krList.problem.empty',
  INVALID: 'kasl.access.krList.problem.invalid',
  TOO_LARGE: 'kasl.access.krList.problem.tooLarge',
  UNREADABLE: 'kasl.access.krList.problem.unreadable',
} as const satisfies Record<NonNullable<IpAccessStatusView['krList']['problem']>, string>;

function StatusSection({
  status,
  onToggle,
}: {
  status: IpAccessStatusView;
  onToggle: (enabled: boolean) => void;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const list = status.krList;
  const domestic =
    status.currentIpDomestic === null
      ? t('kasl.review.domestic.unknown')
      : t(status.currentIpDomestic ? 'kasl.review.domestic.yes' : 'kasl.review.domestic.no');
  return (
    <section aria-labelledby="kasl-access-status" className="border-line mb-8 border-b pb-8">
      <h2 id="kasl-access-status" className="mb-3 text-xl font-bold">
        {t('kasl.access.status.title')}
      </h2>
      <dl className="mb-4 flex flex-col gap-2">
        <div className="flex flex-wrap gap-x-4">
          <dt className="text-text-muted w-48 shrink-0">{t('kasl.access.status.currentIp')}</dt>
          <dd>
            {status.currentIp} ({domestic})
          </dd>
        </div>
        <div className="flex flex-wrap gap-x-4">
          <dt className="text-text-muted w-48 shrink-0">{t('kasl.access.domestic.title')}</dt>
          <dd className="flex flex-wrap items-center gap-2">
            <StatusBadge tone={status.domesticOnly ? 'success' : 'neutral'}>
              {t(status.domesticOnly ? 'kasl.access.domestic.on' : 'kasl.access.domestic.off')}
            </StatusBadge>
            <Button
              size="sm"
              onClick={() => {
                onToggle(!status.domesticOnly);
              }}
            >
              {t(
                status.domesticOnly
                  ? 'kasl.access.domestic.disable'
                  : 'kasl.access.domestic.enable',
              )}
            </Button>
          </dd>
        </div>
        <div className="flex flex-wrap gap-x-4">
          <dt className="text-text-muted w-48 shrink-0">{t('kasl.access.kind.allowOnly')}</dt>
          <dd data-kasl-allow-only={status.allowOnlyRules}>
            {status.allowOnlyRules === 0
              ? t('kasl.access.allowOnly.none')
              : status.allowOnlyEndsAt === null
                ? t('kasl.access.allowOnly.active', { count: status.allowOnlyRules })
                : t('kasl.access.allowOnly.activeUntil', {
                    count: status.allowOnlyRules,
                    at: lastDayOrTime(status.allowOnlyEndsAt, locale, formatDateTime),
                  })}
          </dd>
        </div>
        <div className="flex flex-wrap gap-x-4">
          <dt className="text-text-muted w-48 shrink-0">{t('kasl.access.krList.title')}</dt>
          <dd>
            {list.available
              ? t('kasl.access.krList.available', {
                  ipv4: list.ipv4Ranges,
                  ipv6: list.ipv6Ranges,
                  at: list.loadedAt === null ? '-' : formatDateTime(list.loadedAt, locale),
                })
              : t(
                  list.problem === null
                    ? 'kasl.access.krList.unavailable'
                    : PROBLEM_LABEL[list.problem],
                )}
            {list.lastUpdate?.overdue === true && ` ${t('kasl.access.krList.overdue')}`}
          </dd>
        </div>
      </dl>
      {status.domesticOnly && !status.domesticOnlyEnforced && (
        <Notice tone="warning" title={t('kasl.access.domestic.notEnforced.title')}>
          {t('kasl.access.domestic.notEnforced.body')}
        </Notice>
      )}
    </section>
  );
}

interface AddErrors {
  range?: string;
  expiresAt?: string;
  scope?: string;
  reason?: string;
}

/**
 * 규칙 추가 대화상자. 저장하기 전에 지금 접속한 IP가 막히는지 [저장 전 미리 보기]로 볼 수 있다. 실패하면 입력을 그대로 두고 이유를
 * 대화상자 안에 보인다.
 */
function AddRuleDialog({
  currentIp,
  onAdded,
  onClose,
}: {
  currentIp: string;
  /** 추가했다. 화면이 대화상자를 닫고 목록을 새로 읽은 뒤 알린다 */
  onAdded: (rule: IpRuleView) => Promise<unknown>;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const reasonHelp = useReasonHelp();
  const api = useAccessApi();
  const showFailure = useShowFailure();
  const clearFailure = useClearFailure();
  const formId = useId();
  const [kind, setKind] = useState<string>('BLOCK');
  const [range, setRange] = useState('');
  const [scope, setScope] = useState<string>('ADMIN');
  const [until, setUntil] = useState('');
  /** 만료일을 정할지. 예외 허용은 늘 정한다 */
  const [untilMode, setUntilMode] = useState<OptionalDateMode>('none');
  const [reason, setReason] = useState('');
  const [errors, setErrors] = useState<AddErrors>({});
  const [busy, setBusy] = useState(false);
  /** 미리 보기의 결과와, 그때의 입력(입력을 바꾸면 결과를 감춘다) */
  const [preview, setPreview] = useState<{ of: string; ip: string; wouldBlock: boolean } | null>(
    null,
  );
  const previewRef = useRef<HTMLDivElement>(null);
  const focusAfterRender = useFocusAfterRender();
  const kindRef = useRef<HTMLElement>(null);
  const rangeRef = useRef<HTMLInputElement>(null);
  const untilRef = useRef<HTMLInputElement>(null);
  const scopeRef = useRef<HTMLElement>(null);
  const reasonRef = useRef<HTMLTextAreaElement>(null);
  const block = kind === 'BLOCK';
  const exception = kind === 'ALLOW_EXCEPTION';
  /** 서버에 보낼 만료일(정하지 않으면 빈칸) */
  const effectiveUntil = exception || untilMode === 'date' ? until : '';

  const show = (found: AddErrors) => {
    setErrors(found);
    const target =
      found.range !== undefined
        ? rangeRef.current
        : found.scope !== undefined
          ? scopeRef.current
          : found.expiresAt !== undefined
            ? untilRef.current
            : reasonRef.current;
    if (target !== null) focusByCode(target);
  };

  /** 미리 보기와 추가가 함께 쓰는 칸의 빠진 것 */
  const rangeAndUntilProblems = (): AddErrors => {
    const found: AddErrors = {};
    if (range.trim() === '') found.range = t('kasl.access.field.range.required');
    if (exception && until === '') found.expiresAt = t('kasl.access.field.until.required');
    else if (!exception && untilMode === 'date' && until === '') {
      found.expiresAt = t('kasl.access.field.until.missing');
    }
    return found;
  };

  const entered = `${kind}|${range.trim()}|${scope}|${effectiveUntil}`;
  /** 저장하지 않고, 이 규칙을 넣으면 지금 접속한 IP가 막히는지 서버에 묻는다 (`/access-rules/check`) */
  const check = () => {
    if (busy) return;
    clearFailure();
    const found = rangeAndUntilProblems();
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    setBusy(true);
    api
      .check({
        change: 'ADD_RULE',
        kind: kind as IpRuleKind,
        range: range.trim(),
        scope: block ? (scope as IpRuleScope) : 'ADMIN',
        ...(effectiveUntil === '' ? {} : { expiresAt: kstDayStart(effectiveUntil, 1) }),
      })
      .then(
        (view) => {
          setPreview({ of: entered, ip: view.currentIp, wouldBlock: view.wouldBlock });
          // 결과가 버튼 아래에 나타난다: 결과가 그려진 뒤 그 자리로 초점을 옮겨 읽히게 한다
          focusAfterRender(previewRef);
        },
        (error: unknown) => {
          const fields = fieldErrorsFromApi<Required<AddErrors>>(error);
          if (
            fields !== undefined &&
            (fields.range ?? fields.expiresAt ?? fields.scope) !== undefined
          ) {
            show(fields);
            return;
          }
          showFailure(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    clearFailure();
    const found = rangeAndUntilProblems();
    if (reason.trim() === '') found.reason = t('kasl.reason.required');
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    setBusy(true);
    api
      .addRule({
        kind: kind as IpRuleKind,
        range: range.trim(),
        // 사이트 전체는 차단에만 쓸 수 있다
        scope: block ? (scope as IpRuleScope) : 'ADMIN',
        ...(effectiveUntil === '' ? {} : { expiresAt: kstDayStart(effectiveUntil, 1) }),
        reason: reason.trim(),
      })
      .then(onAdded, (error: unknown) => {
        const fields = fieldErrorsFromApi<Required<AddErrors>>(error);
        if (
          fields !== undefined &&
          (fields.range ?? fields.expiresAt ?? fields.scope ?? fields.reason) !== undefined
        ) {
          show(fields);
          return;
        }
        if (hasProblemCode(error, SELF_LOCKOUT) || isApiError(error, 'conflict')) {
          showFailure(error.detail ?? t('kasl.access.selfLockout'));
          return;
        }
        showFailure(error);
      })
      .finally(() => {
        setBusy(false);
      });
  };

  const guard = useCloseGuard(busy, onClose);

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={t('kasl.access.add.title')}
      initialFocus={kindRef}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant="primary"
            aria-disabled={busy ? true : undefined}
          >
            {t('kasl.access.add.action')}
          </Button>
        </>
      }
    >
      <AdminForm id={formId} onSubmit={submit}>
        <SelectField
          label={t('kasl.access.field.kind')}
          help={t('kasl.access.field.kind.help')}
          value={kind}
          inputRef={kindRef}
          onChange={setKind}
          options={KINDS.map((value) => ({ value, label: t(RULE_KIND[value].label) }))}
        />
        <TextField
          label={t('kasl.access.field.range')}
          help={t('kasl.access.field.range.help', { ip: currentIp })}
          required
          autoComplete="off"
          maxLength={64}
          value={range}
          error={errors.range}
          inputRef={rangeRef}
          onChange={setRange}
        />
        {block && (
          <SelectField
            label={t('kasl.access.field.scope')}
            help={t('kasl.access.field.scope.help')}
            value={scope}
            error={errors.scope}
            inputRef={scopeRef}
            onChange={setScope}
            options={[
              { value: 'ADMIN', label: t('kasl.access.scope.admin') },
              { value: 'SITE', label: t('kasl.access.scope.site') },
            ]}
          />
        )}
        {exception ? (
          <TextField
            label={t('kasl.access.field.until')}
            help={t('kasl.access.field.until.exception')}
            required
            type="date"
            autoComplete="off"
            value={until}
            error={errors.expiresAt}
            inputRef={untilRef}
            onChange={setUntil}
          />
        ) : (
          <OptionalDateField
            name="kasl-access-until"
            label={t('kasl.access.field.until.mode')}
            noneLabel={t('kasl.access.field.until.none')}
            dateLabel={t('kasl.access.field.until.date')}
            dateFieldLabel={t('kasl.access.field.until')}
            dateHelp={t('kasl.access.field.until.help')}
            mode={untilMode}
            onModeChange={setUntilMode}
            date={until}
            onDateChange={setUntil}
            error={errors.expiresAt}
            dateRef={untilRef}
          />
        )}
        {kind === 'ALLOW_ONLY' && untilMode === 'date' && (
          <Notice tone="warning">{t('kasl.access.allowOnly.untilNotice')}</Notice>
        )}
        <TextAreaField
          label={t('kasl.reason.label')}
          help={reasonHelp(
            t(block ? 'kasl.reason.example.ipBlock' : 'kasl.reason.example.ipAllow'),
          )}
          required
          rows={3}
          maxLength={500}
          value={reason}
          error={errors.reason}
          inputRef={reasonRef}
          onChange={setReason}
        />
        <div ref={previewRef} tabIndex={-1} data-kasl-access-preview="">
          {preview !== null && preview.of === entered && (
            <Notice tone={preview.wouldBlock ? 'danger' : 'success'}>
              {t(preview.wouldBlock ? 'kasl.access.check.blocked' : 'kasl.access.check.allowed', {
                ip: preview.ip,
              })}
            </Notice>
          )}
        </div>
        <div>
          <Button aria-disabled={busy ? true : undefined} onClick={check}>
            {t('kasl.access.check.action')}
          </Button>
        </div>
      </AdminForm>
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
    </AdminDialog>
  );
}
