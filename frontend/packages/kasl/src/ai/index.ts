/*
 * `@isaacwell/kasl/ai`: AI 모듈(선택 모듈 `kasl-ai`)의 **공개 화면**: 방문자 AI (`docs/recipes/modules.md` "AI").
 * 관리자 화면(작성 보조, 번역 초안, 챗봇, 사용량)은 `@isaacwell/kasl/ai/admin`에 있다: 공개 번들에 관리자 코드가 섞이지 않게
 * 진입점을 나눈다. 이 파일과 여기서 가져오는 파일은 관리자 쪽(`admin/`)을 가져오지 않는다.
 *
 * 사이트는 `<VisitorAssistant classNames={…} />`를 레이아웃이나 페이지에 하나 둔다. 모양은 사이트가 넘긴다.
 * 방문자 AI를 켜지 않은 사이트에서는 아무것도 그려지지 않는다.
 */
export {
  type VisitorAiNotice,
  type VisitorAiQuestion,
  type VisitorAiReply,
  type VisitorAiStatus,
  VISITOR_AI_CHAT_URL,
  VISITOR_AI_STATUS_URL,
  createVisitorAiApi,
  isVisitorAiPage,
  visitorSessionId,
} from './api.ts';
export {
  type VisitorAssistantClassNames,
  type VisitorAssistantProps,
  VisitorAssistant,
} from './VisitorAssistant.tsx';
// AI 공개 화면의 문구 (코어 공개 사전 + 이 모듈의 문구). 사이트의 배치가 이 모듈의 문구를 쓸 때도 이것을 쓴다
export { type AiMessageKey, aiI18n, useAiT } from './messages/index.ts';
