import { ToneIcon } from '../ui/Alert.tsx';
import { FieldErrorIcon } from '../ui/form.tsx';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  type ReactNode,
  type SyntheticEvent,
  useId,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { Link, useLocation } from 'react-router';
import { type ApiClient, api } from '../api/client.ts';
import { ProblemCode, hasProblemCode } from '../api/errors.ts';
import { apiKey } from '../api/query.ts';
import { useHydrated } from '../site/DataSection.tsx';
import { focusByCode, useRemovedRowFocus } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { useField } from '../headless/form.ts';
import { useLocale } from '../i18n/react.tsx';
import { useAiT } from './messages/index.ts';
import { useApiUrl, useLocalePath } from '../routing/RouterShell.tsx';
import { ChatBubble, ChatLog } from '../ui/ChatBubble.tsx';
import {
  VISITOR_AI_STATUS_URL,
  type VisitorAiNotice,
  type VisitorAiStatus,
  createVisitorAiApi,
  isVisitorAiPage,
  loadVisitorConversation,
  saveVisitorConversation,
  visitorSessionId,
} from './api.ts';
import {
  AiProblem,
  describeAiError,
  isConversationExpired,
  isQuotaExceeded,
  limitScopeOf,
  personalDataOf,
} from './errors.ts';

export interface VisitorAssistantClassNames {
  /** 버튼과 대화 창을 감싼 구역 */
  root?: string;
  /** 대화 창을 여닫는 버튼. 열려 있으면 `aria-expanded="true"`다 */
  toggle?: string;
  panel?: string;
  /** 대화 창의 머리(제목, 소개, [새 대화]) */
  header?: string;
  title?: string;
  intro?: string;
  /** "AI가 답변합니다" 안내 */
  notice?: string;
  /** 대화가 쌓이는 자리(말풍선 목록과 "작성하고 있습니다" 상태) */
  body?: string;
  /** 말풍선 목록(`ChatLog`). 말풍선의 모양은 기본 UI의 `ChatBubble`이 정한다 */
  log?: string;
  /** 말풍선 하나(`<li>`). `data-role`이 `user`·`assistant`다 */
  turn?: string;
  empty?: string;
  form?: string;
  field?: string;
  label?: string;
  /** 입력 칸과 [보내기]를 한 줄에 놓는 묶음 */
  composer?: string;
  input?: string;
  /** 개인정보 안내와 글자 수·남은 질문 수 */
  help?: string;
  error?: string;
  actions?: string;
  button?: string;
  secondaryButton?: string;
  /** "AI가 답변을 작성하고 있습니다" (인공지능 투명성 확보 가이드라인 11쪽 ➋) */
  status?: string;
  /** 실패 안내(`role="alert"`) */
  alert?: string;
  link?: string;
}

export interface VisitorAssistantProps {
  classNames?: VisitorAssistantClassNames;
  /** API 클라이언트. 기본은 공용 클라이언트이고 테스트에서 바꿔 끼운다 */
  client?: ApiClient;
  /** 처음부터 대화 창을 펼쳐 둘지(방문자 AI만 있는 페이지에서). 기본은 접힘 */
  defaultOpen?: boolean;
  /**
   * 상태를 어디서 얻는지.
   * - `first-html`(기본): 서버가 첫 HTML의 초기 데이터에 실어 준 상태만 쓴다. **실려 있지 않으면 방문자 AI가 없는 사이트로 보고
   *   API를 부르지 않는다.** 레이아웃에 두어도 페이지가 뜰 때 호출이 생기지 않는다. 다른 언어판으로 옮겨 그 언어의 상태가
   *   없을 때만 한 번 부른다.
   * - `api`: 화면이 뜬 뒤 `GET /api/public/ai/status`를 부른다(서버가 첫 HTML을 채우지 않는 환경).
   */
  source?: 'first-html' | 'api';
}

interface Turn {
  id: number;
  role: 'user' | 'assistant';
  text: string;
  notice: VisitorAiNotice | null;
}

const NOTICE_KEYS = {
  REFUSED: 'kasl.ai.chat.notice.REFUSED',
  TRUNCATED: 'kasl.ai.chat.notice.TRUNCATED',
  TOOL_LIMIT: 'kasl.ai.chat.notice.TOOL_LIMIT',
  FAILED: 'kasl.ai.chat.notice.FAILED',
} as const;

/** 문구 안에서 요소가 들어갈 자리를 가르는 표시(사람이 쓰는 글에 나오지 않는 글자) */
const SLOT = '\u0000';

/** 자리(`SLOT`) 하나가 있는 문구의 그 자리에 요소를 넣는다 */
function Slotted({ text, children }: { text: string; children: ReactNode }) {
  const [before = '', after = ''] = text.split(SLOT);
  return (
    <>
      {before}
      {children}
      {after}
    </>
  );
}

/** "〈이름〉에게 물어보기". 이름의 언어가 화면과 다르면 이름 부분에만 그 언어를 붙인다 (WCAG 3.1.2) */
function ToggleLabel({ name, lang }: { name: string; lang: string | undefined }) {
  const t = useAiT();
  if (lang === undefined) return <>{t('kasl.ai.visitor.toggle', { name })}</>;
  return (
    <Slotted text={t('kasl.ai.visitor.toggle', { name: SLOT })}>
      <span lang={lang}>{name}</span>
    </Slotted>
  );
}

/**
 * 방문자 AI. 사이트가 레이아웃이나 페이지에 하나 둔다. 모양은 사이트가 클래스로 넘긴다.
 *
 * - 상태(`GET /api/public/ai/status`의 응답)는 서버가 첫 HTML의 초기 데이터로 준다(방문자 AI를 켠 사이트만). `available`이고
 *   지금 페이지가 켠 페이지(`pages`)일 때만 버튼을 그린다. 아니면 아무것도 그리지 않고, 초기 데이터가 없으면 API도 부르지 않는다.
 * - 버튼은 바로 아래의 대화 창을 여닫는다(APG Disclosure). 저절로 뜨지 않고, 내용을 덮는 레이어가 아니라 배치 안에서 펼쳐진다.
 * - 대화 창에는 "AI가 답변합니다"(답 근처)와 "개인정보를 입력하지 마세요"(입력 칸 옆), 사람에게 닿는 길(문의 링크)이 늘 보인다.
 *   문구는 서버가 그 언어로 준 것을 쓴다.
 * - 대화는 채팅방처럼 말풍선(기본 UI의 `ChatLog`·`ChatBubble`, 관리자 AI 도우미와 같은 부품)으로 쌓인다: 내 말은 오른쪽,
 *   AI의 말은 왼쪽이고 말풍선마다 말하는 이의 이름이 보이며 화면 낭독기에는 "나: …"로 읽힌다. 입력 칸과 [보내기]는 아래에 한 줄로 있다.
 * - 답은 꾸밈 없는 글이라 글자로만 그린다. 기다리는 동안 "AI가 답변을 작성하고 있습니다"를 상태로 두고, 답이 오면 알림 영역으로 한 번 읽는다.
 * - 세션 값은 브라우저에서 무작위로 만들어 탭이 열려 있는 동안만 둔다. 서버는 대화를 두지 않는다: 답에 실려 온 서명된 대화(`state`)를
 *   탭 저장소(`sessionStorage`)에 두었다가 다음 질문과 함께 보낸다. 탭을 닫으면 사라지고, 410이면 지우고 새 대화로 다시 묻는다.
 * - 입력 길이와 질문 수의 한도는 서버 값이다. 개인정보로 보이는 글은 서버가 막는다(422): 확인 대화상자 없이 "지우고 다시 입력"을 안내한다.
 *   한도를 넘으면 종류별로 안내하고, 공급자의 사용 한도로 멈췄으면(503 `ai-quota-exceeded`) 문의 링크를 함께 보인다.
 * - 처리방침을 시행하기 전이면(`privacyPolicyPending`, 또는 질문의 409 `privacy-policy-required`) 대화와 입력 칸 대신 질문을 받지 않는
 *   까닭을 보인다.
 */
export function VisitorAssistant({
  classNames = {},
  client = api,
  defaultOpen = false,
  source = 'first-html',
}: VisitorAssistantProps) {
  const apiUrl = useApiUrl();
  const to = useLocalePath();
  const { pathname } = useLocation();
  const [visitorApi] = useState(() => createVisitorAiApi(client));
  const statusUrl = apiUrl(VISITOR_AI_STATUS_URL);
  const queryClient = useQueryClient();
  // 첫 HTML에 어느 언어의 상태든 실려 있었는지: 없으면 방문자 AI를 켜지 않은 사이트다
  const [seeded] = useState(() =>
    queryClient
      .getQueryCache()
      .findAll({ queryKey: [VISITOR_AI_STATUS_URL] })
      .some((query) => query.state.data !== undefined),
  );
  const status = useQuery({
    queryKey: apiKey(statusUrl),
    // 모듈이 없는 사이트(404)와 확인하지 못한 경우는 쓸 수 없는 것으로 본다
    queryFn: ({ signal }) => visitorApi.status(statusUrl, { signal }).catch(() => null),
    enabled: source === 'api' || seeded,
    retry: false,
    // 첫 HTML의 값은 다음 페이지 요청 때 새로 온다: 그사이에는 다시 묻지 않는다
    staleTime: source === 'api' ? 60_000 : Infinity,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  });
  const home = to('/');
  const prefix = home === '/' ? '' : home;
  const path = pathname.slice(prefix.length) || '/';
  // 미리 만든 HTML에는 버튼이 없다(상태는 요청할 때 서버가 싣는다): 이어 붙는 첫 렌더에서는 그리지 않는다
  const hydrated = useHydrated();
  if (!hydrated) return null;
  if (status.data?.available !== true || !isVisitorAiPage(status.data.pages, path)) return null;
  return (
    <Panel
      status={status.data}
      classNames={classNames}
      defaultOpen={defaultOpen}
      ask={visitorApi.ask}
    />
  );
}

interface PanelProps {
  status: VisitorAiStatus;
  classNames: VisitorAssistantClassNames;
  defaultOpen: boolean;
  ask: ReturnType<typeof createVisitorAiApi>['ask'];
}

function Panel({ status, classNames, defaultOpen, ask }: PanelProps) {
  const t = useAiT();
  const locale = useLocale();
  const to = useLocalePath();
  const panelId = useId();
  const inputRef = useRef<HTMLTextAreaElement>(null);
  // 같은 탭에서 앞서 나눈 대화(서명된 대화와 화면의 줄)를 이어 보인다
  const [stored] = useState(() => loadVisitorConversation<Turn>());
  const nextId = useRef(
    stored === null ? 1 : Math.max(0, ...stored.turns.map((turn) => turn.id)) + 1,
  );
  const [open, setOpen] = useState(defaultOpen);
  const [turns, setTurns] = useState<Turn[]>(stored?.turns ?? []);
  const [conversation, setConversation] = useState<string | null>(stored?.state ?? null);
  // 마지막 질문을 보내면 입력 칸이 사라진다: 그 자리의 [새 대화]로 옮긴다
  const [newRef, focusNew] = useRemovedRowFocus<HTMLButtonElement>();
  const [remaining, setRemaining] = useState(stored?.remaining ?? status.maxQuestions);
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);
  const [inputError, setInputError] = useState<string>();
  /** 실패 안내. `contact`가 참이면 문의 링크를 함께 보인다 */
  const [failure, setFailure] = useState<{ message: string; contact: boolean } | null>(null);
  /** 처리방침을 시행하기 전이라 서버가 질문을 거절했다(409) */
  const [rejectedPending, setRejectedPending] = useState(false);
  const pendingRef = useRef<HTMLParagraphElement>(null);
  const pending = status.privacyPolicyPending || rejectedPending;
  const [contactPath, setContactPath] = useState(status.contactPath);
  /** 대화 창을 방금 펼쳤으면 입력 칸으로 초점을 옮긴다(사용자가 누른 결과다) */
  const [opened, setOpened] = useState(0);
  const field = useField({ error: inputError, hasHelp: true, required: true });

  useLayoutEffect(() => {
    if (opened > 0 && inputRef.current !== null) focusByCode(inputRef.current);
  }, [opened]);
  // 거절되면 입력 칸이 사라진다: 초점을 안내로 옮긴다
  useLayoutEffect(() => {
    if (!rejectedPending || pendingRef.current === null) return;
    focusByCode(pendingRef.current);
    announce(t('kasl.ai.visitor.privacyPending'));
  }, [rejectedPending, t]);

  // 기본 언어의 화면에서는 언어를 보내지 않는다(서버가 기본 언어로 답한다)
  const chatLocale = to('/') === '/' ? undefined : locale;
  const exhausted = remaining <= 0;
  // 사이트가 정한 이름과 소개는 이 언어의 글이 없으면 기본 언어로 온다: 그 언어로 읽히게 한다
  const nameLang = status.nameLocale === locale ? undefined : status.nameLocale;
  const introLang =
    status.introLocale === null || status.introLocale === locale ? undefined : status.introLocale;

  const reject = (problem: string) => {
    setInputError(problem);
    announce(problem, 'assertive');
    if (inputRef.current !== null) focusByCode(inputRef.current);
  };

  const send = async (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const text = message.trim();
    if (text === '') {
      reject(t('kasl.ai.chat.error.empty'));
      return;
    }
    if (text.length > status.maxInputChars) {
      reject(
        t('kasl.ai.chat.error.tooLong', {
          max: status.maxInputChars,
          over: text.length - status.maxInputChars,
        }),
      );
      return;
    }
    setInputError(undefined);
    setFailure(null);
    setBusy(true);
    try {
      const question = { message: text, sessionId: visitorSessionId(), locale: chatLocale };
      const retry = { expired: false };
      const reply = await ask({ ...question, state: conversation }).catch((error: unknown) => {
        if (!isConversationExpired(error)) throw error;
        // 대화를 이어 쓸 수 없다(오래 쓰지 않음, 날이 바뀜). 저장해 둔 대화를 지우고 같은 질문을 새 대화로 한 번 보낸다
        retry.expired = true;
        saveVisitorConversation(null);
        return ask({ ...question, state: null });
      });
      const id = nextId.current;
      nextId.current += 2;
      const earlier = retry.expired ? [] : turns;
      const next: Turn[] = [
        ...earlier,
        { id, role: 'user', text, notice: null },
        { id: id + 1, role: 'assistant', text: reply.reply, notice: reply.notice },
      ];
      setConversation(reply.state);
      setRemaining(reply.remainingQuestions);
      if (reply.remainingQuestions <= 0) focusNew();
      setContactPath(reply.contactPath ?? status.contactPath);
      setMessage('');
      setTurns(next);
      saveVisitorConversation({
        state: reply.state,
        remaining: reply.remainingQuestions,
        turns: next,
      });
      // 답이 다 온 뒤에 한 번만 읽는다. 초점은 입력 칸에 둔다
      announce(
        [
          retry.expired ? t('kasl.ai.chat.expired') : '',
          t('kasl.ai.chat.replyAnnounce', { reply: reply.reply }),
          reply.notice === null ? '' : t(NOTICE_KEYS[reply.notice]),
        ]
          .filter((part) => part !== '')
          .join(' '),
      );
    } catch (error) {
      if (hasProblemCode(error, ProblemCode.privacyPolicyRequired)) {
        setRejectedPending(true);
        return;
      }
      const described = describeAiError(error, t, 'visitor');
      if (personalDataOf(error) !== null) {
        // 방문자는 확인하고 보낼 수 없다: 지우고 다시 쓰게 한다. 쓴 글은 그대로 둔다
        reject(described);
      } else {
        // 사이트가 닫혀 있거나 공급자의 사용 한도로 멈췄으면 사람에게 닿는 길을 함께 보인다
        const closed = isQuotaExceeded(error) || hasProblemCode(error, AiProblem.unavailable);
        announce(described, 'assertive');
        // 서버가 이 대화의 질문 수를 다 썼다고 하면(화면이 센 수와 어긋났을 때) 같은 안내와 [새 대화]가 있는 상태로 간다
        if (limitScopeOf(error) === 'CONVERSATION') {
          setRemaining(0);
          focusNew();
        } else setFailure({ message: described, contact: closed });
      }
    } finally {
      setBusy(false);
    }
  };

  const startOver = () => {
    if (busy) return;
    setTurns([]);
    setConversation(null);
    saveVisitorConversation(null);
    setRemaining(status.maxQuestions);
    setMessage('');
    setInputError(undefined);
    setFailure(null);
    announce(t('kasl.ai.chat.started'));
    setOpened((count) => count + 1);
  };

  // 링크만 두면 옆 문장과 붙어 읽힌다: 무엇을 하는 링크인지 문장으로 적는다
  const contact = contactPath !== null && (
    <Slotted text={t('kasl.ai.visitor.contactHelp', { contact: SLOT })}>
      <Link to={to(contactPath)} className={classNames.link}>
        {t('kasl.ai.visitor.contact')}
      </Link>
    </Slotted>
  );

  return (
    <section aria-label={status.name} className={classNames.root} data-kasl-visitor-ai="">
      <button
        type="button"
        aria-expanded={open}
        aria-controls={panelId}
        className={classNames.toggle}
        onClick={() => {
          setOpen(!open);
          if (!open) setOpened((count) => count + 1);
        }}
      >
        <ToggleLabel name={status.name} lang={nameLang} />
      </button>
      <div id={panelId} hidden={!open} className={classNames.panel}>
        <div className={classNames.header}>
          <div className="flex min-w-0 flex-col gap-1">
            <h2 className={classNames.title} lang={nameLang}>
              {status.name}
            </h2>
            {status.intro !== null && (
              <p className={classNames.intro} lang={introLang}>
                {status.intro}
              </p>
            )}
          </div>
          {turns.length > 0 && !exhausted && !pending && (
            <button type="button" className={classNames.secondaryButton} onClick={startOver}>
              {t('kasl.ai.chat.new')}
            </button>
          )}
        </div>
        {pending ? (
          <p
            ref={pendingRef}
            tabIndex={-1}
            className={classNames.notice}
            data-kasl-privacy-pending=""
          >
            <ToneIcon tone="info" />
            <span>{t('kasl.ai.visitor.privacyPending')}</span>
          </p>
        ) : (
          <>
            <p className={classNames.notice}>
              <ToneIcon tone="info" />
              <span>
                {status.aiNotice} {contact}{' '}
                {/* 대화는 서버가 두지 않고 탭 저장소에만 있다: 처리 내용을 그 자리에서 알린다 */}
                {t('kasl.ai.visitor.storage')}
              </span>
            </p>
            <div className={classNames.body}>
              {turns.length === 0 ? (
                <p className={classNames.empty}>{t('kasl.ai.chat.empty')}</p>
              ) : (
                <ChatLog
                  className={classNames.log}
                  aria-label={t('kasl.ai.chat.log')}
                  data-kasl-ai-log=""
                >
                  {turns.map((turn) => (
                    <ChatBubble
                      key={turn.id}
                      from={turn.role === 'user' ? 'self' : 'other'}
                      speaker={turn.role === 'user' ? t('kasl.ai.chat.you') : status.name}
                      speakerLang={turn.role === 'user' ? undefined : nameLang}
                      className={classNames.turn}
                      data-role={turn.role}
                      footer={turn.notice === null ? undefined : t(NOTICE_KEYS[turn.notice])}
                    >
                      {/* 답은 꾸밈 없는 글이다: HTML로 해석하지 않는다 */}
                      {turn.text}
                    </ChatBubble>
                  ))}
                </ChatLog>
              )}
              <p role="status" className={classNames.status}>
                {busy ? t('kasl.ai.chat.writing') : ''}
              </p>
            </div>
            {failure !== null && (
              <p role="alert" className={classNames.alert}>
                <ToneIcon tone="danger" />
                <span>
                  {failure.message} {failure.contact && contact}
                </span>
              </p>
            )}
            {exhausted ? (
              <p className={classNames.actions}>
                {t('kasl.ai.error.limit.conversation')}{' '}
                <button
                  ref={newRef}
                  type="button"
                  className={classNames.button}
                  onClick={startOver}
                >
                  {t('kasl.ai.chat.new')}
                </button>
              </p>
            ) : (
              <form noValidate className={classNames.form} onSubmit={(event) => void send(event)}>
                <div className={classNames.field}>
                  <label {...field.labelProps} className={classNames.label}>
                    {t('kasl.ai.chat.input')}
                  </label>
                  <div className={classNames.composer}>
                    <textarea
                      {...field.controlProps}
                      ref={inputRef}
                      rows={2}
                      autoComplete="off"
                      value={message}
                      className={classNames.input}
                      onChange={(event) => {
                        setMessage(event.target.value);
                        setInputError(undefined);
                      }}
                    />
                    <button
                      type="submit"
                      className={classNames.button}
                      aria-disabled={busy ? true : undefined}
                    >
                      {t('kasl.ai.chat.send')}
                    </button>
                  </div>
                  {inputError !== undefined && (
                    <p {...field.errorProps} className={classNames.error}>
                      <FieldErrorIcon />
                      {inputError}
                    </p>
                  )}
                  <p {...field.helpProps} className={classNames.help}>
                    {t('kasl.ai.visitor.enterHelp', { send: t('kasl.ai.chat.send') })}{' '}
                    {status.privacyNotice}{' '}
                    {t('kasl.ai.chat.input.help', { max: status.maxInputChars, left: remaining })}
                  </p>
                </div>
              </form>
            )}
          </>
        )}
      </div>
    </section>
  );
}
