import { useState } from 'react';
import { ConfirmDialog } from '../headless/ConfirmDialog.tsx';
import { useLocale } from '../i18n/react.tsx';
import { ToneIcon } from '../ui/Alert.tsx';
import { useCommentT } from './messages/index.ts';
import { type CommentClassNames, describeCommentFailure } from './parts.tsx';

/**
 * 회원이 자기 댓글을 지우기 전의 확인 대화상자(공용 `ConfirmDialog`). 댓글 목록과 "내가 작성한 댓글"이 함께 쓴다.
 * 지우는 동안에는 다시 누를 수 없고 닫히지 않는다. 지우지 못하면 열어 둔 채 까닭을 안에 보인다.
 * 여는 동안만 마운트한다.
 */
export function DeleteDialog({
  remove,
  onDeleted,
  onCancel,
  classNames,
}: {
  remove: () => Promise<unknown>;
  onDeleted: () => void;
  onCancel: () => void;
  classNames: CommentClassNames;
}) {
  const t = useCommentT();
  const locale = useLocale();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  return (
    <ConfirmDialog
      open
      danger
      title={t('kasl.comment.dialog.deleteTitle')}
      description={t('kasl.comment.dialog.deleteBody')}
      confirmLabel={t('kasl.comment.confirmDelete')}
      cancelLabel={t('kasl.comment.action.cancel')}
      busy={busy}
      error={
        error === null ? null : (
          <>
            <ToneIcon tone="danger" />
            {error}
          </>
        )
      }
      onConfirm={() => {
        setBusy(true);
        setError(null);
        remove().then(onDeleted, (failure: unknown) => {
          setBusy(false);
          setError(describeCommentFailure(failure, t, locale));
        });
      }}
      onCancel={onCancel}
      classNames={{
        panel: classNames.dialog,
        backdrop: classNames.dialogBackdrop,
        title: classNames.dialogTitle,
        error: classNames.alert,
        actions: classNames.dialogActions ?? classNames.actions,
        cancel: classNames.secondaryButton,
        confirm: classNames.button,
        dangerConfirm: classNames.dangerButton,
      }}
    />
  );
}
