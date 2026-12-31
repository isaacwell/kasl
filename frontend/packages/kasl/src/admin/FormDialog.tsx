import {
  type ReactNode,
  type RefObject,
  type SyntheticEvent,
  useEffect,
  useId,
  useMemo,
  useRef,
  useState,
} from 'react';
import { AdminDialog, useCloseGuard } from './AdminDialog.tsx';
import { AdminForm } from './AdminForm.tsx';
import { Button } from './Button.tsx';
import { ConflictNotice } from './content/edit.tsx';
import { useUnsavedInput } from './LeaveGuardScope.tsx';
import { useKaslAdminT } from './messages/index.ts';

export interface FormDialogProps {
  title: string;
  /** 제목 다음에 읽히는 설명. 길거나 표인 내용은 `children`의 앞에 둔다 */
  description?: ReactNode;
  /** 제출 버튼의 글(동작 이름) */
  submitLabel: string;
  /** 제출 버튼을 위험 모양으로 그릴지 */
  danger?: boolean;
  /** 처리 중인지(`useManageAction`의 `busy`). 다시 제출하거나 닫지 못한다 */
  busy: boolean;
  /**
   * 제출한 뒤의 확인 대화상자가 떠 있는지. 대화상자를 겹치지 않게 그동안 이 대화상자를 거둔다. 칸의 값은 이 대화상자를 그리는
   * 컴포넌트가 쥐므로 확인을 취소하면 입력한 그대로 다시 열린다
   */
  confirming?: boolean;
  /**
   * 이 폼을 여는 동안 다른 곳에서 먼저 변경되었으면 준다(`useHeldForms`의 `stale`): 안내와 [최신 내용 다시 불러오기]를 폼 위에
   * 표시하고, 누르면 이 함수를 부른다(`useReloadLatest`)
   */
  onReload?: (() => void) | undefined;
  /** 처음 초점. 없으면 첫 입력란 */
  initialFocus?: RefObject<HTMLElement | null> | undefined;
  /** 입력란이 많아 스크롤되는 폼이면 버튼 줄을 대화상자의 아래에 고정해 늘 보이게 한다. 기본은 고정하지 않는다 */
  pinFooter?: boolean;
  /**
   * 제출했을 때. 처리 중에는 부르지 않는다. 검증과 오류 입력란으로 초점을 옮기는 일은 화면이 한다.
   * 폼의 제출 이벤트를 넘기므로 `useForm().handleSubmit`을 그대로 줄 수 있다
   */
  onSubmit: (event: SyntheticEvent) => void;
  onClose: () => void;
  children: ReactNode;
}

const FIRST_FIELD =
  'input:not([type="hidden"]):not([disabled]), textarea:not([disabled]), [role="combobox"]';

/**
 * 처리 버튼으로 여는 폼 대화상자. 상세 화면의 처리 폼과 목록 위의 등록 폼을 본문과 나눈다: 화면이 짧고, 읽는 내용과 입력이 섞이지
 * 않으며, 한 번에 폼 하나만 있다.
 *
 * - 열 때만 그린다(`{open && <EditDialog … />}`). 닫으면 칸의 값이 함께 사라진다.
 * - 입력한 내용이 있으면 닫기 전에 같은 대화상자에서 묻고, `LeaveGuardScope` 안이면 화면을 떠나기 전에도 묻는다.
 * - 실패는 대화상자 안에 보인다(`useShowFailure`, `useManageAction`).
 */
export function FormDialog({
  title,
  description,
  submitLabel,
  danger = false,
  busy,
  confirming = false,
  onReload,
  initialFocus,
  pinFooter = false,
  onSubmit,
  onClose,
  children,
}: FormDialogProps) {
  const t = useKaslAdminT();
  const formId = useId();
  const [edited, setEdited] = useState(false);
  useUnsavedInput(edited);
  const guard = useCloseGuard(busy, onClose);
  const fieldsRef = useRef<HTMLDivElement>(null);
  const submitRef = useRef<HTMLButtonElement>(null);
  // 확인을 거친 뒤에는 첫 칸이 아니라 누르던 제출 버튼으로 돌아온다
  const confirmed = useRef(false);
  useEffect(() => {
    if (confirming) confirmed.current = true;
  }, [confirming]);
  const startAt = useMemo(
    () => ({
      get current() {
        if (confirmed.current) return submitRef.current;
        if (initialFocus !== undefined) return initialFocus.current;
        return fieldsRef.current?.querySelector<HTMLElement>(FIRST_FIELD) ?? null;
      },
    }),
    [initialFocus],
  );
  return (
    <AdminDialog
      open={!confirming}
      onClose={guard.close}
      closeGuard={guard}
      title={title}
      {...(description === undefined ? {} : { description })}
      initialFocus={startAt}
      pinFooter={pinFooter}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            ref={submitRef}
            type="submit"
            form={formId}
            variant={danger ? 'danger' : 'primary'}
            aria-disabled={busy ? true : undefined}
          >
            {submitLabel}
          </Button>
        </>
      }
    >
      {onReload !== undefined && <ConflictNotice onReload={onReload} />}
      <AdminForm
        id={formId}
        onEdit={() => {
          if (!edited) setEdited(true);
        }}
        onSubmit={(event: SyntheticEvent) => {
          event.preventDefault();
          if (!busy) onSubmit(event);
        }}
      >
        <div ref={fieldsRef} className="contents">
          {children}
        </div>
      </AdminForm>
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
    </AdminDialog>
  );
}
