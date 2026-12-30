import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useId, useRef, useState } from 'react';
import type {
  LaunchChecklistView,
  LaunchStepView,
  PolicyKind,
  ReviewAlertView,
} from '../../api/types.ts';
import { focusByCode, useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { formatDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ClockIcon, QuestionIcon, ShieldIcon } from '../../ui/icons.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { ACCOUNT_PATH, useMe } from '../auth/AuthProvider.tsx';
import { Button, LinkButton } from '../Button.tsx';
import { ErrorState } from '../parts.tsx';
import {
  ACCESS_NOTICE_PATH,
  POLICY_CONTACTS_PATH,
  INTERNAL_PLAN_DOCUMENTS_PATH,
  POLICY_DOCUMENTS_PATH,
  TERMS_DOCUMENTS_PATH,
  SETTING_GROUPS,
  policyDocumentPath,
  policyEnforcePath,
  settingsTabPath,
} from '../site/site-api.ts';
import { StatusBadge, type Tone } from '../StatusBadge.tsx';
import { OmissionCancel, OmissionForm } from './InternalPlanOmission.tsx';
import {
  ACCESS_NOTICE_LINK,
  INTERNAL_PLAN_STEP,
  LAUNCH_CHECKLIST_URL,
  useLaunchApi,
} from './launch-api.ts';
import { dashboardLinkPath } from './ReviewAlerts.tsx';
import { useLaunchTrail } from './launch-trail-context.tsx';
import { RECENT_ACTIVITY_URL, REVIEW_ALERTS_URL } from './review-api.ts';
import { forgetSeenTodos } from './seen-todos.ts';

/** 대시보드의 사이트 공개 준비 구역 제목의 id */
export const LAUNCH_SECTION_ID = 'kasl-launch-checklist';

// 다시 시도는 전역 기본값을 따른다(할 일 구역과 같다)
const DASHBOARD_QUERY = {
  refetchOnWindowFocus: false,
  refetchOnReconnect: false,
} as const;

/**
 * 단계의 `link` 값 → 화면. 사이트 설정은 그 값이 든 탭으로 간다. 여기 없는 값은 알림과 같은 풀이(`dashboardLinkPath`)를 쓴다:
 * 선택 모듈과 사이트가 더한 단계도 알림의 `link` 값으로 잇는다
 */
const STEP_LINK_PATH: Readonly<Record<string, string>> = {
  account: ACCOUNT_PATH,
  'site-settings-basic': settingsTabPath(SETTING_GROUPS.basic),
  'site-settings-copyright': settingsTabPath('copyright'),
  'policy-contacts': POLICY_CONTACTS_PATH,
  // 연락처를 모두 적고 남은 것이 안내 문구 선택뿐인 처리방침에 적는 정보 단계
  [ACCESS_NOTICE_LINK]: ACCESS_NOTICE_PATH,
  'policy-documents': POLICY_DOCUMENTS_PATH,
  'internal-plan-documents': INTERNAL_PLAN_DOCUMENTS_PATH,
  'terms-documents': TERMS_DOCUMENTS_PATH,
};

/** 대상 문서가 있는 단계의 `link` 값과 그 문서의 종류 */
const STEP_DOCUMENT: Readonly<Record<string, PolicyKind>> = {
  'policy-documents': 'PRIVACY_POLICY',
  'internal-plan-documents': 'INTERNAL_PLAN',
  'terms-documents': 'TERMS',
};

/** 초안을 시행하는 단계. 초안의 편집기가 아니라 시행 화면으로 간다. 시행일을 기다리는 버전은 초안이 아니므로 그 버전의 화면으로 간다 */
const ENFORCE_STEPS: ReadonlySet<string> = new Set(['privacy-policy-effect', 'terms-effect']);

/** 단계가 갈 화면. 처리방침·이용약관의 초안처럼 대상이 있으면 그 문서로 간다. 없으면 undefined */
export function launchStepPath(
  step: Pick<LaunchStepView, 'code' | 'link' | 'linkId' | 'state'>,
): string | undefined {
  if (step.link === null) return undefined;
  if (step.linkId !== null) {
    const kind = STEP_DOCUMENT[step.link];
    if (kind !== undefined) {
      return ENFORCE_STEPS.has(step.code) && step.state !== 'WAITING'
        ? policyEnforcePath(step.linkId, kind)
        : policyDocumentPath(step.linkId, kind);
    }
  }
  return STEP_LINK_PATH[step.link] ?? dashboardLinkPath(step.link);
}

/** 할 일이고 미루지 않은 단계의 수. 숫자 카드의 "처리할 일"에 더한다 */
export function openLaunchSteps(checklist: LaunchChecklistView | undefined): number {
  if (checklist === undefined) return 0;
  return checklist.steps.filter((step) => step.state === 'OPEN' && step.deferred === null).length;
}

/** 사이트 공개 준비 목록. 최고관리자에게만 묻는다(서버도 최고관리자만 준다) */
export function useLaunchChecklistQuery() {
  const me = useMe();
  const api = useLaunchApi();
  return useQuery({
    queryKey: [LAUNCH_CHECKLIST_URL],
    queryFn: ({ signal }) => api.checklist(signal),
    enabled: me.superAdmin,
    ...DASHBOARD_QUERY,
  });
}

const STATE_TONE: Readonly<Record<LaunchStepView['state'], Tone>> = {
  DONE: 'success',
  OPEN: 'warning',
  WAITING: 'neutral',
  UNKNOWN: 'danger',
};

/**
 * 사이트 공개 준비. 방문자에게 개인정보를 받기 전에 끝낼 일을 서버가 정한 차례대로 보인다. 완료는 서버가 실제 상태에서 세고
 * 화면은 표시를 따로 저장하지 않는다.
 *
 * - 할 일·기다림이 남아 있으면 펼친 목록(`ol`, 끝낸 단계는 이름과 "완료" 한 줄). 남은 것이 미룬 일뿐이면 한 줄과 [펴기]
 *   (`aria-expanded`). 모두 끝냈으면 구역을 그리지 않는다.
 * - 상태와 구분은 글 배지와 아이콘 모양으로 보인다(색만으로 전하지 않는다, KWCAG 5.4.1). 다음 할 일에는 `aria-current="step"`과
 *   보이는 글 "다음 할 일".
 * - [나중에 하기]는 법정 의무가 아닌 단계에만 있고 사유를 묻지 않는다(서버가 감사 기록을 남긴다). 누른 버튼이 사라지므로 초점을 구역
 *   제목으로 옮기고 결과를 읽는다.
 * - 내부 관리계획 단계에는 안전성 확보조치 기준 제4조 ① 단서로 생략하는 사이트를 위한 [생략함으로 기록]이 있다.
 */
export function LaunchChecklist() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const me = useMe();
  const api = useLaunchApi();
  const queryClient = useQueryClient();
  const showFailure = useShowFailure();
  const query = useLaunchChecklistQuery();
  const headingRef = useRef<HTMLHeadingElement>(null);
  const focusAfterRender = useFocusAfterRender();
  /** [펴기]와 [접기]. 서로 다른 자리에 그려져 누르면 앞의 것이 사라진다 */
  const toggleRef = useRef<HTMLButtonElement>(null);
  const listId = useId();
  const [expanded, setExpanded] = useState(false);
  const [busy, setBusy] = useState(false);
  const status = useActionStatus();
  const trail = useLaunchTrail();
  if (!me.superAdmin) return null;
  /** 생략 기록의 버튼이 사라진 뒤의 초점: 구역 제목. 모두 끝나 구역이 사라졌으면 화면 제목이다 */
  const focusSection = () => {
    focusAfterRender(() => headingRef.current ?? document.querySelector<HTMLElement>('main h1'));
  };
  const checklist = query.data;
  if (checklist === undefined) {
    if (!query.isError) return null;
    // 실패를 "준비할 일 없음"으로 보이지 않는다: 법정 단계를 놓친다
    return (
      <section aria-labelledby={LAUNCH_SECTION_ID} className="mb-8 flex flex-col gap-3">
        <h2 id={LAUNCH_SECTION_ID} tabIndex={-1} className="text-xl font-bold">
          {t('kasl.launch.title')}
        </h2>
        <ErrorState
          title={t('kasl.launch.failed')}
          error={query.error}
          onRetry={() => void query.refetch()}
        />
      </section>
    );
  }
  if (checklist.done === checklist.total) return null;
  const active = checklist.steps.filter((step) => step.deferred === null);
  const deferred = checklist.steps.filter((step) => step.deferred !== null);
  const onlyDeferred = active.every((step) => step.state === 'DONE');
  const numberOf = (step: LaunchStepView) => checklist.steps.indexOf(step) + 1;

  const alertKinds = () =>
    (queryClient.getQueryData<ReviewAlertView[]>([REVIEW_ALERTS_URL]) ?? []).map(
      (alert) => alert.kind,
    );

  const changeDeferral = (step: LaunchStepView, defer: boolean) => {
    if (busy) return;
    setBusy(true);
    status.start(t('kasl.content.working'));
    (defer ? api.defer(step.code) : api.resume(step.code))
      .then(async (next) => {
        // 목록이 접히고 펴지면 서버가 할 일 알림에서 빼는 종류도 달라진다. 알림을 먼저 다시 받아 함께 바꾼다: 목록만 먼저 접으면
        // 그 사이 남은 일이 없는 것으로 보인다. 받지 못해도 미룬 결과는 보인다(실패는 할 일 구역이 알린다)
        const before = alertKinds();
        await queryClient.refetchQueries({ queryKey: [REVIEW_ALERTS_URL] });
        const after = alertKinds();
        // 목록이 다시 맡아 사라진 알림은 처리한 것이 아니다
        forgetSeenTodos(
          me.session.loginAt,
          before.filter((kind) => !after.includes(kind)),
        );
        // 미루거나 되돌린 것도 감사 로그에 남는다. 최근 활동은 기다리지 않고 따로 바뀐다
        void queryClient.invalidateQueries({ queryKey: [RECENT_ACTIVITY_URL] });
        return next;
      })
      .then(
        (next) => {
          queryClient.setQueryData([LAUNCH_CHECKLIST_URL], next);
          status.reset();
          announce(
            t(defer ? 'kasl.launch.deferred' : 'kasl.launch.resumed', { label: step.label }),
          );
          if (headingRef.current !== null) focusByCode(headingRef.current);
        },
        (error: unknown) => {
          // 누른 버튼은 목록의 단계에 있어 목록 아래의 상태 줄에서 멀다
          status.reset();
          showFailure(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  if (onlyDeferred && !expanded) {
    return (
      <section
        aria-labelledby={LAUNCH_SECTION_ID}
        className="mb-8 flex flex-wrap items-center gap-3"
        data-kasl-launch="collapsed"
      >
        <h2 id={LAUNCH_SECTION_ID} ref={headingRef} tabIndex={-1} className="text-lg font-bold">
          {t('kasl.launch.collapsed', { count: checklist.deferred })}
        </h2>
        <Button
          ref={toggleRef}
          size="sm"
          aria-expanded={false}
          aria-controls={listId}
          onClick={() => {
            setExpanded(true);
            focusAfterRender(toggleRef);
          }}
        >
          {t('kasl.launch.expand')}
        </Button>
      </section>
    );
  }

  const progress =
    checklist.deferred > 0
      ? `${t('kasl.launch.progress', { total: checklist.total, done: checklist.done })}, ${t('kasl.launch.deferredCount', { count: checklist.deferred })}`
      : t('kasl.launch.progress', { total: checklist.total, done: checklist.done });

  const stepItem = (step: LaunchStepView) => {
    const path = launchStepPath(step);
    const next = checklist.next === step.code;
    const number = t('kasl.launch.stepNumber', { number: numberOf(step) });
    if (step.state === 'DONE') {
      return (
        <li key={step.code} className="flex flex-wrap items-center gap-x-3 gap-y-1 p-4">
          <span className="text-text-muted">{number}</span>
          <strong>{step.label}</strong>
          <StatusBadge tone="success">{t('kasl.launch.state.DONE')}</StatusBadge>
          {step.stateNote !== null && <span className="text-text-muted">{step.stateNote}</span>}
          {step.code === INTERNAL_PLAN_STEP && <OmissionCancel onCancelled={focusSection} />}
        </li>
      );
    }
    // 읽는 차례는 보이는 차례와 같다(제목 → 버튼 → 이유, CSS로 순서를 바꾸지 않는다). 버튼이 이유보다 앞에 오므로 단계의 첫 조작
    // 요소에만 이유(와 상태 글)를 aria-describedby로 잇는다
    const reasonId = `${listId}-reason-${numberOf(step)}`;
    const noteId = `${listId}-note-${numberOf(step)}`;
    const describedBy = step.stateNote !== null ? `${reasonId} ${noteId}` : reasonId;
    const canDefer = step.deferrable && step.deferred === null;
    const describesDefer = path === undefined ? describedBy : undefined;
    const describesResume = path === undefined && !canDefer ? describedBy : undefined;
    const hasActions = path !== undefined || canDefer || step.deferred !== null;
    return (
      <li
        key={step.code}
        aria-current={next ? 'step' : undefined}
        className="flex flex-col gap-2 p-4"
        data-kasl-launch-step={step.code}
      >
        <div className="flex flex-wrap items-start justify-between gap-x-3 gap-y-2">
          {/* 버튼 칸은 줄어들지 않고, 좁으면 flex-wrap으로 제목 아래로 내려간다(flex-1이면 320px에서 내려가지 않는다) */}
          <p className="flex min-w-0 flex-auto flex-wrap items-center gap-2">
            <span className="text-text-muted">{number}</span>
            <strong>{step.label}</strong>
            {next && <StatusBadge tone="info">{t('kasl.launch.next')}</StatusBadge>}
            <StatusBadge
              tone={STATE_TONE[step.state]}
              {...(step.state === 'WAITING' ? { icon: ClockIcon } : {})}
            >
              {t(`kasl.launch.state.${step.state}`)}
            </StatusBadge>
            <StatusBadge
              tone="neutral"
              icon={step.duty === 'RECOMMENDED' ? QuestionIcon : ShieldIcon}
              wrap
            >
              {t(`kasl.launch.duty.${step.duty}`)}
            </StatusBadge>
          </p>
          {hasActions && (
            <div className="flex shrink-0 flex-wrap items-center gap-2">
              {path !== undefined && (
                <LinkButton
                  to={path}
                  size="sm"
                  variant={next ? 'primary' : 'secondary'}
                  aria-label={t('kasl.launch.goOf', { label: step.label })}
                  aria-describedby={describedBy}
                  // 들어간 화면 위에 따라가기 막대를 두고, 마치면 다음 할 일로 잇는다
                  onClick={() => {
                    trail?.start(step.code);
                  }}
                >
                  {t('kasl.launch.go')}
                </LinkButton>
              )}
              {canDefer && (
                <Button
                  size="sm"
                  aria-disabled={busy ? true : undefined}
                  aria-label={t('kasl.launch.deferOf', { label: step.label })}
                  aria-describedby={describesDefer}
                  onClick={() => {
                    changeDeferral(step, true);
                  }}
                >
                  {t('kasl.launch.defer')}
                </Button>
              )}
              {step.deferred !== null && (
                <Button
                  size="sm"
                  aria-disabled={busy ? true : undefined}
                  aria-label={t('kasl.launch.resumeOf', { label: step.label })}
                  aria-describedby={describesResume}
                  onClick={() => {
                    changeDeferral(step, false);
                  }}
                >
                  {t('kasl.launch.resume')}
                </Button>
              )}
            </div>
          )}
        </div>
        <p id={reasonId}>{step.reason}</p>
        {(step.basis !== null || !step.deferrable) && (
          <p className="text-text-muted flex flex-wrap gap-x-3 text-sm">
            {step.basis !== null && <span>{t('kasl.launch.basis', { basis: step.basis })}</span>}
            {!step.deferrable && <span>{t('kasl.launch.cannotDefer')}</span>}
          </p>
        )}
        {step.stateNote !== null && (
          <p id={noteId} className="font-medium">
            {step.stateNote}
          </p>
        )}
        {step.deferred !== null && (
          <p className="text-text-muted text-sm">
            {t('kasl.launch.deferredBy', {
              date: formatDate(step.deferred.at, locale),
              name: step.deferred.by,
            })}
          </p>
        )}
        {step.code === INTERNAL_PLAN_STEP && <OmissionForm onRecorded={focusSection} />}
      </li>
    );
  };

  return (
    <section
      aria-labelledby={LAUNCH_SECTION_ID}
      className="mb-8 flex flex-col gap-3"
      data-kasl-launch="open"
    >
      <h2 id={LAUNCH_SECTION_ID} ref={headingRef} tabIndex={-1} className="text-xl font-bold">
        {t('kasl.launch.title')}
      </h2>
      <p className="text-text-muted">{t('kasl.launch.description')}</p>
      <p className="flex flex-wrap items-center gap-3" data-kasl-launch-progress="">
        <span>{progress}</span>
        <progress
          value={checklist.done}
          max={checklist.total}
          className="kasl-progress"
          aria-label={t('kasl.launch.progressLabel')}
        />
      </p>
      {active.length > 0 && (
        <ol
          id={listId}
          className="border-line rounded-card divide-line bg-surface flex flex-col divide-y border"
        >
          {active.map(stepItem)}
        </ol>
      )}
      {deferred.length > 0 && (
        <>
          <h3 className="text-lg font-bold">{t('kasl.launch.deferredTitle')}</h3>
          <ul className="border-line rounded-card divide-line bg-surface flex flex-col divide-y border">
            {deferred.map(stepItem)}
          </ul>
        </>
      )}
      <ActionStatus state={status.state} />
      {onlyDeferred && (
        <p>
          <Button
            ref={toggleRef}
            size="sm"
            aria-expanded={true}
            aria-controls={listId}
            onClick={() => {
              setExpanded(false);
              focusAfterRender(toggleRef);
            }}
          >
            {t('kasl.launch.collapse')}
          </Button>
        </p>
      )}
    </section>
  );
}
