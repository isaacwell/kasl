import { type ApiError, hasProblemCode, isApiError } from '../api/errors.ts';
import type { AiMessageKey, useAiT } from './messages/index.ts';

/*
 * AI API의 오류를 화면의 글로 바꾼다. 관리자 화면과 방문자 AI가 함께 쓴다.
 * 화면은 서버의 글이 아니라 `code`와 확장 멤버(`reason`, `scope`, `kinds`, `confirmable`)로 가른다.
 */

/** 서버의 오류 종류 이름 (`AiExceptions`) */
export const AiProblem = {
  unavailable: 'ai-unavailable',
  limitExceeded: 'ai-limit-exceeded',
  personalData: 'ai-personal-data',
  refused: 'ai-refused',
  invalidOutput: 'ai-invalid-output',
  conversationExpired: 'ai-conversation-expired',
  quotaExceeded: 'ai-quota-exceeded',
} as const;

/**
 * 한도의 종류 (`scope`). 횟수 한도뿐이다(금액 한도는 공급자의 콘솔에서 정한다). 뒤의 다섯은 대화(관리자 챗봇, 방문자 AI)에서만 온다.
 * `SITE_DAY`는 방문자 AI의 사이트 전체 하루 질문 수다
 */
export type AiLimitScope =
  'ADMIN_DAILY' | 'CONVERSATION' | 'VISITOR_MINUTE' | 'VISITOR_DAY' | 'SESSION_DAY' | 'SITE_DAY';

type Translate = ReturnType<typeof useAiT>;

const KIND_KEYS = {
  RESIDENT_NUMBER: 'kasl.ai.personalData.RESIDENT_NUMBER',
  FOREIGNER_NUMBER: 'kasl.ai.personalData.FOREIGNER_NUMBER',
  PASSPORT_NUMBER: 'kasl.ai.personalData.PASSPORT_NUMBER',
  DRIVER_LICENSE: 'kasl.ai.personalData.DRIVER_LICENSE',
  CARD_NUMBER: 'kasl.ai.personalData.CARD_NUMBER',
  PHONE: 'kasl.ai.personalData.PHONE',
  EMAIL: 'kasl.ai.personalData.EMAIL',
} as const satisfies Record<string, AiMessageKey>;

const LIMIT_KEYS = {
  ADMIN_DAILY: 'kasl.ai.error.limit.adminDaily',
  CONVERSATION: 'kasl.ai.error.limit.conversation',
  VISITOR_MINUTE: 'kasl.ai.error.limit.visitorMinute',
  VISITOR_DAY: 'kasl.ai.error.limit.visitorDay',
  SESSION_DAY: 'kasl.ai.error.limit.visitorDay',
  SITE_DAY: 'kasl.ai.error.limit.siteDay',
} as const satisfies Record<AiLimitScope, AiMessageKey>;

const UNAVAILABLE_KEYS = {
  disabled: 'kasl.ai.error.unavailable.disabled',
  paused: 'kasl.ai.error.unavailable.paused',
  'task-off': 'kasl.ai.error.unavailable.taskOff',
  'provider-failed': 'kasl.ai.error.unavailable.providerFailed',
  timeout: 'kasl.ai.error.unavailable.timeout',
} as const satisfies Record<string, AiMessageKey>;

/** 개인정보 종류의 이름을 쉼표로 이은 글("전화번호, 이메일 주소"). 모르는 종류는 서버의 이름 그대로 적는다 */
export function personalDataNames(kinds: readonly string[], t: Translate): string {
  return kinds
    .map((kind) => (kind in KIND_KEYS ? t(KIND_KEYS[kind as keyof typeof KIND_KEYS]) : kind))
    .join(', ');
}

/** 422 `ai-personal-data`가 알려 준 것. 그 오류가 아니면 null */
export function personalDataOf(error: unknown): { kinds: string[]; confirmable: boolean } | null {
  if (!hasProblemCode(error, AiProblem.personalData)) return null;
  const kinds = error.problem['kinds'];
  return {
    kinds: Array.isArray(kinds) ? kinds.filter((kind) => typeof kind === 'string') : [],
    confirmable: error.problem['confirmable'] === true,
  };
}

/** 429 `ai-limit-exceeded`의 한도 종류. 그 오류가 아니거나 모르는 종류면 null */
export function limitScopeOf(error: unknown): AiLimitScope | null {
  if (!hasProblemCode(error, AiProblem.limitExceeded)) return null;
  const scope = error.problem['scope'];
  return typeof scope === 'string' && scope in LIMIT_KEYS ? (scope as AiLimitScope) : null;
}

/**
 * 503 `ai-quota-exceeded`: 그 키가 공급자의 사용 한도에 닿아 그 쪽의 AI가 멈췄다. 방문자 AI에서는
 * "지금은 이용할 수 없습니다"와 함께 다른 연락 방법을 보인다
 */
export function isQuotaExceeded(error: unknown): boolean {
  return hasProblemCode(error, AiProblem.quotaExceeded);
}

/**
 * 410 `ai-conversation-expired`: 대화를 이어 쓸 수 없다(서명이 맞지 않음, 다른 세션, 기한이 지남).
 * 화면은 저장해 둔 대화를 지우고 새 대화를 시작한다
 */
export function isConversationExpired(error: unknown): error is ApiError {
  return hasProblemCode(error, AiProblem.conversationExpired);
}

/**
 * AI 요청의 실패를 사용자에게 보일 글로 만든다. 무엇이 안 됐는지와 무엇을 하면 되는지를 함께 적는다.
 *
 * @param audience 방문자에게는 관리자용 안내(최고관리자에게 알리기 등)를 보이지 않는다
 */
export function describeAiError(
  error: unknown,
  t: Translate,
  audience: 'admin' | 'visitor' = 'admin',
): string {
  const personal = personalDataOf(error);
  if (personal !== null) {
    const kinds = personalDataNames(personal.kinds, t);
    if (audience === 'visitor') return t('kasl.ai.error.personalData.visitor');
    return t(
      personal.confirmable
        ? 'kasl.ai.error.personalData.confirmable'
        : 'kasl.ai.error.personalData.blocked',
      { kinds },
    );
  }
  if (hasProblemCode(error, AiProblem.limitExceeded)) {
    const scope = limitScopeOf(error);
    if (scope === null) return t('kasl.ai.error.limit.other');
    return t(LIMIT_KEYS[scope]);
  }
  if (isQuotaExceeded(error)) {
    return t(audience === 'visitor' ? 'kasl.ai.error.visitorClosed' : 'kasl.ai.error.quota');
  }
  if (hasProblemCode(error, AiProblem.unavailable)) {
    if (audience === 'visitor') return t('kasl.ai.error.visitorClosed');
    const reason = error.problem['reason'];
    return t(
      typeof reason === 'string' && reason in UNAVAILABLE_KEYS
        ? UNAVAILABLE_KEYS[reason as keyof typeof UNAVAILABLE_KEYS]
        : 'kasl.ai.error.unavailable.other',
    );
  }
  if (hasProblemCode(error, AiProblem.refused)) return t('kasl.ai.error.refused');
  if (hasProblemCode(error, AiProblem.invalidOutput)) return t('kasl.ai.error.invalidOutput');
  if (isConversationExpired(error)) return t('kasl.ai.error.conversationExpired');
  if (isApiError(error, 'validation')) {
    const first = error.fieldErrors[0];
    if (first !== undefined) return first.message;
  }
  if (isApiError(error, 'forbidden')) return t('kasl.ai.error.forbidden');
  if (isApiError(error, 'rate-limited')) return t('kasl.ai.error.limit.visitorMinute');
  if (isApiError(error, 'network')) return t('kasl.ai.error.network');
  return t('kasl.ai.error.other');
}
