import {
  type ContentRequest,
  type ContentState,
  DEFAULT_LOCALE,
  type FakeTranslatable,
  type FakeTranslationSource,
  LOCALES,
  renderBody,
  requirePermission,
} from './fake-content.ts';
import { Problem, type Reply, conflict, fieldError, forbidden, notFound } from './fake-http.ts';
import type { components as AiComponents } from '../src/ai/generated/schema.ts';
import type { components as CoreComponents } from '../src/api/generated/schema.ts';
import { rendered } from './rendered-html.ts';

/** 응답의 모양은 백엔드 명세에서 만든 타입으로 검사한다: 가짜가 실제와 벌어지면 컴파일되지 않는다 */
type Api = AiComponents['schemas'];
type Core = CoreComponents['schemas'];

/**
 * 가짜 API 가운데 번역 묶음(코어)과 AI 모듈(선택 모듈 `kasl-ai`).
 *
 * 응답의 모양(경로, 상태 코드, `code`, 확장 멤버 `reason`·`scope`·`kinds`·`confirmable`)은 백엔드에 맞췄다:
 * `TranslationController`·`Translations`, `AiAdminController`, `AiAssistantController`, `AiVisitorController`, `AiExceptions`.
 * **실제 AI는 부르지 않는다.** 결과는 입력에서 만든 정해진 글이다(각본). 각본은 `FakeAiPatch`로 고른다:
 * 모듈 없음 / 꺼짐(기본) / 켜짐 / 일시 중지, 한도 초과, 거절, 쓸 수 없는 답, 공급자 장애.
 * 개인정보 감지는 입력의 글에서 한다(전화번호·이메일은 확인 뒤 전송, 주민등록번호·카드번호는 차단).
 * 서명된 대화는 `fake-state.<대화 id>`라는 글자로 흉내 낸다(서명은 하지 않는다). 흉내만 내는 것: 감사 기록, 방문자별 한도(각본으로만 낸다).
 * 금액 예산은 없다: 공급자의 사용 한도는 각본 `quota`(503 `ai-quota-exceeded`)로 낸다.
 */

type Mode = 'absent' | 'off' | 'on' | 'paused';
type LimitScope =
  'ADMIN_DAILY' | 'CONVERSATION' | 'VISITOR_MINUTE' | 'VISITOR_DAY' | 'SESSION_DAY' | 'SITE_DAY';
type Failure = 'refused' | 'invalid-output' | 'provider-failed' | 'timeout' | 'quota';

interface FakeAction {
  id: string;
  tool: string;
  label: string;
  summary: string;
  status: 'PENDING' | 'EXECUTED' | 'REJECTED' | 'FAILED';
  postId: number;
  expiresAt: string;
}

interface FakeConversation {
  questions: number;
  actions: FakeAction[];
}

export interface AiState {
  mode: Mode;
  /** 관리자 챗봇을 켰는지 (`kasl.ai.admin-assistant.enabled`) */
  assistant: boolean;
  /** 방문자 AI를 켰는지 (`kasl.ai.visitor-assistant.enabled`) */
  visitor: boolean;
  visitorPages: string[] | null;
  /** 시행 중인 처리방침이 없는지. 참이면 방문자의 질문을 거부한다(가짜 서버가 요청마다 정한다) */
  privacyPolicyPending: boolean;
  limit: LimitScope | null;
  failure: Failure | null;
  /** 대화 하나의 질문 수 (`max-messages`, `max-questions`) */
  maxQuestions: number;
  /** 관리자 키가 공급자의 사용 한도에 닿은 상황(사용량 화면의 경고와 점검 알림 `ai-quota`) */
  quotaReached: boolean;
  /** 사이트 설정으로 대체 텍스트의 이미지 전송을 켰는지 (`kasl.ai.alt-text.images`, 기본 꺼짐) */
  altTextImages: boolean;
  /** 번역 용어집 (`kasl.ai.translation.glossary`) */
  glossary: { terms: Api['AiGlossaryTermView'][]; keep: string[]; version: number | null };
  usedToday: number;
  conversations: Map<string, FakeConversation>;
  visitorConversations: Map<string, { questions: number }>;
  nextId: number;
}

/** `FakeWorldPatch` 가운데 AI 쪽 항목 */
export interface FakeAiPatch {
  /**
   * AI의 상태. `absent`는 모듈을 넣지 않은 사이트(API가 404), `off`는 모듈은 있지만 켜지 않은 사이트(기본),
   * `on`은 켠 사이트(모든 작업·챗봇·방문자 AI), `paused`는 끄기 스위치로 멈춘 사이트
   */
  ai?: Mode;
  /** 다음 AI 요청들이 그 한도 초과(429)를 받는다. null이면 푼다 */
  aiLimit?: LimitScope | null;
  /** 다음 AI 요청들이 그 실패를 받는다: 거절(422), 쓸 수 없는 답(502), 공급자 장애·시간 초과(503), 공급자의 사용 한도(503 `ai-quota-exceeded`). null이면 푼다 */
  aiFailure?: Failure | null;
  aiAssistant?: boolean;
  aiVisitor?: boolean;
  /** 방문자 AI 버튼을 켤 페이지의 경로 접두어 */
  aiVisitorPages?: string[] | null;
  /** 대화 하나의 질문 수 */
  aiMaxQuestions?: number;
  /** 지금까지 내준 서명된 대화를 모두 무효로 한다(기한이 지난 상황). 다음 질문이 410을 받는다 */
  aiExpireConversations?: boolean;
  /** 관리자 키가 공급자의 사용 한도에 닿은 상황 */
  aiQuotaReached?: boolean;
  /** 대체 텍스트의 이미지 전송을 켠다(사이트 설정) */
  aiAltTextImages?: boolean;
}

/**
 * 사이트 설정 화면의 AI 탭이 보는 AI 모듈의 상태(`SiteHost.ai`). 모듈을 넣지 않았거나 AI를 켜지 않은 사이트면 null(AI 키가 목록에 없다).
 * 방문자 AI를 끄면 방문자 한도 폼 대신 한 줄 안내가 보이고, 용어집 칸은 단어 쌍·번역하지 않을 말의 수를 요약한다
 */
export function aiSettingsHost(
  state: AiState,
): { visitor: boolean; glossaryTerms: number; glossaryKeep: number } | null {
  if (state.mode === 'absent' || state.mode === 'off') return null;
  return {
    visitor: state.visitor,
    glossaryTerms: state.glossary.terms.length,
    glossaryKeep: state.glossary.keep.length,
  };
}

export function createAi(): AiState {
  return {
    mode: 'off',
    assistant: true,
    visitor: true,
    visitorPages: null,
    privacyPolicyPending: false,
    limit: null,
    failure: null,
    maxQuestions: 10,
    quotaReached: false,
    altTextImages: true,
    glossary: {
      terms: [{ term: '행사', translations: { en: 'event' } }],
      keep: ['데모재단'],
      version: null,
    },
    usedToday: 3,
    conversations: new Map(),
    visitorConversations: new Map(),
    nextId: 1,
  };
}

export function applyAiPatch(state: AiState, patch: FakeAiPatch): void {
  if (patch.ai !== undefined) state.mode = patch.ai;
  if (patch.aiLimit !== undefined) state.limit = patch.aiLimit;
  if (patch.aiFailure !== undefined) state.failure = patch.aiFailure;
  if (patch.aiAssistant !== undefined) state.assistant = patch.aiAssistant;
  if (patch.aiVisitor !== undefined) state.visitor = patch.aiVisitor;
  if (patch.aiVisitorPages !== undefined) state.visitorPages = patch.aiVisitorPages;
  if (patch.aiMaxQuestions !== undefined) state.maxQuestions = patch.aiMaxQuestions;
  if (patch.aiQuotaReached !== undefined) state.quotaReached = patch.aiQuotaReached;
  if (patch.aiAltTextImages !== undefined) state.altTextImages = patch.aiAltTextImages;
  if (patch.aiExpireConversations === true) {
    state.conversations.clear();
    state.visitorConversations.clear();
  }
}

/** AI가 내놓는 점검 알림 (`ai-quota`, `ai-paused`) */
export function aiAlerts(state: AiState): Record<string, unknown>[] {
  const list: Record<string, unknown>[] = [];
  if (state.mode === 'on' && state.quotaReached) {
    list.push({
      kind: 'ai-quota',
      label: 'AI 사용 한도',
      reason: 'admin',
      message:
        '관리자 기능의 AI 키가 AI 서비스 업체의 사용 한도에 도달해 작성 보조·번역 초안·챗봇이 중지되었습니다. AI 서비스 업체(Anthropic, OpenAI)의 관리 화면에서 한도를 확인해 주세요.',
      count: null,
      dueOn: null,
      link: 'ai-usage',
    });
  }
  if (state.mode === 'paused') {
    list.push({
      kind: 'ai-paused',
      label: 'AI 일시 중지',
      reason: 'on',
      message: 'AI 기능이 일시 중지되어 있습니다.',
      count: null,
      dueOn: null,
      link: 'site-settings',
    });
  }
  return list;
}

/* ---------- 번역 묶음 (코어) ---------- */

const entryOf = (post: FakeTranslatable): Core['Entry'] => ({
  id: post.id,
  locale: post.locale,
  status: post.status,
  title: post.title,
  aiAssist: post.aiAssist,
});

/** 같은 묶음에서 그 언어의 글을 찾는다. 묶음이 없는 글은 자기 자신뿐이다 */
function inLocale(source: FakeTranslationSource, post: FakeTranslatable, locale: string) {
  if (post.locale === locale) return post;
  if (post.groupId === null) return null;
  return (
    source
      .all()
      .find((candidate) => candidate.groupId === post.groupId && candidate.locale === locale) ??
    null
  );
}

/** 원문과 글자가 똑같은 부분. 원문 자신이면 빈 목록 */
function sameAsOriginal(
  post: FakeTranslatable,
  original: FakeTranslatable,
): Core['Overview']['sameAsOriginal'] {
  if (post.id === original.id) return [];
  const plain = (html: string) =>
    html
      .replace(/<[^>]*>/g, ' ')
      .replace(/\s+/g, ' ')
      .trim();
  const body = plain(post.html);
  const described = (item: FakeTranslatable, fileId: string) =>
    item.images.find((image) => image.fileId === fileId)?.alt ?? '';
  return [
    ...(post.title.trim() === original.title.trim() ? (['TITLE'] as const) : []),
    ...(body !== '' && body === plain(original.html) ? (['BODY'] as const) : []),
    ...(post.images.some(
      (image) => image.alt !== '' && image.alt === described(original, image.fileId),
    )
      ? (['IMAGES'] as const)
      : []),
  ];
}

/** 번역할 언어를 검사한다: 켜지 않은 언어, 원문과 같은 언어, 이미 있는 언어는 400 `validation`(`locale`) */
function targetLocale(source: FakeTranslationSource, post: FakeTranslatable, raw: unknown): string {
  if (typeof raw !== 'string' || raw.trim() === '') throw fieldError('locale', '필수 항목입니다.');
  if (!LOCALES.includes(raw)) throw fieldError('locale', '사이트에서 켜지 않은 언어입니다.');
  if (raw === post.locale)
    throw fieldError('locale', '원문과 같은 언어로는 번역을 만들 수 없습니다.');
  if (inLocale(source, post, raw) !== null) {
    throw fieldError('locale', '이 글에는 그 언어의 번역이 이미 있습니다.');
  }
  return raw;
}

/**
 * 번역 묶음의 관리자 API (`/api/admin/translations/**`). AI 모듈과 관계없이 늘 있다. 맡지 않는 주소면 null.
 *
 * @param aiModule AI 모듈을 넣은 사이트인지. 넣은 사이트에서만 `aiTranslated`가 "AI 번역"으로 기록된다
 */
export function routeTranslations(
  sources: readonly FakeTranslationSource[],
  aiModule: boolean,
  content: ContentState,
  request: ContentRequest,
): Reply | null {
  const { method, path, body } = request;
  const base = '/api/admin/translations';
  if (!path.startsWith(base)) return null;
  if (path === `${base}/types` && method === 'GET') {
    return { status: 200, body: sources.map((source) => source.type) };
  }
  const match = /^\/api\/admin\/translations\/([^/]+)\/(\d+)(\/original|\/drafts)?$/.exec(path);
  if (match === null) return null;
  const source = sources.find((candidate) => candidate.type === match[1]);
  if (source === undefined) throw notFound();
  const action = match[3] ?? '';
  requirePermission(request, source.menu, action === '' ? 'VIEW' : 'CREATE');
  const post = source.all().find((candidate) => candidate.id === Number(match[2]));
  if (post === undefined) throw notFound();

  if (method === 'GET' && action === '') {
    // 기본 언어가 먼저다
    const locales = [DEFAULT_LOCALE, ...LOCALES.filter((locale) => locale !== DEFAULT_LOCALE)];
    // 묶음의 원문: 가장 먼저 만든 글(번역 글은 원문 뒤에만 생긴다). 묶음이 없으면 자기 자신이다
    const original =
      post.groupId === null
        ? post
        : source
            .all()
            .filter((candidate) => candidate.groupId === post.groupId)
            .reduce((first, candidate) => (candidate.id < first.id ? candidate : first), post);
    return {
      status: 200,
      body: {
        type: source.type,
        id: post.id,
        locale: post.locale,
        groupId: post.groupId,
        translatable: request.can(source.menu, 'CREATE'),
        originalId: original.id,
        originalLocale: original.locale,
        locales: locales.map((locale) => {
          const found = inLocale(source, post, locale);
          return {
            locale,
            source: locale === post.locale,
            original: found?.id === original.id,
            entry: found === null ? null : entryOf(found),
            trashed: false,
          };
        }),
        sameAsOriginal: sameAsOriginal(post, original),
      } satisfies Core['Overview'],
    };
  }
  if (method === 'GET' && action === '/original') {
    return {
      status: 200,
      body: {
        type: source.type,
        id: post.id,
        locale: post.locale,
        title: post.title,
        bodyHtml: post.html,
        // 참고용으로 그릴 출력본(관리자 미리보기와 같다)
        renderedHtml: rendered(renderBody(content, post.html, post.images)),
        images: post.images,
      } satisfies Core['Original'],
    };
  }
  if (method === 'POST' && action === '/drafts') {
    const locale = targetLocale(source, post, body['locale']);
    const title = typeof body['title'] === 'string' ? body['title'].trim() : post.title;
    if (title === '') throw fieldError('title', '필수 항목입니다.');
    if (title.length > 200) throw fieldError('title', '200자까지 입력할 수 있습니다.');
    // 원문에 묶음이 없으면 새로 만든다
    if (post.groupId === null) {
      post.groupId = `group-${source.type}-${post.id}`;
      source.setGroup(post.id, post.groupId);
    }
    const created = source.create(post, {
      locale,
      title,
      // 본문을 보내지 않으면 원문을 복사한다
      body:
        typeof body['body'] === 'object' && body['body'] !== null
          ? (body['body'] as Record<string, unknown>)
          : { html: post.html, images: post.images },
      aiAssist: aiModule && body['aiTranslated'] === true ? 'TRANSLATION' : null,
    });
    return { status: 201, body: entryOf(created) };
  }
  return null;
}

/* ---------- AI 공통 ---------- */

const PROVIDER = 'fake';
const MODEL = 'fake-model';
const DAILY_LIMIT = 50;
const MAX_INPUT = 20_000;
const ASSISTANT_INPUT = 2000;
const VISITOR_INPUT = 500;

const TASK_DEFINITIONS: Omit<Api['AiTaskView'], 'maxInputChars' | 'runnable' | 'editTarget'>[] = [
  { key: 'summarize', label: '요약', inputs: ['text'], output: 'TEXT', htmlFields: [] },
  { key: 'seo-meta', label: '검색 설명', inputs: ['text'], output: 'JSON', htmlFields: [] },
  {
    key: 'polish',
    label: '다듬기',
    inputs: ['text', 'instruction'],
    output: 'HTML',
    htmlFields: [],
  },
  {
    key: 'draft',
    label: '초안 작성',
    inputs: ['outline', 'instruction'],
    output: 'HTML',
    htmlFields: [],
  },
  { key: 'content-check', label: '내용 점검', inputs: ['text'], output: 'JSON', htmlFields: [] },
  // 전용 API가 있는 작업. 범용 실행 API로는 부를 수 없다
  { key: 'alt-text', label: '대체 텍스트 제안', inputs: ['image'], output: 'JSON', htmlFields: [] },
  { key: 'translate', label: '번역 초안', inputs: ['text'], output: 'JSON', htmlFields: ['body'] },
];
const TASKS: Api['AiTaskView'][] = TASK_DEFINITIONS.map((task) => ({
  ...task,
  maxInputChars: MAX_INPUT,
  runnable: task.key !== 'alt-text' && task.key !== 'translate',
  // 작성 보조와 대체 텍스트는 편집 화면의 글을 알려야 한다
  editTarget: task.key !== 'translate',
}));

const unavailable = (reason: string) =>
  new Problem(503, 'ai-unavailable', '지금은 AI 기능을 사용할 수 없습니다.', { reason });
const limitExceeded = (scope: LimitScope) =>
  new Problem(429, 'ai-limit-exceeded', 'AI 사용 한도를 넘었습니다.', { scope });
const expired = () =>
  new Problem(
    410,
    'ai-conversation-expired',
    '대화를 이어 갈 수 없습니다. 새 대화를 시작해 주세요.',
  );
const quotaExceeded = (key: 'ADMIN' | 'VISITOR') =>
  new Problem(503, 'ai-quota-exceeded', 'AI 사용 한도에 도달했습니다.', { key });

/** 서명된 대화의 흉내: `fake-state.<대화 id>`. 모양이 틀렸으면 410 */
const STATE_PREFIX = 'fake-state.';
function conversationOf(state: unknown): string | null {
  if (state === undefined || state === null) return null;
  if (typeof state !== 'string' || !state.startsWith(STATE_PREFIX)) throw expired();
  return state.slice(STATE_PREFIX.length);
}

const stripTags = (html: string) =>
  html
    .replace(/<[^>]*>/g, ' ')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&nbsp;/g, ' ')
    .replace(/&amp;/g, '&')
    .replace(/\s+/g, ' ')
    .trim();
const escapeHtml = (value: string) =>
  value.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');

/** 패턴 검사 (`PersonalDataPatterns`의 흉내). 찾은 종류의 이름을 돌려준다 */
function personalData(text: string): string[] {
  const plain = stripTags(text);
  const kinds: string[] = [];
  if (/\b\d{6}-[1-4]\d{6}\b/.test(plain)) kinds.push('RESIDENT_NUMBER');
  if (/\b(?:\d{4}[- ]){3}\d{4}\b/.test(plain)) kinds.push('CARD_NUMBER');
  if (/\b0\d{1,2}-\d{3,4}-\d{4}\b/.test(plain)) kinds.push('PHONE');
  if (/[^@\s<>]+@[^@\s<>]+\.[a-z]{2,}/i.test(plain)) kinds.push('EMAIL');
  return kinds;
}

const CONFIRMABLE: readonly string[] = ['PHONE', 'EMAIL'];

/**
 * 보내기 전의 개인정보 처리 (`CONFIRM` 규칙): 찾으면 보내지 않고 422 `ai-personal-data`.
 * 전화번호·이메일뿐이면 사람이 확인한 요청(`personalDataConfirmed`)은 보낸다. 고유식별정보·카드번호는 확인해도 막는다.
 *
 * @returns 확인하고 보낸 종류
 */
function checkPersonalData(text: string, confirmed: boolean, visitor = false): string[] {
  const kinds = personalData(text);
  if (kinds.length === 0) return [];
  const confirmable = !visitor && kinds.every((kind) => CONFIRMABLE.includes(kind));
  if (confirmable && confirmed) return kinds;
  throw new Problem(422, 'ai-personal-data', '개인정보로 보이는 내용이 있어 보내지 않았습니다.', {
    kinds,
    confirmable,
  });
}

/** 허용 확인과 한도 (`AiGateway`의 앞 단계). 부를 수 없으면 던진다 */
function admit(state: AiState): void {
  if (state.mode === 'off') throw unavailable('disabled');
  if (state.mode === 'paused') throw unavailable('paused');
  if (state.limit !== null) throw limitExceeded(state.limit);
  if (state.failure === 'provider-failed') throw unavailable('provider-failed');
  if (state.failure === 'timeout') throw unavailable('timeout');
}

/** 편집 화면의 작업: 요청이 알린 글을 편집할 권한(만들기면 CREATE, 고치기면 UPDATE)이 있어야 한다 */
function requireTarget(request: ContentRequest): void {
  const target = request.body['target'];
  if (typeof target !== 'object' || target === null) {
    throw fieldError('target', '어느 글을 편집하는 중인지 알 수 없습니다.');
  }
  const { menu, id } = target as { menu?: unknown; id?: unknown };
  if (typeof menu !== 'string') throw fieldError('target.menu', '필수 항목입니다.');
  requirePermission(request, menu, typeof id === 'number' ? 'UPDATE' : 'CREATE');
}

/** 공급자를 부른 뒤의 실패: 거절, 쓸 수 없는 답 */
function answer(state: AiState): void {
  state.usedToday += 1;
  if (state.failure === 'refused') {
    throw new Problem(422, 'ai-refused', 'AI가 이 요청에는 답하지 않았습니다.');
  }
  if (state.failure === 'invalid-output') {
    throw new Problem(502, 'ai-invalid-output', 'AI가 사용할 수 없는 답을 냈습니다.');
  }
}

const generated = { aiGenerated: true, provider: PROVIDER, model: MODEL };

/* ---------- 작업 ---------- */

function runTask(state: AiState, key: string, request: ContentRequest): Reply {
  const { body } = request;
  const task = TASKS.find((candidate) => candidate.key === key);
  // 없는 작업이거나 범용 API로 부를 수 없는 작업
  if (task === undefined || !task.runnable) throw notFound();
  admit(state);
  requireTarget(request);
  if (state.failure === 'quota') throw quotaExceeded('ADMIN');
  const raw =
    typeof body['input'] === 'object' && body['input'] !== null
      ? (body['input'] as Record<string, unknown>)
      : {};
  const input: Record<string, string> = {};
  for (const [name, value] of Object.entries(raw)) {
    if (!task.inputs.includes(name) || typeof value !== 'string') {
      throw fieldError(`input.${name}`, '이 작업이 받지 않는 입력입니다.');
    }
    if (value.length > task.maxInputChars) {
      throw fieldError(`input.${name}`, `${task.maxInputChars}자까지 보낼 수 있습니다.`);
    }
    input[name] = value;
  }
  const first = task.inputs[0] ?? '';
  const main = input[first] ?? '';
  if (main.trim() === '') throw fieldError(`input.${first}`, '필수 항목입니다.');

  const all = Object.values(input).join(' ');
  let masked: string[] = [];
  let confirmed: string[] = [];
  // 내용 점검은 찾은 자리를 가려서 보낸다(`MASK` 규칙). 그 밖의 작업은 확인을 받는다
  if (key === 'content-check') masked = personalData(all);
  else confirmed = checkPersonalData(all, body['personalDataConfirmed'] === true);
  answer(state);

  const plain = stripTags(main);
  const instruction = input['instruction'] ?? '';
  let text: string | null = null;
  let data: Record<string, unknown> | null = null;
  if (key === 'summarize') {
    text = `요약: ${plain.slice(0, 60)}`;
  } else if (key === 'seo-meta') {
    data = {
      title: `${plain.slice(0, 20)} | 안내`,
      description: `${plain.slice(0, 80)} 자세한 내용을 확인하세요.`,
    };
  } else if (key === 'polish') {
    // 구조(태그)는 그대로 두고 문단 앞에 표시를 붙인다
    text = main.replace(/<p>/g, '<p>(다듬음) ');
    if (instruction !== '') text += `<p>요청 사항 반영: ${escapeHtml(instruction)}</p>`;
  } else if (key === 'draft') {
    text =
      '<h2>초안</h2>' +
      main
        .split('\n')
        .map((line) => line.trim())
        .filter((line) => line !== '')
        .map((line) => `<p>${escapeHtml(line)}에 대해 안내드립니다.</p>`)
        .join('');
  } else {
    const issues: Record<string, string>[] = masked.map((kind) => ({
      type: 'personal-data',
      excerpt: kind === 'EMAIL' ? '이메일 주소' : '번호',
      suggestion: '공개해도 되는 정보인지 확인하세요.',
    }));
    if (/>\s*(여기|클릭|바로가기)\s*</.test(main)) {
      issues.push({
        type: 'vague-link',
        excerpt: '여기',
        suggestion: '링크 문구에 어디로 가는지 적어 주세요. 예: "신청서 다운로드"',
      });
    }
    data = { issues };
  }
  return {
    status: 200,
    body: {
      task: key,
      promptVersion: '1',
      text,
      data,
      ...generated,
      maskedPersonalData: masked,
      confirmedPersonalData: confirmed,
    } satisfies Api['AiTaskRunView'],
  };
}

function altText(state: AiState, content: ContentState, request: ContentRequest): Reply {
  const { body } = request;
  admit(state);
  if (!state.altTextImages) throw unavailable('task-off');
  if (body['imageSendConfirmed'] !== true) {
    throw fieldError(
      'imageSendConfirmed',
      '이미지가 AI 서비스 업체로 전송된다는 것을 확인해야 보낼 수 있습니다.',
    );
  }
  requireTarget(request);
  if (state.failure === 'quota') throw quotaExceeded('ADMIN');
  const fileId = typeof body['fileId'] === 'string' ? body['fileId'] : '';
  const file = content.files.get(fileId);
  if (file?.kind !== 'IMAGE')
    throw fieldError('fileId', '이미지 파일이 아니거나 볼 수 없는 파일입니다.');
  // 글의 정보(`context`)는 사람이 쓴 글이라 보내기 전에 개인정보를 검사한다
  if (typeof body['context'] === 'string') {
    checkPersonalData(body['context'], body['personalDataConfirmed'] === true);
  }
  answer(state);
  // 파일 이름에 unclear가 든 이미지는 AI가 확신하지 못하는 것으로 한다
  const uncertain = /unclear/i.test(file.name);
  return {
    status: 200,
    body: {
      fileId,
      alt: uncertain ? '흐릿한 사진으로 보입니다' : '회색 바탕에 놓인 안내판 사진',
      longDescription: uncertain ? '' : '안내판 가운데에 글자가 한 줄 있습니다.',
      imageText: uncertain ? '' : '어서 오세요',
      uncertain,
      ...generated,
    } satisfies Api['AiAltTextView'],
  };
}

function translationDraft(
  state: AiState,
  sources: readonly FakeTranslationSource[],
  request: ContentRequest,
  type: string,
  id: number,
): Reply {
  const { body } = request;
  admit(state);
  const source = sources.find((candidate) => candidate.type === type);
  if (source === undefined) throw notFound();
  requirePermission(request, source.menu, 'CREATE');
  const post = source.all().find((candidate) => candidate.id === id);
  if (post === undefined) throw notFound();
  const locale = targetLocale(source, post, body['locale']);
  const confirmed = checkPersonalData(
    `${post.title} ${post.html}`,
    body['personalDataConfirmed'] === true,
  );
  answer(state);
  const mark = `[${locale}] `;
  return {
    status: 200,
    body: {
      type,
      id,
      sourceLocale: post.locale,
      targetLocale: locale,
      title: `${mark}${post.title}`,
      // HTML 구조는 그대로 두고 글자만 바꾼다
      bodyHtml: post.html.replace(/<(p|h2|h3|li|caption|th|td)>/g, `<$1>${mark}`),
      images: post.images.map((image) => ({
        fileId: image.fileId,
        altState: image.altState,
        alt: image.altState === 'DESCRIBED' ? `${mark}${image.alt}` : image.alt,
        // 이미지 내용 글은 번역하지 못한 것으로 한다(사람이 직접 써야 하는 경우)
        longDescription: image.longDescription,
        translated: image.longDescription === '',
      })),
      glossaryApplied: post.html.includes('행사') ? ['행사'] : [],
      keptTerms: [],
      ...generated,
      maskedPersonalData: [],
      confirmedPersonalData: confirmed,
    } satisfies Api['TranslationSuggestion'],
  };
}

const MONTH = /^\d{4}-(0[1-9]|1[0-2])$/;

function usage(state: AiState, url: URL): Reply {
  const now = new Date(Date.now() + 9 * 60 * 60 * 1000).toISOString().slice(0, 7);
  const month = url.searchParams.get('month') ?? '';
  if (month !== '' && !MONTH.test(month)) throw fieldError('month', '달의 형식이 맞지 않습니다.');
  const current = month === '' || month === now;
  return {
    status: 200,
    body: {
      month: month === '' ? now : month,
      requests: current ? 128 : 0,
      inputTokens: current ? 120_000 : 0,
      outputTokens: current ? 30_000 : 0,
      quota:
        current && state.quotaReached ? [{ key: 'ADMIN', since: new Date().toISOString() }] : [],
      tasks: current
        ? [
            { task: 'polish', label: '다듬기', requests: 40, failures: 1 },
            { task: 'translate', label: '번역 초안', requests: 12, failures: 0 },
            { task: 'admin-assistant', label: '관리자 챗봇', requests: 56, failures: 2 },
            { task: 'visitor-assistant', label: '방문자 AI', requests: 20, failures: 0 },
          ].map((row, index) => ({
            ...row,
            inputTokens: (index + 1) * 12_000,
            outputTokens: (index + 1) * 3000,
          }))
        : [],
      events: current
        ? [
            { profile: 'ADMIN_ASSISTANT', event: 'QUESTION', hits: 56 },
            { profile: 'VISITOR_ASSISTANT', event: 'QUESTION', hits: 20 },
            { profile: 'VISITOR_ASSISTANT', event: 'PERSONAL_DATA', hits: 2 },
            { profile: 'VISITOR_ASSISTANT', event: 'LIMIT_VISITOR', hits: 1 },
          ]
        : [],
    } satisfies Api['AiUsageView'],
  };
}

/* ---------- 관리자 챗봇 ---------- */

/** 챗봇의 도구가 쓰는 사이트의 상태 */
export interface AiHost {
  /** 공개된 글(챗봇의 조회 도구가 본다) */
  publishedPosts: () => { id: number; title: string }[];
  /** 글을 숨긴다(챗봇의 변경 도구). 없는 글이면 false */
  hidePost: (id: number) => boolean;
}

const TOOLS: Api['ToolView'][] = [
  { name: 'list_posts', label: '게시글 목록 조회', risk: 'READ' },
  { name: 'hide_post', label: '게시글 숨기기', risk: 'WRITE' },
];

const token = (state: AiState, prefix: string) => {
  const value = `${prefix}-${state.nextId}`;
  state.nextId += 1;
  return value;
};

function chat(state: AiState, host: AiHost, body: Record<string, unknown>): Reply {
  admit(state);
  if (!state.assistant) throw unavailable('task-off');
  const message = typeof body['message'] === 'string' ? body['message'].trim() : '';
  if (message === '') throw fieldError('message', '필수 항목입니다.');
  if (message.length > ASSISTANT_INPUT) {
    throw fieldError('message', `${ASSISTANT_INPUT}자까지 입력할 수 있습니다.`);
  }
  let conversationId = conversationOf(body['state']);
  if (conversationId !== null && !state.conversations.has(conversationId)) throw expired();
  const existing = conversationId === null ? undefined : state.conversations.get(conversationId);
  if (existing !== undefined && existing.questions >= state.maxQuestions) {
    throw limitExceeded('CONVERSATION');
  }
  checkPersonalData(message, body['personalDataConfirmed'] === true);
  if (state.failure === 'quota') throw quotaExceeded('ADMIN');
  state.usedToday += 1;

  conversationId ??= token(state, 'conv');
  const conversation = existing ?? { questions: 0, actions: [] };
  state.conversations.set(conversationId, conversation);
  conversation.questions += 1;

  const toolCalls: Api['ChatToolCall'][] = [];
  let reply: string;
  let notice: Api['ChatReply']['notice'] = null;
  const posts = host.publishedPosts();
  if (state.failure === 'refused') {
    // 거절은 이번 질문을 대화에서 지우고 안내한다
    conversation.questions -= 1;
    reply = '이 질문에는 답할 수 없습니다.';
    notice = 'REFUSED';
  } else if (/숨겨|숨기/.test(message)) {
    const target = posts[0];
    if (target === undefined) {
      toolCalls.push({ tool: 'hide_post', label: '게시글 숨기기', status: 'FAILED' });
      reply = '숨길 수 있는 공개 글이 없습니다.';
    } else {
      conversation.actions.push({
        id: token(state, 'act'),
        tool: 'hide_post',
        label: '게시글 숨기기',
        summary: `"${target.title}" 게시글을 숨김 상태로 바꿉니다. 방문자에게 보이지 않게 됩니다.`,
        status: 'PENDING',
        postId: target.id,
        expiresAt: new Date(Date.now() + 10 * 60 * 1000).toISOString(),
      });
      toolCalls.push({ tool: 'hide_post', label: '게시글 숨기기', status: 'PENDING_CONFIRMATION' });
      reply = '게시글을 숨기려면 확인이 필요합니다. 아래 카드의 내용을 확인해 주세요.';
    }
  } else if (message.includes('휴지통')) {
    // 보이는 메뉴의 화면 주소는 링크가 되고, 메뉴에 없는 주소는 글자 그대로다
    reply =
      '지운 글은 휴지통(/trash)에서 복구할 수 있습니다. /no-such-screen 같은 주소는 없습니다.';
  } else if (message.includes('목록')) {
    toolCalls.push({ tool: 'list_posts', label: '게시글 목록 조회', status: 'DONE' });
    reply = `공개된 게시글은 ${posts.length}건입니다.\n가장 최근 글은 "${posts[0]?.title ?? '없음'}"입니다.`;
  } else {
    // 답은 꾸밈 없는 글이다. 받은 글자를 그대로 돌려줘 화면이 HTML로 해석하지 않는지 볼 수 있게 한다
    reply = `"${message}"에 대한 답입니다. 관리자 사용 안내서를 참고했습니다.`;
  }
  return {
    status: 200,
    body: {
      conversationId,
      reply,
      replyFormat: 'TEXT',
      aiGenerated: true,
      toolCalls,
      actions: conversation.actions
        .filter((action) => action.status === 'PENDING')
        .map(({ id, tool, label, summary, status, expiresAt }) => ({
          id,
          tool,
          label,
          summary,
          status,
          expiresAt,
        })),
      notice,
      remainingQuestions: Math.max(0, state.maxQuestions - conversation.questions),
      provider: PROVIDER,
      model: MODEL,
      state: `${STATE_PREFIX}${conversationId}`,
    } satisfies Api['ChatReply'],
  };
}

function decide(
  state: AiState,
  host: AiHost,
  actionId: string,
  body: Record<string, unknown>,
): Reply {
  const conversationId = conversationOf(body['state']);
  if (conversationId === null) throw fieldError('state', '필수 항목입니다.');
  const conversation = state.conversations.get(conversationId);
  if (conversation === undefined) throw expired();
  const action = conversation.actions.find((candidate) => candidate.id === actionId);
  if (action === undefined) throw notFound();
  if (action.status !== 'PENDING' || Date.parse(action.expiresAt) < Date.now()) {
    throw conflict('이미 결정했거나 기한이 지난 작업입니다.');
  }
  const decision = body['decision'];
  if (decision !== 'CONFIRM' && decision !== 'REJECT') {
    throw fieldError('decision', '필수 항목입니다.');
  }
  let result: string | null = null;
  if (decision === 'REJECT') {
    action.status = 'REJECTED';
  } else if (host.hidePost(action.postId)) {
    action.status = 'EXECUTED';
    result = '게시글을 숨김 상태로 바꿨습니다.';
  } else {
    action.status = 'FAILED';
    result = '그사이 글이 없어져 실행하지 못했습니다.';
  }
  return {
    status: 200,
    body: {
      id: action.id,
      tool: action.tool,
      status: action.status,
      result,
      executedAt: new Date().toISOString(),
      state: `${STATE_PREFIX}${conversationId}`,
    } satisfies Api['ActionResult'],
  };
}

/**
 * AI 모듈의 관리자 API (`/api/admin/ai/**`). 모듈을 넣지 않은 사이트(`absent`)에서는 맡지 않는다(404).
 * 부르는 쪽(`fake-api.ts`)이 로그인과 CSRF를 이미 확인했다. 맡지 않는 주소면 null.
 */
export function routeAi(
  state: AiState,
  content: ContentState,
  sources: readonly FakeTranslationSource[],
  host: AiHost,
  request: ContentRequest,
): Reply | null {
  const { method, path, url, body } = request;
  const base = '/api/admin/ai';
  if (!path.startsWith(`${base}/`) || state.mode === 'absent') return null;
  const enabled = state.mode !== 'off';

  if (path === `${base}/status` && method === 'GET') {
    return {
      status: 200,
      body: {
        enabled,
        paused: state.mode === 'paused',
        available: state.mode === 'on',
        provider: enabled ? PROVIDER : null,
        // 대체 텍스트는 사이트 설정으로 이미지 전송을 켰을 때만 나온다
        tasks: enabled
          ? TASKS.filter((entry) => entry.key !== 'alt-text' || state.altTextImages)
          : [],
        limit: { dailyLimit: DAILY_LIMIT, usedToday: enabled ? state.usedToday : 0 },
        visitorBlockedByPrivacy: enabled && state.visitor && state.privacyPolicyPending,
      } satisfies Api['AiStatusView'],
    };
  }
  const task = /^\/api\/admin\/ai\/tasks\/([^/]+)\/run$/.exec(path);
  if (task !== null && method === 'POST') return runTask(state, task[1] ?? '', request);
  if (path === `${base}/alt-text` && method === 'POST') return altText(state, content, request);
  const draft = /^\/api\/admin\/ai\/translations\/([^/]+)\/(\d+)\/draft$/.exec(path);
  if (draft !== null && method === 'POST') {
    return translationDraft(state, sources, request, draft[1] ?? '', Number(draft[2]));
  }
  if (path === `${base}/usage` && method === 'GET') {
    if (!request.superAdmin) throw forbidden('이 작업을 할 권한이 없습니다.');
    return usage(state, url);
  }

  const assistant = `${base}/assistant`;
  if (path === `${assistant}/status` && method === 'GET') {
    return {
      status: 200,
      body: {
        available: state.mode === 'on' && state.assistant,
        enabled: state.assistant,
        tools: TOOLS,
        maxInputChars: ASSISTANT_INPUT,
        maxMessages: state.maxQuestions,
        maxToolCalls: 6,
      } satisfies Api['AssistantStatus'],
    };
  }
  if (path === `${assistant}/chat` && method === 'POST') return chat(state, host, body);
  const action = /^\/api\/admin\/ai\/assistant\/chat\/actions\/([^/]+)$/.exec(path);
  if (action !== null && method === 'POST') return decide(state, host, action[1] ?? '', body);
  if (path === `${base}/glossary`) return glossaryRoute(state, request);
  return null;
}

/** 번역 용어집 (`GET`·`PUT /api/admin/ai/glossary`, 용어집 메뉴의 VIEW·UPDATE) */
function glossaryRoute(state: AiState, request: ContentRequest): Reply | null {
  const { method, body } = request;
  const view = (): Api['AiGlossaryView'] => ({
    terms: state.glossary.terms,
    keep: state.glossary.keep,
    locales: LOCALES.filter((locale) => locale !== DEFAULT_LOCALE),
    canUpdate: request.can('ai-glossary', 'UPDATE'),
    version: state.glossary.version,
  });
  if (method === 'GET') {
    requirePermission(request, 'ai-glossary', 'VIEW');
    return { status: 200, body: view() };
  }
  if (method !== 'PUT') return null;
  requirePermission(request, 'ai-glossary', 'UPDATE');
  const sentVersion = body['version'];
  if (sentVersion !== null && sentVersion !== undefined && sentVersion !== state.glossary.version) {
    throw conflict('그 사이에 다른 사람이 고쳤습니다.');
  }
  const terms = Array.isArray(body['terms']) ? (body['terms'] as Api['AiGlossaryTermView'][]) : [];
  const keep = Array.isArray(body['keep']) ? (body['keep'] as string[]) : [];
  if (terms.some((term) => term.term.trim() === '' || term.term.length > 100)) {
    throw fieldError('value', '원문 용어는 1~100자로 입력해 주세요.');
  }
  state.glossary = { terms, keep, version: (state.glossary.version ?? 0) + 1 };
  return { status: 200, body: view() };
}

/* ---------- 방문자 AI ---------- */

// 고지와 안내 문구는 실제 서버의 것과 같은 글자다 (`kasl-ai.properties`의 `kasl.ai.chat.visitor.*`)
const VISITOR_TEXT = {
  ko: {
    name: '챗봇',
    nameLocale: 'ko',
    introLocale: 'ko',
    intro: '사이트에 공개된 내용 안에서 안내해 드립니다.',
    aiNotice: 'AI가 답변합니다. 답변이 정확하지 않을 수 있으니 중요한 내용은 직접 확인해 주세요.',
    privacyNotice:
      '질문은 답변을 만들기 위해 외부 AI 서비스로 전송되므로, 이름·연락처·주민등록번호 같은 개인정보는 입력하지 마세요.',
  },
  en: {
    name: 'Guide',
    nameLocale: 'en',
    introLocale: 'en',
    intro: 'I can help with what is published on this site.',
    aiNotice:
      'An AI is answering. The answer may be inaccurate, so please check important details yourself.',
    privacyNotice: 'Do not enter personal information (name, contact details, ID numbers, etc.).',
  },
};

const localeOf = (tag: unknown) => (tag === 'en' ? 'en' : 'ko');

/**
 * 방문자 AI의 공개 API (`GET /api/public/ai/status`, `POST /api/public/ai/chat`). 로그인 없이 부른다.
 * 질문은 `/api/public`의 "GET만" 규칙의 예외이고 CSRF는 부르는 쪽이 본다. 맡지 않는 주소면 null.
 */
export function routePublicAi(
  state: AiState,
  host: Pick<AiHost, 'publishedPosts'>,
  request: Pick<ContentRequest, 'method' | 'path' | 'url' | 'body'>,
): Reply | null {
  const { method, path, url, body } = request;
  if (!path.startsWith('/api/public/ai/') || state.mode === 'absent') return null;
  if (path === '/api/public/ai/status' && method === 'GET') {
    return {
      status: 200,
      body: {
        available: state.mode === 'on' && state.visitor,
        ...VISITOR_TEXT[localeOf(url.searchParams.get('locale'))],
        contactPath: '/contact',
        maxInputChars: VISITOR_INPUT,
        maxQuestions: state.maxQuestions,
        pages: state.visitorPages,
        privacyPolicyPending: state.privacyPolicyPending,
      } satisfies Api['VisitorStatus'],
    };
  }
  if (path !== '/api/public/ai/chat' || method !== 'POST') return null;
  if (!state.visitor) throw unavailable('task-off');
  // 처리방침을 시행하기 전에는 방문자의 질문을 읽지 않고 거부한다 (`AiChatEngine.visitorTurn`)
  if (state.privacyPolicyPending) {
    throw new Problem(
      409,
      'privacy-policy-required',
      '이 기능에 적용할 개인정보 처리방침을 준비하고 있어, 지금은 이 기능으로 개인정보를 받지 않습니다. 나중에 다시 이용해 주세요.',
    );
  }
  admit(state);
  const sessionId = typeof body['sessionId'] === 'string' ? body['sessionId'] : '';
  if (sessionId.length < 8 || sessionId.length > 64) {
    throw fieldError('sessionId', '8자 이상 64자 이하여야 합니다.');
  }
  const message = typeof body['message'] === 'string' ? body['message'].trim() : '';
  if (message === '') throw fieldError('message', '필수 항목입니다.');
  if (message.length > VISITOR_INPUT) {
    throw fieldError('message', `${VISITOR_INPUT}자까지 입력할 수 있습니다.`);
  }
  let conversationId = conversationOf(body['state']);
  if (conversationId !== null && !state.visitorConversations.has(conversationId)) throw expired();
  const existing =
    conversationId === null ? undefined : state.visitorConversations.get(conversationId);
  if (existing !== undefined && existing.questions >= state.maxQuestions) {
    throw limitExceeded('CONVERSATION');
  }
  // 방문자는 확인할 수 없다: 개인정보 패턴이 있으면 확인 없이 막는다
  checkPersonalData(message, false, true);
  if (state.failure === 'quota') throw quotaExceeded('VISITOR');

  conversationId ??= token(state, 'visit');
  const conversation = existing ?? { questions: 0 };
  state.visitorConversations.set(conversationId, conversation);
  conversation.questions += 1;
  const english = localeOf(body['locale']) === 'en';
  const found = host.publishedPosts().find((post) => message.includes(post.title.slice(0, 4)));
  let reply: string;
  let notice: Api['ChatReply']['notice'] = null;
  if (state.failure === 'refused') {
    conversation.questions -= 1;
    reply = english ? 'I cannot answer this question.' : '이 질문에는 답할 수 없습니다.';
    notice = 'REFUSED';
  } else if (found !== undefined) {
    reply = `"${found.title}" 글에 안내가 있습니다.`;
  } else {
    reply = english
      ? `Here is what I found about "${message}" in the published pages.`
      : `"${message}"에 대해 공개된 내용에서 찾은 안내입니다.`;
  }
  return {
    status: 200,
    body: {
      conversationId,
      reply,
      replyFormat: 'TEXT',
      aiGenerated: true,
      notice,
      remainingQuestions: Math.max(0, state.maxQuestions - conversation.questions),
      contactPath: '/contact',
      state: `${STATE_PREFIX}${conversationId}`,
    } satisfies Api['VisitorReply'],
  };
}
