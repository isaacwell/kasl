import { useKaslAdminT } from './messages/index.ts';
import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { useLocation } from 'react-router';
import { announce } from '../headless/a11y/live-region.tsx';
import { visibleTop } from '../headless/a11y/visible-top.ts';
import { formatTime } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { TextLink } from '../ui/Button.tsx';
import { ErrorIcon } from '../ui/icons.tsx';
import { useFailureActions } from './Failure.tsx';
import { type DescribeManageErrorOptions, describeFailure } from './manage/describe-error.ts';
import { useClearCarriedNotices } from './Notice.tsx';
import { LaunchTrailNext } from './review/launch-trail-context.tsx';

/**
 * 버튼 옆 상태 줄의 상태.
 *
 * - `idle`: 아무것도 보이지 않는다
 * - `dirty`: "저장하지 않은 변경이 있습니다"
 * - `working`: "저장하는 중입니다" 등(읽힌다)
 * - `done`: "오후 3:04:12에 저장했습니다" 등(읽힌다). `time`은 글에 시각이 들지 않을 때 뒤에 괄호로 붙이는 시각이다.
 *   `link`는 결과가 다른 화면에 있을 때 그 화면으로 가는 링크다
 * - `failed`: "저장하지 못했습니다: 〈이유〉"(`fail`이 한 번 읽는다). 칸 오류가 이유를 알리면 "저장하지 못했습니다"만 보인다
 *
 * `reveal`은 결과가 이 줄에만 있어, 줄이 창 아래로 벗어나 있으면 보일 만큼 창을 내린다는 표시다(`succeed`와 `fail`이 켠다)
 */
/** 결과 글 아래의 링크. 관리자 화면 안의 주소를 준다 */
export interface ActionResultLink {
  to: string;
  label: string;
}

export type ActionState =
  | { kind: 'idle' }
  | { kind: 'dirty' }
  | { kind: 'working'; text?: string }
  | {
      kind: 'done';
      text: string;
      time?: string;
      link?: ActionResultLink | undefined;
      reveal?: boolean;
    }
  | { kind: 'failed'; text?: string; reveal?: boolean };

export interface FailOptions extends DescribeManageErrorOptions {
  /**
   * 이유 앞에 붙이는 글: `save` "저장하지 못했습니다"(기본), `action` "처리하지 못했습니다"(저장이 아닌 동작),
   * `whole` 붙이지 않는다(이유가 이미 온전한 글일 때)
   */
  as?: 'save' | 'action' | 'whole';
}

export interface ActionStatusControl {
  state: ActionState;
  /** 입력을 바꿨다. 앞의 결과("…에 저장했습니다")는 이 글로 바뀐다 */
  markDirty: () => void;
  /** 동작을 시작했다. 글을 주지 않으면 "저장하는 중입니다" */
  start: (text?: string) => void;
  /**
   * 동작이 끝났다. 글을 만드는 함수는 끝난 시각(그 언어의 표기)을 받는다. 주지 않으면 "〈시각〉에 저장했습니다".
   * 초점은 그대로이고, 창은 이 줄이 창 아래로 벗어나 있을 때만 보일 만큼 움직인다
   */
  succeed: (text?: (time: string) => string) => void;
  /**
   * 동작이 끝났다. 시각이 들지 않은 그 화면의 문장("홍길동 계정을 정지했습니다")을 준다. 뒤에 끝난 시각을 괄호로 붙여, 같은 문장이
   * 다시 떠도 방금 한 일인지 알 수 있다. 이어서 할 일이 다른 화면에 있으면 그 화면으로 가는 링크(`link`)도 준다. 그 밖은 `succeed`와 같다
   */
  finish: (message: string, link?: ActionResultLink) => void;
  /**
   * 동작이 실패했다. 이 줄에 이유까지 보이고 바로 한 번 읽는다(`assertive`). 초점은 그대로이고, 창은 이 줄이 창 아래로
   * 벗어나 있을 때만 보일 만큼 움직인다. `cause`는 서버 호출이 던진 오류(이유는 `describeManageError`가 고른다)이거나 화면이 정한
   * 글이다. 세션이 끝난 오류면 읽지 않는다("로그아웃되었습니다" 창이 안내한다)
   */
  fail: (cause: unknown, options?: FailOptions) => void;
  /**
   * 입력 칸이 이유를 알리는 실패. 칸에 오류를 잇고 초점을 그 칸으로 옮긴 뒤 부른다. "저장하지 못했습니다"만 보이고 읽지 않는다
   * (같은 이유를 두 번 읽지 않는다)
   */
  failAtField: (options?: Pick<FailOptions, 'as'>) => void;
  /** 처음 상태로 */
  reset: () => void;
}

/**
 * 버튼 옆 상태 줄의 상태를 다룬다. `<ActionStatus state={status.state} />`와 함께 쓴다.
 * 결과는 저절로 사라지지 않고 다음 변경이나 다음 동작 때 바뀐다.
 */
export function useActionStatus(): ActionStatusControl {
  const t = useKaslAdminT();
  const locale = useLocale();
  const failures = useFailureActions();
  const clearCarried = useClearCarriedNotices();
  const { pathname } = useLocation();
  const [state, setState] = useState<ActionState>({ kind: 'idle' });
  const mounted = useRef(true);
  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);
  const markDirty = useCallback(() => {
    setState((current) =>
      current.kind === 'dirty' || current.kind === 'working' ? current : { kind: 'dirty' },
    );
  }, []);
  const start = useCallback((text?: string) => {
    setState(text === undefined ? { kind: 'working' } : { kind: 'working', text });
  }, []);
  const succeed = useCallback(
    (text?: (time: string) => string) => {
      const time = formatTime(Date.now(), locale);
      clearCarried();
      setState({
        kind: 'done',
        text: text === undefined ? t('kasl.action.status.saved', { time }) : text(time),
        reveal: true,
      });
    },
    [clearCarried, locale, t],
  );
  const finish = useCallback(
    (message: string, link?: ActionResultLink) => {
      clearCarried();
      setState({
        kind: 'done',
        text: message,
        time: formatTime(Date.now(), locale),
        link,
        reveal: true,
      });
    },
    [clearCarried, locale],
  );
  const failAtField = useCallback(
    ({ as = 'save' }: Pick<FailOptions, 'as'> = {}) => {
      setState({
        kind: 'failed',
        text: t(as === 'save' ? 'kasl.action.status.failed' : 'kasl.action.status.actionFailed'),
      });
    },
    [t],
  );
  const fail = useCallback(
    (cause: unknown, { as = 'save', ...options }: FailOptions = {}) => {
      if (failures !== null && (!mounted.current || !failures.isHere(pathname))) {
        // 상태 줄이 사라졌다. 이유를 잃지 않게 다른 곳에 보인다
        failures.show(pathname, cause, options);
        return;
      }
      const described = describeFailure(cause, t, options);
      if (described === null) {
        failAtField({ as });
        return;
      }
      const reason = described.message;
      const text =
        as === 'whole'
          ? reason
          : t(
              as === 'save'
                ? 'kasl.action.status.failedReason'
                : 'kasl.action.status.actionFailedReason',
              { reason },
            );
      setState({ kind: 'failed', text, reveal: true });
      announce(text, 'assertive');
    },
    [failAtField, failures, pathname, t],
  );
  const reset = useCallback(() => {
    setState((current) => (current.kind === 'idle' ? current : { kind: 'idle' }));
  }, []);
  return useMemo(
    () => ({ state, markDirty, start, succeed, finish, fail, failAtField, reset }),
    [state, markDirty, start, succeed, finish, fail, failAtField, reset],
  );
}

/** 이미 보이게 한 결과. 같은 결과로 줄이 다시 그려져도 창을 또 움직이지 않는다 */
const revealed = new WeakSet<ActionState>();

/**
 * 결과 줄이 창 아래로 벗어났거나 일부 가려졌으면 보일 만큼만 창을 내린다. 이미 보이면 움직이지 않는다. 초점은 옮기지 않고,
 * 부드럽게 움직이지도 않는다(동작 줄이기). 줄이 창 위로(고정한 머리글 밑으로) 벗어나 있으면 누른 버튼에서 먼 줄(목록 위의 상태 줄 등)이라 그대로 둔다:
 * 거기까지 올라가면 누른 사람이 하던 자리를 잃는다.
 */
function revealLine(line: HTMLElement) {
  // jsdom에는 scrollIntoView가 없다
  if (typeof line.scrollIntoView !== 'function') return;
  if (line.getBoundingClientRect().bottom <= visibleTop()) return;
  line.scrollIntoView({ block: 'nearest', inline: 'nearest', behavior: 'instant' });
}

/** 결과가 나온 뒤 화면의 길이가 바뀌는 것을 지켜보는 시간(ms) */
const SETTLE_MS = 1000;

/** 사용자가 화면을 직접 움직이거나 다음 조작을 시작했다는 신호 */
const TAKEOVER = ['wheel', 'touchstart', 'pointerdown', 'keydown'] as const;

/**
 * 결과 줄을 보이게 하고, 화면이 자리를 잡을 때까지 지켜본다. 처리로 바뀐 자료는 결과보다 늦게 그려질 수 있고, 그때 줄 위의 내용이
 * 길어지면 줄이 다시 창 밖으로 밀린다. 사용자가 화면을 움직이거나 다음 조작을 시작하면 그만둔다: 그 뒤에는 창을 옮기지 않는다.
 *
 * @returns 그만 지켜보는 함수
 */
function keepLineRevealed(line: HTMLElement): () => void {
  revealLine(line);
  if (typeof ResizeObserver === 'undefined') return () => undefined;
  const observer = new ResizeObserver(() => {
    revealLine(line);
  });
  const stop = () => {
    observer.disconnect();
    clearTimeout(timer);
    for (const type of TAKEOVER) window.removeEventListener(type, stop, true);
  };
  const timer = setTimeout(stop, SETTLE_MS);
  for (const type of TAKEOVER) {
    window.addEventListener(type, stop, { capture: true, passive: true });
  }
  observer.observe(document.body);
  return stop;
}

export interface ActionStatusProps {
  state: ActionState;
  className?: string;
}

/**
 * 버튼 옆(폼 끝의 버튼 줄 아래) 상태 줄. 저장 결과를 누른 버튼 가까이에 보이고 읽는다.
 *
 * - 화면 위쪽 알림 영역은 스크롤을 내린 상태에서 보이지 않는다. 그래서 같은 화면에 머무는 저장의 성공과 실패는 이 줄만 알린다
 *   (알림 영역에 같은 글을 내지 않는다: 두 번 읽힌다). 실패는 이유까지 이 줄에 보인다.
 * - 진행과 성공은 `role="status"`로 읽힌다(4.1.3, 초점은 옮기지 않는다). 실패는 `useActionStatus().fail`이 바로 읽힌다
 *   (`announce`, 여기에 `role="alert"`를 또 두지 않는다). "저장하지 않은 변경"은 입력할 때마다 읽히면 방해가 되어 읽지 않는다.
 * - 누른 버튼이 창 맨 아래에 걸려 있으면 이 줄은 창 밖이다. 결과가 이 줄에만 있으면 보일 만큼 창을 내린다(`keepLineRevealed`).
 * - 떠 있는 요소(토스트, 고정 막대)를 쓰지 않는다: 내용을 덮고, 저절로 사라지면 읽기 전에 놓친다(6.2.1).
 * - 사이트 공개 준비를 따라가는 중이고 저장 뒤 그 단계를 마쳤으면, 성공 글 아래에 "다음 할 일: 〈이름〉(으)로 가기" 링크를 한 줄
 *   둔다(따라가기 막대와 같은 링크). 저장한 버튼 곁에서 바로 이어 가게 한다. 이 줄은 읽히는 영역 밖이다: 막대가 바뀔 때 한 번 읽는다.
 */
export function ActionStatus({ state, className }: ActionStatusProps) {
  const t = useKaslAdminT();
  const lineRef = useRef<HTMLDivElement>(null);
  useLayoutEffect(() => {
    if ((state.kind !== 'done' && state.kind !== 'failed') || state.reveal !== true) {
      return undefined;
    }
    if (lineRef.current === null || revealed.has(state)) return undefined;
    revealed.add(state);
    return keepLineRevealed(lineRef.current);
  }, [state]);
  const live =
    state.kind === 'working'
      ? (state.text ?? t('kasl.content.save.saving'))
      : state.kind === 'done'
        ? state.text
        : '';
  return (
    <div ref={lineRef} className={className}>
      <p role="status" data-kasl-action-status={state.kind}>
        {live}
        {state.kind === 'done' && state.time !== undefined && <span> ({state.time})</span>}
      </p>
      {state.kind === 'dirty' && (
        <p className="text-text-muted" data-kasl-action-status="dirty">
          {t('kasl.action.status.dirty')}
        </p>
      )}
      {state.kind === 'done' && state.link !== undefined && (
        <p>
          <TextLink to={state.link.to}>{state.link.label}</TextLink>
        </p>
      )}
      {state.kind === 'done' && <LaunchTrailNext />}
      {state.kind === 'failed' && (
        // 색만으로 알리지 않게 글과 아이콘을 함께 둔다
        <p
          className="text-danger flex items-start gap-1 font-medium"
          data-kasl-action-status="failed"
        >
          <ErrorIcon className="mt-0.5 size-5 shrink-0" />
          <span className="min-w-0 wrap-break-word">
            {state.text ?? t('kasl.action.status.failed')}
          </span>
        </p>
      )}
    </div>
  );
}
