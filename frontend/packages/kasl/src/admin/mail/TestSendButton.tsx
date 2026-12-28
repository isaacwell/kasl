import { useId, useState } from 'react';
import { ACCOUNT_PATH, useMe } from '../auth/AuthProvider.tsx';
import { Button, TextLink } from '../Button.tsx';
import { describeManageError } from '../manage/actions.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';

export interface TestSendButtonProps {
  /** 테스트 메일 한 통을 보낸다. 서버가 로그인한 관리자의 확인된 주소로만 보낸다(주소를 넘기지 않는다) */
  send: () => Promise<unknown>;
  /** 저장하지 않은 수정이 있는지. 있으면 보내지 않는다: 테스트로 받아 본 글과 저장한 글이 달라지지 않게 한다 */
  unsaved?: boolean;
  /** 버튼의 글. 언어가 둘 이상일 때 언어를 넣는다 */
  label?: string;
}

/**
 * [나에게 테스트 발송]. 보낼 수 없을 때(확인된 이메일이 없음, 저장하지 않음)는 버튼을 `aria-disabled`로 두고 이유를 버튼에 이어
 * 읽히게 한다. 결과와 실패(한도 초과 등)는 버튼 아래에 알린다.
 */
export function TestSendButton({ send, unsaved = false, label }: TestSendButtonProps) {
  const t = useKaslAdminT();
  const me = useMe();
  const helpId = useId();
  const [busy, setBusy] = useState(false);
  const [sent, setSent] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const address = me.emailVerified ? me.email : null;
  const blocked = address === null || unsaved;
  const run = () => {
    if (blocked || busy) return;
    setBusy(true);
    setSent(false);
    setFailure(null);
    send()
      .then(
        () => {
          setSent(true);
        },
        (error: unknown) => {
          setFailure(describeManageError(error, t)?.message ?? null);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };
  return (
    <div className="flex flex-col items-start gap-2" data-kasl-mail-test="">
      <Button
        aria-disabled={blocked || busy ? true : undefined}
        aria-describedby={helpId}
        onClick={run}
      >
        {label ?? t('kasl.mailTest.action')}
      </Button>
      <p id={helpId} className="text-text-muted">
        {address === null
          ? t('kasl.mailTest.noEmail')
          : unsaved
            ? t('kasl.mailTest.unsaved')
            : t('kasl.mailTest.help', { address })}
      </p>
      {address === null && <TextLink to={ACCOUNT_PATH}>{t('kasl.mailTest.account')}</TextLink>}
      <p role="status">
        {busy
          ? t('kasl.mailTest.sending')
          : sent && address !== null
            ? t('kasl.mailTest.sent', { address })
            : ''}
      </p>
      {failure !== null && (
        <div role="alert">
          <Notice tone="danger">{failure}</Notice>
        </div>
      )}
    </div>
  );
}
