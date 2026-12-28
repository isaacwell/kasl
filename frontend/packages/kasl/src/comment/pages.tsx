import { useEffect, useLayoutEffect, useRef, useState, useSyncExternalStore } from 'react';
import { Link, useLocation } from 'react-router';
import { type ApiClient } from '../api/client.ts';
import { isNoLongerAvailable } from '../api/errors.ts';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { useKaslT, useLocale } from '../i18n/react.tsx';
import { PageHeading, useLocalePath } from '../routing/RouterShell.tsx';
import type { PublicRoute } from '../routing/routes.ts';
import {
  captureLinkToken,
  clearLinkToken,
  leaveReopenNotice,
  subscribeLinkToken,
  useLinkTokenGeneration,
  wasLinkOpened,
} from '../site/link-token.ts';
import {
  COMMENT_DELETE_PATH,
  COMMENT_EMAIL_REMOVE_PATH,
  COMMENT_NOTICE_OFF_PATH,
  COMMENT_POST_NOTICE_OFF_PATH,
  type CommentApi,
  PRIVACY_REQUEST_PATH,
  createCommentApi,
} from './api.ts';
import { commentI18n, useCommentT } from './messages/index.ts';
import { type CommentClassNames, describeCommentFailure } from './parts.tsx';
import { ToneIcon } from '../ui/Alert.tsx';

/*
 * 메일의 링크로 여는 댓글 화면 넷: 비회원 댓글의 삭제 확인(`/comment-delete#<토큰>`), 비회원이 남긴 이메일 지우기
 * (`/comment-email-remove#…`), 댓글 하나의 답글 알림 끄기(`/comment-notice-off#…`),
 * 글 하나의 댓글 알림 끄기(`/comment-post-notice-off#…`). 토큰은 `#` 뒤에 있어 서버 로그와 Referer에 남지 않고, 화면이 읽자마자
 * 주소에서 지운다. 여는 것만으로는 아무것도 바꾸지 않고 버튼을 눌러야 바꾼다(메일 보안 검사기가 링크를 미리 열어도 그대로이게).
 */

interface LinkPageProps {
  title: string;
  lead: string;
  confirm: string;
  done: string;
  invalid: string;
  /** 링크를 쓸 수 없을 때 개인정보 요구 화면의 링크도 보일지 */
  requestLink: boolean;
  run: (token: string) => Promise<unknown>;
  classNames: CommentClassNames;
}

type LinkState = 'ready' | 'working' | 'done' | 'invalid' | 'failed';

function LinkActionPage({
  title,
  lead,
  confirm,
  done,
  invalid,
  requestLink,
  run,
  classNames,
}: LinkPageProps) {
  const t = useCommentT();
  const locale = useLocale();
  const to = useLocalePath();
  // 링크의 문제가 아닌 실패(연결, 서버 오류, 횟수 제한). 링크는 그대로라 버튼을 다시 누를 수 있다
  const [failure, setFailure] = useState<unknown>(null);
  const generation = useLinkTokenGeneration();
  const token = useSyncExternalStore(subscribeLinkToken, captureLinkToken, () => null);
  // 새 링크로 다시 들어오면(토큰의 세대가 바뀌면) 처음 상태로 본다
  const [record, setRecord] = useState<{ generation: number; state: LinkState }>({
    generation,
    state: 'ready',
  });
  const state = record.generation === generation ? record.state : 'ready';
  const setState = (next: LinkState) => {
    setRecord({ generation, state: next });
  };
  // 링크로 연 화면을 새로 고쳤다: 링크는 아직 쓸 수 있으니 이메일의 링크를 다시 누르라고 알린다. 미리 만든 HTML에는 이 안내가
  // 없으므로 이은 뒤에 바뀐다(`useSyncExternalStore`의 서버 값은 false다)
  const common = useKaslT();
  const { pathname } = useLocation();
  const opened = useSyncExternalStore(
    subscribeLinkToken,
    () => wasLinkOpened(pathname),
    () => false,
  );
  useEffect(() => leaveReopenNotice, []);
  const reopen = token === null && state === 'ready' && opened;
  const result = useRef<HTMLParagraphElement>(null);
  useLayoutEffect(() => {
    if ((state === 'done' || state === 'invalid') && result.current !== null)
      focusByCode(result.current);
  }, [state]);
  return (
    <section className={classNames.page} data-kasl-comment-link="">
      <PageHeading
        {...(classNames.pageTitle === undefined ? {} : { className: classNames.pageTitle })}
      >
        {title}
      </PageHeading>
      {reopen ? (
        <p className={classNames.notice} data-kasl-link-reopen="">
          <ToneIcon tone="info" />
          {common('kasl.link.reopen')}
        </p>
      ) : state === 'done' || state === 'invalid' || token === null ? (
        <>
          <p
            ref={result}
            tabIndex={-1}
            className={state === 'done' ? classNames.notice : classNames.alert}
          >
            <ToneIcon tone={state === 'done' ? 'info' : 'danger'} />
            {state === 'done' ? done : invalid}
          </p>
          {state !== 'done' && requestLink && (
            <p>
              <Link to={to(PRIVACY_REQUEST_PATH)} className={classNames.link}>
                {t('kasl.comment.guestPending.requestLink')}
              </Link>
            </p>
          )}
        </>
      ) : (
        <>
          <p className={classNames.lead}>{lead}</p>
          <p role="alert" className={state === 'failed' ? classNames.alert : undefined}>
            {state === 'failed' ? <ToneIcon tone="danger" /> : null}
            {state === 'failed' ? describeCommentFailure(failure, t, locale) : ''}
          </p>
          <p className={classNames.actions}>
            <button
              type="button"
              className={classNames.button}
              aria-disabled={state === 'working' ? true : undefined}
              onClick={() => {
                // 보내는 동안에는 다시 보내지 않는다. `disabled`를 쓰면 누른 버튼이 초점을 잃는다
                if (state === 'working') return;
                setState('working');
                run(token)
                  .then(() => {
                    clearLinkToken();
                    setState('done');
                  })
                  .catch((error: unknown) => {
                    if (isNoLongerAvailable(error)) {
                      clearLinkToken();
                      setState('invalid');
                      return;
                    }
                    setFailure(error);
                    setState('failed');
                  });
              }}
            >
              {confirm}
            </button>
          </p>
        </>
      )}
    </section>
  );
}

export interface CommentPagesOptions {
  classNames: CommentClassNames;
  client?: ApiClient;
}

/** 링크로 여는 화면 하나: 주소, 문구 묶음(`kasl.comment.<text>.*`), 버튼이 부르는 API */
interface LinkPage {
  path: string;
  text: 'deletePage' | 'emailRemove' | 'noticeOff' | 'postNoticeOff';
  run: (api: CommentApi, token: string) => Promise<unknown>;
}

const DELETE: LinkPage = {
  path: COMMENT_DELETE_PATH,
  text: 'deletePage',
  run: (api, token) => api.deleteByLink(token),
};
const EMAIL_REMOVE: LinkPage = {
  path: COMMENT_EMAIL_REMOVE_PATH,
  text: 'emailRemove',
  run: (api, token) => api.emailRemove(token),
};
const NOTICE_OFF: LinkPage = {
  path: COMMENT_NOTICE_OFF_PATH,
  text: 'noticeOff',
  run: (api, token) => api.noticeOff(token),
};
const POST_NOTICE_OFF: LinkPage = {
  path: COMMENT_POST_NOTICE_OFF_PATH,
  text: 'postNoticeOff',
  run: (api, token) => api.noticeOff(token),
};

function CommentLinkPage({ link, classNames, client }: CommentPagesOptions & { link: LinkPage }) {
  const t = useCommentT();
  const api = createCommentApi(client);
  return (
    <LinkActionPage
      title={t(`kasl.comment.${link.text}.title`)}
      lead={t(`kasl.comment.${link.text}.lead`)}
      confirm={t(`kasl.comment.${link.text}.confirm`)}
      done={t(`kasl.comment.${link.text}.done`)}
      invalid={t(`kasl.comment.${link.text}.invalid`)}
      requestLink={link.text === 'emailRemove'}
      run={(token) => link.run(api, token)}
      classNames={classNames}
    />
  );
}

/** 비회원 댓글 삭제 확인 화면 */
export function CommentDeletePage(options: CommentPagesOptions) {
  return <CommentLinkPage link={DELETE} {...options} />;
}

/** 비회원이 댓글에 남긴 이메일 주소를 지우는 화면 */
export function CommentEmailRemovePage(options: CommentPagesOptions) {
  return <CommentLinkPage link={EMAIL_REMOVE} {...options} />;
}

/** 댓글 하나의 답글 알림 끄기 화면 */
export function CommentNoticeOffPage(options: CommentPagesOptions) {
  return <CommentLinkPage link={NOTICE_OFF} {...options} />;
}

/** 글 하나의 댓글 알림 끄기 화면 */
export function CommentPostNoticeOffPage(options: CommentPagesOptions) {
  return <CommentLinkPage link={POST_NOTICE_OFF} {...options} />;
}

/** 링크로 여는 댓글 화면의 라우트(프리렌더, 내용은 화면이 그린다) */
export function createCommentRoutes(options: CommentPagesOptions): PublicRoute[] {
  return [DELETE, EMAIL_REMOVE, NOTICE_OFF, POST_NOTICE_OFF].map((link) => ({
    path: link.path,
    page: () => <CommentLinkPage link={link} {...options} />,
    render: 'prerender',
    title: commentI18n.text(`kasl.comment.${link.text}.title`),
    description: commentI18n.text(`kasl.comment.${link.text}.lead`),
    noindex: true,
  }));
}
