import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { AdminDialog, useCloseGuard } from '../../admin/AdminDialog.tsx';
import { TextAreaField } from '../../admin/AdminForm.tsx';
import { Button } from '../../admin/Button.tsx';
import { useUnsavedInput } from '../../admin/LeaveGuardScope.tsx';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import type { MemberDetail } from './api.ts';
import { useMemberAdminT } from './messages/index.ts';

/** 회원 상세의 조치 구역에 두는 [2단계 로그인 끄기]와 언제 쓰는지의 설명. 2단계 로그인을 사용하는 회원에게만 그린다 */
export function MemberTwoStepAction({ busy, onOpen }: { busy: boolean; onOpen: () => void }) {
  const t = useMemberAdminT();
  const hintId = useId();
  return (
    <div className="mt-4 flex flex-col items-start gap-2" data-kasl-member-two-step="">
      <p id={hintId} className="text-text-muted text-help max-w-3xl">
        {t('kasl.members.twoStep.hint')}
      </p>
      <Button
        aria-disabled={busy ? true : undefined}
        aria-describedby={hintId}
        onClick={() => {
          if (!busy) onOpen();
        }}
      >
        {t('kasl.members.twoStep.title')}
      </Button>
    </div>
  );
}

export interface TwoStepDisableDecision {
  /** 요청한 사람이 회원 본인인지 관리자가 확인한 방법 */
  verification: string;
  reason: string;
}

export type TwoStepDisableErrors = Partial<
  Record<keyof TwoStepDisableDecision, string | undefined>
>;

interface MemberTwoStepDialogProps {
  open: boolean;
  /** 처리 중인지. 확인을 다시 누르지 못하고 취소·Esc로도 닫히지 않는다 */
  busy: boolean;
  member: MemberDetail;
  /** `showErrors`는 서버가 거절한 칸의 오류를 그 칸에 보인다 */
  onConfirm: (
    decision: TwoStepDisableDecision,
    showErrors: (found: TwoStepDisableErrors) => void,
  ) => void;
  onCancel: () => void;
}

/**
 * 2단계 로그인을 끄는 확인 대화상자: 관리자를 속여 남의 계정에 들어가는 데 쓰일 수 있으므로 위험을 알리고, 본인을 확인한 방법과
 * 사유를 꼭 받는다. 빈 칸이 있으면 보내지 않고 첫 칸으로 초점을 옮긴다.
 */
export function MemberTwoStepDialog({ open, ...props }: MemberTwoStepDialogProps) {
  // 열려 있는 동안만 그린다: 열 때마다 빈 칸에서 시작한다
  return open ? <OpenTwoStepDialog {...props} /> : null;
}

function OpenTwoStepDialog({
  busy,
  member,
  onConfirm,
  onCancel,
}: Omit<MemberTwoStepDialogProps, 'open'>) {
  const t = useMemberAdminT();
  const formId = useId();
  const [verification, setVerification] = useState('');
  const [reason, setReason] = useState('');
  const [errors, setErrors] = useState<TwoStepDisableErrors>({});
  const verificationRef = useRef<HTMLTextAreaElement>(null);
  const reasonRef = useRef<HTMLTextAreaElement>(null);
  useUnsavedInput(verification !== '' || reason !== '');
  const guard = useCloseGuard(busy, onCancel);
  /** 칸 옆에 오류를 보이고 첫 오류 칸으로 초점을 옮긴다 */
  const show = (found: TwoStepDisableErrors) => {
    setErrors(found);
    const first =
      found.verification !== undefined
        ? verificationRef.current
        : found.reason !== undefined
          ? reasonRef.current
          : null;
    if (first !== null) focusByCode(first);
  };
  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const decision = { verification: verification.trim(), reason: reason.trim() };
    const found: TwoStepDisableErrors = {};
    if (decision.verification === '') {
      found.verification = t('kasl.members.twoStep.verification.required');
    }
    if (decision.reason === '') found.reason = t('kasl.members.twoStep.reason.required');
    show(found);
    if (Object.keys(found).length === 0) onConfirm(decision, show);
  };
  const title = t('kasl.members.twoStep.title');
  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={title}
      description={[
        t('kasl.members.twoStep.body', { name: member.nickname }),
        t('kasl.members.twoStep.risk'),
        t(member.identityCheck ? 'kasl.members.twoStep.noMail' : 'kasl.members.twoStep.mail'),
      ].join(' ')}
      initialFocus={verificationRef}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant="primary"
            aria-disabled={busy ? true : undefined}
          >
            {title}
          </Button>
        </>
      }
    >
      <form id={formId} noValidate className="flex flex-col gap-4" onSubmit={submit}>
        <TextAreaField
          label={t('kasl.members.twoStep.verification')}
          help={t('kasl.members.twoStep.verification.help')}
          required
          rows={3}
          maxLength={500}
          autoComplete="off"
          value={verification}
          error={errors.verification}
          inputRef={verificationRef}
          onChange={(value) => {
            setVerification(value);
            setErrors((current) => ({ ...current, verification: undefined }));
          }}
        />
        <TextAreaField
          label={t('kasl.members.twoStep.reason')}
          help={t('kasl.members.twoStep.reason.help')}
          required
          rows={2}
          maxLength={500}
          autoComplete="off"
          value={reason}
          error={errors.reason}
          inputRef={reasonRef}
          onChange={(value) => {
            setReason(value);
            setErrors((current) => ({ ...current, reason: undefined }));
          }}
        />
      </form>
    </AdminDialog>
  );
}
