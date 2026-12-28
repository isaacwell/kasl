import { useQuery } from '@tanstack/react-query';
import { useMemo } from 'react';
import { useAuth } from '../../admin/auth/AuthProvider.tsx';
import type { EditTarget } from '../../admin/extensions.tsx';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import { isApiError } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import type { components } from '../generated/schema.ts';

/*
 * AI 모듈(선택 모듈 `kasl-ai`)의 관리자 API와 타입.
 *
 * 타입은 백엔드의 OpenAPI 명세(`backend/kasl-ai/build/openapi/kasl-ai.json`)에서 만든 것(`../generated/schema.ts`,
 * `./kasl-repo build`)에 화면이 쓰는 이름을 붙인 것이다. 없는 값은 서버가 생략하지 않고 `null`로 낸다.
 * 모든 결과는 **제안**이다: 서버는 글이나 이미지 설명을 저장하지 않는다.
 */
type Schemas = components['schemas'];

// 관리자 화면의 주소(관리자 주소 아래). 관리자 챗봇은 화면이 아니라 곁 패널이다
/** 점검 알림 `ai-quota`의 `link`(`ai-usage`)가 가리키는 화면 */
export const AI_USAGE_PATH = '/ai/usage';
/** AI 번역 용어집 화면 */
export const AI_GLOSSARY_PATH = '/ai/glossary';
/** 용어집 메뉴의 키. 보기는 `VIEW`, 고치기는 `UPDATE` 권한이다 */
export const AI_GLOSSARY_MENU = 'ai-glossary';

/** 관리자 API의 주소 (`AiAdminController.BASE`) */
export const AI_URL = '/api/admin/ai';
export const AI_STATUS_URL = `${AI_URL}/status`;
export const AI_ASSISTANT_URL = `${AI_URL}/assistant`;
export const AI_ASSISTANT_STATUS_URL = `${AI_ASSISTANT_URL}/status`;
export const AI_GLOSSARY_URL = `${AI_URL}/glossary`;
export const aiUsageUrl = (month?: string) =>
  `${AI_URL}/usage${month === undefined || month === '' ? '' : `?month=${encodeURIComponent(month)}`}`;

/** 화면이 버튼을 가진 코어 작업. 사이트 고유 작업(`AiTask` 빈)은 사이트가 자기 화면에서 `runTask`로 부른다 */
export const WRITING_TASKS = ['summarize', 'seo-meta', 'polish', 'draft', 'content-check'] as const;
export type WritingTaskKey = (typeof WRITING_TASKS)[number];
/** 전용 API가 있는 작업(범용 실행 API로는 부를 수 없다, `runnable: false`) */
export const ALT_TEXT_TASK = 'alt-text';
export const TRANSLATE_TASK = 'translate';

/** 작업 하나 (`AiTaskView`). `inputs`의 첫 번째는 필수이고, `htmlFields`는 구조화 출력에서 HTML인 항목이다 */
export type AiTaskView = Schemas['AiTaskView'];

/**
 * AI의 상태와 이 관리자가 쓸 수 있는 작업 (`AiStatusView`). `enabled`는 사이트가 AI를 켰는지, `paused`는 끄기 스위치로
 * 멈춰 둔 상태인지, `available`은 지금 부를 수 있는지다(거짓이면 AI 버튼을 그리지 않는다)
 */
export type AiStatus = Schemas['AiStatusView'];

/**
 * 작업의 결과 (`AiTaskRunView`). 글 작업은 `text`, 구조화 작업은 `data`이고 다른 쪽은 null이다.
 * `maskedPersonalData`는 보내기 전에 가린, `confirmedPersonalData`는 사람이 확인하고 보낸 개인정보의 종류다
 */
export type AiTaskResult = Schemas['AiTaskRunView'];

/** 대체 텍스트 후보 (`AiAltTextView`). 저장되지 않았다. `uncertain`이면 화면이 "설명 요청"을 권한다 */
export type AiAltText = Schemas['AiAltTextView'];

/** 번역 초안의 이미지 설명 하나. `translated`가 거짓이면 원문 설명 그대로라 사람이 직접 써야 한다 */
export type AiTranslatedImage = Schemas['ImageSuggestion'];

/**
 * 번역 초안 (`AiTranslations.TranslationSuggestion`). 제안일 뿐 저장되지 않았다.
 * `bodyHtml`은 저장본 모양의 HTML(정화를 거쳤다), `glossaryApplied`는 적용한 용어집의 말, `keptTerms`는 번역하지 않고 둔 말이다
 */
export type AiTranslationDraft = Schemas['TranslationSuggestion'];

/** 작업 하나의 사용량 (`AiTaskUsageView`): 요청 수와 토큰 수 */
export type AiTaskUsage = Schemas['AiTaskUsageView'];

/**
 * 그 달의 사용량 (`AiUsageView`): 요청 수와 토큰 수(금액은 세지 않는다. 공급자의 콘솔에서 본다).
 * `events`는 관리자 챗봇·방문자 AI의 사건 횟수(대화 내용 없는 통계)이고, `quota`는 공급자의 사용 한도에 닿아 멈춘 키다
 */
export type AiUsage = Schemas['AiUsageView'];

/** 번역 용어집 (`AiGlossaryView`) */
export type AiGlossary = Schemas['AiGlossaryView'];
export type AiGlossaryTerm = Schemas['AiGlossaryTermView'];

/**
 * 편집 화면이 다루는 글 (`AiTargetRequest`). `menu`는 그 글의 관리자 메뉴, 만들기 화면이면 `id`가 없다(그 메뉴의 CREATE),
 * 고치기 화면이면 있다(UPDATE). 작성 보조와 대체 텍스트 제안은 이 글을 편집할 권한이 있어야 부를 수 있다
 */
export type AiEditTarget = EditTarget;

function targetOf(target: AiEditTarget): Schemas['AiTargetRequest'] {
  return { menu: target.menu, id: target.id };
}

/** 관리자 챗봇의 상태 (`AssistantStatus`) */
export type AssistantStatus = Schemas['AssistantStatus'];

/** 이번 질문에서 모델이 부른 도구 하나 (`ChatToolCall`) */
export type ChatToolCall = Schemas['ChatToolCall'];

/** 관리자의 확인을 기다리는 변경 작업 카드 (`ChatAction`). `summary`는 실행할 내용을 설명하는 한 줄 */
export type ChatAction = Schemas['ChatAction'];

/**
 * 관리자 챗봇의 답 (`ChatReply`). `reply`는 꾸밈 없는 글이다: HTML로 해석하지 않는다.
 * `actions`는 지금 확인을 기다리는 모든 카드(이전 질문의 것 포함)다. `state`는 서명된 대화로, 다음 질문과 카드 결정에 그대로 보낸다
 */
export type ChatReply = Schemas['ChatReply'];

export type ChatNotice = NonNullable<ChatReply['notice']>;

/** 카드에 대한 결정의 결과 (`ActionResult`). `result`는 실행했다면 도구가 돌려준 글(꾸밈 없는 글) */
export type ChatActionResult = Schemas['ActionResult'];

export function createAiAdminApi(client: ApiClient) {
  return {
    status: (options?: RequestOptions) => client.get<AiStatus>(AI_STATUS_URL, options),
    /**
     * 422 `ai-personal-data`의 `confirmable`이 참이면 사람이 확인한 뒤 `personalDataConfirmed: true`로 다시 보낸다.
     * 편집 화면의 작업(`editTarget`)이면 `target`에 그 화면의 글을 싣는다
     */
    runTask: (
      key: string,
      input: Record<string, string>,
      personalDataConfirmed = false,
      target?: AiEditTarget,
    ) =>
      client.post<AiTaskResult>(`${AI_URL}/tasks/${encodeURIComponent(key)}/run`, {
        input,
        ...(personalDataConfirmed ? { personalDataConfirmed: true } : {}),
        ...(target === undefined ? {} : { target: targetOf(target) }),
      } satisfies Schemas['AiTaskRunRequest']),
    /**
     * `context`는 이미지가 쓰일 글의 정보(제목 등, 2,000자까지). 빈 글자면 보내지 않는다. 사람이 이번에 "이 이미지가 AI 공급자에게
     * 전송됩니다"를 확인했을 때만 부른다(서버도 `imageSendConfirmed` 없이는 받지 않는다)
     */
    altText: (fileId: string, target: AiEditTarget, context = '', personalDataConfirmed = false) =>
      client.post<AiAltText>(`${AI_URL}/alt-text`, {
        fileId,
        target: targetOf(target),
        imageSendConfirmed: true,
        ...(context === '' ? {} : { context }),
        ...(personalDataConfirmed ? { personalDataConfirmed: true } : {}),
      } satisfies Schemas['AiAltTextRequest']),
    translationDraft: (type: string, id: number, locale: string, personalDataConfirmed = false) =>
      client.post<AiTranslationDraft>(
        `${AI_URL}/translations/${encodeURIComponent(type)}/${id}/draft`,
        {
          locale,
          ...(personalDataConfirmed ? { personalDataConfirmed: true } : {}),
        } satisfies Schemas['AiTranslationRequest'],
      ),
    /** 최고관리자 전용 */
    usage: (month?: string, options?: RequestOptions) =>
      client.get<AiUsage>(aiUsageUrl(month), options),
    assistantStatus: (options?: RequestOptions) =>
      client.get<AssistantStatus>(AI_ASSISTANT_STATUS_URL, options),
    /** `state`는 앞의 답에 실려 온 서명된 대화 그대로다. 새 대화면 null */
    chat: (message: string, state: string | null, personalDataConfirmed = false) =>
      client.post<ChatReply>(`${AI_ASSISTANT_URL}/chat`, {
        message,
        ...(state === null ? {} : { state }),
        ...(personalDataConfirmed ? { personalDataConfirmed: true } : {}),
      } satisfies Schemas['ChatRequest']),
    /** 이미 결정했거나 기한이 지난 카드는 409, 이어 쓸 수 없는 대화는 410 */
    decide: (state: string, actionId: string, decision: 'CONFIRM' | 'REJECT') =>
      client.post<ChatActionResult>(
        `${AI_ASSISTANT_URL}/chat/actions/${encodeURIComponent(actionId)}`,
        { state, decision } satisfies Schemas['ActionRequest'],
      ),
    /** 번역 용어집(용어집 메뉴의 VIEW) */
    glossary: (options?: RequestOptions) => client.get<AiGlossary>(AI_GLOSSARY_URL, options),
    /** 용어집 고치기(용어집 메뉴의 UPDATE). `version`이 다르면 409 */
    updateGlossary: (terms: AiGlossaryTerm[], keep: string[], version: number | null) =>
      client.put<AiGlossary>(AI_GLOSSARY_URL, {
        terms,
        keep,
        version,
      } satisfies Schemas['AiGlossaryUpdateRequest']),
  };
}

export type AiAdminApi = ReturnType<typeof createAiAdminApi>;

export function useAiAdminApi(): AiAdminApi {
  const { client } = useAuth();
  return useMemo(() => createAiAdminApi(client), [client]);
}

const PROBE = {
  retry: false,
  staleTime: 60_000,
  refetchOnWindowFocus: false,
  refetchOnReconnect: false,
} as const;

/**
 * AI의 상태. 모듈을 넣지 않은 사이트(404)와 확인하지 못한 경우는 null이다: **null이거나 `available`이 거짓이면
 * 화면은 AI 버튼을 하나도 그리지 않는다**.
 */
export function useAiStatus(): AiStatus | null {
  return useAiStatusQuery().data ?? null;
}

/**
 * AI의 상태와 아직 묻는 중인지. 확인하지 못했으면(오류) 묻기를 마친 것이고 상태는 null이다.
 * 상태가 오기 전에 그린 것을 나중에 바꾸면 안 되는 자리(메뉴, `useAiNavFilter`)가 쓴다.
 */
export function useAiStatusProbe(): { status: AiStatus | null; pending: boolean } {
  const query = useAiStatusQuery();
  return { status: query.data ?? null, pending: query.isPending };
}

function useAiStatusQuery() {
  const api = useAiAdminApi();
  return useQuery({
    queryKey: apiKey(AI_STATUS_URL),
    queryFn: async ({ signal }) => {
      try {
        return await api.status({ signal });
      } catch (error) {
        if (isApiError(error, 'not-found')) return null;
        throw error;
      }
    },
    ...PROBE,
  });
}

/** 지금 쓸 수 있는 작업. AI를 쓸 수 없거나 그 작업이 없으면 undefined */
export function useAiTask(key: string): AiTaskView | undefined {
  const status = useAiStatus();
  if (status?.available !== true) return undefined;
  return status.tasks.find((task) => task.key === key);
}

/**
 * 관리자 챗봇의 상태. AI를 쓸 수 없으면 묻지 않는다. 쓸 수 없거나 확인하지 못했으면 null이고,
 * 아직 확인하는 중이면 `pending`이 참이다(화면이 "쓸 수 없음"을 잠깐 보였다가 바꾸지 않게).
 */
export function useAssistantStatus(): { status: AssistantStatus | null; pending: boolean } {
  const api = useAiAdminApi();
  const aiQuery = useAiStatusQuery();
  const ai = aiQuery.data ?? null;
  const query = useQuery({
    queryKey: apiKey(AI_ASSISTANT_STATUS_URL),
    queryFn: async ({ signal }) => {
      try {
        return await api.assistantStatus({ signal });
      } catch (error) {
        if (isApiError(error, 'not-found')) return null;
        throw error;
      }
    },
    enabled: ai?.available === true,
    ...PROBE,
  });
  return {
    status: query.data ?? null,
    pending: aiQuery.isPending || (ai?.available === true && query.isPending),
  };
}
