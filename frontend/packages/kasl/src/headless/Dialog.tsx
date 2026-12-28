import {
  type HTMLAttributes,
  type KeyboardEvent,
  type MouseEvent,
  type ReactNode,
  type Ref,
  type RefObject,
  createContext,
  useCallback,
  useContext,
  useEffect,
  useId,
  useMemo,
  useRef,
} from 'react';
import { createPortal } from 'react-dom';
import { useFocusTrap, useInertOthers } from './a11y/focus.tsx';
import { isComposingKey } from './a11y/keys.ts';

interface DialogContextValue {
  titleId: string;
  descriptionId: string;
}

const DialogContext = createContext<DialogContextValue | null>(null);

function useDialogContext(): DialogContextValue {
  const context = useContext(DialogContext);
  if (context === null) throw new Error('Dialog 밖에서는 쓸 수 없습니다');
  return context;
}

let scrollLocks = 0;
let unlockedOverflow = '';

/**
 * 배경의 스크롤을 멈춘다. 겹친 대화상자는 함께 사라질 때 바깥 것이 먼저 정리될 수 있어, 저마다 앞의 값을 되돌리면 안쪽 것이 멈춘
 * 상태를 되살려 화면이 스크롤되지 않는다. 그래서 수를 세어 마지막 것이 닫힐 때만 되돌린다
 */
function lockBodyScroll(): () => void {
  const { style } = document.body;
  if (scrollLocks === 0) {
    unlockedOverflow = style.overflow;
    style.overflow = 'hidden';
  }
  scrollLocks += 1;
  return () => {
    scrollLocks -= 1;
    if (scrollLocks === 0) style.overflow = unlockedOverflow;
  };
}

export interface DialogProps {
  open: boolean;
  /** 닫기 요청 (Esc, 바깥 누름). 닫기 버튼은 내용 안에 직접 둔다 */
  onClose: () => void;
  /**
   * `dialog`: 일반 대화상자. `alertdialog`: 바로 답해야 하는 경고(세션 만료, 되돌릴 수 없는 작업 확인).
   * 경고는 바깥을 눌러도 닫히지 않는다.
   */
  role?: 'dialog' | 'alertdialog';
  /** 처음 초점을 받을 요소. 없으면 첫 번째 조작 요소 */
  initialFocus?: RefObject<HTMLElement | null>;
  /** Esc로 닫을지. 기본 true */
  closeOnEscape?: boolean;
  /** 바깥을 눌러 닫을지. 기본은 `dialog`만 true */
  closeOnBackdrop?: boolean;
  /**
   * 열려 있는 동안 뒤 화면(다른 대화상자도)을 완전히 숨길지. 기본 false. 화면을 떼지 않으므로 입력하던 내용은 닫으면 그대로 보인다.
   * 자리를 비운 사이 로그인이 끝났을 때처럼 뒤의 내용을 다른 사람이 보면 안 되는 경우에 쓴다. 숨기는 규칙은 `styles/base.css`에 있다
   */
  hidesPage?: boolean;
  /** 대화상자 상자의 클래스 */
  className?: string;
  /** 화면을 덮는 배경의 클래스 */
  backdropClassName?: string;
  /** 안에 `DialogTitle`을 반드시 둔다 (대화상자의 이름, KWCAG 6.4.2) */
  children: ReactNode;
}

/**
 * 모달 대화상자 (APG Dialog (Modal), Alert Dialog).
 *
 * - 사용자가 버튼을 눌러 열 때만 쓴다. 페이지를 열 때 저절로 띄우지 않는다 (KWCAG 7.2.1, 심사 오류 26-2).
 * - 열리면 초점이 안으로 들어가고 Tab이 안에서 돈다. 닫히면 연 자리로 돌아간다 (6.1.2).
 * - 배경은 `inert`가 되어 가상 커서도 나가지 못한다. 배경 스크롤도 멈춘다.
 * - 이름은 `DialogTitle`, 설명은 `DialogDescription`으로 연결된다.
 */
export function Dialog({
  open,
  onClose,
  role = 'dialog',
  initialFocus,
  closeOnEscape = true,
  closeOnBackdrop = role === 'dialog',
  hidesPage = false,
  className,
  backdropClassName,
  children,
}: DialogProps) {
  const hostRef = useRef<HTMLDivElement>(null);
  const panelRef = useRef<HTMLDivElement>(null);
  const titleId = useId();
  const descriptionId = useId();
  const context = useMemo(() => ({ titleId, descriptionId }), [titleId, descriptionId]);

  // 순서가 중요하다: 닫힐 때 정리는 선언한 순서로 돈다. 배경의 inert를 먼저 풀어야 연 버튼이 초점을 받을 수 있다
  useInertOthers(hostRef, open);
  const trapKeyDown = useFocusTrap(panelRef, { active: open, initialFocus });

  useEffect(() => (open ? lockBodyScroll() : undefined), [open]);

  const handleKeyDown = useCallback(
    (event: KeyboardEvent) => {
      // 조합 중의 Esc는 입력기의 것이다. 조합을 취소하려다 창이 닫혀 입력한 내용을 잃지 않게 한다
      if (event.key === 'Escape' && closeOnEscape && !isComposingKey(event)) {
        // 겹친 대화상자에서 바깥 것까지 닫히지 않게 한다
        event.stopPropagation();
        onClose();
        return;
      }
      trapKeyDown(event);
    },
    [closeOnEscape, onClose, trapKeyDown],
  );

  const handleBackdropClick = useCallback(
    (event: MouseEvent) => {
      if (closeOnBackdrop && event.target === event.currentTarget) onClose();
    },
    [closeOnBackdrop, onClose],
  );

  if (!open || typeof document === 'undefined') return null;

  return createPortal(
    <DialogContext.Provider value={context}>
      <div ref={hostRef} data-kasl-dialog-root="" data-kasl-hides-page={hidesPage ? '' : undefined}>
        {/* 바깥 누름은 마우스 편의일 뿐이다. 키보드는 Esc와 닫기 버튼으로 닫는다 */}
        {/* eslint-disable-next-line jsx-a11y/click-events-have-key-events, jsx-a11y/no-static-element-interactions */}
        <div className={backdropClassName} data-kasl-backdrop="" onClick={handleBackdropClick}>
          {/* eslint-disable-next-line jsx-a11y/no-static-element-interactions -- 안에서 올라온 Esc와 Tab(초점 가두기)을 받는다 */}
          <div
            ref={panelRef}
            role={role}
            aria-modal="true"
            aria-labelledby={titleId}
            tabIndex={-1}
            className={className}
            onKeyDown={handleKeyDown}
          >
            {children}
          </div>
        </div>
      </div>
    </DialogContext.Provider>,
    document.body,
  );
}

export interface DialogTitleProps extends Omit<HTMLAttributes<HTMLHeadingElement>, 'id'> {
  /** 열린 채로 내용이 바뀌는 대화상자가 새 제목으로 초점을 옮길 때 쓴다(`tabIndex={-1}`과 함께) */
  ref?: Ref<HTMLHeadingElement>;
  children: ReactNode;
}

/** 대화상자의 제목(`<h2>`)이자 이름. */
export function DialogTitle({ children, ...rest }: DialogTitleProps) {
  const { titleId } = useDialogContext();
  return (
    <h2 id={titleId} {...rest}>
      {children}
    </h2>
  );
}

export interface DialogDescriptionProps extends Omit<HTMLAttributes<HTMLDivElement>, 'id'> {
  children: ReactNode;
}

/**
 * 대화상자가 열릴 때 제목 다음에 읽히는 설명. 무엇이 일어나는지 글로 적는다.
 * 그려졌을 때만 대화상자에 `aria-describedby`를 건다.
 */
export function DialogDescription({ children, ...rest }: DialogDescriptionProps) {
  const { descriptionId } = useDialogContext();
  const connect = useCallback(
    (node: HTMLDivElement | null) => {
      const dialog = node?.closest('[role="dialog"],[role="alertdialog"]');
      dialog?.setAttribute('aria-describedby', descriptionId);
      return () => {
        dialog?.removeAttribute('aria-describedby');
      };
    },
    [descriptionId],
  );
  return (
    <div id={descriptionId} ref={connect} {...rest}>
      {children}
    </div>
  );
}
