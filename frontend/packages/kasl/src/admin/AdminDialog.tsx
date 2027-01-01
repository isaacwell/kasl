import { useKaslAdminT } from './messages/index.ts';
import { type ReasonVisibility, useReasonHelp } from './reason-help.ts';
import { type ReactNode, type SyntheticEvent, useId, useRef, useState } from 'react';
import { focusByCode } from '../headless/a11y/focus.tsx';
import type { DialogProps } from '../ui/Dialog.tsx';
import {
  type CloseGuard,
  type CloseGuardTexts,
  GuardedDialog,
  useCloseGuard,
} from '../ui/CloseGuard.tsx';
import { useClearFailure, useFailureInDialog } from './Failure.tsx';
import { useUnsavedInput } from './LeaveGuardScope.tsx';
import { TextAreaField } from '../ui/form.tsx';
import { Button } from '../ui/Button.tsx';
import { Alert } from '../ui/Alert.tsx';
import { ErrorIcon } from '../ui/icons.tsx';

export { type CloseGuard, useCloseGuard } from '../ui/CloseGuard.tsx';

export interface AdminDialogProps extends DialogProps {
  /**
   * 입력한 내용이 있으면 닫기 전에 묻는다(`useCloseGuard()`). 입력란이 있는 대화상자에는 꼭 준다: 린트 규칙
   * `kasl/dialog-close-guard`가 빠진 곳을 찾는다
   */
  closeGuard?: CloseGuard;
}

/** 닫기 전의 물음에 쓰는 관리자 화면의 글 */
function useCloseGuardTexts(): CloseGuardTexts {
  const t = useKaslAdminT();
  return {
    body: t('kasl.dialog.discard.body'),
    keep: t('kasl.dialog.discard.keep'),
    discard: t('kasl.dialog.discard.confirm'),
  };
}

/**
 * 관리자 화면의 대화상자. 모양과 동작은 공용 기본 UI(`@isaacwell/kasl/ui`)의 `Dialog`와 같다.
 * 열려 있는 동안 난 실패(`useShowFailure`)를 버튼 줄 위에 보인다: 대화상자 위에 오류 대화상자를 겹쳐 띄우지 않는다. 칸을 고치면
 * 지운다: 고치기 전의 입력에 대한 이유다.
 */
export function AdminDialog({ children, closeGuard, ...props }: AdminDialogProps) {
  const failure = useFailureInDialog(props.open);
  const clearFailure = useClearFailure();
  const texts = useCloseGuardTexts();
  return (
    <GuardedDialog
      {...props}
      guard={closeGuard}
      texts={texts}
      onEdited={() => {
        if (failure !== null) clearFailure();
      }}
      after={
        failure !== null && (
          // 같은 이유로 다시 실패해도 다시 읽히게 새로 만든다
          <Alert key={failure.id} tone={failure.tone}>
            {failure.message}
          </Alert>
        )
      }
    >
      {children}
    </GuardedDialog>
  );
}

/**
 * 화면에 펼친 폼을 닫기 전의 물음. 폼과 함께 그리고, 폼의 [취소]에는 `guard.close`를, 칸에 입력할 때는 `guard.edited`를 부른다.
 * 처음 초점은 [계속 입력]이고 Esc도 계속 입력하는 쪽이다. 닫으면 초점이 누른 버튼으로 돌아간다.
 */
export function CloseGuardConfirm({ guard }: { guard: CloseGuard }) {
  const t = useKaslAdminT();
  const texts = useCloseGuardTexts();
  return (
    <ConfirmDialog
      open={guard.asking}
      title={t('kasl.content.leave.title')}
      description={t('kasl.dialog.discard.form')}
      confirmLabel={texts.discard}
      cancelLabel={texts.keep}
      danger
      onConfirm={guard.discard}
      onCancel={guard.keep}
    />
  );
}

export interface ConfirmDialogProps {
  open: boolean;
  title: string;
  /** 무엇이 어떻게 되는지 글로 적는다 ("공지 3건을 영구 삭제합니다. 되돌릴 수 없습니다.") */
  description: ReactNode;
  /**
   * 확인하기 전에 살펴볼 내용(보낼 통지의 글, 비교표). 설명 아래, 버튼 위에 그린다.
   * 설명(`description`)은 대화상자가 열릴 때 통째로 읽히므로 길거나 표인 내용은 여기에 둔다
   */
  children?: ReactNode;
  /** 확인 버튼의 글. "확인"이 아니라 동작 이름("영구 삭제")을 쓴다 */
  confirmLabel: string;
  cancelLabel?: string;
  /** 되돌릴 수 없는 작업인지. 확인 버튼이 위험 모양이 된다 */
  danger?: boolean;
  /**
   * 처리 중인지. 확인 버튼을 다시 누르지 못하게 하고, 취소·Esc·닫기로도 닫히지 않는다
   * (닫히면 취소한 것처럼 보이지만 보낸 요청은 끝까지 간다)
   */
  busy?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

/**
 * 확인 대화상자 (`alertdialog`).
 * 처음 초점은 **취소**에 둔다. Enter를 잘못 눌러 되돌릴 수 없는 작업이 실행되지 않게 한다.
 * 위험한 확인 버튼은 취소와 떨어져 반대쪽 끝에 있다(잘못 누르지 않게).
 * 사유를 남겨야 하는 작업은 `ReasonDialog`를 쓴다.
 */
export function ConfirmDialog({
  open,
  title,
  description,
  children,
  confirmLabel,
  cancelLabel,
  danger = false,
  busy = false,
  onConfirm,
  onCancel,
}: ConfirmDialogProps) {
  const t = useKaslAdminT();
  const cancelRef = useRef<HTMLButtonElement>(null);
  const cancel = () => {
    if (!busy) onCancel();
  };
  return (
    <AdminDialog
      open={open}
      onClose={cancel}
      role="alertdialog"
      title={title}
      description={description}
      initialFocus={cancelRef}
      pinFooter={children !== undefined}
      footer={
        <>
          <Button ref={cancelRef} aria-disabled={busy ? true : undefined} onClick={cancel}>
            {cancelLabel ?? t('kasl.confirm.cancel')}
          </Button>
          <Button
            variant={danger ? 'danger' : 'primary'}
            aria-disabled={busy ? true : undefined}
            onClick={() => {
              if (!busy) onConfirm();
            }}
          >
            {confirmLabel}
          </Button>
        </>
      }
    >
      {children}
    </AdminDialog>
  );
}

interface ReasonDialogBaseProps {
  open: boolean;
  title: string;
  /** 무엇이 어떻게 되는지 */
  description: ReactNode;
  /** 확인 버튼의 글 (동작 이름: "권한 변경", "내려받기") */
  confirmLabel: string;
  cancelLabel?: string;
  danger?: boolean;
  /** 처리 중인지. 확인을 다시 누르지 못하고, 취소·Esc·닫기로도 닫히지 않는다(닫히면 취소한 것처럼 보이지만 요청은 끝까지 간다) */
  busy?: boolean;
  /** 사유 칸의 레이블. 기본 "사유" */
  reasonLabel?: string;
  /** 사유 칸의 접어 두는 보조 도움말((?) 버튼) */
  reasonMoreHelp?: string;
  /** 앞뒤 공백을 뺀 사유를 넘긴다 */
  onConfirm: (reason: string) => void;
  onCancel: () => void;
}

/**
 * 사유 칸에 무엇을 입력하는지는 화면마다 다르다: `reasonExample`이나 `reasonHelp` 가운데 하나를 꼭 준다(빠지면 타입 오류).
 */
export type ReasonDialogProps = ReasonDialogBaseProps &
  (
    | {
        /** 공용 도움말 뒤에 붙는 이 화면의 예("예: 부서를 옮겨 이 업무를 맡지 않음") */
        reasonExample: string;
        /**
         * 입력한 사유를 상대방에게 표시하는지(`recipient`), 내부 기록에만 남기는지(`internal`). 공용 도움말이 그 사실과 주의할 점을
         * 알린다. 주지 않으면 감사 로그에 남는다고만 알린다. 실제로 표시하거나 숨기는 일은 화면과 서버가 한다
         */
        reasonVisibility?: ReasonVisibility;
        reasonHelp?: never;
      }
    | {
        /** 공용 도움말 대신 쓰는 사유 칸의 도움말. 무엇을 입력하는지와 남는 곳을 함께 적는다 */
        reasonHelp: string;
        reasonExample?: never;
        reasonVisibility?: never;
      }
  );

/**
 * 사유 입력 대화상자. 권한 변경, 내려받기, 영구 삭제처럼 **사유가 필수**인 작업에 쓴다.
 * 사유가 비어 있으면 칸 옆에 오류를 글로 보이고 초점을 칸으로 돌린다. 입력한 글은 지우지 않는다.
 */
export function ReasonDialog(props: ReasonDialogProps) {
  // 열려 있는 동안만 그린다: 닫으면 입력한 사유도 사라진다. 처리하지 못해 열려 있으면 입력한 사유로 다시 누를 수 있다
  return props.open ? <OpenReasonDialog {...props} /> : null;
}

function OpenReasonDialog({
  title,
  description,
  confirmLabel,
  cancelLabel,
  danger = false,
  busy = false,
  reasonLabel,
  reasonExample,
  reasonVisibility,
  reasonHelp,
  reasonMoreHelp,
  onConfirm,
  onCancel,
}: ReasonDialogProps) {
  const t = useKaslAdminT();
  const helpWithExample = useReasonHelp();
  const [reason, setReason] = useState('');
  const [error, setError] = useState<string | undefined>(undefined);
  const inputRef = useRef<HTMLTextAreaElement>(null);
  const formId = useId();

  useUnsavedInput(reason !== '');
  const guard = useCloseGuard(busy, onCancel);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const trimmed = reason.trim();
    if (trimmed === '') {
      setError(t('kasl.reason.required'));
      if (inputRef.current !== null) focusByCode(inputRef.current);
      return;
    }
    setError(undefined);
    onConfirm(trimmed);
  };

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={title}
      description={description}
      initialFocus={inputRef}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {cancelLabel ?? t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant={danger ? 'danger' : 'primary'}
            aria-disabled={busy ? true : undefined}
          >
            {confirmLabel}
          </Button>
        </>
      }
    >
      <form id={formId} noValidate onSubmit={submit}>
        <TextAreaField
          label={reasonLabel ?? t('kasl.reason.label')}
          help={reasonHelp ?? helpWithExample(reasonExample, reasonVisibility)}
          {...(reasonMoreHelp === undefined ? {} : { moreHelp: reasonMoreHelp })}
          required
          value={reason}
          error={error}
          inputRef={inputRef}
          autoComplete="off"
          onChange={(value) => {
            setReason(value);
            setError(undefined);
          }}
        />
      </form>
    </AdminDialog>
  );
}

export interface ReauthPromptProps {
  open: boolean;
  /** 기본 "본인 확인이 필요합니다" */
  title?: string;
  /** 왜 다시 인증해야 하는지. 기본 "계속하려면 패스키로 다시 인증해 주세요." */
  description?: ReactNode;
  /**
   * 패스키 인증을 실행한다(WebAuthn 호출과 서버 확인). `AuthProvider`가 넣는다.
   * 실패하거나 사용자가 취소하면 던진다.
   */
  onReauth: () => Promise<void>;
  /** 인증이 끝났을 때. 대화상자를 닫고 하던 작업을 잇는다 */
  onSuccess: () => void;
  onCancel: () => void;
}

/**
 * 재인증 요청 대화상자(`@RequiresReauth` 작업, 최대 유지 시간이 끝나기 전의 재인증).
 * 패스키 호출은 주입받는다. 이 부품은 기다리는 중·실패를 글과 `role="status"`·`role="alert"`로 알리고,
 * 실패해도 대화상자와 뒤 화면의 입력 내용을 그대로 둔다.
 */
export function ReauthPrompt({
  open,
  title,
  description,
  onReauth,
  onSuccess,
  onCancel,
}: ReauthPromptProps) {
  const t = useKaslAdminT();
  const [state, setState] = useState<'idle' | 'pending' | 'failed'>('idle');
  const actionRef = useRef<HTMLButtonElement>(null);

  const run = () => {
    if (state === 'pending') return;
    setState('pending');
    onReauth().then(
      () => {
        setState('idle');
        onSuccess();
      },
      () => {
        setState('failed');
      },
    );
  };

  const cancel = () => {
    setState('idle');
    onCancel();
  };

  return (
    <AdminDialog
      open={open}
      onClose={cancel}
      title={title ?? t('kasl.reauth.title')}
      description={description ?? t('kasl.reauth.body')}
      initialFocus={actionRef}
      footer={
        <>
          <Button onClick={cancel}>{t('kasl.confirm.cancel')}</Button>
          <Button
            ref={actionRef}
            variant="primary"
            aria-disabled={state === 'pending' ? true : undefined}
            onClick={run}
          >
            {t('kasl.reauth.action')}
          </Button>
        </>
      }
    >
      <p role="status">{state === 'pending' ? t('kasl.reauth.pending') : ''}</p>
      {state === 'failed' && (
        <p role="alert" className="text-danger flex items-start gap-1 font-medium">
          <ErrorIcon className="mt-0.5 size-5 shrink-0" />
          {t('kasl.reauth.failed')}
        </p>
      )}
    </AdminDialog>
  );
}
