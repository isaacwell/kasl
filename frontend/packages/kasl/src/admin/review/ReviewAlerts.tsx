import { EXPOSURE_PATH } from '../exposure/exposure-api.ts';
import { PRIVACY_INCIDENTS_PATH } from '../privacy/incidents-api.ts';
import { PRIVACY_PROVISIONS_PATH } from '../privacy/provisions-api.ts';
import { PRIVACY_REQUESTS_PATH } from '../privacy/requests-api.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { useEffect, useId, useRef, useState } from 'react';
import type { OperatorTaskView, ReviewAlertView } from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { formatDate, formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ACCESS_RULES_PATH } from '../access/access-api.ts';
import { AUDIT_EXPLANATIONS_PATH, AUDIT_SEALS_PATH } from '../audit/audit-api.ts';
import { FORMS_PATH } from '../forms/forms-api.ts';
import { RETENTION_HOLDS_PATH } from '../retention/retention-api.ts';
import {
  ACCESSIBILITY_MARK_PATH,
  BUSINESS_INFO_PATH,
  INTERNAL_PLAN_DOCUMENTS_PATH,
  INTERNAL_PLAN_PATH,
  LEGAL_PROFILE_PATH,
  POLICY_DOCUMENTS_PATH,
  TERMS_DOCUMENTS_PATH,
  SETTINGS_PATH,
  SETTING_GROUPS,
  settingsTabPath,
} from '../site/site-api.ts';
import { useAuth, useMe } from '../auth/AuthProvider.tsx';
import { type AdminNavEntry, useAdminNav } from '../AdminLayout.tsx';
import { hasFeature } from '../auth/permissions.ts';
import { Button, LinkButton } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { Notice } from '../Notice.tsx';
import { ErrorState } from '../parts.tsx';
import { WarningIcon } from '../icons.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import { instantToKst } from '../content/kst.ts';
import { VisuallyHidden } from '../../headless/a11y/VisuallyHidden.tsx';
import {
  ACCESS_REVIEW_PATH,
  ACCOUNT_REVIEW_PATH,
  BLOCKED_SCHEDULES_URL,
  DORMANT_ACCOUNTS_PATH,
  FEATURE_REVIEWS,
  HOLIDAYS_PATH,
  IMAGE_DESCRIPTIONS_PATH,
  IMAGE_SLOT_CHANGES_URL,
  MENU_ALERTS_URL,
  OPERATOR_TASKS_URL,
  PLAN_REVIEW_FORM_PATH,
  PLAN_REVIEW_PATH,
  USAGE_NOTICES_PATH,
  PRIVACY_TRAINING_NEW_PATH,
  REVIEW_ALERTS_URL,
  useReviewApi,
} from './review-api.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { useLawBasis } from '../legal-basis.ts';

/**
 * 알림의 `link` 값 → 바로 갈 화면.
 * 따로 화면이 없는 것(악성프로그램 검사)과 대시보드 안의 목록(예약 공개 실패, 이미지 슬롯)은 링크를 그리지 않는다.
 */
const LINK_PATH: Readonly<Record<string, string>> = {
  'access-review': ACCESS_REVIEW_PATH,
  'account-review': ACCOUNT_REVIEW_PATH,
  'dormant-accounts': DORMANT_ACCOUNTS_PATH,
  'plan-review': PLAN_REVIEW_PATH,
  'plan-review-form': PLAN_REVIEW_FORM_PATH,
  // 교육을 기록하는 화면으로 바로 간다(현황과 교육 일정은 그 화면의 부모 화면)
  'privacy-training': PRIVACY_TRAINING_NEW_PATH,
  roles: '/roles',
  'access-rules': ACCESS_RULES_PATH,
  'policy-documents': POLICY_DOCUMENTS_PATH,
  // 시행 중인 내부 관리계획이 없거나 갱신이 필요함: 작성하고 시행하는 화면
  'internal-plan-documents': INTERNAL_PLAN_DOCUMENTS_PATH,
  // 시행 중인 이용약관이 없음: 회원 모듈이 있고 가입을 받는 사이트에만 온다
  'terms-documents': TERMS_DOCUMENTS_PATH,
  // 새로 시행된 내부 관리계획 읽기: 관리자 한 사람의 알림이라 최고관리자가 아니어도 온다
  'internal-plan': INTERNAL_PLAN_PATH,
  // 사유 확인(소명) 요청: 요청받은 관리자 한 사람의 할 일이라 최고관리자가 아니어도 온다
  'audit-explanations': AUDIT_EXPLANATIONS_PATH,
  // 감사 로그 봉인의 마지막 검증 결과가 다름: 최고관리자에게만 온다
  'audit-seals': AUDIT_SEALS_PATH,
  // 해마다의 공휴일 확인: 근무 시간 외 판정의 휴일 화면
  holidays: HOLIDAYS_PATH,
  // 다른 관리자에게 맡긴 이미지 설명: 그 글을 고칠 수 있는 관리자에게도 온다
  'image-descriptions': IMAGE_DESCRIPTIONS_PATH,
  'site-settings': SETTINGS_PATH,
  forms: FORMS_PATH,
  'retention-holds': RETENTION_HOLDS_PATH,
  // 개인정보 기록: 정보주체 요구의 기한, 유출 사고의 통지·신고
  'privacy-requests': PRIVACY_REQUESTS_PATH,
  // 개인정보 노출 점검의 처리 전 확실 등급
  exposure: EXPOSURE_PATH,
  'privacy-incidents': PRIVACY_INCIDENTS_PATH,
  'privacy-provisions': PRIVACY_PROVISIONS_PATH,
  // 개인정보 이용·제공 내역 통지: 올해의 답과 통지 기록
  'usage-notices': USAGE_NOTICES_PATH,
  // 기관의 법적 성격: 영리 기관인데 정보통신서비스 제공자가 아니라고 답한 것
  'legal-profile': LEGAL_PROFILE_PATH,
  'accessibility-mark': ACCESSIBILITY_MARK_PATH,
  // 파는 사이트의 비어 있는 사업자 정보
  'business-info': BUSINESS_INFO_PATH,
  // 선택 모듈(회원, AI)의 화면. 모듈을 넣지 않은 사이트에는 이 알림이 오지 않는다
  members: '/members',
  reports: '/reports',
  // 기관 등의 요청과 저작권 게시중단
  'legal-requests': '/legal-requests',
  // 승인을 기다리는 댓글: 댓글 목록은 처음에 승인 대기를 보인다
  comments: '/comments',
  // 대시보드 "이번 주" 숫자의 댓글: 상태와 상관없이 센 수라 모든 댓글을 보인다
  'comments-all': '/comments?status=all',
  // `ai-quota` 알림 (`@isaacwell/kasl/ai/admin`의 사용량 화면)
  'ai-usage': '/ai/usage',
};

/**
 * 같은 화면이라도 알림 종류에 맞는 자리로 바로 가는 것. 사이트 설정은 그 설정이 든 탭으로 간다
 */
const KIND_PATH: Readonly<Record<string, string>> = {
  'ai-crawlers-edge-pending': settingsTabPath(SETTING_GROUPS.search),
  'ai-paused': settingsTabPath(SETTING_GROUPS.ai),
  'ai-visitor-site-limit': settingsTabPath(SETTING_GROUPS.ai),
  // 저작권 게시중단의 수령인
  'copyright-agent-unset': settingsTabPath('copyright'),
};

/** 할 일 목록에서 처음에 보이는 줄 수. 나머지는 [모두 보기]로 편다. 법정 기한이 있는 일은 이보다 많아도 모두 보인다 */
export const TODO_LIMIT = 5;

/**
 * 법이 처리 기한을 정한 할 일(정보주체 요구 10일, 유출 통지·신고 72시간·24시간, 신고의 지체 없는 조치와 결과 통지 14일, 기관 요청의 법정 기한,
 * 저작권 재개 판단). 맨 앞에 기한이 가까운 순으로 두고 접힘에 넣지 않는다(데이터가 쌓이면
 * 앞의 5건 밖으로 밀려 기한을 넘길 수 있다). 서버가 주는 기한(`dueOn`)이 없는 것은 그 뒤에 서버 순서대로 둔다
 */
const LEGAL_DEADLINE_KINDS: readonly string[] = [
  'privacy-request-due',
  'privacy-request-online-new',
  'privacy-incident-notice-due',
  'privacy-incident-report-pending',
  'privacy-incident-intrusion-report-pending',
  'report-urgent',
  'report-auto-block-skipped',
  'report-open',
  'report-overdue',
  'report-notice-due',
  'report-measure-expired',
  'legal-request-due',
  'legal-request-election-delete',
  'legal-request-election-restored',
  'copyright-resume-restored',
  'legal-request-hold-restored',
  'retention-hold-restored',
  'copyright-resume-decision-due',
  'copyright-resume-tomorrow',
];

/**
 * 할 일이 접힘에 들지 않고 늘 보이는지(법정 기한). 공개 전 준비는 할 일이 아니라 대시보드의 "사이트 공개 준비"가 맡는다(서버가
 * 그 알림을 최고관리자의 할 일에서 뺀다)
 */
export function isPinnedTodo(alert: Pick<ReviewAlertView, 'kind'>): boolean {
  return LEGAL_DEADLINE_KINDS.includes(alert.kind);
}

/**
 * 할 일의 순서를 정하는 곳은 여기 하나다: ① 법정 기한이 있는 일을 기한이 가까운 순(기한이 없으면 뒤)으로 ② 나머지는 서버가 준
 * 순서 그대로. 같은 자리끼리는 서버 순서를 지킨다(정렬이 안정적이다). 공개 전 준비의 차례는 서버가 정한다(사이트 공개 준비)
 */
export function todoOrder(alerts: readonly ReviewAlertView[]): ReviewAlertView[] {
  const group = (alert: ReviewAlertView) => (LEGAL_DEADLINE_KINDS.includes(alert.kind) ? 0 : 1);
  return [...alerts].sort((a, b) => {
    const byGroup = group(a) - group(b);
    if (byGroup !== 0 || !LEGAL_DEADLINE_KINDS.includes(a.kind)) return byGroup;
    if (a.dueOn === b.dueOn) return 0;
    if (a.dueOn === null) return 1;
    if (b.dueOn === null) return -1;
    return a.dueOn < b.dueOn ? -1 : 1;
  });
}

/**
 * 접힌 상태에서 보일 할 일: 늘 보이는 것(법정 기한)은 모두, 나머지는 합쳐 `TODO_LIMIT`줄이 될 때까지. `ordered`는 `todoOrder`의 결과다
 */
export function collapsedTodos(ordered: readonly ReviewAlertView[]): ReviewAlertView[] {
  const pinned = ordered.filter(isPinnedTodo).length;
  const room = Math.max(TODO_LIMIT - pinned, 0);
  let others = 0;
  return ordered.filter((alert) => {
    if (isPinnedTodo(alert)) return true;
    others += 1;
    return others <= room;
  });
}

/** 서버가 푼 글이 아니라 종류만으로 대시보드의 다른 안내와 겹치는 알림. 따로 그리는 안내가 있어 여기서는 뺀다 */
const SHOWN_ELSEWHERE: readonly string[] = ['unassigned-menus'];

// 다시 시도는 전역 기본값(연결 문제와 5xx만 한 번 더)을 따른다: 한 번의 실패로 할 일이 비어 보이지 않게
const DASHBOARD_QUERY = {
  refetchOnWindowFocus: false,
  refetchOnReconnect: false,
} as const;

const STORAGE_PREFIX = 'kasl-review-alerts-later:';
/** 이번 로그인에서 처음 본 할 일의 종류. 진행 정도("N건 중 M건 처리")의 기준이다 */
const START_PREFIX = 'kasl-dashboard-start:';

/** 기한이 이만큼(일) 안에 들거나 지난 할 일을 "기한 임박"으로 센다 */
export const DUE_SOON_DAYS = 7;

/** 대시보드의 할 일 구역 제목의 id. 요약의 숫자 카드가 이리로 잇는다 */
export const TODO_SECTION_ID = 'kasl-review-alerts';

/**
 * 대시보드가 보일 할 일(점검 알림): 최고관리자는 모든 점검 알림, 다른 관리자는 자기가 볼 수 있는 메뉴의 알림.
 * 요약의 숫자 카드와 할 일 목록이 같은 질의를 쓴다(한 번만 부른다).
 */
export function useDashboardAlerts(): ReviewAlertView[] | undefined {
  return useDashboardAlertsQuery().data;
}

/** `useDashboardAlerts`와 같은 질의에 실패 상태와 다시 부르기를 더한 것. 실패를 "할 일 없음"으로 보이지 않을 때 쓴다 */
export function useDashboardAlertsQuery(): {
  data: ReviewAlertView[] | undefined;
  isError: boolean;
  error: unknown;
  refetch: () => void;
} {
  const me = useMe();
  const api = useReviewApi();
  const superAdmin = hasFeature(me, FEATURE_REVIEWS);
  const alerts = useQuery({
    queryKey: [superAdmin ? REVIEW_ALERTS_URL : MENU_ALERTS_URL],
    queryFn: ({ signal }) => (superAdmin ? api.alerts(signal) : api.menuAlerts(signal)),
    ...DASHBOARD_QUERY,
  });
  return {
    data: alerts.data?.filter((alert) => !SHOWN_ELSEWHERE.includes(alert.kind)),
    isError: alerts.isError,
    error: alerts.error,
    refetch: () => void alerts.refetch(),
  };
}

/** 기한이 `DUE_SOON_DAYS`일 안에 들거나 이미 지난 할 일인지. 날짜는 한국 시간이다 */
export function isDueSoon(alert: ReviewAlertView, now: number = Date.now()): boolean {
  if (alert.dueOn === null) return false;
  return alert.dueOn <= instantToKst(now + DUE_SOON_DAYS * 24 * 60 * 60 * 1000).date;
}

/** 알림의 `link` 값: 알림의 메뉴(`menu`)를 가진 메뉴 항목의 화면으로 간다(꺼진 언어의 글). 주소는 사이트의 메뉴가 정한다 */
export const MENU_LIST_LINK = 'menu-list';

/**
 * 알림의 `link`·종류로 갈 화면. 없으면 undefined.
 * `menu-list`는 보이는 메뉴 항목(`nav`)에서 알림의 메뉴를 가진 항목을 찾는다(그 메뉴를 볼 수 없으면 링크가 없다)
 */
export function alertPath(
  alert: Pick<ReviewAlertView, 'kind' | 'link' | 'menu'>,
  nav: readonly AdminNavEntry[] = [],
): string | undefined {
  if (alert.link === null) return undefined;
  if (alert.link === MENU_LIST_LINK) {
    return alert.menu === null ? undefined : nav.find((item) => item.menu === alert.menu)?.to;
  }
  return KIND_PATH[alert.kind] ?? LINK_PATH[alert.link];
}

/** 대시보드 숫자(이번 주)의 `link` 값 → 화면. 없으면 undefined */
export function dashboardLinkPath(link: string): string | undefined {
  return LINK_PATH[link];
}

function readStart(loginAt: string): string[] | null {
  try {
    const raw = sessionStorage.getItem(START_PREFIX + loginAt);
    if (raw === null) return null;
    const parsed: unknown = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed.filter((kind) => typeof kind === 'string') : null;
  } catch {
    return null;
  }
}

function writeStart(loginAt: string, kinds: readonly string[]): void {
  try {
    for (let index = sessionStorage.length - 1; index >= 0; index -= 1) {
      const key = sessionStorage.key(index);
      if (key?.startsWith(START_PREFIX) === true) sessionStorage.removeItem(key);
    }
    sessionStorage.setItem(START_PREFIX + loginAt, JSON.stringify(kinds));
  } catch {
    // 저장소를 쓸 수 없으면 이 화면을 연 동안만 센다
  }
}

/** "나중에"로 숨긴 알림의 종류. 이번 로그인(세션의 로그인 시각) 동안만 기억한다: 서버에는 상태가 없다 */
function readLater(loginAt: string): string[] {
  try {
    const raw: unknown = JSON.parse(sessionStorage.getItem(STORAGE_PREFIX + loginAt) ?? '[]');
    return Array.isArray(raw) ? raw.filter((kind) => typeof kind === 'string') : [];
  } catch {
    return [];
  }
}

function writeLater(loginAt: string, kinds: readonly string[]): void {
  try {
    for (let index = sessionStorage.length - 1; index >= 0; index -= 1) {
      const key = sessionStorage.key(index);
      if (key?.startsWith(STORAGE_PREFIX) === true) sessionStorage.removeItem(key);
    }
    sessionStorage.setItem(STORAGE_PREFIX + loginAt, JSON.stringify(kinds));
  } catch {
    // 저장소를 쓸 수 없으면 이 화면에서만 숨긴다
  }
}

/**
 * 할 일. 대시보드에 지금 필요한 점검과 처리 기한을 **한 목록에 모아** 보인다.
 * 처음부터 배치 안에 있는 자리이고 저절로 뜨는 창이 아니다 (KWCAG 7.2.1, 심사 오류 26-2).
 *
 * 최고관리자가 아닌 관리자에게는 같은 구역에 **자기가 볼 수 있는 메뉴의 알림**만 보인다(신고 담당자의 신고 처리 기한처럼
 * 알림의 종류가 메뉴를 정한 것). 최고관리자는 그 알림도 모두 보므로 따로 부르지 않는다.
 *
 * - 앞의 `TODO_LIMIT`줄만 보이고 나머지는 [모두 보기]로 편다(`aria-expanded`). 법정 기한이 있는 일은 접지 않는다(`collapsedTodos`).
 * - 이번 로그인에서 처음 본 할 일 가운데 처리해 사라진 것을 세어 진행 정도를 보인다(`<progress>`와 글자). 서버에는 상태가 없다.
 * - 알림마다 [지금 처리](바로 갈 화면이 있을 때)와 [나중에]를 둔다. [나중에]는 이번 로그인 동안만 숨긴다.
 *   숨기면 누른 버튼이 사라지므로 초점을 구역의 제목으로 옮기고 결과를 알린다.
 * - 기한이 `DUE_SOON_DAYS`일 안이거나 지난 것은 "기한 임박" 글자를 붙인다(색만으로 전하지 않는다).
 */
export function ReviewAlerts() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const me = useMe();
  const loginAt = me.session.loginAt;
  const [later, setLater] = useState(() => ({ loginAt, kinds: readLater(loginAt) }));
  if (later.loginAt !== loginAt) setLater({ loginAt, kinds: readLater(loginAt) });
  const [start, setStart] = useState(() => ({ loginAt, kinds: readStart(loginAt) }));
  if (start.loginAt !== loginAt) setStart({ loginAt, kinds: readStart(loginAt) });
  const [expanded, setExpanded] = useState(false);
  const headingRef = useRef<HTMLHeadingElement>(null);
  const listId = useId();
  const query = useDashboardAlertsQuery();
  const all = query.data;
  const nav = useAdminNav();
  // 이번 로그인에서 처음 본 할 일을 기억한다(그 뒤에 처리한 것을 센다)
  if (all !== undefined && start.kinds === null) {
    setStart({ loginAt, kinds: [...new Set(all.map((alert) => alert.kind))] });
  }
  useEffect(() => {
    if (start.kinds !== null) writeStart(start.loginAt, start.kinds);
  }, [start]);
  if (all === undefined) {
    // 실패하면 구역을 숨기지 않고 알린다: 할 일이 없는 것으로 읽히면 처리 기한을 놓친다
    if (!query.isError) return null;
    return (
      <section aria-labelledby={TODO_SECTION_ID} className="mb-8 flex flex-col gap-3">
        <h2 id={TODO_SECTION_ID} ref={headingRef} tabIndex={-1} className="text-xl font-bold">
          {t('kasl.review.alerts.title')}
        </h2>
        <ErrorState
          title={t('kasl.review.alerts.failed')}
          error={query.error}
          onRetry={query.refetch}
        />
      </section>
    );
  }
  const kinds = new Set(all.map((alert) => alert.kind));
  const initial = start.kinds ?? [];
  // 한 종류의 할 일이 여러 개여도 하나로 센다. 그 뒤에 새로 생긴 종류는 처음 본 것이 아니므로 넣지 않는다
  const total = initial.length;
  const done = initial.filter((kind) => !kinds.has(kind)).length;
  if (all.length === 0 && done === 0) return null;
  const ordered = todoOrder(all);
  const shown = ordered.filter((alert) => !later.kinds.includes(alert.kind));
  const hidden = all.length - shown.length;
  const collapsed = collapsedTodos(shown);
  const visible = expanded ? shown : collapsed;

  const postpone = (alert: ReviewAlertView) => {
    const next = [...later.kinds, alert.kind];
    setLater({ loginAt, kinds: next });
    writeLater(loginAt, next);
    announce(t('kasl.review.alerts.postponed', { label: alert.label }));
    if (headingRef.current !== null) focusByCode(headingRef.current);
  };
  const showAgain = () => {
    setLater({ loginAt, kinds: [] });
    writeLater(loginAt, []);
    announce(t('kasl.review.alerts.restored'));
    if (headingRef.current !== null) focusByCode(headingRef.current);
  };

  return (
    <section aria-labelledby={TODO_SECTION_ID} className="mb-8 flex flex-col gap-3">
      <h2 id={TODO_SECTION_ID} ref={headingRef} tabIndex={-1} className="text-xl font-bold">
        {t('kasl.review.alerts.title')}
      </h2>
      {done > 0 && (
        <p className="flex flex-wrap items-center gap-3" data-kasl-todo-progress="">
          <progress
            value={done}
            max={total}
            className="kasl-progress"
            aria-label={t('kasl.review.alerts.progressLabel')}
          />
          <span>{t('kasl.review.alerts.progress', { total, done })}</span>
        </p>
      )}
      {all.length === 0 && <p>{t('kasl.review.alerts.allDone')}</p>}
      {visible.length > 0 && (
        // 알림을 상자 하나에 줄로 모은다: 같은 색 상자가 줄줄이 이어지는 피로를 줄인다.
        // 뜻은 아이콘 모양과 화면 낭독기용 글자("주의:")로도 전한다 (KWCAG 5.4.1, 알림 상자 `Notice`와 같다)
        <ul
          id={listId}
          className="border-line rounded-card divide-line bg-surface flex flex-col divide-y border"
        >
          {visible.map((alert) => {
            // 갈 화면이 없는 알림(서버 작업 문제)은 link가 null이고 할 일을 글에 적는다
            const path = alertPath(alert, nav);
            const soon = isDueSoon(alert);
            // 한 종류가 대상마다 여러 개일 수 있다(폼마다의 처리하지 않은 제출): 글까지 묶어 구별한다
            return (
              <li
                key={`${alert.kind}:${alert.message}`}
                className="flex flex-wrap items-start gap-x-3 gap-y-2 p-4 md:flex-nowrap"
              >
                <WarningIcon className="text-warning mt-0.5 size-6 shrink-0" />
                <p className="min-w-0 flex-1">
                  <VisuallyHidden>{`${t('kasl.tone.warning')}: `}</VisuallyHidden>
                  <strong className="block">
                    {alert.count === null
                      ? alert.label
                      : t('kasl.review.alerts.labelCount', {
                          label: alert.label,
                          count: alert.count,
                        })}
                  </strong>
                  <span className="text-text-muted">
                    {alert.message}
                    {alert.dueOn !== null &&
                      ` ${t('kasl.review.alerts.dueOn', {
                        date: formatDate(`${alert.dueOn}T00:00:00+09:00`, locale),
                      })}`}
                  </span>
                  {soon && (
                    <span className="mt-1 block">
                      <StatusBadge tone="warning">{t('kasl.review.alerts.dueSoon')}</StatusBadge>
                    </span>
                  )}
                </p>
                <div className="flex shrink-0 flex-wrap gap-2 max-md:w-full max-md:ps-9">
                  {path !== undefined && (
                    <LinkButton
                      to={path}
                      size="sm"
                      variant="primary"
                      aria-label={t('kasl.review.alerts.goOf', { label: alert.label })}
                    >
                      {t('kasl.review.alerts.go')}
                    </LinkButton>
                  )}
                  <Button
                    size="sm"
                    aria-label={t('kasl.review.alerts.laterOf', { label: alert.label })}
                    onClick={() => {
                      postpone(alert);
                    }}
                  >
                    {t('kasl.review.alerts.later')}
                  </Button>
                </div>
              </li>
            );
          })}
        </ul>
      )}
      {shown.length > collapsed.length && (
        <p>
          <Button
            size="sm"
            aria-expanded={expanded}
            aria-controls={listId}
            onClick={() => {
              setExpanded(!expanded);
            }}
          >
            {expanded
              ? t('kasl.review.alerts.showLess', { count: collapsed.length })
              : t('kasl.review.alerts.showAll', { count: shown.length })}
          </Button>
        </p>
      )}
      {hidden > 0 && (
        <p className="flex flex-wrap items-center gap-2">
          {t('kasl.review.alerts.hidden', { count: hidden })}
          <Button size="sm" onClick={showAgain}>
            {t('kasl.review.alerts.showAgain')}
          </Button>
        </p>
      )}
    </section>
  );
}

/**
 * 예약 시각이 됐지만 공개하지 못한 글. 로그인한 누구에게나, 자기가 볼 수 있는 메뉴의 글만 온다.
 * 설명이 없는 이미지 때문에 막힌 것이므로 이미지 수를 함께 적는다. 글의 편집 화면 주소는 사이트마다 달라 링크는 걸지 않는다.
 */
export function BlockedSchedules() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const { me } = useAuth();
  const api = useReviewApi();
  const blocked = useQuery({
    queryKey: [BLOCKED_SCHEDULES_URL],
    queryFn: ({ signal }) => api.blockedSchedules(signal),
    enabled: me !== null,
    ...DASHBOARD_QUERY,
  });
  if (blocked.data === undefined || blocked.data.length === 0) return null;
  return (
    <section aria-label={t('kasl.review.blocked.title')} className="mb-6">
      <Notice tone="warning" title={t('kasl.review.blocked.title')}>
        {t('kasl.review.blocked.body')}
      </Notice>
      <ul className="mt-2 list-disc ps-6">
        {blocked.data.map((item) => (
          <li key={`${item.type}:${item.id}`}>
            {/* 글이 그사이 없어졌으면 제목이 없다: 종류와 번호만 적는다 */}
            {t(
              item.title === null ? 'kasl.review.blocked.item' : 'kasl.review.blocked.itemTitled',
              {
                typeName: item.typeLabel,
                title: item.title ?? '',
                id: item.id,
                at: formatDateTime(item.failedAt, locale),
                images: item.imageCount,
              },
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}

/** 정의가 바뀐 이미지 슬롯. 최고관리자에게만 보인다. 사본을 다시 만드는 것은 운영자의 서버 명령이다 */
export function ImageSlotChanges() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const { me } = useAuth();
  const api = useReviewApi();
  const allowed = hasFeature(me, FEATURE_REVIEWS);
  const changes = useQuery({
    queryKey: [IMAGE_SLOT_CHANGES_URL],
    queryFn: ({ signal }) => api.imageSlotChanges(signal),
    enabled: allowed,
    ...DASHBOARD_QUERY,
  });
  if (!allowed || changes.data === undefined || changes.data.length === 0) return null;
  return (
    <section aria-label={t('kasl.review.slots.title')} className="mb-6">
      <Notice tone="info" title={t('kasl.review.slots.title')}>
        {t('kasl.review.slots.body')}
      </Notice>
      <ul className="mt-2 list-disc ps-6">
        {changes.data.map((change) => (
          <li key={change.slot}>
            {t('kasl.review.slots.item', {
              slot: change.slot,
              at: formatDateTime(change.changedAt, locale),
            })}
          </li>
        ))}
      </ul>
    </section>
  );
}

/** 운영자 정기 작업의 결과 칸 글 */
function operatorResultKey(
  task: OperatorTaskView,
):
  | 'kasl.review.operatorTasks.result.ok'
  | 'kasl.review.operatorTasks.result.failed'
  | 'kasl.review.operatorTasks.result.unreadable'
  | 'kasl.review.operatorTasks.result.none' {
  if (task.result === 'OK') return 'kasl.review.operatorTasks.result.ok';
  if (task.result === 'FAILED' || task.result === 'REJECTED') {
    return 'kasl.review.operatorTasks.result.failed';
  }
  if (task.problem === 'UNREADABLE') return 'kasl.review.operatorTasks.result.unreadable';
  return 'kasl.review.operatorTasks.result.none';
}

/**
 * 기록이 아직 없어 다음 기한이 "기록이 없음을 처음 확인한 날 + 한 주기"인지(서버 `OperatorTasks`). 그 날은 첫 기한이라고 밝힌다.
 * 결과를 읽을 수 없는 것(UNREADABLE)은 기록이 있었던 것이라 뺀다
 */
function firstDue(task: OperatorTaskView): boolean {
  return task.lastDoneAt === null && (task.problem === null || task.problem === 'MISSING');
}

/**
 * 운영자 정기 작업. 최고관리자에게 서버 운영 담당자의 매월 서버 접속기록 점검과 매년 복원 연습의
 * 마지막 실시일과 다음 기한을 보인다. 운영 담당자가 서버에서 결과를 적으면(`kasl-status record`) 서버 작업 결과 파일로 남고
 * 앱이 읽는다. 밀린 것은 할 일에도 나온다. 결과 파일 폴더가 없는 구성(개발)에서는 목록이 비어 그리지 않는다.
 * 대시보드 아래쪽에 한 줄 상태와 접힌 표로 보인다. 확인할 것이 있으면 표를 펴 둔다.
 */
export function OperatorTasks() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const { me } = useAuth();
  const api = useReviewApi();
  const allowed = hasFeature(me, FEATURE_REVIEWS);
  const tasks = useQuery({
    queryKey: [OPERATOR_TASKS_URL],
    queryFn: ({ signal }) => api.operatorTasks(signal),
    enabled: allowed,
    ...DASHBOARD_QUERY,
  });
  if (!allowed || tasks.data === undefined || tasks.data.length === 0) return null;
  // 다음 기한은 그 시각 "전까지"다. 날짜로는 그 앞의 날(그날 끝까지)로 보인다
  const dueDay = (at: string) => formatDate(new Date(Date.parse(at) - 1000).toISOString(), locale);
  const problems = tasks.data.filter((row) => row.problemLabel !== null).length;
  return (
    <section aria-labelledby="kasl-operator-tasks" className="mb-6 flex flex-col gap-2">
      <h2 id="kasl-operator-tasks" className="text-xl font-bold">
        {t('kasl.review.operatorTasks.title')}
      </h2>
      <p>
        {problems === 0
          ? t('kasl.review.operatorTasks.status.ok')
          : t('kasl.review.operatorTasks.status.problem', { count: problems })}
      </p>
      {/* 자주 볼 것이 아니라 기본으로 접는다. 확인할 것이 있으면 펴 둔다 */}
      <details open={problems > 0} className="border-line rounded-card border">
        <summary className="hover:kasl-overlay-fill rounded-card min-h-10 cursor-pointer px-4 py-2 font-medium">
          {t('kasl.review.operatorTasks.details')}
        </summary>
        <div className="flex flex-col gap-2 px-4 pb-4">
          <HelpParagraph
            className="max-w-3xl"
            subject={t('kasl.review.operatorTasks.title')}
            moreHelp={t('kasl.review.operatorTasks.description.more')}
            basis={lawBasis(
              'safetyStandard',
              t('kasl.review.operatorTasks.description.basis.article'),
              t('kasl.review.operatorTasks.description.basis.summary'),
            )}
          >
            {t('kasl.review.operatorTasks.description')}
          </HelpParagraph>
          <DataTable
            caption={t('kasl.review.operatorTasks.title')}
            captionHidden
            columns={[
              {
                id: 'task',
                header: t('kasl.review.operatorTasks.column.task'),
                rowHeader: true,
                cell: (row) => row.label,
              },
              {
                id: 'last',
                header: t('kasl.review.operatorTasks.column.last'),
                nowrap: true,
                cell: (row) =>
                  row.lastDoneAt === null
                    ? t('kasl.review.operatorTasks.result.none')
                    : formatDate(row.lastDoneAt, locale),
              },
              {
                id: 'result',
                header: t('kasl.review.operatorTasks.column.result'),
                nowrap: true,
                cell: (row) => t(operatorResultKey(row)),
              },
              {
                id: 'due',
                nowrap: true,
                header: t('kasl.review.operatorTasks.column.due'),
                cell: (row) => (
                  <>
                    {row.dueBy === null
                      ? t('kasl.audit.none')
                      : firstDue(row)
                        ? t('kasl.review.operatorTasks.firstDue', { date: dueDay(row.dueBy) })
                        : dueDay(row.dueBy)}
                    {row.problemLabel !== null && (
                      <strong className="text-danger block">{row.problemLabel}</strong>
                    )}
                  </>
                ),
              },
              {
                id: 'note',
                header: t('kasl.review.operatorTasks.column.note'),
                cell: (row) => row.message ?? t('kasl.audit.none'),
              },
            ]}
            rows={tasks.data}
            getRowId={(row) => row.job}
            getRowName={(row) => row.label}
          />
          {tasks.data.some((row) => row.dueBy !== null && firstDue(row)) && (
            <p className="text-text-muted max-w-3xl">
              {t('kasl.review.operatorTasks.firstDue.help')}
            </p>
          )}
        </div>
      </details>
    </section>
  );
}
