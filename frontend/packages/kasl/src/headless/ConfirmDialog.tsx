import { type ReactNode, useRef } from 'react';
import { useKaslT } from '../i18n/react.tsx';
import { Dialog, DialogDescription, DialogTitle } from './Dialog.tsx';

/** 확인 대화상자의 부분마다 입힐 클래스 */
export interface ConfirmDialogClassNames {
  /** 대화상자 상자 */
  panel?: string | undefined;
  /** 화면을 덮는 배경 */
  backdrop?: string | undefined;
  title?: string | undefined;
  description?: string | undefined;
  /** 실패한 이유. 이유가 있을 때만 붙는다 */
  error?: string | undefined;
  /** 버튼 줄. [취소]가 앞, 확인이 뒤다. 둘을 떨어뜨린다 */
  actions?: string | undefined;
  cancel?: string | undefined;
  confirm?: string | undefined;
  /** 되돌릴 수 없는 일(`danger`)의 확인 버튼. 없으면 `confirm` */
  dangerConfirm?: string | undefined;
}

export interface ConfirmDialogProps {
  open: boolean;
  title: string;
  /** 무엇이 바뀌고 되돌릴 수 있는지 */
  description: ReactNode;
  /** 확인 버튼의 글. "확인"이 아니라 하는 일을 그대로 적는다("삭제") */
  confirmLabel: string;
  /** 기본은 "취소" */
  cancelLabel?: string | undefined;
  /** 되돌릴 수 없는 일인지. 확인 버튼이 `dangerConfirm` 모양이 된다. 되돌릴 수 없다는 것은 `description`에도 글로 적는다 */
  danger?: boolean | undefined;
  /**
   * 처리 중인지. 확인 버튼을 다시 누를 수 없고 [취소]·Esc로도 닫히지 않는다(`aria-disabled`, 초점은 남는다).
   * 닫히면 취소한 것처럼 보이지만 보낸 요청은 끝까지 가기 때문이다.
   * 빠뜨리면 두 번 눌러 요청이 두 번 가므로 꼭 준다(빠지면 타입 오류)
   */
  busy: boolean;
  /** 처리하지 못한 이유. 대화상자 안에 보이고 읽힌다. 없으면 null. 실패를 빠뜨리지 않게 꼭 준다(빠지면 타입 오류) */
  error: ReactNode;
  onConfirm: () => void;
  /** [취소]나 Esc. 처리 중에는 부르지 않는다 */
  onCancel: () => void;
  classNames?: ConfirmDialogClassNames | undefined;
}

/**
 * 확인 대화상자 (APG Alert Dialog, WCAG 3.3.4 오류 예방). 되돌릴 수 없거나 밖으로 나가는 일을 하기 전에 한 번 더 묻는다.
 * 모양이 없다. 공개 화면의 기본 모양은 `@isaacwell/kasl/site-ui`의 `ConfirmDialog`다.
 *
 * - 처음 초점은 **[취소]**다: Enter를 두 번 눌러도 아무것도 바뀌지 않는다.
 * - 버튼은 [취소], 확인의 차례다. 화면을 오가도 같은 자리의 버튼이 같은 일을 한다.
 * - 실패하면 닫지 않고 `error`로 이유를 보인다. 성공했을 때만 `open`을 끈다.
 * - 닫으면 연 버튼으로 초점이 돌아간다. 성공해 그 버튼이 사라지면 부르는 쪽이 다음 자리(`useFocusAfterRender`)로 옮긴다.
 */
export function ConfirmDialog({
  open,
  title,
  description,
  confirmLabel,
  cancelLabel,
  danger = false,
  busy,
  error,
  onConfirm,
  onCancel,
  classNames = {},
}: ConfirmDialogProps) {
  const t = useKaslT();
  const cancelRef = useRef<HTMLButtonElement>(null);
  const cancel = () => {
    if (!busy) onCancel();
  };
  const failed = error !== null && error !== undefined && error !== '' && error !== false;
  return (
    <Dialog
      open={open}
      role="alertdialog"
      onClose={cancel}
      initialFocus={cancelRef}
      {...(classNames.panel === undefined ? {} : { className: classNames.panel })}
      {...(classNames.backdrop === undefined ? {} : { backdropClassName: classNames.backdrop })}
    >
      <DialogTitle className={classNames.title}>{title}</DialogTitle>
      <DialogDescription className={classNames.description}>{description}</DialogDescription>
      {/* 내용이 없어도 자리는 늘 있어야 나타날 때 읽힌다 */}
      <div role="alert" className={failed ? classNames.error : undefined}>
        {failed ? error : null}
      </div>
      <div className={classNames.actions}>
        <button
          ref={cancelRef}
          type="button"
          aria-disabled={busy ? true : undefined}
          className={classNames.cancel}
          onClick={cancel}
        >
          {cancelLabel ?? t('kasl.dialog.cancel')}
        </button>{' '}
        <button
          type="button"
          aria-disabled={busy ? true : undefined}
          className={danger ? (classNames.dangerConfirm ?? classNames.confirm) : classNames.confirm}
          onClick={() => {
            if (!busy) onConfirm();
          }}
        >
          {confirmLabel}
        </button>
      </div>
    </Dialog>
  );
}
