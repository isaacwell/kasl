import {
  type AnchorHTMLAttributes,
  type KeyboardEvent,
  type MouseEvent,
  type RefObject,
  useCallback,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { LIVE_REGION_ATTRIBUTE } from './live-region.tsx';
import { visibleTop } from './visible-top.ts';

let codeFocusDepth = 0;
let lastCodeFocusTarget: Element | null = null;

/**
 * 코드가 초점을 옮길 때 쓰는 함수 (대화상자 열기·닫기, 페이지 이동 뒤 `<h1>`, 오류 칸).
 * 옮기는 동안 표시를 남겨, 세션 활동 신호가 이 `focusin`을 사용자의 활동으로 세지 않게 한다.
 * 경고창이 스스로 세션을 연장하면 자동 접속차단이 무력해지기 때문이다.
 *
 * 초점을 받은 요소가 창 밖이면 바로 보이게 한다(`preventScroll`을 주면 그대로 둔다).
 */
export function focusByCode(element: HTMLElement | SVGElement, options?: FocusOptions): void {
  codeFocusDepth += 1;
  lastCodeFocusTarget = element;
  try {
    element.focus(options);
  } finally {
    codeFocusDepth -= 1;
  }
  if (options?.preventScroll !== true) showFocused(element);
}

/**
 * WebKit(Safari)은 `focus()`의 스크롤을 나중으로 미루고, 그 사이 화면이 짧아져 스크롤 위치가 바뀌면 아예 하지 않는다. 처리한 뒤 폼이
 * 사라지며 초점을 구역 제목으로 옮길 때 제목과 결과가 창 밖에 남는다. 그래서 창을 완전히 벗어나 있으면 여기서 옮긴다. 다른 브라우저는
 * `focus()`가 이미 옮겼으므로 아무 일도 하지 않는다. 자리는 브라우저처럼 가운데이고, 창보다 큰 요소는 처음부터 보인다.
 */
function showFocused(element: HTMLElement | SVGElement): void {
  // jsdom에는 scrollIntoView가 없다
  if (typeof element.scrollIntoView !== 'function' || document.activeElement !== element) return;
  const { top, bottom, height, width } = element.getBoundingClientRect();
  // 그려진 상자가 없으면 보일 것도 없다
  if (width === 0 && height === 0) return;
  // 고정한 머리글 밑도 창 밖으로 본다
  const edge = visibleTop();
  if (bottom > edge && top < window.innerHeight) return;
  element.scrollIntoView({
    block: height > window.innerHeight - edge ? 'start' : 'center',
    inline: 'nearest',
    behavior: 'instant',
  });
}

/**
 * 이 초점 이동이 코드가 옮긴 것인지 알려 준다. `focusin` 처리기 안에서 부른다.
 * 창이 뒤에 있으면 브라우저가 초점 이벤트를 늦게 보내므로, 마지막으로 코드가 옮긴 대상도 함께 본다.
 */
export function isFocusMovedByCode(event?: Event): boolean {
  if (codeFocusDepth > 0) return true;
  return (
    event !== undefined && lastCodeFocusTarget !== null && event.target === lastCodeFocusTarget
  );
}

/** 이 요소가 마지막으로 코드가 초점을 옮긴 자리인지 (그 뒤 사용자의 입력이 아직 없었는지). */
export function isCodeFocusTarget(element: Element | null): boolean {
  return element !== null && element === lastCodeFocusTarget;
}

/** 사용자가 직접 입력했을 때 부른다. 그 뒤의 초점 이동은 다시 사용자의 것으로 본다. */
export function clearCodeFocusMark(): void {
  lastCodeFocusTarget = null;
}

const TABBABLE = [
  'a[href]',
  'area[href]',
  'button:not([disabled])',
  'input:not([disabled]):not([type="hidden"])',
  'select:not([disabled])',
  'textarea:not([disabled])',
  'summary',
  'iframe',
  'audio[controls]',
  'video[controls]',
  '[contenteditable]:not([contenteditable="false"])',
  '[tabindex]',
].join(',');

/** Tab으로 갈 수 있는 요소를 문서 순서대로 찾는다. 숨겨졌거나 `inert`인 것은 뺀다. */
export function tabbableElements(container: HTMLElement): HTMLElement[] {
  return [...container.querySelectorAll<HTMLElement>(TABBABLE)].filter((element) => {
    if (element.tabIndex < 0 || element.closest('[hidden],[inert]') !== null) return false;
    // jsdom에는 checkVisibility가 없다. 없으면 보이는 것으로 본다
    return typeof element.checkVisibility === 'function'
      ? element.checkVisibility({ visibilityProperty: true })
      : true;
  });
}

/** 붙은 버튼 줄과 초점 받은 요소 사이의 간격(px). 요소 둘레의 초점 표시도 버튼 줄에 가리지 않게 한다 */
const REVEAL_GAP = 4;

/**
 * 대화상자(`panel`) 안의 요소를 보이는 자리로 스크롤한다. 이미 다 보이면 스크롤하지 않는다. 대화상자의 끝에 붙인(sticky) 버튼 줄 밑도
 * 보이지 않는 자리로 본다(WCAG 2.4.11): 브라우저의 초점 스크롤은 창과 스크롤 상자만 보므로 그 줄에 가린 요소를 보이는 것으로 여긴다.
 * 보이는 자리보다 큰 요소는 위쪽부터 보인다.
 */
export function revealInDialog(target: Element, panel: HTMLElement): void {
  if (target === panel || !panel.contains(target)) return;
  const bounds = () => {
    const box = panel.getBoundingClientRect();
    let top = Math.max(0, box.top);
    let bottom = Math.min(window.innerHeight, box.bottom);
    const middle = (top + bottom) / 2;
    for (const child of panel.children) {
      if (child.contains(target) || getComputedStyle(child).position !== 'sticky') continue;
      const pinned = child.getBoundingClientRect();
      if (pinned.top > middle) bottom = Math.min(bottom, pinned.top - REVEAL_GAP);
      else if (pinned.bottom < middle) top = Math.max(top, pinned.bottom + REVEAL_GAP);
    }
    return { top, bottom };
  };
  const seen = bounds();
  const before = target.getBoundingClientRect();
  if (before.top >= seen.top && before.bottom <= seen.bottom) return;
  // 안쪽의 스크롤 상자(긴 표)까지 브라우저가 옮긴 뒤, 버튼 줄에 가린 만큼만 더 옮긴다. jsdom에는 scrollIntoView가 없다
  if (typeof target.scrollIntoView === 'function') target.scrollIntoView({ block: 'nearest' });
  const { top, bottom } = bounds();
  const after = target.getBoundingClientRect();
  if (after.top < top) panel.scrollTop -= top - after.top;
  else if (after.bottom > bottom) {
    panel.scrollTop += Math.min(after.bottom - bottom, after.top - top);
  }
}

/**
 * 가둘 때의 첫 초점. 이미 보이는 요소면 스크롤하지 않고, 보이지 않을 때만 보이는 자리까지 옮긴다. 브라우저의 초점 스크롤은
 * `scroll-padding`에 걸친 요소도 옮기려 해, 아래에 붙인 버튼 줄의 [취소]로 시작하는 대화상자가 맨 아래로 내려간 채 열린다
 */
function focusFirst(first: HTMLElement, container: HTMLElement): void {
  focusByCode(first, { preventScroll: true });
  revealInDialog(first, container);
}

/**
 * 가둔 동안 초점을 받은 요소가 늘 보이게 한다. 누르는 중(마우스·터치)에 받은 초점은 두고 본다: 누르는 사이 화면이 움직이면 뗀 자리가
 * 다른 요소가 되어 누름이 사라진다.
 *
 * @returns 그만 보는 함수
 */
function keepFocusVisible(container: HTMLElement): () => void {
  let pressing = false;
  let frame = 0;
  const press = () => {
    pressing = true;
  };
  const release = () => {
    pressing = false;
  };
  const reveal = (event: FocusEvent) => {
    const target = event.target;
    if (pressing || !(target instanceof HTMLElement)) return;
    revealInDialog(target, container);
    // 브라우저의 초점 스크롤은 이 이벤트 뒤에 올 수 있다: 그 뒤에 한 번 더 본다
    cancelAnimationFrame(frame);
    frame = requestAnimationFrame(() => {
      if (!pressing && document.activeElement === target) revealInDialog(target, container);
    });
  };
  container.addEventListener('focusin', reveal);
  document.addEventListener('pointerdown', press, true);
  document.addEventListener('pointerup', release, true);
  document.addEventListener('pointercancel', release, true);
  return () => {
    cancelAnimationFrame(frame);
    container.removeEventListener('focusin', reveal);
    document.removeEventListener('pointerdown', press, true);
    document.removeEventListener('pointerup', release, true);
    document.removeEventListener('pointercancel', release, true);
  };
}

/**
 * 가두기가 끝나 연 자리로 초점을 돌려준다. 스크롤은 브라우저의 초점 이동에 맡기지 않고 바로 한다: WebKit은 `focus()`의 스크롤을 미뤘다가
 * 그때 초점이 있는 요소로 옮긴다. 대화상자가 닫히며 확인 대화상자가 이어서 열리면, 미룬 스크롤이 새 대화상자의 [취소]를 따라가
 * 제목이 보이지 않게 내려간 채 열린다
 */
function returnFocus(opener: HTMLElement): void {
  focusByCode(opener, { preventScroll: true });
  // jsdom에는 scrollIntoView가 없다
  if (typeof opener.scrollIntoView === 'function') opener.scrollIntoView({ block: 'nearest' });
}

export interface FocusTrapOptions {
  /** 가두는 동안 true */
  active: boolean;
  /** 처음 초점을 받을 요소. 없으면 첫 번째 조작 요소, 그것도 없으면 영역 자체 */
  initialFocus?: RefObject<HTMLElement | null> | undefined;
  /** 풀릴 때 초점을 연 자리로 되돌릴지. 기본 true */
  restoreFocus?: boolean;
}

/**
 * 초점을 영역 안에 가두고, 풀릴 때 연 자리로 되돌린다 (모달 대화상자, KWCAG 6.1.2).
 * Tab과 Shift+Tab이 영역의 처음과 끝에서 서로 이어진다. 초점 이동은 `focusByCode`로 한다.
 * 초점은 영역을 그리는 커밋 안에서 옮긴다(useLayoutEffect). useEffect는 화면이 보인 뒤에 돌 수 있어, 그 사이의 입력이나
 * 다른 초점 이동을 늦게 도는 effect가 덮어쓴다.
 * 가둔 동안 초점을 받은 요소는 영역의 끝에 붙인 버튼 줄에 가리지 않게 스크롤한다(`revealInDialog`).
 *
 * @returns 영역에 붙일 `onKeyDown`
 */
export function useFocusTrap(
  containerRef: RefObject<HTMLElement | null>,
  { active, initialFocus, restoreFocus = true }: FocusTrapOptions,
): (event: KeyboardEvent) => void {
  useLayoutEffect(() => {
    if (!active) return undefined;
    const container = containerRef.current;
    if (container === null) return undefined;
    const opener = document.activeElement;
    const first = initialFocus?.current ?? tabbableElements(container)[0] ?? container;
    focusFirst(first, container);
    const stop = keepFocusVisible(container);
    return () => {
      stop();
      if (restoreFocus && opener instanceof HTMLElement && opener.isConnected) returnFocus(opener);
    };
  }, [active, containerRef, initialFocus, restoreFocus]);

  return useCallback(
    (event: KeyboardEvent) => {
      if (event.key !== 'Tab') return;
      const container = containerRef.current;
      if (container === null) return;
      const tabbable = tabbableElements(container);
      const first = tabbable[0];
      const last = tabbable.at(-1);
      if (first === undefined || last === undefined) {
        event.preventDefault();
        return;
      }
      const current = document.activeElement;
      if (event.shiftKey && (current === first || current === container)) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && current === last) {
        event.preventDefault();
        first.focus();
      }
    },
    [containerRef],
  );
}

/**
 * 영역 밖을 `inert`로 만들어 화면 낭독기의 가상 커서도 모달 밖으로 나가지 못하게 한다.
 * `<body>` 바로 아래의 형제만 건드리고, 알림 영역(`aria-live`)은 남겨 둔다(막으면 알림이 읽히지 않는다).
 * `useFocusTrap`과 같은 단계(useLayoutEffect)에서 돈다. 닫힐 때 inert를 먼저 풀어야 연 자리로 초점이 돌아간다.
 */
export function useInertOthers(hostRef: RefObject<HTMLElement | null>, active: boolean): void {
  useLayoutEffect(() => {
    if (!active) return undefined;
    const host = hostRef.current;
    if (host === null) return undefined;
    const changed: Element[] = [];
    for (const sibling of host.parentElement?.children ?? []) {
      if (sibling === host || sibling.hasAttribute(LIVE_REGION_ATTRIBUTE)) continue;
      if (sibling.hasAttribute('inert')) continue;
      sibling.setAttribute('inert', '');
      changed.push(sibling);
    }
    return () => {
      for (const sibling of changed) sibling.removeAttribute('inert');
    };
  }, [hostRef, active]);
}

export type RovingOrientation = 'horizontal' | 'vertical' | 'both';

export interface RovingTabIndexOptions {
  /** 항목 수 */
  count: number;
  /** 화살표 방향. 기본 `horizontal`(좌·우). `both`는 네 방향 모두 */
  orientation?: RovingOrientation;
  /**
   * 가로 묶음(`horizontal`)이 여러 줄로 보일 때 위·아래 화살표로 윗줄·아랫줄의 항목으로 옮길지. 기본 false.
   * 줄은 항목의 차례가 아니라 지금 화면에 보이는 자리로 정하고, 그 줄에서 가로로 가장 가까운 항목으로 간다.
   * 더 갈 줄이 없으면 그 자리에 머문다(좌·우와 달리 이어지지 않는다).
   */
  rows?: boolean;
  /** 끝에서 처음으로 이어질지. 기본 true */
  loop?: boolean;
  /** 처음에 Tab이 멈추는 항목. 기본 0 */
  initialIndex?: number;
  /** 건너뛸 항목인지 (쓸 수 없는 항목) */
  isDisabled?: (index: number) => boolean;
  /** 화살표로 옮겨 갔을 때 (자동 선택 탭 등) */
  onMove?: (index: number) => void;
}

export interface RovingTabIndex {
  /** Tab이 멈추는 항목 */
  activeIndex: number;
  setActiveIndex: (index: number) => void;
  /** 항목에 줄 `tabIndex`와 처리기 */
  itemProps: (index: number) => {
    tabIndex: 0 | -1;
    onKeyDown: (event: KeyboardEvent<HTMLElement>) => void;
    onFocus: () => void;
    'data-roving-index': number;
  };
}

/**
 * 화면에 보이는 윗줄(`-1`)·아랫줄(`1`)에서 가로로 가장 가까운 항목. 그 방향에 줄이 없으면 undefined.
 *
 * 세로 가운데가 지금 항목의 위·아래 끝을 벗어난 항목이 다른 줄이고, 그 가운데 가장 가까운 줄만 본다. 가로 거리는 지금 항목의
 * 가운데에서 상대 항목까지다(폭이 넓은 항목 바로 아래에서 올라가면 그 항목으로 간다). 거리가 같으면 가운데끼리 가까운 쪽이다.
 */
function nearestInNextRow(
  from: HTMLElement,
  items: readonly HTMLElement[],
  direction: 1 | -1,
): HTMLElement | undefined {
  const boxes = items.map((item) => ({ item, box: item.getBoundingClientRect() }));
  const middle = (box: DOMRect) => (box.top + box.bottom) / 2;
  const center = (box: DOMRect) => (box.left + box.right) / 2;
  const here = from.getBoundingClientRect();
  const beyond = boxes.filter(({ box }) =>
    direction === 1 ? middle(box) > here.bottom : middle(box) < here.top,
  );
  const distance = (box: DOMRect) => Math.abs(middle(box) - middle(here));
  const row = beyond.reduce<DOMRect | undefined>(
    (nearest, { box }) =>
      nearest === undefined || distance(box) < distance(nearest) ? box : nearest,
    undefined,
  );
  if (row === undefined) return undefined;
  const x = center(here);
  const gap = (box: DOMRect) => Math.max(box.left - x, x - box.right, 0);
  const inRow = beyond.filter(({ box }) => middle(box) >= row.top && middle(box) <= row.bottom);
  inRow.sort(
    (a, b) => gap(a.box) - gap(b.box) || Math.abs(center(a.box) - x) - Math.abs(center(b.box) - x),
  );
  return inRow[0]?.item;
}

/**
 * roving tabindex: 묶음(탭, 메뉴, 도구 모음)에 Tab은 한 번만 멈추고 안에서는 화살표·Home·End로 옮긴다 (APG).
 * 항목 요소는 `data-roving-index` 속성으로 찾으므로 ref를 따로 모으지 않아도 된다.
 */
export function useRovingTabIndex(
  containerRef: RefObject<HTMLElement | null>,
  options: RovingTabIndexOptions,
): RovingTabIndex {
  const { count, orientation = 'horizontal', rows = false } = options;
  const { loop = true, initialIndex = 0 } = options;
  const { isDisabled, onMove } = options;
  const [activeIndex, setActiveIndex] = useState(initialIndex);
  const current = Math.min(activeIndex, Math.max(count - 1, 0));

  const move = useCallback(
    (from: number, step: 1 | -1, start?: number) => {
      let index = start ?? from + step;
      for (let tried = 0; tried < count; tried += 1) {
        if (index < 0 || index >= count) {
          if (!loop) return;
          index = (index + count) % count;
        }
        if (isDisabled?.(index) !== true) {
          setActiveIndex(index);
          const target = containerRef.current?.querySelector<HTMLElement>(
            `[data-roving-index="${index}"]`,
          );
          target?.focus();
          onMove?.(index);
          return;
        }
        index += step;
      }
    },
    [containerRef, count, isDisabled, loop, onMove],
  );

  const moveRow = useCallback(
    (from: HTMLElement, direction: 1 | -1) => {
      const container = containerRef.current;
      if (container === null) return;
      const usable = [...container.querySelectorAll<HTMLElement>('[data-roving-index]')].filter(
        (item) => isDisabled?.(Number(item.dataset['rovingIndex'])) !== true,
      );
      const target = nearestInNextRow(from, usable, direction);
      if (target === undefined) return;
      const index = Number(target.dataset['rovingIndex']);
      setActiveIndex(index);
      target.focus();
      onMove?.(index);
    },
    [containerRef, isDisabled, onMove],
  );

  const itemProps = useCallback(
    (index: number) => ({
      tabIndex: index === current ? (0 as const) : (-1 as const),
      'data-roving-index': index,
      onFocus: () => {
        setActiveIndex(index);
      },
      onKeyDown: (event: KeyboardEvent<HTMLElement>) => {
        const horizontal = orientation !== 'vertical';
        const vertical = orientation !== 'horizontal';
        let handled = true;
        if ((event.key === 'ArrowRight' && horizontal) || (event.key === 'ArrowDown' && vertical)) {
          move(index, 1);
        } else if (
          (event.key === 'ArrowLeft' && horizontal) ||
          (event.key === 'ArrowUp' && vertical)
        ) {
          move(index, -1);
        } else if (event.key === 'Home') {
          move(index, 1, 0);
        } else if (event.key === 'End') {
          move(index, -1, count - 1);
        } else if (
          rows &&
          orientation === 'horizontal' &&
          (event.key === 'ArrowDown' || event.key === 'ArrowUp') &&
          !(event.altKey || event.ctrlKey || event.metaKey || event.shiftKey)
        ) {
          // 갈 줄이 없어도 화살표의 기본 동작(페이지 스크롤)은 막는다
          const item = containerRef.current?.querySelector<HTMLElement>(
            `[data-roving-index="${index}"]`,
          );
          if (item) moveRow(item, event.key === 'ArrowDown' ? 1 : -1);
        } else {
          handled = false;
        }
        if (handled) event.preventDefault();
      },
    }),
    [containerRef, count, current, move, moveRow, orientation, rows],
  );

  return { activeIndex: current, setActiveIndex, itemProps };
}

export interface SkipLinkProps extends Omit<AnchorHTMLAttributes<HTMLAnchorElement>, 'href'> {
  /** 본문 영역의 `id`. 그 요소에는 `tabIndex={-1}`을 준다 */
  targetId: string;
}

/**
 * 건너뛰기 링크("본문 바로가기"). 레이아웃 맨 앞에 둔다 (KWCAG 6.4.1).
 * 화면만 스크롤하는 것이 아니라 키보드 초점을 본문으로 실제로 옮긴다.
 * 평소에 숨기려면 초점을 받을 때 보이게 한다(`display: none`으로 숨기면 Tab이 닿지 않는다).
 */
export function SkipLink({ targetId, onClick, children, ...rest }: SkipLinkProps) {
  const handleClick = (event: MouseEvent<HTMLAnchorElement>) => {
    onClick?.(event);
    const target = document.getElementById(targetId);
    if (target === null) return;
    // 주소의 #을 바꾸면 라우터가 이동으로 본다. 초점만 옮긴다(초점을 받으면 브라우저가 그 자리로 스크롤한다)
    event.preventDefault();
    target.focus();
  };
  return (
    <a href={`#${targetId}`} data-kasl-skip-link="" onClick={handleClick} {...rest}>
      {children}
    </a>
  );
}

/** 스스로 초점을 받지 못하는 요소(제목 등)를 코드로 초점을 옮길 수 있게 한다. 버튼처럼 받는 요소에는 달지 않는다(Tab 순서에서 빠진다) */
function makeFocusable(element: HTMLElement | SVGElement): void {
  if (element.tabIndex < 0) element.tabIndex = -1;
}

/** 초점을 받을 요소: ref, 또는 렌더가 끝난 뒤 요소를 찾는 함수(없으면 `null`: 옮기지 않는다) */
export type FocusAfterRenderTarget =
  RefObject<HTMLElement | SVGElement | null> | (() => HTMLElement | SVGElement | null);

/**
 * 상태를 바꾼 뒤 **그 렌더가 화면에 반영된 다음** 초점을 옮기는 요청. 돌려받은 함수를 상태를 바꾸는 자리(`setState` 옆)에서
 * 부르면, 같은 때 바꾼 상태가 반영된 렌더 뒤(`useLayoutEffect`)에 대상을 찾아 `focusByCode`로 옮긴다.
 *
 * 새로 나타날 요소(결과 알림, 다시 붙는 버튼, 오류 표시가 붙은 칸)로 초점을 옮길 때 쓴다. `requestAnimationFrame`에 맡기지 않는다:
 * 비동기 응답 뒤처럼 이벤트 밖에서 바꾼 상태는 React가 다음 화면 갱신보다 늦게 그릴 수 있어, 그 사이에 찾으면 요소가 아직 없거나
 * 비어 있어 초점이 문서로 빠지거나 빈 내용이 읽힌다.
 * 제목처럼 스스로 초점을 받지 못하는 요소에는 `tabindex="-1"`을 준다. 없으면 `focus()`가 말없이 아무 일도 하지 않는다.
 * 함수를 부르는 것만으로도 다시 그리므로 바꾼 상태가 없어도(같은 값) 초점은 옮긴다. 한 렌더 사이에 여러 번 부르면 마지막 것만 옮긴다.
 */
export function useFocusAfterRender(): (target: FocusAfterRenderTarget) => void {
  const pending = useRef<FocusAfterRenderTarget | null>(null);
  const [, setRequests] = useState(0);
  useLayoutEffect(() => {
    const target = pending.current;
    if (target === null) return;
    pending.current = null;
    const element = typeof target === 'function' ? target() : target.current;
    if (element === null) return;
    makeFocusable(element);
    focusByCode(element);
  });
  return useCallback((target: FocusAfterRenderTarget) => {
    pending.current = target;
    setRequests((count) => count + 1);
  }, []);
}

/**
 * 구역 제목(`<h2>` 등)으로 초점을 옮기는 요청. 처리한 뒤 누른 버튼이 사라지거나 결과가 다른 구역에 보일 때 쓴다: 그대로 두면 초점이
 * 문서 처음으로 떨어진다 (KWCAG 6.1.2). 목록에서 행이 사라진 것이면 `useRemovedRowFocus`를 쓴다.
 *
 * ```tsx
 * const [headingRef, focusHeading] = useHeadingFocus();
 * // <h2 ref={headingRef}>…</h2>, 처리한 뒤 대화상자를 닫는 setState 옆에서 focusHeading()
 * ```
 *
 * 초점은 부른 렌더가 화면에 반영된 뒤 옮기므로, 같은 자리에서 닫은 확인 대화상자가 초점을 되돌리고 배경의 `inert`가 풀린 다음이다.
 * 제목의 `tabIndex`는 이 함수가 넣는다.
 *
 * @returns 제목에 달 ref와, 초점을 옮기는 함수(렌더 사이에 바뀌지 않는다)
 */
export function useHeadingFocus(): [RefObject<HTMLHeadingElement | null>, () => void] {
  const ref = useRef<HTMLHeadingElement>(null);
  // 요청 횟수. 바뀔 때마다 한 번 옮긴다
  const [requests, setRequests] = useState(0);
  useLayoutEffect(() => {
    const heading = ref.current;
    if (requests === 0 || heading === null) return;
    heading.tabIndex = -1;
    focusByCode(heading);
  }, [requests]);
  return [
    ref,
    useCallback(() => {
      setRequests((count) => count + 1);
    }, []),
  ];
}

/** 초점이 있던 요소가 사라져 갈 곳을 잃었는지(문서 처음으로 떨어졌는지) */
function focusLost(): boolean {
  const active = document.activeElement;
  return active === null || active === document.body || !active.isConnected;
}

/**
 * 목록의 행이 사라져 초점이 갈 곳을 잃었으면 목록 제목으로 옮긴다 (KWCAG 6.1.2). ref는 목록 제목(표의 `caption`, 구역의 `h2`, 순서
 * 목록의 `ol`)에 달고, 돌려받은 함수는 목록을 다시 불러온 뒤 대화상자를 닫는 `setState`와 같은 자리에서 부른다.
 *
 * - 초점이 남아 있으면(누른 버튼이 그대로 있다) 옮기지 않는다.
 * - 제목도 사라졌으면(마지막 행이 빠져 빈 상태가 보인다) `fallbackId`의 요소로 옮긴다.
 * - 다시 불러온 목록은 요청이 끝난 다음 차례에 그려질 수 있다(TanStack Query의 알림은 `setTimeout(0)`이다). 그때 사라지는
 *   버튼에 초점이 돌아가 있었으면 다시 잃으므로, 그 차례가 지난 뒤 한 번 더 본다.
 */
export function useRemovedRowFocus<Target extends HTMLElement = HTMLElement>(
  fallbackId?: string,
): [RefObject<Target | null>, () => void] {
  const ref = useRef<Target>(null);
  // 요청 횟수. 바뀔 때마다 초점을 잃었는지 본다
  const [requests, setRequests] = useState(0);
  useLayoutEffect(() => {
    if (requests === 0 || !focusLost()) return;
    const target =
      ref.current ?? (fallbackId === undefined ? null : document.getElementById(fallbackId));
    if (target === null) return;
    makeFocusable(target);
    focusByCode(target);
  }, [requests, fallbackId]);
  return [
    ref,
    useCallback(() => {
      const request = () => {
        setRequests((count) => count + 1);
      };
      request();
      setTimeout(request, 0);
    }, []),
  ];
}

export interface RemovedItemFocus<List extends HTMLElement, Fallback extends HTMLElement> {
  /** 항목들을 담은 요소에 단다 */
  listRef: RefObject<List | null>;
  /** 남은 항목이 없을 때 갈 곳([추가] 버튼, 찾는 칸)에 단다 */
  fallbackRef: RefObject<Fallback | null>;
  /** 항목을 빼는 `setState`와 같은 자리에서, 뺀 항목의 차례(0부터)로 부른다. 차례를 주지 않으면 바로 `fallbackRef`로 간다 */
  focusNext: (index?: number) => void;
}

/**
 * 저장하기 전에 폼 안의 항목을 뺐을 때의 초점: 다음 항목, 없으면 앞 항목, 그것도 없으면 `fallbackRef`로 옮긴다 (KWCAG 6.1.2).
 * 항목 안에서는 적는 칸으로, 칸이 없으면 첫 버튼으로 간다(버튼부터 고르면 Enter를 한 번 더 눌렀을 때 다음 항목까지 빠진다).
 * 초점을 잃었을 때만 옮긴다.
 *
 * @param itemSelector `listRef`의 요소 안에서 항목을 찾는 선택자. 주지 않으면 바로 아래 요소가 모두 항목이다
 */
export function useRemovedItemFocus<
  List extends HTMLElement = HTMLElement,
  Fallback extends HTMLElement = HTMLButtonElement,
>(itemSelector = ':scope > *'): RemovedItemFocus<List, Fallback> {
  const listRef = useRef<List>(null);
  const fallbackRef = useRef<Fallback>(null);
  const focusAfterRender = useFocusAfterRender();
  const focusNext = useCallback(
    (index = -1) => {
      focusAfterRender(() => {
        if (!focusLost()) return null;
        const items = [...(listRef.current?.querySelectorAll(itemSelector) ?? [])];
        const next = index < 0 ? undefined : (items[index] ?? items[index - 1]);
        return (
          next?.querySelector<HTMLElement>(':is(input, select, textarea):not([hidden])') ??
          next?.querySelector<HTMLElement>('button, a[href]') ??
          fallbackRef.current
        );
      });
    },
    [focusAfterRender, itemSelector],
  );
  return { listRef, fallbackRef, focusNext };
}

/** 요소의 이름: `aria-label`이 있으면 그것, 없으면 보이는 글 */
function nameOf(element: Element | null | undefined): string {
  return (element?.getAttribute('aria-label') ?? element?.textContent ?? '').trim();
}

/**
 * 저장하면 통째로 새로 그리는 화면(버전을 `key`로 쓰는 폼·상세)의 초점. 새로 그리면 누른 버튼과 대화상자가 함께 사라져 초점이 문서
 * 처음으로 떨어진다 (KWCAG 6.1.2). 새로 그린 화면에서 조금 전 누른 버튼과 이름이 같은 버튼을 찾아 옮기고, 그런 버튼이 없으면(정지가
 * 재개로 바뀌었다 등) 그 구역의 제목으로 옮긴다. 구역도 사라졌으면 `fallbackId`의 요소로 옮긴다.
 *
 * 다시 그려도 남는 바깥 컴포넌트가 부르고, 돌려받은 ref를 바깥의 요소에 단다. 초점을 잃었을 때만 옮긴다.
 *
 * ```tsx
 * const areaRef = useRemountFocus<HTMLDivElement>(data?.version, ADMIN_MAIN_ID);
 * return <div ref={areaRef} className="contents"><Detail key={form.key} … /></div>;
 * ```
 */
export function useRemountFocus<Target extends HTMLElement = HTMLElement>(
  version: unknown,
  fallbackId?: string,
): RefObject<Target | null> {
  const ref = useRef<Target>(null);
  /** 영역 안에서 마지막으로 초점을 받은 요소의 이름과 그 구역의 제목. 대화상자는 `body` 바로 아래에 그려져 여기에 들지 않는다 */
  const last = useRef<{ name: string; section: string } | null>(null);
  useLayoutEffect(() => {
    const area = ref.current;
    if (area === null) return undefined;
    const remember = (event: FocusEvent) => {
      const target = event.target as Element;
      last.current = {
        name: target.tagName === 'BUTTON' ? nameOf(target) : '',
        section: nameOf(target.closest('section')?.querySelector('h2')),
      };
    };
    area.addEventListener('focusin', remember);
    return () => {
      area.removeEventListener('focusin', remember);
    };
  });
  useLayoutEffect(() => {
    const area = ref.current;
    const from = last.current;
    if (area === null || from === null || !focusLost()) return;
    const heading = [...area.querySelectorAll<HTMLElement>('h2')].find(
      (candidate) => nameOf(candidate) === from.section,
    );
    const scope = heading?.closest('section') ?? area;
    const button =
      from.name === ''
        ? undefined
        : [...scope.querySelectorAll<HTMLElement>('button')].find(
            (candidate) => nameOf(candidate) === from.name,
          );
    const target =
      button ?? heading ?? (fallbackId === undefined ? null : document.getElementById(fallbackId));
    if (target === null) return;
    makeFocusable(target);
    focusByCode(target);
  }, [version, fallbackId]);
  return ref;
}
