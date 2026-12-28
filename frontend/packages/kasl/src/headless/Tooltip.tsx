import {
  type PointerEvent,
  type ReactNode,
  useCallback,
  useEffect,
  useId,
  useMemo,
  useRef,
  useState,
} from 'react';
import { type PopupSide, useAnchoredPosition, useDismiss } from './a11y/popup.ts';

/** 포인터를 올린 뒤 툴팁을 띄우기까지 기다리는 시간(ms). 화면을 지나가는 포인터마다 뜨지 않게 한다 */
export const TOOLTIP_SHOW_DELAY = 300;
/**
 * 포인터가 기준 요소를 떠난 뒤 닫기까지 기다리는 시간(ms). 그 사이에 툴팁 위로 옮기면 남는다 (WCAG 1.4.13 "옮겨도 남음").
 * 시간이 지나 저절로 사라지는 것이 아니라 떠난 뒤의 짧은 유예다.
 */
export const TOOLTIP_HIDE_DELAY = 150;

/** 기준 요소(툴팁을 다는 버튼 등)에 펼쳐 넣을 속성 */
export interface TooltipTriggerProps {
  ref: (element: HTMLElement | null) => void;
  'aria-describedby': string;
  onFocus: () => void;
  onBlur: () => void;
  onPointerEnter: (event: PointerEvent) => void;
  onPointerLeave: (event: PointerEvent) => void;
}

export interface TooltipProps {
  /**
   * 툴팁의 글. 보조 설명만 담는다: 터치 기기에서는 뜨지 않을 수 있으므로 꼭 필요한 정보의 유일한 자리로 쓰지 않는다.
   * 링크·버튼 같은 조작 요소를 넣을 수 없게 글자만 받는다(그런 내용은 디스클로저나 대화상자로).
   */
  content: string;
  /** 기준 요소를 그리는 함수. 받은 속성을 초점을 받는 요소(버튼, 링크, 입력란)에 펼친다 */
  children: (props: TooltipTriggerProps) => ReactNode;
  /** 기준 요소의 어느 쪽에 놓을지. 기본 `top`(자리가 없으면 반대쪽) */
  side?: PopupSide;
  className?: string;
  /**
   * 기준 요소에 초점이 있을 때 Esc로 툴팁을 닫으면서 Esc를 기준 요소 쪽에도 넘길지. 기본 false(툴팁만 닫는다).
   * Esc가 이미 뜻을 가진 곳(에디터 도구 모음의 "편집 영역으로 돌아가기")에서 한 번에 둘 다 되게 한다: 화면 낭독기 사용자에게는
   * 툴팁이 보이지 않으므로 툴팁만 닫는 Esc는 아무 일도 없는 키가 된다. 포인터만 올려 뜬 툴팁(초점은 다른 곳)은 true여도 툴팁만 닫는다
   */
  passEscape?: boolean;
  /** true인 동안 띄우지 않는다. 기준 요소가 연 목록(콤보박스의 목록 등)을 툴팁이 가리지 않게 한다 */
  disabled?: boolean;
}

/**
 * 툴팁 (APG Tooltip, WCAG 1.4.13): 초점을 받거나 포인터를 올리면 기준 요소의 보조 설명을 띄운다.
 *
 * - 연결은 기준 요소의 `aria-describedby`다. 툴팁(`role="tooltip"`)은 닫혀 있어도 문서에 남아(`hidden`) 설명으로 읽힌다.
 * - 초점을 받으면 바로, 포인터를 올리면 잠깐 뒤 뜬다. 터치로는 뜨지 않는다.
 * - **Esc로 닫힌다**(초점은 그대로). 닫은 뒤에는 초점이나 포인터가 떠났다 돌아올 때 다시 뜬다.
 * - 포인터를 툴팁 위로 옮겨도 남는다. 초점과 포인터가 모두 떠나거나 Esc를 누를 때까지 **저절로 사라지지 않는다**.
 * - 툴팁 안에는 조작 요소를 두지 않는다. 아이콘 버튼의 이름은 툴팁이 아니라 `aria-label`이 맡는다.
 *
 * 사람 확인(국내 화면 낭독기): 기준 요소에 닿을 때 이름 뒤에 툴팁 글이 설명으로 읽히는지(가상 커서와 Tab 모두),
 * 툴팁이 떠 있을 때 같은 글이 두 번 읽히지 않는지.
 */
export function Tooltip({
  content,
  children,
  side = 'top',
  className,
  passEscape = false,
  disabled = false,
}: TooltipProps) {
  const id = useId();
  const [focused, setFocused] = useState(false);
  const [hovered, setHovered] = useState(false);
  /** Esc로 닫았는지. 초점을 다시 받거나 포인터를 다시 올리면 풀린다 */
  const [dismissed, setDismissed] = useState(false);
  // 기준 요소는 상태로 쥔다(렌더 중에 넘기는 속성이라 ref를 쓰지 않는다). 자리 계산에는 RefObject 모양으로 넘긴다
  const [anchor, setAnchor] = useState<HTMLElement | null>(null);
  const anchorRef = useMemo(() => ({ current: anchor }), [anchor]);
  const tooltipRef = useRef<HTMLDivElement>(null);
  const timer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);
  const open = (focused || hovered) && !dismissed && !disabled;
  const position = useAnchoredPosition(anchorRef, tooltipRef, { open, side, align: 'center' });

  useEffect(
    () => () => {
      clearTimeout(timer.current);
    },
    [],
  );

  const onDismiss = useCallback(() => {
    // 포인터만 올려 둔 경우: 포인터 상태를 풀어 두어야 떠났다 돌아올 때 다시 뜬다
    clearTimeout(timer.current);
    setHovered(false);
    setDismissed(true);
  }, []);
  const refs = useMemo(() => [anchorRef], [anchorRef]);
  useDismiss(refs, {
    enabled: open,
    onDismiss,
    outside: false,
    stopEscape: !passEscape || !focused,
  });

  const pointerIn = (event: PointerEvent, delay: number) => {
    if (event.pointerType === 'touch') return;
    clearTimeout(timer.current);
    if (hovered) return;
    timer.current = setTimeout(() => {
      setHovered(true);
      setDismissed(false);
    }, delay);
  };
  const pointerOut = () => {
    clearTimeout(timer.current);
    timer.current = setTimeout(() => {
      setHovered(false);
    }, TOOLTIP_HIDE_DELAY);
  };

  return (
    <>
      <Trigger
        render={children}
        props={{
          ref: setAnchor,
          'aria-describedby': id,
          onFocus: () => {
            setFocused(true);
            setDismissed(false);
          },
          onBlur: () => {
            setFocused(false);
          },
          onPointerEnter: (event) => {
            pointerIn(event, TOOLTIP_SHOW_DELAY);
          },
          onPointerLeave: pointerOut,
        }}
      />
      <div
        ref={tooltipRef}
        id={id}
        role="tooltip"
        hidden={!open}
        style={position.style}
        data-side={position.side}
        className={className}
        onPointerEnter={(event) => {
          pointerIn(event, 0);
        }}
        onPointerLeave={pointerOut}
      >
        {content}
      </div>
    </>
  );
}

/** 기준 요소를 그린다. 받은 함수를 렌더 중에 부르므로 처리기들을 JSX 속성으로 건네 렌더와 떼어 둔다 */
function Trigger({
  render,
  props,
}: {
  render: TooltipProps['children'];
  props: TooltipTriggerProps;
}) {
  return render(props);
}
