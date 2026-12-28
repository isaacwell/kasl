import { useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type ReactNode, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useLocation } from 'react-router';
import type { LaunchChecklistView } from '../../api/types.ts';
import { announce } from '../../headless/a11y/live-region.tsx';
import { ADMIN_SESSION_STORAGE_PREFIX, useAuth, useMe } from '../auth/AuthProvider.tsx';
import { Button, LinkButton } from '../Button.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { VisuallyHidden } from '../../headless/a11y/VisuallyHidden.tsx';
import { ToneIcon, noticeClass } from '../../ui/Alert.tsx';
import { ACCESS_NOTICE_PATH } from '../site/site-api.ts';
import { launchStepPath } from './LaunchChecklist.tsx';
import { ACCESS_NOTICE_LINK, LAUNCH_CHECKLIST_URL, useLaunchApi } from './launch-api.ts';
import {
  LAUNCH_TRAIL_DASHBOARD_PATH,
  LaunchTrailContext,
  type LaunchTrailControl,
  LaunchTrailNext,
  type LaunchTrailView,
  useLaunchTrail,
} from './launch-trail-context.tsx';

/**
 * 따라가는 단계를 둔 탭 저장소의 이름 앞부분. 로그인 시각을 붙여 이번 로그인에만 쓰고, 로그아웃·세션 종료 때 지운다
 * (`ADMIN_SESSION_STORAGE_PREFIX`)
 */
const TRAIL_PREFIX = `${ADMIN_SESSION_STORAGE_PREFIX}launch-trail:`;

function readTrail(loginAt: string): string | null {
  try {
    const value = sessionStorage.getItem(TRAIL_PREFIX + loginAt);
    return value === null || value === '' ? null : value;
  } catch {
    return null;
  }
}

function writeTrail(loginAt: string, code: string | null): void {
  try {
    for (let index = sessionStorage.length - 1; index >= 0; index -= 1) {
      const key = sessionStorage.key(index);
      if (key?.startsWith(TRAIL_PREFIX) === true) sessionStorage.removeItem(key);
    }
    if (code !== null) sessionStorage.setItem(TRAIL_PREFIX + loginAt, code);
  } catch {
    // 저장소를 쓸 수 없으면 이 화면을 연 동안만 따라간다
  }
}

/**
 * 따라가던 단계(`code`)를 앞서 마쳤고 그 뒤에 새로 마친 단계가 있으면 그 단계. 한 번에 여럿이면 다음 할 일로 알리던 것,
 * 그것이 없으면 차례가 가장 뒤인 것이다. 없으면 `null`
 */
function finishedAfter(
  before: LaunchChecklistView | undefined,
  after: LaunchChecklistView | undefined,
  code: string | null,
): string | null {
  if (before === undefined || after === undefined) return null;
  const doneBefore = new Set(
    before.steps.filter((step) => step.state === 'DONE').map((step) => step.code),
  );
  if (code === null || !doneBefore.has(code)) return null;
  const finished = after.steps
    .filter((step) => step.state === 'DONE' && !doneBefore.has(step.code))
    .map((step) => step.code);
  if (before.next !== null && finished.includes(before.next)) return before.next;
  return finished.at(-1) ?? null;
}

/**
 * 사이트 공개 준비의 따라가기. 준비 목록의 [하러 가기]로 들어가면 그 단계를 탭 저장소에 적어 두고
 * (주소 값이 아니다: 한 단계가 목록 → 도우미 → 편집 → 목록 → 시행처럼 여러 화면을 지나도 잃지 않고, 화면마다 링크에 실을 필요가 없다),
 * 따라가는 동안에만 준비 목록을 다시 읽는다. 다시 읽는 때는 관리자 API의 쓰기가 성공한 뒤(`api.use`의 `onWrite`)와 창으로 돌아올 때
 * (확인 이메일은 다른 탭이나 메일 프로그램에서 연다)이다. 따라가지 않을 때는 대시보드 밖에서 요청이 늘지 않는다.
 *
 * 끝나는 때: 대시보드를 열 때, 막대의 [이 안내 닫기], 다른 단계를 따라갈 때(바뀜), 로그아웃(탭 저장소를 지운다).
 * 최고관리자에게만 있다(준비 목록이 최고관리자의 것이다).
 */
export function LaunchTrailProvider({ children }: { children: ReactNode }) {
  const t = useKaslAdminT();
  const me = useMe();
  const loginAt = me.session.loginAt;
  const { client } = useAuth();
  const api = useLaunchApi();
  const queryClient = useQueryClient();
  const { pathname } = useLocation();
  const [trail, setTrail] = useState(() => ({
    loginAt,
    code: me.superAdmin ? readTrail(loginAt) : null,
  }));
  if (trail.loginAt !== loginAt) {
    setTrail({ loginAt, code: me.superAdmin ? readTrail(loginAt) : null });
  }
  // 대시보드를 열면(처음 열 때도) 따라가기를 끝낸다. 목록의 [하러 가기]는 대시보드에서 누르므로 주소가 바뀔 때만 본다
  const [lastPath, setLastPath] = useState<string | null>(null);
  if (lastPath !== pathname) {
    setLastPath(pathname);
    if (pathname === LAUNCH_TRAIL_DASHBOARD_PATH && trail.code !== null) {
      setTrail({ loginAt, code: null });
    }
  }
  const code = trail.code;
  useEffect(() => {
    writeTrail(loginAt, code);
  }, [loginAt, code]);

  const following = code !== null && me.superAdmin;
  const query = useQuery({
    queryKey: [LAUNCH_CHECKLIST_URL],
    queryFn: ({ signal }) => api.checklist(signal),
    enabled: following,
    refetchOnWindowFocus: following,
    refetchOnReconnect: false,
  });

  // 따라가는 동안 저장(관리자 API의 쓰기)이 성공하면 준비 목록을 다시 읽는다
  useEffect(() => {
    if (!following) return undefined;
    return client.use({
      onWrite: () => {
        void queryClient.invalidateQueries({ queryKey: [LAUNCH_CHECKLIST_URL] });
      },
    });
  }, [following, client, queryClient]);

  // 이메일 확인은 이 화면의 쓰기가 아니라 메일의 링크(다른 탭, 다른 기기)로 끝난다. 확인된 것을 알게 되면 대시보드의 목록도 맞춘다
  const verified = me.emailVerified;
  const lastVerified = useRef(verified);
  useEffect(() => {
    if (lastVerified.current === verified) return;
    lastVerified.current = verified;
    void queryClient.invalidateQueries({ queryKey: [LAUNCH_CHECKLIST_URL] });
  }, [verified, queryClient]);

  const checklist = following ? query.data : undefined;
  // 마친 단계의 막대를 둔 채 다음 단계를 링크로 들어가지 않고 마치면(시행 화면에서 바로 이어 하는 것 등) 방금 마친 단계로 바꾼다.
  // 아직 하던 단계가 남았으면 그대로 그 단계를 따라간다
  const [lastChecklist, setLastChecklist] = useState(checklist);
  if (lastChecklist !== checklist) {
    setLastChecklist(checklist);
    const finishedNow = finishedAfter(lastChecklist, checklist, code);
    if (finishedNow !== null) setTrail({ loginAt, code: finishedNow });
  }
  const view = useMemo<LaunchTrailView | null>(() => {
    if (checklist === undefined || code === null) return null;
    const index = checklist.steps.findIndex((step) => step.code === code);
    const step = checklist.steps[index];
    if (step === undefined) return null;
    const nextStep =
      checklist.next === null
        ? undefined
        : checklist.steps.find((each) => each.code === checklist.next);
    const nextPath = nextStep === undefined ? undefined : launchStepPath(nextStep);
    return {
      code,
      label: step.label,
      number: index + 1,
      total: checklist.total,
      finished: step.state === 'DONE',
      remaining:
        step.state !== 'DONE' && step.link === ACCESS_NOTICE_LINK
          ? { label: t('kasl.retention.accessResponse.title'), path: ACCESS_NOTICE_PATH }
          : null,
      next:
        nextStep === undefined || nextPath === undefined
          ? null
          : { code: nextStep.code, label: nextStep.label, path: nextPath },
      deferred: checklist.deferred,
      allDone: checklist.done === checklist.total,
    };
  }, [checklist, code, t]);

  // 따라가던 단계가 이 화면에서 끝나면(할 일 → 완료로 바뀌면) 한 번 읽는다. 초점은 옮기지 않는다(4.1.3).
  // 처음부터 끝난 단계였거나 새로 고친 뒤 다시 받은 것은 읽지 않는다
  const sawOpen = useRef(new Set<string>());
  const announcement =
    view === null || !view.finished
      ? null
      : `${t('kasl.launch.trail.finished', { label: view.label })} ${
          view.next !== null
            ? t('kasl.launch.trail.next', { label: view.next.label })
            : view.allDone
              ? t('kasl.launch.trail.allDone')
              : view.deferred > 0
                ? t('kasl.launch.trail.onlyDeferred', { count: view.deferred })
                : t('kasl.launch.trail.noNext')
        }`;
  useEffect(() => {
    const open = sawOpen.current;
    if (checklist === undefined || view === null) {
      open.clear();
      return;
    }
    const finishedHere = view.finished && open.has(view.code);
    for (const step of checklist.steps) {
      if (step.state === 'DONE') open.delete(step.code);
      else open.add(step.code);
    }
    if (finishedHere && announcement !== null) announce(announcement);
  }, [checklist, view, announcement]);

  // 저장했는데 그 단계에 할 일이 하나 남았으면(연락처를 적은 뒤의 안내 문구 선택) 무엇이 남았는지 한 번 읽는다.
  // 남은 채로 들어온 단계는 목록의 이유가 이미 말했으므로 읽지 않는다
  const remainingText =
    view === null || view.remaining === null
      ? null
      : t('kasl.launch.trail.remaining', { label: view.remaining.label });
  const sawWithoutRemaining = useRef<string | null>(null);
  useEffect(() => {
    if (view === null) {
      sawWithoutRemaining.current = null;
    } else if (remainingText === null) {
      sawWithoutRemaining.current = view.code;
    } else if (sawWithoutRemaining.current === view.code) {
      sawWithoutRemaining.current = null;
      announce(remainingText);
    }
  }, [view, remainingText]);

  const start = useCallback(
    (next: string) => {
      setTrail({ loginAt, code: next });
    },
    [loginAt],
  );
  const end = useCallback(() => {
    setTrail({ loginAt, code: null });
  }, [loginAt]);
  const value = useMemo<LaunchTrailControl>(() => ({ view, start, end }), [view, start, end]);
  return <LaunchTrailContext.Provider value={value}>{children}</LaunchTrailContext.Provider>;
}

/**
 * 따라가기 막대. 관리자 본문 맨 위, 알림 영역 바로 아래에 둔다. 따라가는 동안 모든 화면에 "사이트 공개 준비 N/M단계 ·
 * 지금 하는 일"과 [준비 목록으로]·[이 안내 닫기]를 보이고, 그 단계를 마치면 "〈이름〉을(를) 마쳤습니다"와 다음 할 일로 가는 링크로 바뀐다.
 *
 * 화면 높이 한도를 지키려고 넓은 화면에서는 한 줄로 그린다(좁으면 줄을 바꾼다). 처음부터 배치 안에 있는 글이고 떠 있지 않으며
 * 저절로 사라지지 않는다(6.2.1). 스스로 읽히는 영역(`role="status"`)이 아니고 바뀔 때만 알림 영역으로 한 번 읽는다(4.1.3).
 * 상태는 글과 아이콘 모양으로 전한다(색만으로 전하지 않는다, 5.4.1).
 */
export function LaunchTrailBar() {
  const t = useKaslAdminT();
  const trail = useLaunchTrail();
  // 닫으면 막대가 버튼과 함께 사라진다: 화면 제목으로 옮긴다
  const focusAfterRender = useFocusAfterRender();
  const view = trail?.view ?? null;
  if (trail === null || view === null) return null;
  const tone = view.finished ? 'success' : 'info';
  return (
    <section
      aria-label={t('kasl.launch.trail.region')}
      className={`${noticeClass(tone)} mb-4 flex-wrap items-center py-2`}
      data-kasl-launch-trail={view.finished ? 'finished' : 'following'}
    >
      <ToneIcon tone={tone} />
      <p className="min-w-0 flex-1">
        <VisuallyHidden>{`${t(tone === 'success' ? 'kasl.tone.success' : 'kasl.tone.info')}: `}</VisuallyHidden>
        {view.finished ? (
          <>
            <strong>{t('kasl.launch.trail.finished', { label: view.label })}</strong>{' '}
            <LaunchTrailNext as="span" />
          </>
        ) : (
          <>
            <strong>
              {t('kasl.launch.trail.title', { number: view.number, total: view.total })}
            </strong>
            {' · '}
            {t('kasl.launch.trail.current', { label: view.label })} <LaunchTrailNext as="span" />
          </>
        )}
      </p>
      <span className="flex flex-wrap gap-2">
        {view.next === null && view.finished ? null : (
          <LinkButton to={LAUNCH_TRAIL_DASHBOARD_PATH} size="sm">
            {t('kasl.launch.trail.toList')}
          </LinkButton>
        )}
        <Button
          size="sm"
          onClick={() => {
            trail.end();
            focusAfterRender(() => document.querySelector<HTMLElement>('main h1'));
          }}
        >
          {t('kasl.launch.trail.close')}
        </Button>
      </span>
    </section>
  );
}
