import { ToneIcon } from '../ui/Alert.tsx';
import { FieldErrorIcon } from '../ui/form.tsx';
import {
  type ComponentType,
  createElement,
  useEffect,
  useId,
  useLayoutEffect,
  useRef,
  useState,
  useSyncExternalStore,
} from 'react';
import { useLocation } from 'react-router';
import { type ApiClient, api } from '../api/client.ts';
import { isApiError, isRateLimited } from '../api/errors.ts';
import type { InquiryView } from '../api/types.ts';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { formatDate, formatDateTime } from '../i18n/format.ts';
import { kaslI18n } from '../i18n/messages/index.ts';
import { useKaslT, useLocale } from '../i18n/react.tsx';
import { PageHeading, useApiUrl, useLocalePath } from '../routing/RouterShell.tsx';
import type { PublicRoute } from '../routing/routes.ts';
import {
  captureLinkToken,
  clearLinkToken,
  leaveReopenNotice,
  subscribeLinkToken,
  useLinkTokenGeneration,
  wasLinkOpened,
} from './link-token.ts';

/*
 * 1:1 문의의 답변 보기 (답변하는 공개 폼).
 *
 * 비회원은 답변 알림 메일의 링크 `<사이트>/form-reply#<토큰>`으로 이 화면을 연다. 토큰은 `#` 뒤에 있어 서버 로그와
 * Referer에 남지 않고, 화면이 읽자마자 주소에서 지운다(`link-token.ts`). 토큰은 본문으로 보내 질문과 답변을 받는다.
 * 링크는 기한(7일) 안에 여러 번 열 수 있다. 주소에서 지웠으므로 새로 고치면 메일의 링크를 다시 열라고 안내한다.
 * 토큰이 없거나 쓸 수 없는 링크면 "링크 다시 받기"(이메일 주소)를 보인다. 응답은 문의가 있든 없든 같다.
 * 회원이 로그인해서 낸 문의는 내 정보의 "내 문의"에서 본다(같은 `InquiryDetails`로 그린다).
 * 답변을 읽고 더 물을 것이 있으면 같은 양식으로 가게 "다시 문의하기"를 둔다. 코어는 사이트의 화면 주소를 모르므로
 * 사이트가 폼을 등록할 때 알려 준 경로(`PublicForm.page`, 응답의 `formPage`)가 있을 때만 그린다.
 */

/** 답변 보기 화면의 주소(언어 접두어 제외). 백엔드 `PublicForm.REPLY_PAGE`와 같은 글자다 */
export const FORM_REPLY_PATH = '/form-reply';

/** 링크의 토큰으로 문의를 여는 공개 API (`POST`, CSRF 필요) */
export const FORM_REPLY_VIEW_URL = '/api/public/form-replies/view';

/** 링크를 다시 받는 공개 API (`POST`, CSRF 필요). 늘 204다 */
export const FORM_REPLY_LINKS_URL = '/api/public/form-replies/links';

/** 여러 줄 글의 줄바꿈을 살리고 긴 낱말은 줄을 넘긴다 */
const PRE_WRAP = { whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' } as const;

const EMAIL = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;

export interface FormReplyClassNames {
  root?: string | undefined;
  title?: string | undefined;
  lead?: string | undefined;
  /** 문의 하나(질문과 답변)를 감싸는 영역 */
  inquiry?: string | undefined;
  sectionTitle?: string | undefined;
  list?: string | undefined;
  term?: string | undefined;
  value?: string | undefined;
  /** 답변 본문 */
  reply?: string | undefined;
  /** 링크 기한, 파기 예정 같은 덧붙임 */
  meta?: string | undefined;
  /** "다시 문의하기" 링크. 빠뜨리면 본문과 구분되지 않으므로 반드시 적는다 */
  link: string | undefined;
  /** 링크로 연 화면을 새로 고쳤을 때의 안내 */
  notice?: string | undefined;
  /** 쓸 수 없는 링크, 보내지 못함 */
  alert?: string | undefined;
  /** 링크 다시 받기 */
  form?: string | undefined;
  field?: string | undefined;
  label?: string | undefined;
  required?: string | undefined;
  input?: string | undefined;
  help?: string | undefined;
  error?: string | undefined;
  submit?: string | undefined;
  done?: string | undefined;
}

export interface InquiryDetailsProps {
  inquiry: InquiryView;
  /** 질문·답변 제목의 단계. 기본 2 */
  headingLevel?: 2 | 3 | 4;
  classNames?: Partial<FormReplyClassNames>;
}

/** 문의 하나: 질문(낸 값)과 답변. 답변이 없으면 "답변을 기다리고 있습니다"를 보인다 */
export function InquiryDetails({
  inquiry,
  headingLevel = 2,
  classNames = {},
}: InquiryDetailsProps) {
  const t = useKaslT();
  const locale = useLocale();
  const questionId = useId();
  const replyId = useId();
  const heading = (id: string, text: string) =>
    createElement(`h${headingLevel}`, { id, className: classNames.sectionTitle }, text);
  return (
    <div className={classNames.inquiry} data-kasl-inquiry="">
      <section aria-labelledby={questionId}>
        {heading(questionId, t('kasl.formReply.question'))}
        <dl className={classNames.list}>
          <dt className={classNames.term}>{t('kasl.formReply.form')}</dt>
          <dd className={classNames.value}>{inquiry.form}</dd>
          <dt className={classNames.term}>{t('kasl.formReply.receivedAt')}</dt>
          <dd className={classNames.value}>{formatDateTime(inquiry.receivedAt, locale)}</dd>
          {inquiry.values.map((item, index) => (
            <div key={index}>
              <dt className={classNames.term}>{item.label}</dt>
              <dd className={classNames.value} style={PRE_WRAP}>
                {item.value}
              </dd>
            </div>
          ))}
        </dl>
      </section>
      <section aria-labelledby={replyId}>
        {heading(replyId, t('kasl.formReply.answer'))}
        {inquiry.reply === null ? (
          <p className={classNames.value}>{t('kasl.formReply.waiting')}</p>
        ) : (
          <>
            {inquiry.repliedAt !== null && (
              <p className={classNames.meta}>
                {t('kasl.formReply.repliedAt', { at: formatDateTime(inquiry.repliedAt, locale) })}
              </p>
            )}
            <p className={classNames.reply} style={PRE_WRAP}>
              {inquiry.reply}
            </p>
          </>
        )}
      </section>
      <p className={classNames.meta}>
        {t('kasl.formReply.purgeAt', { date: formatDate(inquiry.purgeAt, locale) })}
      </p>
    </div>
  );
}

interface ResendFormProps {
  client: ApiClient;
  classNames: FormReplyClassNames;
}

/** 모양을 주지 않은 화면 */
const NO_CLASS_NAMES: FormReplyClassNames = { link: undefined };

/** 링크 다시 받기: 문의할 때 적은 이메일 주소를 넣는다. 결과 안내는 문의가 있든 없든 같다 */
function ResendForm({ client, classNames }: ResendFormProps) {
  const t = useKaslT();
  const apiUrl = useApiUrl();
  const inputId = useId();
  const helpId = useId();
  const errorId = useId();
  const [email, setEmail] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [failure, setFailure] = useState<string | null>(null);
  const [sending, setSending] = useState(false);
  const [sent, setSent] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);
  const doneRef = useRef<HTMLParagraphElement>(null);
  const { pathname } = useLocation();
  // 링크로 연 화면을 새로 고쳤다: 링크는 아직 쓸 수 있으니 이메일의 링크를 다시 누르라고 먼저 알린다
  const [reopen] = useState(() => wasLinkOpened(pathname));
  useEffect(() => leaveReopenNotice, []);

  useLayoutEffect(() => {
    if (!sent || doneRef.current === null) return;
    focusByCode(doneRef.current);
    announce(t('kasl.formReply.resend.done'));
  }, [sent, t]);

  if (sent) {
    return (
      <p ref={doneRef} tabIndex={-1} className={classNames.done}>
        <ToneIcon tone="success" />
        {t('kasl.formReply.resend.done')}
      </p>
    );
  }

  const submit = async () => {
    if (sending) return;
    setFailure(null);
    if (!EMAIL.test(email.trim())) {
      setError(t('kasl.formReply.resend.invalid'));
      inputRef.current?.focus();
      return;
    }
    setError(null);
    setSending(true);
    try {
      await client.post<undefined>(apiUrl(FORM_REPLY_LINKS_URL), { email: email.trim() });
      setSent(true);
    } catch (caught) {
      if (isApiError(caught, 'validation')) {
        setError(t('kasl.formReply.resend.invalid'));
        inputRef.current?.focus();
      } else if (isRateLimited(caught)) {
        setFailure(t('kasl.formReply.resend.rateLimited'));
      } else {
        setFailure(t('kasl.formReply.resend.failed'));
      }
    } finally {
      setSending(false);
    }
  };

  return (
    <form
      noValidate
      className={classNames.form}
      onSubmit={(event) => {
        event.preventDefault();
        void submit();
      }}
    >
      {reopen && (
        <p className={classNames.notice} data-kasl-link-reopen="">
          <ToneIcon tone="info" />
          {t('kasl.link.reopen')}
        </p>
      )}
      <p className={classNames.lead}>{t('kasl.formReply.resend.lead')}</p>
      <div className={classNames.field}>
        <label htmlFor={inputId} className={classNames.label}>
          {t('kasl.formReply.resend.email')}{' '}
          <span className={classNames.required}>{t('kasl.formReply.required')}</span>
        </label>
        <input
          ref={inputRef}
          id={inputId}
          type="email"
          name="email"
          autoComplete="email"
          required
          aria-required="true"
          aria-invalid={error === null ? undefined : true}
          aria-describedby={error === null ? helpId : `${errorId} ${helpId}`}
          className={classNames.input}
          value={email}
          onChange={(event) => {
            setEmail(event.target.value);
          }}
        />
        {error !== null && (
          <p id={errorId} className={classNames.error}>
            <FieldErrorIcon />
            {error}
          </p>
        )}
        <p id={helpId} className={classNames.help}>
          {t('kasl.formReply.resend.help')}
        </p>
      </div>
      {failure !== null && (
        <p role="alert" className={classNames.alert}>
          <ToneIcon tone="danger" />
          {failure}
        </p>
      )}
      <button
        type="submit"
        className={classNames.submit}
        aria-disabled={sending ? true : undefined}
      >
        {sending ? t('kasl.formReply.resend.sending') : t('kasl.formReply.resend.submit')}
      </button>
    </form>
  );
}

export interface FormReplyPageProps {
  /** 불러오는 동안 그릴 사이트의 화면 */
  loading: ComponentType;
  classNames?: FormReplyClassNames;
  /** 기본은 코어의 API 클라이언트(CSRF를 처리한다) */
  client?: ApiClient;
}

type LinkState =
  | { kind: 'loading' }
  | { kind: 'shown'; inquiry: InquiryView }
  | { kind: 'unusable' }
  | { kind: 'failed' };

/** 링크로 연 문의 */
function LinkedInquiry({
  token,
  loading: Loading,
  client,
  classNames,
}: {
  token: string;
  loading: ComponentType;
  client: ApiClient;
  classNames: FormReplyClassNames;
}) {
  const t = useKaslT();
  const locale = useLocale();
  const apiUrl = useApiUrl();
  const to = useLocalePath();
  const [state, setState] = useState<LinkState>({ kind: 'loading' });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let alive = true;
    client.post<InquiryView>(apiUrl(FORM_REPLY_VIEW_URL), { token }).then(
      (inquiry) => {
        if (alive) setState({ kind: 'shown', inquiry });
      },
      (error: unknown) => {
        if (!alive) return;
        if (isApiError(error, 'not-found')) {
          // 쓸 수 없는 링크의 토큰은 버린다(다시 보내지 않는다)
          clearLinkToken();
          setState({ kind: 'unusable' });
        } else {
          setState({ kind: 'failed' });
        }
      },
    );
    return () => {
      alive = false;
    };
  }, [apiUrl, client, token, attempt]);

  if (state.kind === 'loading') return <Loading />;
  if (state.kind === 'failed') {
    return (
      <>
        <p role="alert" className={classNames.alert}>
          <ToneIcon tone="danger" />
          {t('kasl.formReply.failed')}
        </p>
        <button
          type="button"
          className={classNames.submit}
          onClick={() => {
            setState({ kind: 'loading' });
            setAttempt((value) => value + 1);
          }}
        >
          {t('kasl.formReply.retry')}
        </button>
      </>
    );
  }
  if (state.kind === 'unusable') {
    return (
      <>
        <p role="alert" className={classNames.alert}>
          <ToneIcon tone="danger" />
          {t('kasl.formReply.unusable')}
        </p>
        <ResendForm client={client} classNames={classNames} />
      </>
    );
  }
  const { inquiry } = state;
  return (
    <>
      <InquiryDetails inquiry={inquiry} classNames={classNames} />
      {inquiry.linkExpiresAt !== null && (
        <p className={classNames.meta}>
          {t('kasl.formReply.linkExpires', {
            at: formatDateTime(inquiry.linkExpiresAt, locale),
          })}
        </p>
      )}
      {inquiry.formPage !== null && (
        <p data-kasl-form-reply-ask-again="">
          {t('kasl.formReply.askAgain.lead')}{' '}
          <a href={to(inquiry.formPage)} className={classNames.link}>
            {t('kasl.formReply.askAgain')}
          </a>
        </p>
      )}
    </>
  );
}

/**
 * 답변 보기 화면 (`/form-reply`). 주소에 토큰이 있으면 그 문의를, 없으면 링크 다시 받기를 보인다.
 * 첫 HTML(프리렌더)에는 제목만 있고 토큰은 브라우저에서만 읽는다.
 */
export function FormReplyPage({
  loading: Loading,
  classNames = NO_CLASS_NAMES,
  client = api,
}: FormReplyPageProps) {
  const t = useKaslT();
  // 열린 화면에 새 링크를 붙여 넣으면(주소의 `#` 뒤만 바뀐다) 처음부터 다시 그린다
  const generation = useLinkTokenGeneration();
  // 첫 HTML(프리렌더)과 이어 붙일 때는 undefined, 그 뒤에는 브라우저에서 읽은 값이다
  const token = useSyncExternalStore(subscribeLinkToken, captureLinkToken, () => undefined);

  return (
    <section className={classNames.root} data-kasl-form-reply="">
      <PageHeading {...(classNames.title === undefined ? {} : { className: classNames.title })}>
        {t('kasl.formReply.title')}
      </PageHeading>
      {token === undefined ? (
        <Loading />
      ) : token === null ? (
        <ResendForm client={client} classNames={classNames} />
      ) : (
        <LinkedInquiry
          key={generation}
          token={token}
          loading={Loading}
          client={client}
          classNames={classNames}
        />
      )}
    </section>
  );
}

/**
 * 답변 보기의 공개 라우트(`/form-reply`). 내용이 코드에 있는 화면이라 첫 HTML은 빌드할 때 만든다(`prerender`).
 * 코어가 사이트의 공개 라우트에 늘 더한다(`createSitePublicApp`).
 */
export function createFormReplyRoutes(options: FormReplyPageProps): PublicRoute[] {
  const Page = () => <FormReplyPage {...options} />;
  return [
    {
      path: FORM_REPLY_PATH,
      page: Page,
      render: 'prerender',
      title: kaslI18n.text('kasl.formReply.title'),
      description: kaslI18n.text('kasl.formReply.description'),
      noindex: true,
    },
  ];
}
