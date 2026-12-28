import {
  ConfirmDialog as HeadlessConfirmDialog,
  type ConfirmDialogProps as HeadlessConfirmDialogProps,
} from '../headless/ConfirmDialog.tsx';
import { ToneIcon } from '../ui/Alert.tsx';
import { alertClass, dialogClassNames } from './classes.ts';
import { primaryButtonClass, dangerButtonClass, subtleButtonClass } from './parts.tsx';

export interface ConfirmDialogProps extends Omit<
  HeadlessConfirmDialogProps,
  'classNames' | 'error'
> {
  /** 처리하지 못한 이유의 글. 대화상자 안에 오류 아이콘과 함께 보이고 읽힌다. 없으면 null */
  error: string | null;
}

/**
 * 공개 화면의 확인 대화상자. 삭제처럼 되돌릴 수 없거나 밖으로 나가는 일을 하기 전에 한 번 더 묻는다.
 * 동작은 headless `ConfirmDialog`(처음 초점은 [취소], [취소] → 확인, 처리 중 다시 누르기와 닫기 막기)이고 모양은 사이트 토큰이다.
 * 대화상자를 직접 조립하지 않고 이것을 쓴다. 관리자 화면은 `@isaacwell/kasl/admin`의 `ConfirmDialog`를 쓴다.
 */
export function ConfirmDialog({ error, ...props }: ConfirmDialogProps) {
  return (
    <HeadlessConfirmDialog
      {...props}
      error={
        error === null ? null : (
          <>
            <ToneIcon tone="danger" />
            {error}
          </>
        )
      }
      classNames={{
        panel: dialogClassNames.dialog,
        backdrop: dialogClassNames.dialogBackdrop,
        title: dialogClassNames.dialogTitle,
        error: alertClass,
        actions: dialogClassNames.dialogActions,
        cancel: subtleButtonClass,
        confirm: primaryButtonClass,
        dangerConfirm: dangerButtonClass,
      }}
    />
  );
}
