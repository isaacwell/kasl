import { useAiAdminT } from './messages/index.ts';
import {
  type ReactNode,
  type SyntheticEvent,
  useEffect,
  useId,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { AdminForm } from '../../admin/AdminForm.tsx';
import { useAutosize } from '../../admin/autosize.ts';
import { isNavPath, useAdminNav } from '../../admin/AdminLayout.tsx';
import { Button, TextLink } from '../../admin/Button.tsx';
import { Notice } from '../../admin/Notice.tsx';
import { ADMIN_SESSION_STORAGE_PREFIX } from '../../admin/auth/AuthProvider.tsx';
import { SidePanel } from '../../admin/SidePanel.tsx';
import { ChatBubble, ChatLog } from '../../ui/ChatBubble.tsx';
import { FieldShell, controlClass } from '../../ui/form.tsx';
import { PlusIcon, SendIcon } from '../../ui/icons.tsx';
import { useField } from '../../headless/form.ts';
import { isConflict, isSessionEnded } from '../../api/errors.ts';
import { focusByCode, useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { describeAiError, isConversationExpired, limitScopeOf } from '../errors.ts';
import {
  type AssistantStatus,
  type ChatAction,
  type ChatActionResult,
  type ChatNotice,
  type ChatToolCall,
  useAiAdminApi,
  useAssistantStatus,
} from './api.ts';
import { AiGeneratedBadge, useAiCall } from './parts.tsx';

interface Turn {
  id: number;
  role: 'user' | 'assistant';
  text: string;
  toolCalls: ChatToolCall[];
  notice: ChatNotice | null;
}

/** 확인 카드 하나: 서버가 준 카드와, 결정한 뒤의 결과 */
interface Card {
  action: ChatAction;
  result: ChatActionResult | null;
}

const NOTICE_KEYS = {
  REFUSED: 'kasl.ai.chat.notice.REFUSED',
  TRUNCATED: 'kasl.ai.chat.notice.TRUNCATED',
  TOOL_LIMIT: 'kasl.ai.chat.notice.TOOL_LIMIT',
  FAILED: 'kasl.ai.chat.notice.FAILED',
} as const;
const TOOL_STATUS_KEYS = {
  DONE: 'kasl.ai.assistant.tool.DONE',
  FAILED: 'kasl.ai.assistant.tool.FAILED',
  PENDING_CONFIRMATION: 'kasl.ai.assistant.tool.PENDING_CONFIRMATION',
  SKIPPED: 'kasl.ai.assistant.tool.SKIPPED',
} as const;
const RESULT_KEYS = {
  EXECUTED: 'kasl.ai.assistant.action.EXECUTED',
  REJECTED: 'kasl.ai.assistant.action.REJECTED',
  FAILED: 'kasl.ai.assistant.action.FAILED',
} as const;

/** 탭 저장소의 이름. 로그아웃·세션 종료 때 코어가 이 앞부분의 값을 모두 지운다 */
const STORAGE_KEY = `${ADMIN_SESSION_STORAGE_PREFIX}ai-assistant`;

/** 탭 저장소에 둔 대화: 서버가 서명한 대화(`state`)와 화면에 그린 것 */
interface Stored {
  state: string;
  remaining: number;
  turns: Turn[];
  cards: Card[];
}

function loadStored(): Stored | null {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY);
    if (raw === null) return null;
    const parsed = JSON.parse(raw) as Partial<Stored>;
    if (
      typeof parsed.state !== 'string' ||
      typeof parsed.remaining !== 'number' ||
      !Array.isArray(parsed.turns) ||
      !Array.isArray(parsed.cards)
    ) {
      return null;
    }
    return {
      state: parsed.state,
      remaining: parsed.remaining,
      turns: parsed.turns,
      cards: parsed.cards,
    };
  } catch {
    return null;
  }
}

function saveStored(stored: Stored | null): void {
  try {
    if (stored === null) sessionStorage.removeItem(STORAGE_KEY);
    else sessionStorage.setItem(STORAGE_KEY, JSON.stringify(stored));
  } catch {
    // 저장소를 쓸 수 없으면 화면이 떠 있는 동안만 이어 간다
  }
}

/**
 * 관리자 챗봇, 곁 패널. 머리글의 [AI 도우미](`AiHeaderLinks`)로 열고 닫는다.
 *
 * - 본문 오른쪽의 곁 패널(`SidePanel`)이라 메뉴를 옮겨도 대화가 그대로 남는다. 닫아도 그린 채 숨긴다(쓰던 질문과 가는 중인 요청이 남는다).
 * - 답(`reply`)은 **꾸밈 없는 글**이다. HTML로 해석하지 않고 글자로만 그린다. 다만 답 속의 화면 주소(`/trash` 등)가 지금 관리자에게
 *   보이는 메뉴의 화면이면 링크로 그린다: 누르면 본문만 바뀌고 패널과 대화는 남는다(좁은 화면에서는 패널을 닫아 본문을 보인다).
 * - 조회 도구는 서버가 바로 실행하고 무엇을 썼는지 답 아래에 적는다. **변경 도구는 실행되지 않고 확인 카드가 된다**(패널 안):
 *   무엇을 하려는지(`summary`)를 보이고 관리자가 [실행]을 눌러야 실행된다. [하지 않기]를 누르면 실행하지 않는다.
 *   결정은 서버에 기록되고(감사 로그) 다음 질문 때 AI에게 알려진다.
 * - 서버는 대화를 두지 않는다: 답에 실려 온 서명된 대화(`state`)를 탭 저장소(`sessionStorage`)에 두었다가 다음 질문과 카드 결정에
 *   그대로 보낸다. 서명에 로그인 세션이 들어가 같은 세션에서만 이어 쓴다. 로그아웃·세션 종료(401)·탭 닫기 때 지운다.
 *   이어 쓸 수 없으면(410) 알리고 새 대화로 이어 간다. 화면의 지난 글은 참고로 남긴다.
 * - 카드마다 [실행]할 수 있는 마지막 시각이 있다. 지났거나 이미 결정한 카드는 409로 알린다.
 * - 접근성: 패널을 열면 초점이 질문 칸으로 간다. 답을 기다리는 동안 "AI가 답변을 작성하고 있습니다"를
 *   상태로 두고, 답이 오면 알림 영역으로 **한 번** 읽는다(패널을 닫아 두었어도 읽는다). 초점은 질문 칸에 남는다.
 *   카드의 버튼은 Tab 순서 안에 있고, 결정하면 사라지는 버튼 대신 그 카드의 결과 줄로 초점이 간다.
 *
 * 쓸 수 없으면(모듈 없음, 꺼짐, 일시 중지, 확인 중) 아무것도 그리지 않는다. 그러면 머리글의 버튼도 없다.
 */
export function AssistantPanel() {
  const { status } = useAssistantStatus();
  if (status?.available !== true) return null;
  return <Conversation status={status} />;
}

function Conversation({ status }: { status: AssistantStatus }) {
  const t = useAiAdminT();
  const api = useAiAdminApi();
  const call = useAiCall();
  const logId = useId();
  const cardsId = useId();
  const inputRef = useRef<HTMLTextAreaElement>(null);
  const cardRefs = useRef(new Map<string, HTMLElement>());
  // 같은 탭에서 앞서 나눈 대화를 이어 보인다(로그인 세션이 바뀌었으면 서버가 410으로 알린다)
  const [stored] = useState(loadStored);
  const nextId = useRef(
    stored === null ? 1 : Math.max(0, ...stored.turns.map((entry) => entry.id)) + 1,
  );
  const [conversation, setConversation] = useState<string | null>(stored?.state ?? null);
  const [turns, setTurns] = useState<Turn[]>(stored?.turns ?? []);
  const [cards, setCards] = useState<Card[]>(stored?.cards ?? []);
  const [message, setMessage] = useState('');
  const [inputError, setInputError] = useState<string>();
  // 마지막 질문을 보내면 질문 칸이 사라진다: 그 자리의 [새 대화]로 옮긴다
  const [newRef, focusNew] = useRemovedRowFocus<HTMLButtonElement>();
  const [remaining, setRemaining] = useState<number | null>(stored?.remaining ?? null);

  // 서명된 대화와 화면의 것을 탭 저장소에 둔다
  useEffect(() => {
    saveStored(
      conversation === null
        ? null
        : { state: conversation, remaining: remaining ?? status.maxMessages, turns, cards },
    );
  }, [conversation, remaining, turns, cards, status.maxMessages]);
  /** 대화가 없어져 새 대화로 이어 간다는 안내 */
  const [expired, setExpired] = useState(false);
  const [deciding, setDeciding] = useState<string | null>(null);
  /** 방금 결정한 카드. 그려진 뒤에 그 카드의 결과 줄로 초점을 옮긴다 */
  const [decided, setDecided] = useState<{ id: string; at: number } | null>(null);
  /** 새 대화를 시작할 때마다 올린다. 질문 칸이 (다시) 그려진 뒤에 초점을 옮긴다 */
  const [restarted, setRestarted] = useState(0);

  useLayoutEffect(() => {
    if (restarted > 0 && inputRef.current !== null) focusByCode(inputRef.current);
  }, [restarted]);

  useLayoutEffect(() => {
    if (decided === null) return;
    const target = cardRefs.current.get(decided.id);
    if (target !== undefined) focusByCode(target);
  }, [decided]);

  const turn = (role: Turn['role'], text: string, extra: Partial<Turn> = {}): Turn => {
    const id = nextId.current;
    nextId.current += 1;
    return { id, role, text, toolCalls: [], notice: null, ...extra };
  };

  const forget = () => {
    setConversation(null);
    saveStored(null);
    setRemaining(null);
    // 없어진 대화의 카드는 더 결정할 수 없다. 결정이 끝난 것만 기록으로 남긴다
    setCards((current) => current.filter((card) => card.result !== null));
  };

  const send = async (event: SyntheticEvent) => {
    event.preventDefault();
    const text = message.trim();
    if (call.busy) return;
    const over = text.length - status.maxInputChars;
    if (text === '' || over > 0) {
      const problem =
        text === ''
          ? t('kasl.ai.chat.error.empty')
          : t('kasl.ai.chat.error.tooLong', { max: status.maxInputChars, over });
      setInputError(problem);
      announce(problem, 'assertive');
      if (inputRef.current !== null) focusByCode(inputRef.current);
      return;
    }
    setInputError(undefined);
    setExpired(false);
    // 대화가 없어져 새 대화로 다시 보냈는지
    const retry = { lost: false, exhausted: false };
    const reply = await call.run(async (confirmed) => {
      try {
        return await api.chat(text, retry.lost ? null : conversation, confirmed);
      } catch (error) {
        // 로그인 세션이 끝났다(401): 이 세션에 묶인 대화를 지운다
        if (isSessionEnded(error)) forget();
        // 서버가 이 대화의 질문 수를 다 썼다고 하면(화면이 센 수와 어긋났을 때) [새 대화]가 있는 안내로 간다
        if (limitScopeOf(error) === 'CONVERSATION') retry.exhausted = true;
        if (!isConversationExpired(error) || retry.lost) throw error;
        // 대화를 이어 쓸 수 없다(오래 쓰지 않음, 다시 로그인). 같은 질문을 새 대화로 한 번 보낸다
        retry.lost = true;
        return api.chat(text, null, confirmed);
      }
    });
    if (retry.lost) {
      forget();
      setExpired(true);
    }
    if (retry.exhausted) {
      focusNew();
      // 같은 글의 안내가 [새 대화] 버튼과 함께 보이므로 실패 안내는 거둔다(알림 영역으로는 이미 읽혔다)
      setRemaining(0);
      call.clear();
    }
    if (reply === null) return;
    setConversation(reply.state);
    setRemaining(reply.remainingQuestions);
    if (reply.remainingQuestions <= 0) focusNew();
    setMessage('');
    setTurns((current) => [
      ...current,
      turn('user', text),
      turn('assistant', reply.reply, { toolCalls: reply.toolCalls, notice: reply.notice }),
    ]);
    setCards((current) => {
      const known = new Set(current.map((card) => card.action.id));
      return [
        ...current,
        ...reply.actions
          .filter((action) => !known.has(action.id))
          .map((action) => ({ action, result: null })),
      ];
    });
    // 답이 다 온 뒤에 한 번만 읽는다. 초점은 질문 칸에 둔다
    const waiting = reply.actions.length;
    announce(
      [
        retry.lost ? t('kasl.ai.chat.expired') : '',
        t('kasl.ai.chat.replyAnnounce', { reply: reply.reply }),
        reply.notice === null ? '' : t(NOTICE_KEYS[reply.notice]),
        waiting > 0 ? t('kasl.ai.assistant.actions.waiting', { count: waiting }) : '',
      ]
        .filter((part) => part !== '')
        .join(' '),
    );
  };

  const decide = (card: Card, decision: 'CONFIRM' | 'REJECT') => {
    if (deciding !== null || conversation === null) return;
    setDeciding(card.action.id);
    call.clear();
    api
      .decide(conversation, card.action.id, decision)
      .then(
        (result) => {
          // 결정을 담은 새 서명된 대화: 다음 질문 때 결정이 AI에게 알려진다
          setConversation(result.state);
          setCards((current) =>
            current.map((entry) => (entry.action.id === result.id ? { ...entry, result } : entry)),
          );
          setDecided({ id: result.id, at: Date.now() });
          announce(
            `${t(RESULT_KEYS[result.status], { label: card.action.label })} ${result.result ?? ''}`.trim(),
            result.status === 'FAILED' ? 'assertive' : 'polite',
          );
        },
        (error: unknown) => {
          if (isSessionEnded(error)) {
            forget();
            return;
          }
          if (isConversationExpired(error)) {
            forget();
            setExpired(true);
            announce(t('kasl.ai.chat.expired'), 'assertive');
            if (inputRef.current !== null) focusByCode(inputRef.current);
            return;
          }
          call.fail(
            isConflict(error) ? t('kasl.ai.assistant.action.conflict') : describeAiError(error, t),
          );
        },
      )
      .finally(() => {
        setDeciding(null);
      });
  };

  const startOver = () => {
    if (call.busy) return;
    // 서버에는 대화가 없다: 탭 저장소의 서명된 대화를 지우면 끝난다
    setConversation(null);
    saveStored(null);
    setTurns([]);
    setCards([]);
    setRemaining(null);
    setExpired(false);
    setMessage('');
    setInputError(undefined);
    call.clear();
    announce(t('kasl.ai.chat.started'));
    setRestarted((count) => count + 1);
  };

  const exhausted = remaining !== null && remaining <= 0;
  const left = remaining ?? status.maxMessages;
  const inputField = useField({ error: inputError, hasHelp: true });
  useAutosize(inputRef, message);

  // 새 말이 쌓이면 그 말이 보이게 대화 영역을 옮긴다. 초점은 옮기지 않는다(답은 `aria-live`로 읽힌다)
  const logRef = useRef<HTMLOListElement>(null);
  useEffect(() => {
    const last = logRef.current?.lastElementChild;
    if (last instanceof HTMLElement && typeof last.scrollIntoView === 'function') {
      last.scrollIntoView({ block: 'nearest' });
    }
  }, [turns.length]);

  // 질문 칸은 대화가 짧든 길든 패널 맨 아래에 붙어 있고, 그 위의 대화만 스크롤한다
  const footer = exhausted ? (
    <Notice
      tone="info"
      actions={
        <Button ref={newRef} size="sm" onClick={startOver}>
          {t('kasl.ai.chat.new')}
        </Button>
      }
    >
      {t('kasl.ai.error.limit.conversation')}
    </Notice>
  ) : (
    <AdminForm onSubmit={(event) => void send(event)}>
      <FieldShell
        label={t('kasl.ai.chat.input')}
        help={t('kasl.ai.chat.input.help', { max: status.maxInputChars, left })}
        error={inputError}
        required={false}
        field={inputField}
      >
        {/* 입력란은 글에 맞춰 늘어나고(최대 10줄 남짓), [보내기]는 입력란의 아래 끝에 맞춘 같은 높이(44px)다 */}
        <div className="flex items-end gap-2">
          <textarea
            {...inputField.controlProps}
            ref={inputRef}
            autoComplete="off"
            rows={1}
            value={message}
            className={`${controlClass} field-sizing-content max-h-40 min-h-11 flex-1 resize-none`}
            onChange={(event) => {
              setMessage(event.target.value);
              setInputError(undefined);
            }}
          />
          <Button
            type="submit"
            variant="primary"
            className="h-11"
            aria-disabled={call.busy ? true : undefined}
          >
            <SendIcon className="size-4 shrink-0" />
            {t('kasl.ai.chat.send')}
          </Button>
        </div>
      </FieldShell>
      <p role="status" className="text-text-muted text-sm empty:hidden">
        {call.waiting ? t('kasl.ai.chat.writing') : ''}
      </p>
    </AdminForm>
  );

  return (
    <SidePanel
      title={t('kasl.ai.assistant.title')}
      initialFocus={inputRef}
      footer={footer}
      actions={
        <Button size="sm" onClick={startOver}>
          <PlusIcon className="size-4 shrink-0" />
          {t('kasl.ai.chat.new')}
        </Button>
      }
    >
      <div className="flex flex-col gap-4" data-kasl-ai-assistant="">
        <p className="text-text-muted">{t('kasl.ai.assistant.description')}</p>
        <Notice tone="info">{t('kasl.ai.assistant.notice')}</Notice>
        {status.tools.length > 0 && turns.length === 0 && (
          <section aria-labelledby={`${logId}-tools`}>
            <h3 id={`${logId}-tools`} className="font-bold">
              {t('kasl.ai.assistant.tools')}
            </h3>
            <ul className="mt-2 flex list-disc flex-col gap-1 ps-6">
              {status.tools.map((tool) => (
                <li key={tool.name}>
                  {tool.label}
                  <span className="text-text-muted">
                    {` (${t(tool.risk === 'WRITE' ? 'kasl.ai.assistant.risk.WRITE' : 'kasl.ai.assistant.risk.READ')})`}
                  </span>
                </li>
              ))}
            </ul>
          </section>
        )}
        <section aria-labelledby={logId} className="flex flex-col gap-3">
          <h3 id={logId} className="font-bold">
            {t('kasl.ai.chat.log')}
          </h3>
          {turns.length === 0 ? (
            <p className="text-text-muted">{t('kasl.ai.chat.empty')}</p>
          ) : (
            <ChatLog ref={logRef} data-kasl-ai-log="">
              {turns.map((entry) => (
                <ChatBubble
                  key={entry.id}
                  from={entry.role === 'user' ? 'self' : 'other'}
                  speaker={t(entry.role === 'user' ? 'kasl.ai.chat.you' : 'kasl.ai.assistant.name')}
                  badge={entry.role === 'assistant' ? <AiGeneratedBadge /> : undefined}
                  data-role={entry.role}
                  footer={
                    entry.notice === null && entry.toolCalls.length === 0 ? undefined : (
                      <>
                        {entry.notice !== null && (
                          <p className="text-text font-medium">{t(NOTICE_KEYS[entry.notice])}</p>
                        )}
                        {entry.toolCalls.length > 0 && (
                          <ul className="flex flex-col gap-1">
                            {entry.toolCalls.map((toolCall, index) => (
                              <li key={`${index}:${toolCall.tool}`}>
                                {t('kasl.ai.assistant.tool', {
                                  label: toolCall.label,
                                  status: t(TOOL_STATUS_KEYS[toolCall.status]),
                                })}
                              </li>
                            ))}
                          </ul>
                        )}
                      </>
                    )
                  }
                >
                  {/* 답은 꾸밈 없는 글이다: HTML로 해석하지 않는다. 보이는 메뉴의 화면 주소만 링크가 된다 */}
                  {entry.role === 'assistant' ? <ReplyText text={entry.text} /> : entry.text}
                </ChatBubble>
              ))}
            </ChatLog>
          )}
        </section>
        {cards.length > 0 && (
          <section aria-labelledby={cardsId} className="flex flex-col gap-3">
            <h3 id={cardsId} className="font-bold">
              {t('kasl.ai.assistant.actions.title')}
            </h3>
            <p className="text-text-muted">
              {t('kasl.ai.assistant.actions.help', {
                confirm: t('kasl.ai.assistant.action.confirm'),
              })}
            </p>
            <ul className="flex flex-col gap-3">
              {cards.map((card) => (
                <li
                  key={card.action.id}
                  className="border-line-strong rounded-card flex flex-col gap-2 border-2 p-4"
                  data-kasl-ai-action={card.result?.status ?? 'PENDING'}
                >
                  <p className="font-bold">{card.action.label}</p>
                  <p className="break-words whitespace-pre-wrap">{card.action.summary}</p>
                  {card.result === null ? (
                    <div className="flex flex-wrap justify-between gap-2">
                      <Button
                        aria-disabled={deciding !== null ? true : undefined}
                        onClick={() => {
                          decide(card, 'REJECT');
                        }}
                      >
                        {t('kasl.ai.assistant.action.reject')}
                      </Button>
                      <Button
                        variant="primary"
                        aria-disabled={deciding !== null ? true : undefined}
                        onClick={() => {
                          decide(card, 'CONFIRM');
                        }}
                      >
                        {t('kasl.ai.assistant.action.confirm')}
                      </Button>
                    </div>
                  ) : (
                    <p
                      ref={(element) => {
                        if (element === null) cardRefs.current.delete(card.action.id);
                        else cardRefs.current.set(card.action.id, element);
                      }}
                      tabIndex={-1}
                      className="break-words whitespace-pre-wrap"
                    >
                      <strong>
                        {t(RESULT_KEYS[card.result.status], { label: card.action.label })}
                      </strong>
                      {card.result.result !== null && ` ${card.result.result}`}
                    </p>
                  )}
                </li>
              ))}
            </ul>
          </section>
        )}
        {expired && <Notice tone="warning">{t('kasl.ai.chat.expired')}</Notice>}
        {call.failure !== null && <Notice tone="danger">{call.failure}</Notice>}
      </div>
      {call.dialog}
    </SidePanel>
  );
}

/** 화면 주소로 보이는 낱말: 빗금으로 시작하고 앞이 글자·빗금·주소의 일부가 아닌 것 (`/trash`, `/board-posts/3`) */
const PATH_PATTERN = /(?<![\w/:.@-])(\/[a-z0-9][a-z0-9-]*(?:\/[a-z0-9][a-z0-9-]*)*)/g;

/**
 * 답의 글. 꾸밈 없는 글로 그리되, 지금 관리자에게 보이는 메뉴의 화면 주소는 앱 안의 링크로 그린다.
 * 메뉴에 없는 주소, 바깥 주소, 그 밖의 글은 모두 글자 그대로다.
 */
export function ReplyText({ text }: { text: string }) {
  const nav = useAdminNav();
  const parts: ReactNode[] = [];
  let last = 0;
  for (const match of text.matchAll(PATH_PATTERN)) {
    const path = match[1] ?? '';
    if (!isNavPath(nav, path)) continue;
    const start = match.index;
    if (start > last) parts.push(text.slice(last, start));
    parts.push(
      <TextLink key={`${start}:${path}`} to={path} data-kasl-ai-reply-link="">
        {path}
      </TextLink>,
    );
    last = start + path.length;
  }
  if (last < text.length) parts.push(text.slice(last));
  return <>{parts}</>;
}
