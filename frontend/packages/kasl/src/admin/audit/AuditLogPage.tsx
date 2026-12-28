import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { type ReactNode, type SyntheticEvent, useRef, useState } from 'react';
import { useSearchParams } from 'react-router';
import { isReauthRequired } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import type {
  AuditActorType,
  AuditCheckVerdict,
  AuditDetail,
  AuditSubject,
} from '../../api/types.ts';
import { focusByCode, useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { UnsavedInputsProvider, useUnsavedInputs } from '../../headless/unsaved.tsx';
import { formatLocalDateTime, formatLocalDateTimeRangeParts, isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { AdminDialog, useCloseGuard } from '../AdminDialog.tsx';
import { AdminForm, SelectField, TextField } from '../AdminForm.tsx';
import { Button, LinkButton } from '../Button.tsx';
import { useLeaveGuard } from '../content/edit.tsx';
import { DataTable } from '../DataTable.tsx';
import { EmptyState, ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import { adminPersonLabel } from '../person-label.ts';
import { StatusBadge, type Tone } from '../StatusBadge.tsx';
import { AuditCheckSection, VERDICT_LABEL } from './AuditCheckSection.tsx';
import { SEAL_RESULT } from './AuditSealsPage.tsx';
import { SealStatusBox } from './SealStatusBox.tsx';
import {
  AUDIT_CHECK_VERDICTS,
  AUDIT_FILTER_KEYS,
  AUDIT_ADMINS_URL,
  AUDIT_FILTER_OPTIONS_URL,
  AUDIT_TARGET_SEARCH_TYPES_URL,
  AUDIT_LOGS_PATH,
  type AuditFilter,
  type AuditOption,
  type AuditRow,
  EMPTY_AUDIT_FILTER,
  auditLogsUrl,
  groupAuditRows,
  sealVerifyOutcome,
  useAuditApi,
} from './audit-api.ts';
import { FilterApplyButton, FilterBar } from '../FilterBar.tsx';
import { DataSubjectPicker } from '../privacy/DataSubjectPicker.tsx';
import { parseSubjectRef } from '../privacy/data-subjects-api.ts';
import { TargetPicker } from '../TargetPicker.tsx';
import { useFilterDraft } from '../filter-draft.ts';
import { keepSize, paginationOf, usePagingParams } from '../paging.ts';

/** 감사 로그는 한 번에 훑어보는 일이 많아 기본 행 수를 50으로 둔다(20·100도 고른다) */
const PAGE_SIZE = 50;
const ANY = '';

const ACTOR_LABEL = {
  ADMIN: 'kasl.audit.actor.admin',
  MEMBER: 'kasl.audit.actor.member',
  SYSTEM: 'kasl.audit.actor.system',
} as const satisfies Record<AuditActorType, string>;

const DATE = /^\d{4}-\d{2}-\d{2}$/;

/** "자세한 조건"에 접어 두는 조건. 하나라도 있으면 펼친 채로 보인다 */
const MORE_KEYS = [
  'actor',
  'actorType',
  'actorId',
  'ip',
  'targetType',
  'target',
  'targetId',
  'subject',
  'subjectRef',
  'offHours',
  'checked',
  'verdict',
] as const satisfies readonly (keyof AuditFilter)[];

/** 회원 행위자를 고르는 찾기의 종류 */
const MEMBER_TYPES = ['member'] as const;

/** 확인 결과 배지의 색조. 뜻은 배지의 글자("확인 결과: 부당한 열람")가 전하고 색은 보조다 */
const VERDICT_TONE: Record<AuditCheckVerdict, Tone> = {
  LEGITIMATE: 'success',
  MISTAKE: 'warning',
  IMPROPER: 'danger',
  INVESTIGATING: 'info',
};

const SUBJECT_NAMES = 3;

/** 번호 하나가 사람 하나인 종류(회원·관리자)의 셈 */
const PERSON_SUBJECT_KEYS = {
  count: 'kasl.audit.subjects.count',
  named: 'kasl.audit.subjects.named',
  namedMore: 'kasl.audit.subjects.namedMore',
} as const;
/** 번호 하나가 기록 하나인 종류의 셈. 한 사람이 양식을 두 번 냈을 수 있어 "명"으로 세지 않는다 */
const RECORD_SUBJECT_KEYS = {
  count: 'kasl.audit.subjects.records',
  named: 'kasl.audit.subjects.records.named',
  namedMore: 'kasl.audit.subjects.records.namedMore',
} as const;

function readFilter(params: URLSearchParams): AuditFilter {
  const filter = { ...EMPTY_AUDIT_FILTER };
  for (const name of AUDIT_FILTER_KEYS) filter[name] = params.get(name) ?? '';
  if (!DATE.test(filter.from)) filter.from = '';
  if (!DATE.test(filter.to)) filter.to = '';
  if (!(filter.actorType in ACTOR_LABEL)) filter.actorType = ANY;
  if (!/^\d+$/.test(filter.actorId)) filter.actorId = '';
  // 대상 번호는 대상 종류와 함께만 조건이 된다(서버도 종류 없는 번호는 보지 않는다)
  if (filter.targetType === '' || !/^[A-Za-z0-9_-]{1,100}$/.test(filter.targetId))
    filter.targetId = '';
  if (filter.offHours !== 'true') filter.offHours = '';
  if (filter.checked !== 'true' && filter.checked !== 'false') filter.checked = '';
  if (!(filter.verdict in VERDICT_LABEL)) filter.verdict = '';
  return filter;
}

/** 조건을 한 글자열로: 같은 조건이면 같다 */
const filterKeyOf = (filter: AuditFilter) =>
  AUDIT_FILTER_KEYS.map((name) => filter[name]).join('\u0000');

/** 코드별 수(봉인 실행 기록의 결과별 수 등): 서버가 "이름표 수"로 이은 글을 보인다 */
const counts = (value: unknown): value is Record<string, number> =>
  typeof value === 'object' &&
  value !== null &&
  !Array.isArray(value) &&
  Object.values(value).every((part) => typeof part === 'number');

/**
 * 감사 로그 조회 (`/audit-logs`, 최고관리자 전용). 최신 순으로만 보인다. 고치거나 지우는 기능은 없다.
 *
 * - 조건은 주소 쿼리에 둔다. 입력하는 동안에는 바뀌지 않고 [조회]를 눌러야 바뀐다. 기본은 기간·작업 종류·이름 검색만 보이고, 행위자·대상·정보주체·IP는
 *   "자세한 조건"에 접어 둔다. 사람과 대상은 번호가 아니라 이름(회원은 닉네임·이메일)으로 찾는다.
 *   정보주체는 정보주체 찾기 부품으로 찾아 한 사람을 고른다(조건은 `subjectRef`).
 * - 같은 사람이 같은 목록을 넘겨 본 "개인정보 목록 조회"는 5분 단위로 묶어 한 줄로 보인다(`groupAuditRows`).
 * - 표는 코드 대신 이름을 보인다: 행위자 "center-admin · 관리자", 자동 처리 "자동 처리(신고)", 대상 "신고 3번", 정보주체 "회원 4명(…)".
 *   [자세히]에서 기록의 나머지(상세 값의 이름표 목록, 경로, 접속 프로그램)를 보고, 코드는 그 옆에 작게 보인다.
 * - 조회 자체가 감사 로그에 남는다는 것을 알린다. 그래서 창으로 돌아왔다고 다시 부르지 않는다.
 * - "근무 시간 외만", 확인 결과 있음·없음, 판단으로도 거른다. [자세히]에서 확인 결과를 적고 소명을 요청한다.
 */
export function AuditLogPage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useAuditApi();
  const [params, setParams] = useSearchParams();
  const filter = readFilter(params);
  const filterKey = filterKeyOf(filter);
  const paging = usePagingParams(PAGE_SIZE);
  const { draft, setDraft, willApply } = useFilterDraft(filter, filterKey);
  const [error, setError] = useState<string | undefined>(undefined);
  const [opened, setOpened] = useState<AuditRow | null>(null);
  // [자세히]의 폼 둘은 따로 저장한다. 둘 가운데 저장하지 않은 것이 있으면 닫거나 떠나기 전에 묻는다
  const inputs = useUnsavedInputs();
  const leave = useLeaveGuard(inputs.any);
  const guard = useCloseGuard(false, () => {
    setOpened(null);
  });
  const closeDetail = () => {
    if (inputs.any) guard.close();
    else guard.discard();
  };
  const toRef = useRef<HTMLInputElement>(null);
  const targetTypeRef = useRef<HTMLElement>(null);
  const applyRef = useRef<HTMLButtonElement>(null);
  const focusAfterRender = useFocusAfterRender();

  // 작업 종류와 대상 종류는 지금 기록에 나온 값에서 고른다. 코드를 적는 칸은 두지 않는다: 받는 중이면 "전체"만,
  // 받지 못했으면 "전체"만 두고 칸 아래에 알린다(다시 시도는 화면을 새로 고침)
  const options = useQuery({
    queryKey: apiKey(AUDIT_FILTER_OPTIONS_URL),
    queryFn: ({ signal }) => api.filterOptions(signal),
    refetchOnWindowFocus: false,
    retry: false,
  });
  const optionsHelp = options.isError ? { help: t('kasl.audit.filter.options.failed') } : {};
  /**
   * 코드의 이름. 선택지를 받지 못한 것과, 받았지만 이름이 없는 것(없앤 기능의 옛 기록. 서버는 이름을 모르면 코드를 이름으로 준다)을
   * 나눠 알리고 코드를 함께 보인다
   */
  const optionName = (items: readonly AuditOption[] | undefined, code: string) => {
    if (items === undefined) {
      return options.isFetched ? t('kasl.state.nameUnavailable', { key: code }) : code;
    }
    const label = items.find((item) => item.code === code)?.label ?? code;
    return label === code ? t('kasl.state.nameNotFound', { key: code }) : label;
  };
  /** 선택지에 "전체"를 더한다. 주소에서 온 값이 선택지에 없으면 그 값도 고를 수 있게 둔다 */
  const choices = (items: readonly AuditOption[] | undefined, current: string) => {
    const codes = (items ?? []).map((item) => item.code);
    if (current !== '' && !codes.includes(current)) codes.push(current);
    return [
      { value: '', label: t('kasl.audit.filter.any') },
      ...codes.map((code) => ({ value: code, label: optionName(items, code) })),
    ];
  };
  // 행위자는 종류에 맞춰 고른다: 관리자는 계정 목록에서, 회원은 정보주체 찾기로. 계정 목록을 보이면 열람 기록이 남으므로
  // "관리자"를 골랐을 때만 받는다
  const adminChoice = draft.actorType === 'ADMIN';
  const adminList = useQuery({
    queryKey: apiKey(AUDIT_ADMINS_URL),
    queryFn: ({ signal }) => api.admins(signal),
    enabled: adminChoice,
    refetchOnWindowFocus: false,
    retry: false,
  });
  // 대상은 종류를 고르면 그 종류를 찾을 수 있는지 보고, 찾을 수 있으면 찾아 고르고 아니면 이름·제목 글로 거른다
  const searchTypes = useQuery({
    queryKey: apiKey(AUDIT_TARGET_SEARCH_TYPES_URL),
    queryFn: ({ signal }) => api.targetSearchTypes(signal),
    enabled: draft.targetType !== '',
    refetchOnWindowFocus: false,
    retry: false,
  });
  /** 대상 종류의 이름: 필터 선택지(서버의 이름)에서 찾는다 */
  const typeName = (code: string) => optionName(options.data?.targetTypes, code);
  const targetSearchable =
    draft.targetType !== '' && (searchTypes.data ?? []).includes(draft.targetType);
  const url = auditLogsUrl(filter, paging.page, paging.size);
  const logs = useQuery({
    queryKey: apiKey(url),
    queryFn: ({ signal }) => api.logs(filter, paging.page, paging.size, signal),
    placeholderData: (previous) => previous,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  });

  const set = (name: keyof AuditFilter) => (value: string) => {
    setDraft((current) => ({ ...current, [name]: value }));
  };
  const apply = (event: SyntheticEvent) => {
    event.preventDefault();
    if (draft.from !== '' && draft.to !== '' && draft.to < draft.from) {
      setError(t('kasl.audit.filter.period.order'));
      if (toRef.current !== null) focusByCode(toRef.current);
      return;
    }
    setError(undefined);
    const next: Record<string, string> = {};
    for (const name of AUDIT_FILTER_KEYS) {
      const value = draft[name].trim();
      if (value !== '') next[name] = value;
    }
    willApply(filterKeyOf(readFilter(new URLSearchParams(next))));
    // 고른 행 수는 필터를 바꿔도 남긴다
    setParams({ ...next, ...keepSize(params) });
  };
  const filtered = filterKey !== filterKeyOf(EMPTY_AUDIT_FILTER);
  const moreOpen = MORE_KEYS.some((name) => filter[name] !== '');

  // 봉인 상태 상자는 기록이 온 뒤에 마운트되어 봉인 목록을 묻는다. 늦게 오면 상자가 늘어 필터 폼과 표를 민다: 첫 응답이 모두
  // 온 뒤 한 번에 보인다
  const settled = useFirstLoadsSettled(!logs.isPending);

  if (logs.isPending) return <WhenSettled settled={false} />;
  const rows = groupAuditRows(logs.data?.items ?? []);
  const actor = (row: AuditRow) => {
    const { item } = row;
    switch (item.actorType) {
      case 'ADMIN':
        return item.actorLabel === null
          ? t('kasl.audit.actor.admin')
          : t('kasl.audit.actor.admin.named', { name: item.actorLabel });
      case 'MEMBER':
        if (item.actorLabel !== null) {
          return t('kasl.audit.actor.member.named', { name: item.actorLabel });
        }
        return item.actorId === null
          ? t('kasl.audit.actor.member')
          : t('kasl.audit.actor.member.numbered', { id: item.actorId });
      case 'SYSTEM':
        return item.actorLabel === null
          ? t('kasl.audit.actor.system')
          : t('kasl.audit.actor.system.named', { name: item.actorLabel });
    }
  };
  const target = (row: AuditRow) => {
    const { item } = row;
    if (item.targetSelf) return t('kasl.audit.target.self');
    if (item.targetType === null) return t('kasl.audit.none');
    const typeName = item.targetTypeName ?? item.targetType;
    // 같은 자동 작업의 묶음은 대상이 행마다 달라 종류만 적는다
    if (row.automatic) return typeName;
    const seal = sealVerifyOutcome(item);
    // 봉인 검증의 실행 기록은 봉인 하나가 아니라 검증한 범위가 대상이다
    if (seal?.kind === 'run' && seal.fromSeq !== null && seal.toSeq !== null) {
      return t('kasl.audit.sealRun.range', { typeName, from: seal.fromSeq, to: seal.toSeq });
    }
    if (item.targetName !== null)
      return t('kasl.audit.target.named', { typeName, name: item.targetName });
    if (item.targetId === null) return typeName;
    return t('kasl.audit.target.numbered', { typeName, id: item.targetId });
  };
  /** 정보주체 하나: "회원 · 닉네임" 또는 "회원 4번" */
  const subjectName = (subject: AuditSubject) => {
    const typeName = subject.typeName ?? subject.type;
    if (typeName === null) return subject.ref;
    if (subject.name !== null)
      return t('kasl.audit.target.named', { typeName, name: subject.name });
    return t('kasl.audit.target.numbered', { typeName, id: subject.id ?? '' });
  };
  /** 정보주체 칸: 종류마다 "회원 4명(닉네임, 닉네임 외)". 한 사람이 여럿일 수 있는 기록(양식 제출, 댓글 등)은 "양식 제출 2건" */
  const subjects = (row: AuditRow) => {
    if (row.subjects.length === 0) return t('kasl.audit.none');
    const groups = new Map<string, AuditSubject[]>();
    for (const subject of row.subjects) {
      const key = subject.typeName ?? subject.type ?? subject.ref;
      groups.set(key, [...(groups.get(key) ?? []), subject]);
    }
    return [...groups]
      .map(([typeName, members]) => {
        const first = members[0];
        if (members.length === 1 && first !== undefined) return subjectName(first);
        const keys =
          first?.type === 'member' || first?.type === 'admin'
            ? PERSON_SUBJECT_KEYS
            : RECORD_SUBJECT_KEYS;
        const names = members.flatMap((member) => (member.name === null ? [] : [member.name]));
        if (names.length === 0) {
          return t(keys.count, { typeName, count: members.length });
        }
        return t(
          names.length > SUBJECT_NAMES || names.length < members.length
            ? keys.namedMore
            : keys.named,
          {
            typeName,
            count: members.length,
            names: names.slice(0, SUBJECT_NAMES).join(', '),
          },
        );
      })
      .join(', ');
  };
  /**
   * 일시. 표 모양(md 이상)에서 시각 안에서는 줄을 바꾸지 않는다. 묶은 행의 기간은 시작 시각과 "~끝 시각" 사이에서만
   * 줄을 바꿀 수 있다: 기간 전체를 한 줄로 두면 이 열이 넓어져 1280px 창(표 폭 920px)에서 표가 넘친다(Firefox·WebKit).
   * 같은 날의 기간("2026. 12. 7. 오후 11:42~11:45", 날짜를 한 번만 쓴다)은 표 폭이 넉넉하면(64rem 이상) 한 줄이고,
   * 날짜가 다른 기간은 길어 늘 나눌 수 있다
   */
  const when = (row: AuditRow): ReactNode => {
    if (row.count <= 1) {
      return (
        <span className="md:whitespace-nowrap">
          {formatLocalDateTime(row.item.occurredAt, locale)}
        </span>
      );
    }
    const [start, rest] = formatLocalDateTimeRangeParts(row.firstAt, row.item.occurredAt, locale);
    const sameDay = isoDate(row.firstAt) === isoDate(row.item.occurredAt);
    // Chromium은 줄을 바꾸지 않는 칸 안의 <wbr>에서도 줄을 바꾸므로 넓은 표에서는 <wbr>도 그리지 않는다
    return (
      <span className={sameDay ? '@5xl:whitespace-nowrap' : undefined} data-kasl-audit-period>
        <span className="md:whitespace-nowrap">{start}</span>
        <wbr className={sameDay ? '@5xl:hidden' : undefined} />
        <span className="md:whitespace-nowrap">{rest}</span>
      </span>
    );
  };
  /** 작업 이름. 같은 목록을 넘겨 본 묶음은 횟수를, 같은 자동 작업의 묶음은 건수를 붙인다 */
  const actionName = (row: AuditRow) =>
    row.count <= 1
      ? row.item.actionLabel
      : `${row.item.actionLabel} ${t(
          row.automatic ? 'kasl.audit.grouped.items' : 'kasl.audit.grouped.count',
          { count: row.count },
        )}`;
  /**
   * 봉인 검증의 결과 배지: 행마다의 [검증]은 그 결과, 실행 기록은 기록이 변경된 봉인 수(빨강)나 모두 이상 없음(초록).
   * 불일치는 상세를 열지 않아도 목록에서 보인다.
   */
  const sealResult = (row: AuditRow): ReactNode => {
    const seal = sealVerifyOutcome(row.item);
    if (seal === null) return null;
    if (seal.kind === 'row') {
      const known = SEAL_RESULT[seal.result];
      return <StatusBadge tone={known.tone}>{t(known.label)}</StatusBadge>;
    }
    if (seal.mismatched.length > 0) {
      return (
        <StatusBadge tone="danger">
          {t('kasl.audit.sealRun.mismatch', {
            count: seal.mismatched.length,
            seqs: seal.mismatched.join(', '),
          })}
        </StatusBadge>
      );
    }
    return seal.checked > 0 ? (
      <StatusBadge tone="success">
        {t('kasl.audit.sealRun.allOk', { count: seal.checked })}
      </StatusBadge>
    ) : (
      <StatusBadge tone="neutral">{t('kasl.audit.sealRun.none')}</StatusBadge>
    );
  };
  const rowName = (row: AuditRow) => `${row.item.actionLabel} #${row.item.id}`;
  /**
   * 확인 결과 배지: 가장 최근 판단, 답을 기다리는 소명 요청. 값이 있을 때만 작업 이름 아래에 보인다.
   * 판단은 "확인 결과: …"로 글자에 이름을 담아 열 머리 없이도 뜻이 읽힌다
   */
  const checkBadges = (row: AuditRow): ReactNode[] => {
    const { check } = row.item;
    const badges: ReactNode[] = [];
    if (check.verdict !== null) {
      badges.push(
        <StatusBadge key="verdict" tone={VERDICT_TONE[check.verdict]} wrap>
          {t('kasl.audit.checkResult', { verdict: t(VERDICT_LABEL[check.verdict]) })}
        </StatusBadge>,
      );
    }
    if (check.openRequests > 0) {
      badges.push(
        <StatusBadge key="waiting" tone="warning" wrap>
          {t('kasl.auditCheck.column.waiting', { count: check.openRequests })}
        </StatusBadge>,
      );
    }
    return badges;
  };

  return (
    <WhenSettled settled={settled}>
      <PageHeader title={t('kasl.audit.title')} description={t('kasl.audit.description')} />
      <SealStatusBox />
      <AdminForm
        role="search"
        aria-label={t('kasl.audit.filter.title')}
        className="mb-6"
        onSubmit={apply}
      >
        <FilterBar>
          <TextField
            label={t('kasl.audit.filter.from')}
            type="date"
            autoComplete="off"
            value={draft.from}
            onChange={set('from')}
          />
          <TextField
            label={t('kasl.audit.filter.to')}
            help={t('kasl.audit.filter.period.help')}
            type="date"
            autoComplete="off"
            value={draft.to}
            error={error}
            inputRef={toRef}
            onChange={set('to')}
          />
          <SelectField
            label={t('kasl.audit.filter.actionKind')}
            {...optionsHelp}
            value={draft.action}
            onChange={set('action')}
            options={choices(options.data?.actions, draft.action)}
          />
          <TextField
            label={t('kasl.audit.filter.q')}
            help={t('kasl.audit.filter.q.help')}
            type="search"
            autoComplete="off"
            value={draft.q}
            onChange={set('q')}
          />
        </FilterBar>
        <details open={moreOpen} className="border-line rounded-card border p-4">
          <summary className="cursor-pointer font-medium">{t('kasl.audit.filter.more')}</summary>
          <FilterBar className="mt-4">
            <SelectField
              label={t('kasl.audit.filter.actorType')}
              value={draft.actorType}
              onChange={(next) => {
                // 행위자 종류를 바꾸면 고른 사람과 이름 글을 비운다(보이지 않는 조건을 남기지 않는다)
                setDraft((current) => ({ ...current, actorType: next, actorId: '', actor: '' }));
              }}
              options={[
                { value: ANY, label: t('kasl.audit.filter.any') },
                ...(['ADMIN', 'MEMBER', 'SYSTEM'] as const).map((value) => ({
                  value,
                  label: t(ACTOR_LABEL[value]),
                })),
              ]}
            />
            {adminChoice && (
              <SelectField
                label={t('kasl.audit.filter.actorAdmin')}
                {...(adminList.isError ? { help: t('kasl.audit.filter.actorAdmin.failed') } : {})}
                value={draft.actorId}
                onChange={set('actorId')}
                options={[
                  { value: '', label: t('kasl.audit.filter.any') },
                  ...(adminList.data ?? []).map((admin) => ({
                    value: String(admin.id),
                    label: adminPersonLabel(admin.displayName, admin.username),
                  })),
                  // 주소로 들어온 번호가 목록에 없으면(지운 계정, 받는 중) 번호로 남긴다
                  ...(draft.actorId !== '' &&
                  !(adminList.data ?? []).some((admin) => String(admin.id) === draft.actorId)
                    ? [
                        {
                          value: draft.actorId,
                          label: t('kasl.audit.filter.actorAdmin.unknown', { id: draft.actorId }),
                        },
                      ]
                    : []),
                ]}
              />
            )}
            {/* 이름 글은 종류를 고르지 않았거나 자동 처리일 때 쓴다. 주소로 들어온 글은 그대로 보인다 */}
            {(draft.actorType === ANY || draft.actorType === 'SYSTEM' || draft.actor !== '') && (
              <TextField
                label={t('kasl.audit.filter.actor')}
                help={t(
                  draft.actorType === 'SYSTEM'
                    ? 'kasl.audit.filter.actor.help.system'
                    : 'kasl.audit.filter.actor.help',
                )}
                autoComplete="off"
                value={draft.actor}
                onChange={set('actor')}
              />
            )}
            <TextField
              label={t('kasl.audit.filter.ip')}
              help={t('kasl.audit.filter.ip.help')}
              autoComplete="off"
              value={draft.ip}
              onChange={set('ip')}
            />
            <SelectField
              label={t('kasl.audit.filter.targetType')}
              inputRef={targetTypeRef}
              {...optionsHelp}
              value={draft.targetType}
              onChange={(next) => {
                // 대상 종류를 바꾸면 고른 대상을 비운다
                setDraft((current) => ({ ...current, targetType: next, targetId: '' }));
              }}
              options={choices(options.data?.targetTypes, draft.targetType)}
            />
            {(!targetSearchable || draft.target !== '') && (
              <TextField
                label={t('kasl.audit.filter.target')}
                help={t('kasl.audit.filter.target.help')}
                autoComplete="off"
                value={draft.target}
                onChange={set('target')}
              />
            )}
            <SelectField
              label={t('kasl.auditCheck.filter.offHours')}
              help={t('kasl.auditCheck.filter.offHours.help')}
              value={draft.offHours}
              onChange={set('offHours')}
              options={[
                { value: ANY, label: t('kasl.audit.filter.any') },
                { value: 'true', label: t('kasl.auditCheck.filter.offHours.only') },
              ]}
            />
            <SelectField
              label={t('kasl.auditCheck.filter.checked')}
              value={draft.checked}
              onChange={set('checked')}
              options={[
                { value: ANY, label: t('kasl.audit.filter.any') },
                { value: 'true', label: t('kasl.auditCheck.filter.checked.yes') },
                { value: 'false', label: t('kasl.auditCheck.filter.checked.no') },
              ]}
            />
            <SelectField
              label={t('kasl.auditCheck.filter.verdict')}
              help={t('kasl.auditCheck.filter.verdict.help')}
              value={draft.verdict}
              onChange={set('verdict')}
              options={[
                { value: ANY, label: t('kasl.audit.filter.any') },
                ...AUDIT_CHECK_VERDICTS.map((value) => ({
                  value,
                  label: t(VERDICT_LABEL[value]),
                })),
              ]}
            />
            {/* 이름으로 찾는 조건(주소의 `subject`)은 주소로 들어온 때만 보인다. 이 화면에서는 아래의 찾기로 한 사람을 고른다 */}
            {filter.subject !== '' && (
              <TextField
                label={t('kasl.audit.filter.subject')}
                help={t('kasl.audit.filter.subject.help')}
                autoComplete="off"
                value={draft.subject}
                onChange={set('subject')}
              />
            )}
          </FilterBar>
          {/* 회원 행위자는 정보주체 찾기로 고른다. 고른 회원의 번호가 `actorId` 조건이 된다 */}
          {draft.actorType === 'MEMBER' && (
            <div className="mt-7">
              <DataSubjectPicker
                context="audit"
                types={MEMBER_TYPES}
                label={t('kasl.audit.filter.actorMember')}
                help={t('kasl.audit.filter.actorMember.help')}
                max={1}
                value={draft.actorId === '' ? [] : [`member:${draft.actorId}`]}
                onChange={(refs) => {
                  set('actorId')(String(parseSubjectRef(refs[0] ?? '')?.id ?? ''));
                }}
              />
            </div>
          )}
          {/* 찾을 수 있는 대상 종류는 이름·제목으로 찾아 하나를 고른다. 고른 대상의 번호가 `targetId` 조건이 된다 */}
          {targetSearchable && (
            <div className="mt-7">
              <TargetPicker
                key={draft.targetType}
                type={draft.targetType}
                typeName={typeName(draft.targetType)}
                label={t('kasl.audit.filter.targetPicker', {
                  typeName: typeName(draft.targetType),
                })}
                help={t('kasl.audit.filter.targetPicker.help')}
                value={draft.targetId === '' ? [] : [draft.targetId]}
                onChange={(ids) => {
                  set('targetId')(ids[0] ?? '');
                }}
                search={(...request) => api.searchTargets(draft.targetType, ...request)}
                describe={(id) =>
                  api.target(draft.targetType, id).then(
                    (found) => found,
                    (error: unknown) => {
                      // 재인증하지 않아 이름을 받지 못한 것은 없는 대상이 아니다: 번호로 보인다
                      if (isReauthRequired(error)) throw error;
                      return null;
                    },
                  )
                }
              />
            </div>
          )}
          {/* 찾을 수 없는 종류의 번호가 주소로 들어왔으면 그 조건을 보이고 뺄 수 있게 한다 */}
          {!targetSearchable && draft.targetId !== '' && !searchTypes.isPending && (
            <div className="border-line rounded-card mt-7 flex flex-wrap items-center justify-between gap-x-3 gap-y-1 border p-3">
              <span>
                {t('kasl.audit.filter.targetFixed', {
                  name: t('kasl.audit.target.numbered', {
                    typeName: typeName(draft.targetType),
                    id: draft.targetId,
                  }),
                })}
              </span>
              <Button
                size="sm"
                onClick={() => {
                  set('targetId')('');
                  focusAfterRender(targetTypeRef);
                }}
              >
                {t('kasl.audit.filter.targetFixed.remove')}
              </Button>
            </div>
          )}
          {/* 정보주체는 번호가 아니라 찾아서 고른다. 고른 사람의 참조가 `subjectRef` 조건이 된다 */}
          <div className="mt-7">
            <DataSubjectPicker
              context="audit"
              label={t('kasl.audit.filter.subjectPicker')}
              help={t('kasl.audit.filter.subjectPicker.help')}
              max={1}
              value={draft.subjectRef.trim() === '' ? [] : [draft.subjectRef.trim()]}
              onChange={(refs) => {
                set('subjectRef')(refs[0] ?? '');
              }}
            />
          </div>
        </details>
        <div className="flex flex-wrap gap-2">
          <FilterApplyButton variant="primary" ref={applyRef} />
          {filtered && (
            <LinkButton
              to={AUDIT_LOGS_PATH}
              onClick={(event) => {
                // 새 탭으로 여는 누름은 이 화면을 옮기지 않는다
                const newTab = event.metaKey || event.ctrlKey || event.shiftKey || event.altKey;
                if (event.button === 0 && !newTab) {
                  willApply(filterKeyOf(EMPTY_AUDIT_FILTER), EMPTY_AUDIT_FILTER);
                  // 조건이 없어지면 이 링크도 사라진다: 옆의 [적용]으로 옮겨 둔다
                  if (applyRef.current !== null) focusByCode(applyRef.current);
                }
              }}
            >
              {t('kasl.audit.filter.clear')}
            </LinkButton>
          )}
        </div>
      </AdminForm>
      {logs.isError && <ErrorState onRetry={() => void logs.refetch()} />}
      {logs.data?.totalItems === 0 && (
        <EmptyState
          title={filtered ? t('kasl.audit.emptyFiltered') : t('kasl.audit.empty')}
          description={
            filtered
              ? [
                  t('kasl.audit.emptyFiltered.body'),
                  // 회원의 이름은 기록에 저장하지 않아 이름 검색에 걸리지 않는다: 회원을 찾는 방법을 알린다
                  ...(filter.q === '' ? [] : [t('kasl.audit.emptyFiltered.q')]),
                ].join(' ')
              : undefined
          }
        />
      )}
      {logs.data !== undefined && logs.data.totalItems > 0 && (
        // 일시 칸이 표 폭에 따라 기간의 줄바꿈을 정한다(@5xl)
        <div className="@container">
          <DataTable
            busy={logs.isPlaceholderData}
            caption={t('kasl.audit.caption')}
            summary={[
              t('kasl.audit.summary', { total: logs.data.totalItems }),
              // 아래의 "1 ~ 50번째"는 기록의 수라, 묶은 페이지는 보이는 행이 더 적은 까닭을 적는다
              ...(rows.length < logs.data.items.length
                ? [
                    t('kasl.audit.summary.grouped', {
                      count: logs.data.items.length,
                      rows: rows.length,
                    }),
                  ]
                : []),
            ].join(' ')}
            columns={[
              { id: 'at', header: t('kasl.audit.column.at'), cell: when },
              {
                id: 'action',
                header: t('kasl.audit.column.action'),
                rowHeader: true,
                // 짧은 작업 이름("휴지통으로 이동")은 한 줄에 들어가는 폭을 둔다. 긴 이름만 띄어쓰기에서 줄을 바꾼다.
                // 봉인 검증 결과와 확인 결과는 값이 있을 때만 그 아래에 배지로 보인다
                cell: (row) => {
                  const badge = sealResult(row);
                  const checks = checkBadges(row);
                  return (
                    <span className="md:block md:min-w-32">
                      {actionName(row)}
                      {badge !== null && (
                        <span className="mt-1 block" data-kasl-audit-seal-result>
                          {badge}
                        </span>
                      )}
                      {checks.length > 0 && (
                        <span className="mt-1 flex flex-wrap gap-1" data-kasl-audit-check-result>
                          {checks}
                        </span>
                      )}
                    </span>
                  );
                },
              },
              {
                id: 'actor',
                header: t('kasl.audit.column.actor'),
                // 표 모양(md 이상)에서는 이름의 줄을 바꾸지 않는다. 좁은 화면의 카드에서는 넘치지 않게 바꾼다.
                // IP 주소는 [자세히]에서 본다(둘째 줄에 두면 행이 길어진다). 자동 처리의 긴 이름("자동 처리(감사 로그 봉인 매일 검증)")은
                // 띄어쓰기에서 줄을 바꾼다: 한 줄로 두면 이 열이 넓어져 대상 칸이 눌린다
                cell: (row) => (
                  <span
                    className={
                      row.item.actorType === 'SYSTEM' ? 'block' : 'block md:whitespace-nowrap'
                    }
                    data-kasl-audit-actor={row.item.actorType}
                  >
                    {actor(row)}
                  </span>
                ),
              },
              {
                id: 'target',
                header: t('kasl.audit.column.target'),
                // 두세 글자마다 줄이 바뀌지 않게 표 모양에서 최소 너비를 둔다. 사유는 [자세히]에서 본다
                cell: (row) => (
                  <span className="block md:min-w-48" data-kasl-audit-target>
                    {target(row)}
                  </span>
                ),
              },
              { id: 'subjects', header: t('kasl.audit.column.subjects'), cell: subjects },
            ]}
            rows={rows}
            getRowId={(row) => String(row.item.id)}
            getRowName={rowName}
            rowActions={(row) => [
              {
                id: 'detail',
                label: t('kasl.audit.detail.action'),
                onSelect: () => {
                  setOpened(row);
                },
              },
            ]}
            pagination={paginationOf(paging, logs.data)}
          />
        </div>
      )}
      <AdminDialog
        open={opened !== null}
        title={t('kasl.audit.detail.title')}
        onClose={closeDetail}
        closeGuard={guard}
        footer={<Button onClick={closeDetail}>{t('kasl.dialog.close')}</Button>}
      >
        {opened !== null && (
          <dl className="flex flex-col gap-2">
            <Pair label={t('kasl.audit.column.at')}>{when(opened)}</Pair>
            <Pair label={t('kasl.audit.column.action')}>
              <Coded code={opened.item.action}>{actionName(opened)}</Coded>
            </Pair>
            {sealResult(opened) !== null && (
              <Pair label={t('kasl.audit.sealRun.result')}>{sealResult(opened)}</Pair>
            )}
            <Pair label={t('kasl.audit.column.actor')}>
              <Coded
                code={
                  opened.item.actorId === null
                    ? null
                    : t('kasl.audit.detail.number', { id: opened.item.actorId })
                }
              >
                {actor(opened)}
              </Coded>
            </Pair>
            <Pair label={t('kasl.audit.detail.channel')}>
              <Coded code={opened.item.channel}>{opened.item.channelLabel}</Coded>
            </Pair>
            <Pair label={t('kasl.audit.column.target')}>
              <Coded
                code={
                  opened.item.targetType === null
                    ? null
                    : opened.item.targetId === null
                      ? opened.item.targetType
                      : `${opened.item.targetType}:${opened.item.targetId}`
                }
              >
                {target({ ...opened, automatic: false })}
              </Coded>
            </Pair>
            <Pair label={t('kasl.audit.column.subjects')}>
              {opened.subjects.length === 0 ? (
                t('kasl.audit.none')
              ) : (
                <ul className="flex flex-col">
                  {opened.subjects.map((subject) => (
                    <li key={subject.ref}>
                      <Coded code={subject.ref}>{subjectName(subject)}</Coded>
                    </li>
                  ))}
                </ul>
              )}
            </Pair>
            <Pair label={t('kasl.audit.column.reason')}>
              {opened.item.reasonText ?? t('kasl.audit.none')}
            </Pair>
            <Pair label={t('kasl.audit.column.ip')}>
              {opened.item.ip ??
                t(
                  opened.item.actorType === 'ADMIN'
                    ? 'kasl.audit.none'
                    : 'kasl.audit.detail.ip.notKept',
                )}
            </Pair>
            <Pair label={t('kasl.audit.detail.userAgent')}>
              {opened.item.userAgent ??
                t(
                  opened.item.actorType === 'ADMIN' || opened.item.ip !== null
                    ? 'kasl.audit.none'
                    : 'kasl.audit.detail.userAgent.notKept',
                )}
            </Pair>
            <Pair label={t('kasl.audit.detail.values')}>
              {opened.item.details.length === 0 ? (
                t('kasl.audit.none')
              ) : (
                <dl className="flex flex-col gap-1">
                  {opened.item.details.map((detail) => (
                    <DetailValue key={detail.key} detail={detail} />
                  ))}
                </dl>
              )}
            </Pair>
          </dl>
        )}
        {opened !== null && (
          <UnsavedInputsProvider inputs={inputs}>
            <AuditCheckSection auditLogId={opened.item.id} />
          </UnsavedInputsProvider>
        )}
      </AdminDialog>
      {leave.dialog}
    </WhenSettled>
  );
}

/** 상세 값 하나: 이름표와 사람이 읽는 값. 이름표로 바꾼 코드는 옆에 작게 보인다 */
function DetailValue({ detail }: { detail: AuditDetail }) {
  const t = useKaslAdminT();
  let value: ReactNode;
  if (detail.children.length > 0) {
    // 변경 전·후처럼 여러 항목으로 된 값: 항목마다 같은 이름표로 푼다
    value = (
      <dl className="border-line flex flex-col gap-1 border-s-2 ps-3">
        {detail.children.map((child) => (
          <DetailValue key={child.key} detail={child} />
        ))}
      </dl>
    );
  } else {
    const code = Array.isArray(detail.value)
      ? detail.value.join(', ')
      : counts(detail.value)
        ? Object.keys(detail.value).join(', ')
        : String(detail.value);
    value = <Coded code={detail.coded ? code : null}>{detail.text ?? t('kasl.audit.none')}</Coded>;
  }
  return (
    <div className="flex flex-col sm:flex-row sm:gap-2">
      <dt className="text-text-muted sm:min-w-32">
        <Coded code={detail.label === null ? null : detail.key}>{detail.label ?? detail.key}</Coded>
      </dt>
      <dd className="break-words">{value}</dd>
    </div>
  );
}

/** 이름 옆에 원래 코드를 작게 */
function Coded({ code, children }: { code: string | null; children: ReactNode }) {
  return (
    <>
      {children}
      {code !== null && (
        <>
          {' '}
          <span className="text-text-muted text-sm" lang="en">
            ({code})
          </span>
        </>
      )}
    </>
  );
}

function Pair({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex flex-col">
      <dt className="text-text-muted">{label}</dt>
      <dd className="break-words">{children}</dd>
    </div>
  );
}
