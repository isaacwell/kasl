import { useEffect, useState, useSyncExternalStore } from 'react';
import { useLocation } from 'react-router';
import type { ApiClient } from '../api/client.ts';
import { PageHeading } from '../routing/RouterShell.tsx';
import { useLeaveConfirm } from '../site/leave-confirm.ts';
import {
  captureLinkToken,
  clearLinkToken,
  leaveReopenNotice,
  subscribeLinkToken,
  useLinkTokenGeneration,
  wasLinkOpened,
} from '../site/link-token.ts';
import { ToneIcon } from '../ui/Alert.tsx';
import { ObjectionForm } from './ObjectionForm.tsx';
import { useReportT } from './messages/index.ts';
import { type ReportClassNames, Result } from './parts.tsx';

/** 회원 게시자에게 보낸 링크의 값이 시작하는 글자 (백엔드 `ReportObjections.MEMBER_TOKEN`). 그 회원으로 로그인해야 제출할 수 있다 */
const MEMBER_TOKEN = 'm.';

export interface ReportObjectionClassNames extends ReportClassNames {
  root?: string | undefined;
  title?: string | undefined;
}

export interface ReportObjectionPageProps {
  classNames?: ReportObjectionClassNames;
  /** 기본은 코어의 API 클라이언트(CSRF를 처리한다) */
  client?: ApiClient;
}

/**
 * 이메일의 링크로 여는 의견 제출 화면. 링크의 값은 읽는 즉시 주소에서 지우고 메모리에만 둔다. 이 화면은 어느 글에 어떤 조치가 있었는지
 * 표시하지 않는다: 링크를 다른 사람이 열어도 드러나는 것이 없고, 게시자는 이메일로 이미 알고 있다
 */
export function ReportObjectionPage({ classNames = {}, client }: ReportObjectionPageProps) {
  const t = useReportT();
  const generation = useLinkTokenGeneration();
  return (
    <article className={classNames.root} data-kasl-report-objection-page="">
      <PageHeading {...(classNames.title === undefined ? {} : { className: classNames.title })}>
        {t('kasl.report.objection.title')}
      </PageHeading>
      {/* 열린 화면에 새 링크가 들어오면 처음부터 다시 그린다 */}
      <Linked key={generation} classNames={classNames} client={client} />
    </article>
  );
}

function Linked({
  classNames,
  client,
}: {
  classNames: ReportObjectionClassNames;
  client: ApiClient | undefined;
}) {
  const t = useReportT();
  const token = useSyncExternalStore(subscribeLinkToken, captureLinkToken, () => null);
  const { pathname } = useLocation();
  const opened = useSyncExternalStore(
    subscribeLinkToken,
    () => wasLinkOpened(pathname),
    () => false,
  );
  useEffect(() => leaveReopenNotice, []);
  const [progress, setProgress] = useState({ busy: false, unfinished: false });
  const [submitted, setSubmitted] = useState(false);
  useLeaveConfirm(progress.unfinished && !submitted, t('kasl.report.objection.leave'));
  if (submitted) return <Result classNames={classNames}>{t('kasl.report.objection.done')}</Result>;
  if (token === null) {
    return (
      <p className={classNames.notice} {...(opened ? { 'data-kasl-link-reopen': '' } : {})}>
        <ToneIcon tone="info" />
        {t(opened ? 'kasl.link.reopen' : 'kasl.report.objection.noLink')}
      </p>
    );
  }
  return (
    <>
      <p className={classNames.lead}>{t('kasl.report.objection.lead')}</p>
      {token.startsWith(MEMBER_TOKEN) && (
        <p className={classNames.notice} data-kasl-report-objection-login="">
          <ToneIcon tone="info" />
          {t('kasl.report.objection.login')}
        </p>
      )}
      <ObjectionForm
        of={{ token }}
        classNames={classNames}
        client={client}
        onProgress={setProgress}
        onSubmitted={() => {
          // 한 번만 사용할 수 있는 링크다
          clearLinkToken();
          setSubmitted(true);
        }}
      />
    </>
  );
}
