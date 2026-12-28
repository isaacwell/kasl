import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { AdminDialog, useCloseGuard } from '../../admin/AdminDialog.tsx';
import { SelectField, TextAreaField } from '../../admin/AdminForm.tsx';
import { Button } from '../../admin/Button.tsx';
import { useReasonHelp } from '../../admin/reason-help.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { COMMENT_REASONS, type CommentAdminReason } from './api.ts';
import { useCommentAdminT } from './messages/index.ts';

/** 글쓴이에게 사유를 알리는 동작. 사유가 필수다 */
export type ModerateAction = 'HIDE' | 'DELETE';

/** 사유가 필수인 동작인지(승인과 숨김 해제는 묻지 않고 바로 한다) */
export const isModerateAction = (action: string): action is ModerateAction =>
  action === 'HIDE' || action === 'DELETE';

export interface ModerateDialogProps {
  /** 묻고 있는 동작. 없으면 닫혀 있다 */
  action: ModerateAction | null;
  /** 무엇이 어떻게 되는지 */
  description: string;
  /** 사유 칸의 도움말(기록과 글쓴이 알림). 주지 않으면 기본 안내 */
  reasonHelp?: string;
  /** 근거가 "기타"인 보류가 덮는 댓글을 지울 때: 지우는 까닭을 글로 더 받는다 */
  holdReasonRequired?: boolean;
  busy: boolean;
  onConfirm: (action: ModerateAction, reason: CommentAdminReason, holdReason?: string) => void;
  onCancel: () => void;
}

/**
 * 댓글을 숨기거나 지우기 전에 사유를 받는 대화상자. 사유는 글쓴이에게 메일로 가므로 처음에 아무것도 고르지 않은 채 두고, 고르지 않고
 * 누르면 칸 옆 글로 알리고 초점을 그 칸으로 옮긴다. 처리하지 못하면 고른 사유를 그대로 두고 까닭을 안에 보인다.
 */
export function ModerateDialog({ action, ...props }: ModerateDialogProps) {
  // 열려 있는 동안만 그린다: 닫으면 고른 사유와 입력한 글도 사라진다
  return action === null ? null : <OpenModerateDialog action={action} {...props} />;
}

function OpenModerateDialog({
  action,
  description,
  reasonHelp,
  holdReasonRequired = false,
  busy,
  onConfirm,
  onCancel,
}: ModerateDialogProps & { action: ModerateAction }) {
  const t = useCommentAdminT();
  const holdHelp = useReasonHelp();
  const [reason, setReason] = useState<CommentAdminReason | ''>('');
  const [holdReason, setHoldReason] = useState('');
  const [errors, setErrors] = useState<{ reason?: string; holdReason?: string }>({});
  const reasonRef = useRef<HTMLElement>(null);
  const holdReasonRef = useRef<HTMLTextAreaElement>(null);
  const formId = useId();
  const guard = useCloseGuard(busy, onCancel);
  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const hold = holdReason.trim();
    const found: { reason?: string; holdReason?: string } = {
      ...(reason === '' ? { reason: t('kasl.comments.reason.required') } : {}),
      ...(holdReasonRequired && hold === '' ? { holdReason: t('kasl.reason.required') } : {}),
    };
    setErrors(found);
    if (reason === '') {
      if (reasonRef.current !== null) focusByCode(reasonRef.current);
      return;
    }
    if (found.holdReason !== undefined) {
      if (holdReasonRef.current !== null) focusByCode(holdReasonRef.current);
      return;
    }
    if (holdReasonRequired) onConfirm(action, reason, hold);
    else onConfirm(action, reason);
  };

  return (
    <AdminDialog
      open
      onClose={guard.close}
      // 고른 사유 하나는 다시 고르면 된다. 글을 입력하는 칸이 있을 때만 묻는다
      {...(holdReasonRequired ? { closeGuard: guard } : {})}
      title={t(
        action === 'DELETE'
          ? 'kasl.comments.action.delete.title'
          : 'kasl.comments.action.hide.title',
      )}
      description={description}
      initialFocus={reasonRef}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant={action === 'DELETE' ? 'danger' : 'primary'}
            aria-disabled={busy ? true : undefined}
          >
            {t(`kasl.comments.action.${action}`)}
          </Button>
        </>
      }
    >
      <form id={formId} noValidate onSubmit={submit} className="flex flex-col gap-6">
        <SelectField
          label={t('kasl.comments.reason.label')}
          help={reasonHelp ?? t('kasl.comments.reason.help')}
          required
          value={reason}
          error={errors.reason}
          inputRef={reasonRef}
          onChange={(value) => {
            setReason(value as CommentAdminReason | '');
            setErrors((current) =>
              current.holdReason === undefined ? {} : { holdReason: current.holdReason },
            );
          }}
          options={[
            // 처음 값. 고르면 다시 이 값으로 돌릴 수 없다
            ...(reason === '' ? [{ value: '', label: t('kasl.comments.reason.choose') }] : []),
            ...COMMENT_REASONS.map((value) => ({
              value,
              label: t(`kasl.comments.reason.${value}`),
            })),
          ]}
        />
        {holdReasonRequired && (
          <TextAreaField
            label={t('kasl.comments.retention.holdReason')}
            help={holdHelp(t('kasl.reason.example.purgeHeld'))}
            required
            autoComplete="off"
            value={holdReason}
            error={errors.holdReason}
            inputRef={holdReasonRef}
            onChange={(value) => {
              setHoldReason(value);
              setErrors((current) =>
                current.reason === undefined ? {} : { reason: current.reason },
              );
            }}
          />
        )}
      </form>
    </AdminDialog>
  );
}
