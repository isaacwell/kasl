import { useFocusAfterRender, useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { useShowFailure } from '../Failure.tsx';
import { type KaslAdminPlainKey, useKaslAdminT } from '../messages/index.ts';
import { useQueries, useQuery, useQueryClient } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { useId, useLayoutEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router';
import { apiKey } from '../../api/query.ts';
import type {
  ChildPrivacyCheck,
  PolicyDocumentSummary,
  PolicyKind,
  PolicyStatus,
  PrivacyPolicyGap,
} from '../../api/types.ts';
import { formatDate } from '../../i18n/format.ts';
import { REVIEW_ALERTS_URL } from '../review/review-api.ts';
import {
  InternalPlanOmissionPanel,
  useInternalPlanOmissionQuery,
} from '../review/InternalPlanOmission.tsx';
import { useLocale } from '../../i18n/react.tsx';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { Notice, useNotify } from '../Notice.tsx';
import { ErrorState, LoadingState, PageHeader, WhenSettled, useBodyShown } from '../parts.tsx';
import { StatusBadge, type Tone } from '../StatusBadge.tsx';
import {
  POLICY_CONTACTS_PATH,
  POLICY_CONTACTS_URL,
  POLICY_DOCUMENTS_URL,
  POLICY_KINDS_URL,
  enforcedVersion,
  forgetEnforced,
  policyDocumentPath,
  policyEnforcePath,
  policyListUrl,
  policyQuestionsPath,
  useSiteApi,
} from './site-api.ts';
import { type TermsAudience, termsText } from './terms-texts.ts';
import { DEFAULT_PAGE_SIZE, paginationOf, usePagingState } from '../paging.ts';

/** 버전의 상태 표시. 색만이 아니라 글자와 아이콘으로 알린다 (5.4.1) */
export const POLICY_STATUS = {
  DRAFT: { tone: 'neutral', label: 'kasl.policy.status.draft' },
  SCHEDULED: { tone: 'info', label: 'kasl.policy.status.scheduled' },
  CURRENT: { tone: 'success', label: 'kasl.policy.status.current' },
  ARCHIVED: { tone: 'neutral', label: 'kasl.policy.status.archived' },
} as const satisfies Record<PolicyStatus, { tone: Tone; label: string }>;

export const POLICY_KIND_LABEL = {
  PRIVACY_POLICY: 'kasl.policy.kind.privacy',
  INTERNAL_PLAN: 'kasl.policy.kind.plan',
  CHILD_PRIVACY: 'kasl.policy.kind.child',
  TERMS: 'kasl.policy.kind.terms',
} as const satisfies Record<PolicyKind, string>;

/** 중대한 변경의 배지. 이용약관은 시행할 때 답한 "회원(회원이 없는 사이트는 작성자)에게 불리한 변경"이다 */
export const policyMajorBadge = (kind: PolicyKind, audience: TermsAudience | null) =>
  kind === 'TERMS' ? termsText(audience).badge : 'kasl.policy.badge.major';

const POLICY_KIND_HELP = {
  PRIVACY_POLICY: 'kasl.policy.kind.privacy.help',
  INTERNAL_PLAN: 'kasl.policy.kind.plan.help',
  CHILD_PRIVACY: 'kasl.policy.kind.child.help',
} as const satisfies Record<Exclude<PolicyKind, 'TERMS'>, string>;

/**
 * 처리방침이 바뀌었거나 바뀔 예정일 때 아동용 안내도 맞는지 확인하라는 안내와 [확인함].
 * 아동용 안내의 새 버전을 처리방침의 시행일과 같은 날이나 그 전으로 예약·시행해도 사라진다.
 */
function ChildPrivacyCheckNotice({
  check,
  onConfirmed,
}: {
  check: ChildPrivacyCheck;
  /** 확인했다. 이 안내는 사라진다 */ onConfirmed: () => void;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useSiteApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const [busy, setBusy] = useState(false);
  const confirm = () => {
    if (busy) return;
    setBusy(true);
    api
      .confirmChildPrivacy()
      .then(
        (next) => {
          queryClient.setQueryData(apiKey(POLICY_KINDS_URL), next);
          void queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] });
          notify(t('kasl.policy.childCheck.done'));
          onConfirmed();
        },
        (error: unknown) => {
          showFailure(error);
          void queryClient.invalidateQueries({ queryKey: [POLICY_KINDS_URL] });
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };
  return (
    <div className="flex flex-col items-start gap-2" data-kasl-child-privacy-check="">
      <Notice tone="warning">
        {t(
          check.privacyStatus === 'SCHEDULED'
            ? 'kasl.policy.childCheck.scheduled'
            : 'kasl.policy.childCheck.changed',
          {
            version: check.privacyVersion,
            date: formatDate(check.privacyEffectiveFrom, locale),
          },
        )}
      </Notice>
      <Button aria-disabled={busy ? true : undefined} onClick={confirm}>
        {t('kasl.policy.childCheck.confirm')}
      </Button>
    </div>
  );
}

interface KindSectionProps {
  kind: PolicyKind;
  /** 아동용 안내에 보일 확인 안내. 확인할 것이 없거나 다른 종류면 없다 */
  check?: ChildPrivacyCheck | null;
  /** 구역의 제목. 없으면 종류의 이름이다 */
  heading?: string;
  /** 이용약관이 적용되는 사람. 이용약관의 구역만 주고, 아직 모르면 `null`이다 */
  termsAudience?: TermsAudience | null;
}

/**
 * 새 버전을 만드는 버튼의 설명. 지금 보이는 버튼만 설명한다: 시행 중인 버전이 없는 문서가 있으면 [초안 작성 도우미로 시작], 있는 문서가
 * 있으면 [새 버전 만들기]. 문서마다의 목록 첫 쪽과 같은 질의라 한 번만 부른다. 내부 관리계획을 생략해도 버튼은 그대로 있다
 */
export function PolicyCreateHelp({ kinds }: { kinds: readonly PolicyKind[] }) {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const lists = useQueries({
    queries: kinds.map((kind) => ({
      queryKey: apiKey(policyListUrl(kind, 1, DEFAULT_PAGE_SIZE)),
      queryFn: ({ signal }: { signal: AbortSignal }) =>
        api.policies(kind, 1, DEFAULT_PAGE_SIZE, signal),
    })),
  });
  // 초안이나 시행 예정인 버전이 있는 문서에는 만드는 버튼이 없다
  const open = lists.flatMap(({ data }) =>
    data === undefined ||
    data.items.some((item) => item.status === 'DRAFT' || item.status === 'SCHEDULED')
      ? []
      : [data.items.some((item) => item.status === 'CURRENT')],
  );
  return (
    <>
      {open.includes(false) && (
        <p className="text-text-muted">{t('kasl.policy.create.help.first')}</p>
      )}
      {open.includes(true) && <p className="text-text-muted">{t('kasl.policy.create.help')}</p>}
    </>
  );
}

/** 초안의 상태와 [수정]·[시행]. 채울 것이 남았으면 [수정]이 주 버튼이다. [시행]은 늘 눌리고, 채울 것이 있으면 시행 화면이 무엇인지 알린다 */
function DraftActions({ draft, kindLabel }: { draft: PolicyDocumentSummary; kindLabel: string }) {
  const t = useKaslAdminT();
  const { readiness, version } = draft;
  const blockers = readiness?.blockers ?? [];
  const ready = readiness !== null && blockers.length === 0;
  const values = { kind: kindLabel, version };
  return (
    <div className="flex flex-col gap-3" data-kasl-policy-draft-actions="">
      <p className="flex flex-wrap items-center gap-2">
        {t('kasl.policy.draft.exists', { version })}
        {ready && (
          <StatusBadge tone="success" wrap>
            {t('kasl.policy.draft.state.ready')}
          </StatusBadge>
        )}
        {blockers.map((blocker) => (
          <StatusBadge key={blocker} tone="warning" wrap>
            {blocker === 'PLACEHOLDERS'
              ? t('kasl.policy.draft.state.fillIns', { count: readiness?.placeholders ?? 0 })
              : t(DRAFT_BLOCKER[blocker])}
          </StatusBadge>
        ))}
      </p>
      <div className="flex flex-wrap gap-2">
        <LinkButton
          variant={ready ? 'secondary' : 'primary'}
          to={policyDocumentPath(draft.id, draft.kind)}
          aria-label={t('kasl.policy.draft.editOf', values)}
        >
          {t('kasl.policy.draft.edit')}
        </LinkButton>
        <LinkButton
          variant={ready ? 'primary' : 'secondary'}
          to={policyEnforcePath(draft.id, draft.kind)}
          aria-label={t('kasl.policy.draft.enforceOf', values)}
        >
          {t('kasl.policy.draft.enforce')}
        </LinkButton>
      </div>
    </div>
  );
}

const DRAFT_BLOCKER = {
  EMPTY_BODY: 'kasl.policy.draft.state.empty',
  OVERSEAS_ANSWERS: 'kasl.policy.draft.state.overseas',
} as const;

/** 달라진 설정의 이름을 몇 개까지 보일지. 나머지는 수로 알리고 상세에서 앞뒤 값과 함께 보인다 */
const CHANGED_SHOWN = 5;

/**
 * 고쳐야 하는 버전의 알림: 어느 문서가 왜 갱신 대상인지 목록에서 바로 보인다(대시보드의 할 일 "갱신"이 이 화면으로 온다). 앞뒤 값은 그 버전의
 * 상세에 있다
 */
function OutdatedNotice({
  target,
  draft,
  kindLabel,
}: {
  target: PolicyDocumentSummary;
  /** 작성 중인 초안. 있으면 새 버전을 만들지 않고 그 초안에 반영한다 */
  draft: PolicyDocumentSummary | undefined;
  kindLabel: string;
}) {
  const t = useKaslAdminT();
  const names = target.changedSettings;
  const rest = names.length - CHANGED_SHOWN;
  return (
    <div data-kasl-policy-list-outdated="">
      <Notice
        tone="warning"
        title={t('kasl.policy.list.outdated.title', { kind: kindLabel })}
        actions={
          <TextLink to={policyDocumentPath(target.id, target.kind)}>
            {t('kasl.policy.list.outdated.link', { version: target.version })}
          </TextLink>
        }
      >
        <p>{t('kasl.policy.list.outdated.names', { version: target.version })}</p>
        <ul className="list-disc ps-6">
          {names.slice(0, CHANGED_SHOWN).map((name) => (
            <li key={name}>{name}</li>
          ))}
          {rest > 0 && <li>{t('kasl.policy.list.outdated.rest', { count: rest })}</li>}
        </ul>
        <p>
          {target.status === 'SCHEDULED'
            ? t('kasl.policy.list.outdated.scheduled')
            : draft === undefined
              ? t('kasl.policy.list.outdated.current')
              : t('kasl.policy.list.outdated.draft', { version: draft.version })}
        </p>
      </Notice>
    </div>
  );
}

/** 종류 하나의 버전 목록과 새 초안 만들기 */
export function PolicyKindSection({
  kind,
  check = null,
  heading,
  termsAudience = null,
}: KindSectionProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useSiteApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const headingId = useId();
  const [headingRef, focusHeading] = useRemovedRowFocus<HTMLHeadingElement>();
  const paging = usePagingState();
  const [busy, setBusy] = useState(false);
  const list = useQuery({
    queryKey: apiKey(policyListUrl(kind, paging.page, paging.size)),
    queryFn: ({ signal }) => api.policies(kind, paging.page, paging.size, signal),
    placeholderData: (previous) => previous,
  });
  const kindLabel = t(POLICY_KIND_LABEL[kind]);
  // 시행 화면에서 시행하고 돌아왔으면 그 버전의 줄로 초점을 옮긴다: 상태가 바뀐 줄이 결과를 보여 준다. 첫 쪽에 없으면 구역 제목이다
  const shown = useBodyShown();
  const enforced = enforcedVersion(useLocation().state, kind);
  const enforcedRow = list.data?.items.find((item) => item.version === enforced)?.id;
  const loaded = list.data !== undefined;
  const focusedEnforced = useRef(false);
  const focusAfterRender = useFocusAfterRender();
  useLayoutEffect(() => {
    if (!shown || !loaded || enforced === null || focusedEnforced.current) return;
    focusedEnforced.current = true;
    forgetEnforced();
    // 화면 제목이 페이지 이동의 초점을 받은 다음에 옮긴다
    focusAfterRender(() => {
      const heading = headingRef.current;
      return enforcedRow === undefined
        ? heading
        : (heading?.parentElement?.querySelector<HTMLElement>(
            `[data-kasl-policy-version="${enforcedRow}"]`,
          ) ?? heading);
    });
  }, [shown, loaded, enforced, enforcedRow, headingRef, focusAfterRender]);
  // 내부 관리계획을 단서로 생략한다고 기록했으면 "시행 중인 버전 없음" 경고를 내지 않는다(생략 기록이 대신 보인다)
  const omission = useInternalPlanOmissionQuery();
  const omitted = kind === 'INTERNAL_PLAN' && (omission.data?.omission ?? null) !== null;

  /** 새 버전을 만들어 편집기로 연다: 시행 중인 버전의 복사(`PREVIOUS`)나 빈 본문(`BLANK`) */
  const create = (source: 'PREVIOUS' | 'BLANK') => {
    if (busy) return;
    setBusy(true);
    api
      .createPolicy({ kind, source })
      .then(
        async (created) => {
          await queryClient.invalidateQueries({ queryKey: [POLICY_DOCUMENTS_URL] });
          notify(
            t(source === 'BLANK' ? 'kasl.policy.created.blank' : 'kasl.policy.created.copy', {
              version: created.version,
            }),
            { keepOnNavigate: true },
          );
          void navigate(policyDocumentPath(created.id, kind));
        },
        (error: unknown) => {
          showFailure(error);
          void list.refetch();
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const day = (value: string | null) =>
    value === null ? t('kasl.policy.none') : formatDate(value, locale);

  let content;
  if (list.isPending) content = <LoadingState />;
  else if (list.isError) content = <ErrorState onRetry={() => void list.refetch()} />;
  else {
    const data = list.data;
    const current = data.items.find((item) => item.status === 'CURRENT');
    const pending = data.items.find(
      (item) => item.status === 'DRAFT' || item.status === 'SCHEDULED',
    );
    const scheduled = pending?.status === 'SCHEDULED' ? pending : undefined;
    const outdated = data.items.find((item) => item.changedSettings.length > 0);
    // 첫 쪽에 없으면(버전이 아주 많을 때) 진행 중인 버전이 있는지 모른다. 서버가 409로 막는다
    content = (
      <>
        {paging.page === 1 && current === undefined && !omitted && (
          // 시행을 예약했으면 할 일이 아니라 기다릴 것이다
          <Notice tone={scheduled === undefined ? 'warning' : 'info'}>
            {scheduled === undefined
              ? t('kasl.policy.noCurrent', { kind: kindLabel })
              : t('kasl.policy.noCurrent.scheduled', {
                  kind: kindLabel,
                  version: scheduled.version,
                  date: day(scheduled.effectiveFrom),
                })}
          </Notice>
        )}
        {outdated !== undefined && (
          <OutdatedNotice
            target={outdated}
            draft={pending?.status === 'DRAFT' ? pending : undefined}
            kindLabel={kindLabel}
          />
        )}
        {check !== null && <ChildPrivacyCheckNotice check={check} onConfirmed={focusHeading} />}
        {pending === undefined ? (
          <div className="flex flex-col gap-3">
            {/* 시행 중인 버전이 없으면 도우미로 시작하는 것이 주 버튼, 있으면 그 버전을 바탕으로 새 버전을 만드는 것이 주 버튼이다.
                빈 화면으로 시작하기는 늘 보조 버튼이다. 버튼의 설명은 문서마다 되풀이하지 않고 화면 위에 한 번만 둔다 */}
            <div className="flex flex-wrap gap-2">
              {current === undefined && (
                // 도우미를 열기만 한다: 초안은 도우미에서 저장할 때 만든다
                <LinkButton
                  variant="primary"
                  to={policyQuestionsPath(kind)}
                  aria-label={t('kasl.policy.create.assistantOf', { kind: kindLabel })}
                >
                  {t('kasl.policy.create.assistant')}
                </LinkButton>
              )}
              {current !== undefined && (
                <Button
                  variant="primary"
                  aria-disabled={busy ? true : undefined}
                  aria-label={t('kasl.policy.create.copyOf', { kind: kindLabel })}
                  onClick={() => {
                    create('PREVIOUS');
                  }}
                >
                  {t('kasl.policy.create.copy')}
                </Button>
              )}
              <Button
                aria-disabled={busy ? true : undefined}
                aria-label={t('kasl.policy.create.blankOf', { kind: kindLabel })}
                onClick={() => {
                  create('BLANK');
                }}
              >
                {t('kasl.policy.create.blank')}
              </Button>
            </div>
          </div>
        ) : pending.status === 'DRAFT' ? (
          <DraftActions draft={pending} kindLabel={kindLabel} />
        ) : (
          <p className="text-text-muted">
            {t('kasl.policy.pendingExists', { version: pending.version })}
          </p>
        )}
        {data.totalItems > 0 && (
          <DataTable<PolicyDocumentSummary>
            busy={list.isPlaceholderData}
            caption={t('kasl.policy.list.caption', { kind: kindLabel })}
            summary={t('kasl.policy.list.summary', { total: data.totalItems })}
            columns={[
              {
                id: 'version',
                header: t('kasl.policy.column.version'),
                rowHeader: true,
                cell: (item) => (
                  <TextLink
                    to={policyDocumentPath(item.id, kind)}
                    data-kasl-policy-version={item.id}
                  >
                    {t('kasl.policy.versionOf', { kind: kindLabel, version: item.version })}
                  </TextLink>
                ),
              },
              {
                id: 'status',
                nowrap: true,
                header: t('kasl.policy.column.status'),
                cell: (item) => (
                  <span className="flex flex-wrap items-center gap-2">
                    <StatusBadge tone={POLICY_STATUS[item.status].tone}>
                      {t(POLICY_STATUS[item.status].label)}
                    </StatusBadge>
                    {item.majorChange && (
                      <StatusBadge tone="warning">
                        {t(policyMajorBadge(item.kind, termsAudience))}
                      </StatusBadge>
                    )}
                    {item.changedSettings.length > 0 && (
                      <StatusBadge tone="warning">
                        {t('kasl.policy.list.outdated.badge')}
                      </StatusBadge>
                    )}
                  </span>
                ),
              },
              {
                id: 'effectiveFrom',
                nowrap: true,
                header: t('kasl.policy.column.effectiveFrom'),
                cell: (item) => day(item.effectiveFrom),
              },
              {
                id: 'effectiveTo',
                nowrap: true,
                header: t('kasl.policy.column.effectiveTo'),
                cell: (item) => day(item.effectiveTo),
              },
              {
                id: 'approval',
                header: t('kasl.policy.column.approval'),
                cell: (item) =>
                  item.approval === null
                    ? t('kasl.policy.none')
                    : t('kasl.policy.approval.summary', {
                        name: item.approval.name,
                        date: formatDate(`${item.approval.approvedOn}T00:00:00+09:00`, locale),
                      }),
              },
            ]}
            rows={data.items}
            getRowId={(item) => String(item.id)}
            getRowName={(item) =>
              t('kasl.policy.versionOf', { kind: kindLabel, version: item.version })
            }
            pagination={paginationOf(paging, data)}
          />
        )}
      </>
    );
  }

  return (
    <section
      aria-labelledby={headingId}
      // 구역 사이는 mb-10이고, 마지막 구역의 아래 여백은 본문 상자의 안쪽 여백과 겹쳐 빈 자리만 늘리므로 없앤다
      className="mb-10 flex flex-col gap-3 last:mb-0"
      data-kasl-policy-kind={kind}
    >
      <h2 ref={headingRef} id={headingId} className="text-xl font-bold">
        {heading ?? kindLabel}
      </h2>
      {(kind !== 'TERMS' || termsAudience !== null) && (
        <p className="text-text-muted">
          {t(kind === 'TERMS' ? termsText(termsAudience).kindHelp : POLICY_KIND_HELP[kind])}
        </p>
      )}
      {kind === 'INTERNAL_PLAN' && <InternalPlanOmissionPanel headingLevel={3} />}
      {content}
    </section>
  );
}

const MISSING_CONTACT_LABEL: Partial<Record<string, KaslAdminPlainKey>> = {
  processorName: 'kasl.policy.missingContacts.processorName',
  officerIdentity: 'kasl.policy.missingContacts.officerIdentity',
  officerContact: 'kasl.policy.missingContacts.officerContact',
};

const GAP_TEXT = {
  GUEST_COMMENTS: 'kasl.policy.gap.GUEST_COMMENTS',
  VISITOR_AI: 'kasl.policy.gap.VISITOR_AI',
} as const satisfies Record<PrivacyPolicyGap, KaslAdminPlainKey>;

/** 켠 기능을 시행 중인 처리방침이 다루지 않아 받지 않고 있다는 안내. 막힌 기능마다 한 줄이고, 푸는 방법은 같아 한 번만 적는다 */
function PrivacyGapNotice({ gaps }: { gaps: readonly PrivacyPolicyGap[] }) {
  const t = useKaslAdminT();
  if (gaps.length === 0) return null;
  return (
    <div className="mb-6 max-w-3xl" data-kasl-privacy-gaps="">
      <Notice tone="warning" title={t('kasl.policy.gap.title')}>
        <ul className="flex list-disc flex-col gap-1 ps-6">
          {gaps.map((gap) => (
            <li key={gap}>{t(GAP_TEXT[gap])}</li>
          ))}
        </ul>
        <p className="mt-2">{t('kasl.policy.gap.action')}</p>
      </Notice>
    </div>
  );
}

/**
 * 개인정보 처리방침과 아동용 개인정보 안내 (`/policy-documents`, 최고관리자). 내부 관리계획과 이용약관은 메뉴가 따로다.
 *
 * 종류마다 버전의 목록을 보이고 새 초안을 만든다. 보일 종류는 서버가 정한다(`/kinds`): 아동용 안내는 만 14세 미만 가입을 켠
 * 사이트에만 있다. 종류를 묻는 동안이나 실패했을 때도 처리방침은 늘 보인다. 버전 번호(`version`)는 종류 안에서 1부터 매긴 번호다.
 * 진행 중인 버전(초안이나 시행 예정)은 종류마다 하나라, 있으면 새로 만드는 버튼이 없다. 초안이면 그 상태(채울 것, 시행할 수 있음)와
 * [수정]·[시행]을 보인다: 초안의 화면은 고치기만 하고 시행은 여기의 [시행]으로 연 화면(`PolicyEnforcePage`)에서 한다.
 * 시행 중인 버전이 없으면 주 버튼은 [초안 작성 도우미로 시작]이다: 초안을 만들지 않고 도우미(`/policy-documents/questions`)만
 * 열며, 초안은 도우미의 [저장하고 초안 만들기]가 답으로 채워 만든다. 시행 중인 버전이 있으면 주 버튼은 [새 버전 만들기]로, 그 본문을 복사해 편집기로 연다. [빈 화면으로 시작]은 늘 보조 버튼이다.
 * 편집기의 [초안 작성 도우미]는 언제든 다시 연다.
 */
export function PolicyDocumentsPage() {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const kinds = useQuery({
    queryKey: apiKey(POLICY_KINDS_URL),
    queryFn: ({ signal }) => api.policyKinds(signal),
  });
  // 초안에 들어갈 사이트의 값(처리자 이름, 보호책임자, 열람 청구 부서). 비었으면 초안을 만들기 전에 먼저 채우라고 안내한다
  const contacts = useQuery({
    queryKey: apiKey(POLICY_CONTACTS_URL),
    queryFn: ({ signal }) => api.policyContacts(signal),
    retry: false,
  });
  // 초안에 작성할 자리로 남는 것은 법정 최소뿐이다: 판정은 서버의 것(`PolicyContacts.missingRequired`)
  const missing = contacts.data?.missingRequired ?? [];
  // 처리방침을 시행한 뒤에는 첫 작성 순서와 버튼 설명을 접는다. 처리방침 구역의 첫 쪽과 같은 질의라 한 번만 부른다
  const privacyPolicies = useQuery({
    queryKey: apiKey(policyListUrl('PRIVACY_POLICY', 1, DEFAULT_PAGE_SIZE)),
    queryFn: ({ signal }) => api.policies('PRIVACY_POLICY', 1, DEFAULT_PAGE_SIZE, signal),
  });
  const policyInForce =
    privacyPolicies.data?.items.some((item) => item.status === 'CURRENT') === true;
  // 내부 관리계획과 이용약관은 메뉴를 따로 둔다(`InternalPlanDocumentsPage`, `TermsDocumentsPage`)
  const list: PolicyKind[] = (kinds.data?.kinds ?? ['PRIVACY_POLICY']).filter(
    (kind) => kind === 'PRIVACY_POLICY' || kind === 'CHILD_PRIVACY',
  );
  const check = kinds.data?.childPrivacyCheck ?? null;
  // 주 조회 없이 종류마다 목록을 따로 받는다. 위 종류의 목록이 늦게 와서 불러오는 중이 표·버튼으로 늘거나 아동용 안내 구역이
  // 끼어들면 이미 보이던 아래 구역의 [새 버전 만들기] 등을 민다: 첫 응답이 모두 온 뒤 한 번에 보인다
  const settled = useFirstLoadsSettled(true);
  const guide = (
    <p>
      {t(
        list.includes('CHILD_PRIVACY')
          ? 'kasl.policy.guide.order.child'
          : 'kasl.policy.guide.order',
      )}
    </p>
  );
  const help = <PolicyCreateHelp kinds={list} />;
  return (
    <WhenSettled settled={settled}>
      <PageHeader title={t('kasl.policy.title')} description={t('kasl.policy.description')} />
      <PrivacyGapNotice gaps={kinds.data?.privacyGaps ?? []} />
      {/* 무엇부터 할지와 버튼의 뜻은 문서마다 같아 여기에 한 번만 둔다 */}
      <div className="mb-6 flex max-w-3xl flex-col gap-2" data-kasl-policy-guide="">
        {!policyInForce && guide}
        {missing.length > 0 && (
          <Notice
            tone="warning"
            actions={
              <TextLink to={POLICY_CONTACTS_PATH}>{t('kasl.policy.missingContacts.link')}</TextLink>
            }
          >
            <span data-kasl-policy-contacts-first="">
              {t('kasl.policy.contactsFirst', {
                items: missing
                  .flatMap((key) => {
                    const label = MISSING_CONTACT_LABEL[key];
                    return label === undefined ? [] : [t(label)];
                  })
                  .join(', '),
              })}
            </span>
          </Notice>
        )}
        {!policyInForce && help}
        {policyInForce && (
          <details className="border-line rounded-card border" data-kasl-policy-guide-folded="">
            <summary className="hover:kasl-overlay-fill rounded-card min-h-10 cursor-pointer px-4 py-2 font-medium">
              {t('kasl.policy.guide.show')}
            </summary>
            <div className="flex flex-col gap-2 px-4 pb-4">
              {guide}
              {help}
            </div>
          </details>
        )}
      </div>
      {list.map((kind) => (
        <PolicyKindSection
          key={kind}
          kind={kind}
          // 문서가 하나뿐이면 구역 이름이 화면 제목을 되풀이하지 않게 한다
          {...(list.length === 1 ? { heading: t('kasl.policy.versions') } : {})}
          {...(kind === 'CHILD_PRIVACY' ? { check } : {})}
        />
      ))}
    </WhenSettled>
  );
}
