import { type ApiClient, type RequestOptions, api } from '../api/client.ts';

import type { components } from './generated/schema.ts';

/*
 * 방문자 AI의 공개 API와 타입 (`AiVisitorController`).
 * 타입은 백엔드의 OpenAPI 명세(`backend/kasl-ai/build/openapi/kasl-ai.json`)에서 만든 것(`generated/schema.ts`,
 * `./kasl-repo build`)에 화면이 쓰는 이름을 붙인 것이다.
 */
type Schemas = components['schemas'];

export const VISITOR_AI_STATUS_URL = '/api/public/ai/status';
export const VISITOR_AI_CHAT_URL = '/api/public/ai/chat';

/**
 * 방문자 AI의 상태 (`VisitorStatus`). 문구(`name`, `intro`, `aiNotice`, `privacyNotice`)는 서버가 그 언어로 준다.
 * `available`이 거짓이면 화면은 버튼을 그리지 않는다. `aiNotice`("AI가 답변합니다")는 AI의 답 근처에,
 * `privacyNotice`("개인정보를 입력하지 마세요")는 입력창 옆에 늘 보인다. `contactPath`는 사람에게 닿는 길의 경로,
 * `maxQuestions`는 대화 하나의 질문 수, `pages`는 버튼을 켤 페이지의 경로 접두어다(null이면 모든 공개 페이지).
 */
export type VisitorAiStatus = Schemas['VisitorStatus'];

/** 방문자 AI의 답 (`VisitorReply`). `reply`는 꾸밈 없는 글이다: HTML로 해석하지 않는다 */
export type VisitorAiReply = Schemas['VisitorReply'];

export type VisitorAiNotice = NonNullable<VisitorAiReply['notice']>;

/**
 * 화면이 넘기는 질문. `sessionId`는 브라우저가 만든 임의 값(8~64자)이고 `locale`은 기본 언어면 보내지 않는다.
 * `state`는 앞의 답에 실려 온 서명된 대화 그대로다. 새 대화면 null.
 */
export interface VisitorAiQuestion {
  message: string;
  sessionId: string;
  state: string | null;
  locale?: string | undefined;
}

/**
 * 방문자 AI의 공개 API. 질문은 `/api/public`의 "GET만" 규칙의 예외라 CSRF 토큰이 필요하다:
 * API 클라이언트가 `GET /api/public/csrf-token`을 먼저 받아 헤더에 싣는다.
 */
export function createVisitorAiApi(client: ApiClient = api) {
  return {
    status: (url: string, options?: RequestOptions) => client.get<VisitorAiStatus>(url, options),
    ask: ({ message, sessionId, state, locale }: VisitorAiQuestion) =>
      client.post<VisitorAiReply>(VISITOR_AI_CHAT_URL, {
        message,
        sessionId,
        ...(state === null ? {} : { state }),
        ...(locale === undefined ? {} : { locale }),
      } satisfies Schemas['VisitorRequest']),
  };
}

const SESSION_KEY = 'kasl-ai-session';
let memorySession: string | null = null;

function randomId(): string {
  if (typeof crypto.randomUUID === 'function') return crypto.randomUUID();
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  return Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
}

const CONVERSATION_KEY = 'kasl-ai-visitor-conversation';

/** 탭 저장소에 둔 방문자 대화: 서버가 서명한 대화(`state`)와 화면에 그린 줄 */
export interface StoredVisitorConversation<T> {
  state: string;
  remaining: number;
  turns: T[];
}

/**
 * 탭 저장소(`sessionStorage`)에 둔 방문자 대화. 서버는 대화를 두지 않으므로 다음 질문에 `state`를 그대로 보낸다.
 * 탭을 닫으면 사라진다. 저장소를 쓸 수 없으면 null이다(대화는 화면이 떠 있는 동안만 이어진다).
 */
export function loadVisitorConversation<T>(): StoredVisitorConversation<T> | null {
  try {
    const raw = window.sessionStorage.getItem(CONVERSATION_KEY);
    if (raw === null) return null;
    const parsed = JSON.parse(raw) as Partial<StoredVisitorConversation<T>>;
    if (
      typeof parsed.state !== 'string' ||
      typeof parsed.remaining !== 'number' ||
      !Array.isArray(parsed.turns)
    ) {
      return null;
    }
    return { state: parsed.state, remaining: parsed.remaining, turns: parsed.turns };
  } catch {
    return null;
  }
}

/** 방문자 대화를 탭 저장소에 둔다. null이면 지운다(새 대화, 410) */
export function saveVisitorConversation<T>(
  conversation: StoredVisitorConversation<T> | null,
): void {
  try {
    if (conversation === null) window.sessionStorage.removeItem(CONVERSATION_KEY);
    else window.sessionStorage.setItem(CONVERSATION_KEY, JSON.stringify(conversation));
  } catch {
    // 저장소가 가득 찼거나 쓸 수 없으면 화면의 값만 쓴다
  }
}

/**
 * 방문자 한도에 쓰는 브라우저 세션 값. 브라우저에서 무작위로 만들고 **탭이 열려 있는 동안만**(`sessionStorage`) 둔다.
 * 사람을 알아보는 값이 아니고 서버도 그대로 저장하지 않는다(그날의 한도 세기와 대화의 묶음에만 쓴다). 저장소를 쓸 수 없으면 화면이 떠 있는 동안만 기억한다.
 */
export function visitorSessionId(): string {
  try {
    const stored = window.sessionStorage.getItem(SESSION_KEY);
    if (stored !== null && /^[A-Za-z0-9-]{8,64}$/.test(stored)) return stored;
    const created = randomId();
    window.sessionStorage.setItem(SESSION_KEY, created);
    return created;
  } catch {
    memorySession ??= randomId();
    return memorySession;
  }
}

/** 지금 페이지가 방문자 AI를 켠 페이지인지. `pages`가 없으면 모든 공개 페이지다 */
export function isVisitorAiPage(pages: readonly string[] | null, path: string): boolean {
  if (pages === null || pages.length === 0) return true;
  return pages.some((prefix) => {
    const base = prefix.replace(/\/+$/, '');
    return base === '' || path === base || path.startsWith(`${base}/`);
  });
}
