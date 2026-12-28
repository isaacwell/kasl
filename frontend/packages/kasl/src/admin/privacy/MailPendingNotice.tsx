import { type ReactNode, useRef, useState } from 'react';
import { useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { formatNumber, formatTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { Button } from '../Button.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';

/**
 * 통지 이메일이 전송 중이라는 안내와 [전송 결과 새로 고침]. 새로 고친 결과를 버튼 아래에 보이고 읽는다. 전송이 끝나면 안내와 버튼이
 * 사라지므로 결과 글로 초점을 옮긴다 (KWCAG 6.1.2). 결과를 남기려면 전송 중인 이메일이 없어도 그려 둔다
 */
export function MailPendingNotice({
  pending,
  children,
  refresh,
}: {
  /** 전송 중인 이메일의 수. 0이면 안내를 보이지 않는다 */
  pending: number;
  children: ReactNode;
  /** 전송 결과를 다시 받아 그 수를 돌려준다. 받지 못하면 던진다 */
  refresh: () => Promise<{ pending: number; failed: number }>;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const status = useActionStatus();
  const [busy, setBusy] = useState(false);
  const [finished, setFinished] = useState<string | null>(null);
  const buttonRef = useRef<HTMLButtonElement>(null);
  const finishedRef = useRef<HTMLParagraphElement>(null);
  const focusAfterRender = useFocusAfterRender();

  const press = () => {
    if (busy) return;
    setBusy(true);
    status.start(t('kasl.privacyIncidents.mailPending.refreshing'));
    refresh()
      .then(
        (now) => {
          if (now.pending > 0) {
            status.succeed((time) =>
              t('kasl.privacyIncidents.mailPending.refreshed', {
                time,
                count: formatNumber(now.pending, locale),
              }),
            );
            return;
          }
          const text = t(
            now.failed > 0
              ? 'kasl.privacyIncidents.mailPending.finished.failed'
              : 'kasl.privacyIncidents.mailPending.finished',
            { time: formatTime(Date.now(), locale), count: formatNumber(now.failed, locale) },
          );
          status.reset();
          setFinished(text);
          const active = document.activeElement;
          // 기다리는 사이 다른 곳으로 옮겨 갔으면 초점은 두고 읽기만 한다
          if (active === null || active === document.body || active === buttonRef.current) {
            focusAfterRender(finishedRef);
          } else {
            announce(text);
          }
        },
        (error: unknown) => {
          status.fail(error, { as: 'action' });
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  if (pending > 0) {
    return (
      <>
        <Notice
          tone="info"
          actions={
            <Button
              ref={buttonRef}
              size="sm"
              aria-disabled={busy ? true : undefined}
              onClick={press}
            >
              {t('kasl.privacyIncidents.mailPending.refresh')}
            </Button>
          }
        >
          {children}
        </Notice>
        <ActionStatus state={status.state} />
      </>
    );
  }
  return finished === null ? null : (
    <p ref={finishedRef} tabIndex={-1} data-kasl-mail-finished="">
      {finished}
    </p>
  );
}
