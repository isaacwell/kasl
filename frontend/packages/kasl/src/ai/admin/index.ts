/*
 * `@isaacwell/kasl/ai/admin`: AI 모듈(선택 모듈 `kasl-ai`)의 관리자 화면 (`docs/recipes/modules.md` "AI").
 * 방문자 AI는 `@isaacwell/kasl/ai`에 있다: 공개 번들에 관리자 코드가 섞이지 않게 진입점을 나눈다.
 *
 * 사이트의 관리자 진입 파일이 `createAiAdmin()`이 돌려준 라우트와 끼울 부품을 등록한다:
 *
 * ```ts
 * const ai = createAiAdmin();
 * createAdminApp({ nav: [...ai.nav, …], routes: [...ai.routes, …], extensions: ai.extensions }).mount();
 * ```
 *
 * - 끼우는 부품(`extensions`): 글 편집 화면의 작성 보조, 이미지 설명 칸의 대체 텍스트 제안, "번역 만들기"의 AI 번역 초안,
 *   본문 오른쪽 곁 패널의 관리자 챗봇과 상단 막대의 [AI 도우미] 버튼, 메뉴 필터(꺼진 AI의 메뉴를 감춘다),
 *   사이트 설정의 AI 탭에서 방문자 AI가 처리방침 때문에 막혀 있다는 안내.
 * - 화면과 메뉴("설정" 묶음): 사용량(`/ai/usage`, 최고관리자), 번역 용어집(`/ai/glossary`, 용어집 메뉴).
 *
 * 모든 부품은 `GET /api/admin/ai/status`의 `available`이 거짓이면(꺼짐, 일시 중지) **아무것도 그리지 않는다.**
 * 이 함수를 부르지 않은 사이트(모듈 없음)의 관리자 화면에는 AI 코드도 API 호출도 없다.
 * AI가 만든 것은 모두 제안이고, 사람이 [적용]·[실행]을 눌러야 글과 사이트에 닿는다.
 */
import { aiAdminI18n } from './messages/index.ts';
import type { AdminNavItem } from '../../admin/AdminLayout.tsx';
import type { AdminExtensions } from '../../admin/extensions.tsx';
import { SETTING_GROUPS } from '../../admin/site/site-api.ts';
import type { AdminRoute } from '../../routing/routes.ts';
import { AiUsagePage } from './AiUsagePage.tsx';
import { AltTextSuggest } from './AltTextSuggest.tsx';
import { AI_GLOSSARY_MENU, AI_GLOSSARY_PATH, AI_USAGE_PATH } from './api.ts';
import { AssistantPanel } from './AssistantPanel.tsx';
import { GlossaryPage } from './GlossaryPage.tsx';
import { AiHeaderLinks, useAiNavFilter } from './HeaderLinks.tsx';
import { TranslationDraft } from './TranslationDraft.tsx';
import { VisitorBlockedSection } from './VisitorBlockedNotice.tsx';
import { WritingAssist } from './WritingAssist.tsx';

export interface AiAdminModule {
  /**
   * 관리자 메뉴의 "설정" 묶음에 들어갈 항목(용어집, 사용량). 용어집의 묶음은 서버의 메뉴 등록이 정한다.
   * 꺼진 AI의 항목은 `extensions.useNavFilter`가 감춘다
   */
  nav: AdminNavItem[];
  routes: AdminRoute[];
  /** `createAdminApp({ extensions })`에 넘긴다 */
  extensions: AdminExtensions;
}

/** AI 모듈의 관리자 라우트와 코어 화면에 끼울 부품을 만든다 */
export function createAiAdmin(): AiAdminModule {
  return {
    nav: [
      {
        to: AI_GLOSSARY_PATH,
        label: aiAdminI18n.text('kasl.ai.glossary.title'),
        description: aiAdminI18n.text('kasl.ai.glossary.menuHint'),
        menu: AI_GLOSSARY_MENU,
      },
      {
        to: AI_USAGE_PATH,
        label: aiAdminI18n.text('kasl.ai.usage.title'),
        description: aiAdminI18n.text('kasl.ai.usage.menuHint'),
        superAdmin: true,
        group: 'settings',
      },
    ],
    routes: [
      {
        path: AI_USAGE_PATH,
        page: AiUsagePage,
        title: aiAdminI18n.text('kasl.ai.usage.title'),
        superAdmin: true,
      },
      {
        path: AI_GLOSSARY_PATH,
        page: GlossaryPage,
        title: aiAdminI18n.text('kasl.ai.glossary.title'),
        menu: AI_GLOSSARY_MENU,
      },
    ],
    extensions: {
      writingAssist: WritingAssist,
      altTextSuggest: AltTextSuggest,
      translationDraft: TranslationDraft,
      headerActions: AiHeaderLinks,
      sidePanel: AssistantPanel,
      useNavFilter: useAiNavFilter,
      // 다루는 설정은 없고, 방문자 AI가 처리방침 때문에 막혀 있을 때만 안내를 보인다
      settingsSections: [
        {
          group: SETTING_GROUPS.ai,
          keys: [],
          component: VisitorBlockedSection,
          superAdminOnly: true,
        },
      ],
    },
  };
}

export {
  type AiAdminApi,
  type AiAltText,
  type AiEditTarget,
  type AiGlossary,
  type AiStatus,
  type AiTaskResult,
  type AiTaskView,
  type AiTranslationDraft,
  type AiUsage,
  type AssistantStatus,
  type ChatAction,
  type ChatActionResult,
  type ChatReply,
  AI_GLOSSARY_MENU,
  AI_GLOSSARY_PATH,
  AI_STATUS_URL,
  AI_USAGE_PATH,
  createAiAdminApi,
  useAiAdminApi,
  useAiStatus,
  useAiTask,
} from './api.ts';
export { AiUsagePage } from './AiUsagePage.tsx';
export { AltTextSuggest } from './AltTextSuggest.tsx';
export { AssistantPanel, ReplyText } from './AssistantPanel.tsx';
export { GlossaryPage } from './GlossaryPage.tsx';
export { AiHeaderLinks, useAiNavFilter } from './HeaderLinks.tsx';
export { type AiCall, AiGeneratedBadge, useAiCall } from './parts.tsx';
export { TranslationDraft } from './TranslationDraft.tsx';
export { WritingAssist } from './WritingAssist.tsx';
export {
  type AiLimitScope,
  AiProblem,
  describeAiError,
  isQuotaExceeded,
  personalDataOf,
} from '../errors.ts';
// AI 관리자 화면의 문구 (코어 공개·관리자 사전 + 이 모듈의 공개·관리자 문구)
export { type AiAdminMessageKey, aiAdminI18n, useAiAdminT } from './messages/index.ts';
