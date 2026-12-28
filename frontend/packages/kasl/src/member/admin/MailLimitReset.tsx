import { useMemberAdminT } from './messages/index.ts';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { AdminDialog, useCloseGuard } from '../../admin/AdminDialog.tsx';
import { AdminForm, TextAreaField, TextField } from '../../admin/AdminForm.tsx';
import { Button } from '../../admin/Button.tsx';
import { useShowFailure } from '../../admin/Failure.tsx';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { useMemberAdminApi } from './api.ts';

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

interface Errors {
  email?: string | undefined;
  reason?: string | undefined;
}

/**
 * 한 주소의 메일 발송 한도 초기화. 가입·이메일 변경의 인증 코드와 재설정 링크는 한 주소에 한 시간 5통·하루 30통이고,
 * 2단계 로그인의 인증 코드는 따로 한 시간 10통·하루 50통이다.
 * 코드를 받지 못했다는 연락을 받고 본인을 확인한 뒤에 쓴다. 회원이 아닌 가입 시도의 주소도 된다.
 * 회원 목록의 머리말에 있는 버튼으로 대화상자를 연다. 메뉴의 `UPDATE` 권한과 재인증이 필요하고 사유를 꼭 받는다. 감사 로그에는 주소 대신 그 해시의 앞부분이 남는다.
 */
export function MailLimitResetButton({
  onOpen,
  onDone,
}: {
  /** 대화상자를 연다. 앞의 결과를 지울 때 쓴다 */
  onOpen: () => void;
  /** 초기화했다. 화면이 상태 줄에 알린다 */
  onDone: (address: string) => void;
}) {
  const t = useMemberAdminT();
  const [open, setOpen] = useState(false);
  return (
    <>
      <Button
        onClick={() => {
          onOpen();
          setOpen(true);
        }}
      >
        {t('kasl.members.mailLimit.title')}
      </Button>
      {open && (
        <MailLimitResetDialog
          onDone={(address) => {
            setOpen(false);
            onDone(address);
          }}
          onClose={() => {
            setOpen(false);
          }}
        />
      )}
    </>
  );
}

function MailLimitResetDialog({
  onDone,
  onClose,
}: {
  onDone: (address: string) => void;
  onClose: () => void;
}) {
  const t = useMemberAdminT();
  const api = useMemberAdminApi();
  const showFailure = useShowFailure();
  const formId = useId();
  const [email, setEmail] = useState('');
  const [reason, setReason] = useState('');
  const [errors, setErrors] = useState<Errors>({});
  const [sending, setSending] = useState(false);
  const emailRef = useRef<HTMLInputElement>(null);
  const reasonRef = useRef<HTMLTextAreaElement>(null);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (sending) return;
    const address = email.trim();
    const why = reason.trim();
    const next: Errors = {
      email: EMAIL.test(address)
        ? undefined
        : t(address === '' ? 'kasl.member.error.emailRequired' : 'kasl.member.error.emailFormat'),
      reason: why === '' ? t('kasl.members.mailLimit.reasonRequired') : undefined,
    };
    setErrors(next);
    if (next.email !== undefined) {
      if (emailRef.current !== null) focusByCode(emailRef.current);
      return;
    }
    if (next.reason !== undefined) {
      if (reasonRef.current !== null) focusByCode(reasonRef.current);
      return;
    }
    setSending(true);
    api
      .resetMailLimit(address, why)
      .then(
        () => {
          onDone(address);
        },
        (error: unknown) => {
          const fields = fieldErrorsFromApi<{ email: string; reason: string }>(error);
          if (fields !== undefined) {
            setErrors({ email: fields.email, reason: fields.reason });
            return;
          }
          showFailure(error);
        },
      )
      .finally(() => {
        setSending(false);
      });
  };

  const guard = useCloseGuard(sending, onClose);

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={t('kasl.members.mailLimit.title')}
      description={t('kasl.members.mailLimit.description')}
      initialFocus={emailRef}
      footer={
        <>
          <Button aria-disabled={sending ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant="primary"
            aria-disabled={sending ? true : undefined}
          >
            {t('kasl.members.mailLimit.action')}
          </Button>
        </>
      }
    >
      <AdminForm id={formId} onSubmit={submit}>
        <TextField
          label={t('kasl.members.field.email')}
          help={t('kasl.members.mailLimit.emailHelp')}
          moreHelp={t('kasl.members.mailLimit.emailHelp.more')}
          required
          type="email"
          autoComplete="off"
          maxLength={254}
          value={email}
          error={errors.email}
          inputRef={emailRef}
          onChange={setEmail}
        />
        <TextAreaField
          label={t('kasl.members.mailLimit.reason')}
          help={t('kasl.members.mailLimit.reasonHelp')}
          required
          maxLength={500}
          value={reason}
          error={errors.reason}
          inputRef={reasonRef}
          onChange={setReason}
        />
      </AdminForm>
      <p role="status">{sending ? t('kasl.content.working') : ''}</p>
    </AdminDialog>
  );
}
