import { type ReactNode, useId } from 'react';
import { EARLY_PRESS } from './early-press.ts';
import { useControllableState } from './state.ts';

export interface DisclosureProps {
  /** 버튼에 보이는 글 */
  summary: ReactNode;
  children: ReactNode;
  /** 펼친 상태. 주면 밖에서 상태를 쥔다 */
  open?: boolean;
  defaultOpen?: boolean;
  onToggle?: (open: boolean) => void;
  className?: string;
  buttonClassName?: string;
  panelClassName?: string;
}

/**
 * 디스클로저 (APG Disclosure): 버튼 하나가 바로 아래 내용을 보였다 숨겼다 한다.
 * 버튼은 `aria-expanded`와 `aria-controls`를 갖고, 접힌 내용은 `hidden`이라 초점이 가지 않는다 (KWCAG 6.1.2, 심사 오류 11-5).
 * 미리 만든 화면에서 스크립트가 준비되기 전에 누른 것은 준비된 뒤에 반영한다.
 * 제목으로 묶은 여러 구역은 `Accordion`을 쓴다.
 */
export function Disclosure({
  summary,
  children,
  open,
  defaultOpen = false,
  onToggle,
  className,
  buttonClassName,
  panelClassName,
}: DisclosureProps) {
  const [isOpen, setOpen] = useControllableState(open, defaultOpen, onToggle);
  const panelId = useId();
  return (
    <div className={className} data-open={isOpen ? '' : undefined}>
      <button
        type="button"
        aria-expanded={isOpen}
        aria-controls={panelId}
        className={buttonClassName}
        {...EARLY_PRESS}
        onClick={() => {
          setOpen(!isOpen);
        }}
      >
        {summary}
      </button>
      <div id={panelId} hidden={!isOpen} className={panelClassName}>
        {children}
      </div>
    </div>
  );
}
