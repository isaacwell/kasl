import { useCallback, useEffect, useRef } from 'react';

export type Politeness = 'polite' | 'assertive';

/** 알림 영역을 찾는 표식. 대화상자가 배경을 `inert`로 만들 때 이 요소는 건너뛴다. */
export const LIVE_REGION_ATTRIBUTE = 'data-kasl-live';

/** 읽힌 문구를 지우기까지의 시간(ms). 남겨 두면 가상 커서로 읽다가 지난 알림을 만난다 */
const CLEAR_AFTER = 10_000;
/** 알림 영역을 방금 만들었을 때 문구를 넣기까지 기다리는 시간(ms). 빈 영역이 먼저 있어야 변화로 읽힌다 */
const FIRST_MESSAGE_DELAY = 100;

interface Region {
  root: HTMLElement;
  nodes: Record<Politeness, HTMLElement>;
  /** 영역을 방금 만들어 아직 넣지 못한 알림(부른 순서대로). 넣어도 될 때는 null */
  waiting: (() => void)[] | null;
}

let region: Region | undefined;
const lastText: Record<Politeness, string> = { polite: '', assertive: '' };
const clearTimers: Partial<Record<Politeness, ReturnType<typeof setTimeout>>> = {};

function createNode(politeness: Politeness): HTMLElement {
  const node = document.createElement('div');
  node.setAttribute('role', politeness === 'polite' ? 'status' : 'alert');
  node.setAttribute('aria-live', politeness);
  node.setAttribute('aria-atomic', 'true');
  return node;
}

/** 알림 영역이 없으면 `<body>` 끝에 만든다. @returns 영역과, 이번에 새로 만들었는지 */
function ensureRegion(): { region: Region; created: boolean } {
  if (region?.root.isConnected === true) return { region, created: false };
  const root = document.createElement('div');
  root.setAttribute(LIVE_REGION_ATTRIBUTE, '');
  // VisuallyHidden과 같은 값. React 밖에서 만드는 요소라 직접 적는다
  root.style.cssText =
    'position:absolute;width:1px;height:1px;margin:-1px;padding:0;overflow:hidden;clip-path:inset(50%);white-space:nowrap;border:0';
  const nodes = { polite: createNode('polite'), assertive: createNode('assertive') };
  root.append(nodes.polite, nodes.assertive);
  document.body.append(root);
  region = { root, nodes, waiting: null };
  lastText.polite = '';
  lastText.assertive = '';
  return { region, created: true };
}

function write(node: HTMLElement, politeness: Politeness, text: string): void {
  // 같은 문구를 다시 알리면 화면 낭독기가 변화로 보지 않는다. 끝에 보이지 않는 공백을 번갈아 붙여 다른 글로 만든다
  const content = text === lastText[politeness] ? `${text}\u00A0` : text;
  lastText[politeness] = content;
  // 늦게 도는 타이머에서도 불린다. 전역 `document`가 아니라 그 영역의 문서로 만든다
  const message = node.ownerDocument.createElement('span');
  message.textContent = content;
  node.replaceChildren(message);

  clearTimeout(clearTimers[politeness]);
  clearTimers[politeness] = setTimeout(() => {
    node.replaceChildren();
    lastText[politeness] = '';
  }, CLEAR_AFTER);
}

/**
 * 화면 낭독기에 상태 변화를 알린다 (저장 완료, 목록 갱신, 세션 경고 등, KWCAG 8.2.1).
 * 화면의 알림 영역 하나(`<body>` 끝)로 모아서 내보낸다. 초점은 옮기지 않는다.
 *
 * @param politeness `polite`는 읽던 것을 마친 뒤, `assertive`는 바로 읽는다(오류·경고에만 쓴다)
 */
export function announce(text: string, politeness: Politeness = 'polite'): void {
  if (typeof document === 'undefined' || text === '') return;
  const { region: current, created } = ensureRegion();
  const node = current.nodes[politeness];
  if (created) {
    // 빈 영역이 먼저 있어야 변화로 읽힌다. 그동안 온 알림은 모아 두었다가 부른 순서대로 넣는다
    // (바로 넣으면 먼저 부른 알림이 나중에 쓰여 뒤의 알림을 덮는다)
    current.waiting = [];
    setTimeout(() => {
      const waiting = current.waiting ?? [];
      current.waiting = null;
      for (const run of waiting) run();
    }, FIRST_MESSAGE_DELAY);
  }
  if (current.waiting === null) write(node, politeness, text);
  else {
    current.waiting.push(() => {
      write(node, politeness, text);
    });
  }
}

/**
 * 알림 영역을 미리 만들어 둔다. 레이아웃에 한 번 넣는다.
 * 영역이 문구보다 먼저 있어야 첫 알림부터 확실히 읽힌다. 넣지 않아도 `announce`가 처음 부를 때 만든다.
 */
export function LiveRegion() {
  useEffect(() => {
    ensureRegion();
  }, []);
  return null;
}

/** 부품 안에서 쓰는 `announce`. */
export function useAnnounce(): typeof announce {
  return announce;
}

/**
 * 자주 바뀌는 값(진행률, 남은 시간)을 정해진 단계를 넘을 때만 알린다.
 * 매번 읽으면 화면 낭독기가 다른 내용을 읽지 못한다.
 *
 * @param value 지금 값. null이면 알리지 않고 단계를 처음으로 되돌린다
 * @param steps 알릴 단계(오름차순). 값이 단계 이상이 되는 순간 한 번 알린다
 * @param message 단계에 해당하는 문구
 */
export function useSteppedAnnounce(
  value: number | null,
  steps: readonly number[],
  message: (step: number) => string,
  politeness: Politeness = 'polite',
): void {
  const announced = useRef<number | null>(null);
  const messageOf = useRef(message);
  useEffect(() => {
    messageOf.current = message;
  }, [message]);

  const reached = value === null ? null : (steps.findLast((step) => value >= step) ?? null);
  const notify = useCallback(
    (step: number) => {
      announce(messageOf.current(step), politeness);
    },
    [politeness],
  );
  useEffect(() => {
    if (reached === announced.current) return;
    announced.current = reached;
    if (reached !== null) notify(reached);
  }, [reached, notify]);
}
