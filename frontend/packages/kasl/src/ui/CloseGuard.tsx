import {
  type ComponentType,
  type ReactNode,
  useId,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { Button } from './Button.tsx';
import { Dialog, type DialogProps } from './Dialog.tsx';

/** 입력하는 대화상자와 펼침 폼의 닫기. `useCloseGuard`가 만들고 `AdminDialog`의 `closeGuard`에 준다 */
export interface CloseGuard {
  /** [취소], Esc, 닫기 버튼. 입력한 내용이 있으면 닫지 않고 묻는다. 처리 중에는 아무것도 하지 않는다 */
  close: () => void;
  /** 닫을지 묻고 있는지 */
  asking: boolean;
  /** 칸에 입력했다 */
  edited: () => void;
  /** 닫지 않고 계속 입력한다 */
  keep: () => void;
  /** 입력한 내용을 버리고 닫는다 */
  discard: () => void;
  /**
   * 입력한 내용이 없는 처음 상태로 되돌린다. 폼을 닫아도 `useCloseGuard`를 부른 컴포넌트가 남는 자리에서 저장한 뒤나 다시 열 때
   * 부른다. 열려 있는 동안만 그리는 대화상자는 부를 일이 없다
   */
  reset: () => void;
}

/**
 * 입력한 내용이 있는 대화상자를 닫기 전에 묻는다. 대화상자 위에 대화상자를 겹치지 않고, 같은 대화상자의 버튼 줄이 물음으로 바뀐다.
 * 아무것도 입력하지 않았으면 바로 닫는다. 화면에 펼친 폼의 [취소]는 같은 값을 `CloseGuardConfirm`에 주어 대화상자로 묻는다.
 */
export function useCloseGuard(busy: boolean, onClose: () => void): CloseGuard {
  const editedRef = useRef(false);
  const [asking, setAsking] = useState(false);
  const reset = () => {
    editedRef.current = false;
    setAsking(false);
  };
  return {
    asking,
    close: () => {
      if (busy) return;
      // 묻는 중의 Esc는 계속 입력이다: 두 번 눌러 입력한 내용을 잃지 않는다
      if (asking) setAsking(false);
      else if (editedRef.current) setAsking(true);
      else onClose();
    },
    edited: () => {
      editedRef.current = true;
      if (asking) setAsking(false);
    },
    keep: () => {
      setAsking(false);
    },
    discard: () => {
      reset();
      onClose();
    },
    reset,
  };
}

/** 닫기 전의 물음에 쓰는 글. 관리자 화면과 편집기가 저마다의 문구 사전에서 준다 */
export interface CloseGuardTexts {
  /** 닫으면 무엇이 사라지는지 */
  body: string;
  keep: string;
  discard: string;
}

export interface GuardedDialogProps extends DialogProps {
  /** 그릴 대화상자. 기본은 공용 기본 UI의 `Dialog` */
  dialog?: ComponentType<DialogProps>;
  /** 없으면 묻지 않고 닫는다 */
  guard: CloseGuard | undefined;
  texts: CloseGuardTexts;
  /** 칸에 입력했다 */
  onEdited?: () => void;
  /** 입력하는 칸 아래, 묻지 않는 동안 보이는 것(실패한 이유) */
  after?: ReactNode;
}

/** 입력한 내용이 있으면 닫기 전에 버튼 줄이 물음으로 바뀌는 대화상자. 관리자 화면은 `AdminDialog`를 쓴다 */
export function GuardedDialog({
  dialog: Base = Dialog,
  guard,
  texts,
  onEdited,
  after,
  children,
  footer,
  ...props
}: GuardedDialogProps) {
  const edited = () => {
    guard?.edited();
    onEdited?.();
  };
  const askId = useId();
  const asking = guard?.asking === true;
  const keepRef = useRef<HTMLButtonElement>(null);
  const contentRef = useRef<HTMLDivElement>(null);
  /** 묻기 전에 초점이 있던 칸. [취소]에서 물었으면 그 버튼은 물음으로 바뀌며 사라진다 */
  const beforeRef = useRef<HTMLElement | null>(null);
  const askedRef = useRef(false);
  const initialFocus = props.initialFocus;
  useLayoutEffect(() => {
    if (asking === askedRef.current) return;
    askedRef.current = asking;
    if (asking) {
      const active = document.activeElement;
      beforeRef.current =
        active instanceof HTMLElement && contentRef.current?.contains(active) === true
          ? active
          : null;
      if (keepRef.current !== null) focusByCode(keepRef.current);
      return;
    }
    const back =
      beforeRef.current?.isConnected === true ? beforeRef.current : initialFocus?.current;
    if (back !== null && back !== undefined) focusByCode(back);
  }, [asking, initialFocus]);
  return (
    <Base
      {...props}
      footer={
        asking ? (
          <>
            <Button ref={keepRef} aria-describedby={askId} onClick={guard.keep}>
              {texts.keep}
            </Button>
            <Button variant="danger" onClick={guard.discard}>
              {texts.discard}
            </Button>
          </>
        ) : (
          footer
        )
      }
    >
      <div ref={contentRef} className="contents" onInput={edited} onChange={edited}>
        {children}
      </div>
      {!asking && after}
      {asking && (
        <p id={askId} className="font-bold">
          {texts.body}
        </p>
      )}
    </Base>
  );
}
