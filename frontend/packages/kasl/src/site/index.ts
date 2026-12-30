/**
 * `@isaacwell/kasl/site`: 사이트 선언. 사이트는 `src/site.ts` 하나로 쓰는 모듈·기능·고정 페이지·메뉴·푸터를 정하고,
 * 진입 HTML·진입 파일·배치·기본 페이지는 KASL이 준다(Vite 플러그인 `kasl()`이 만든다).
 * 관리자 쪽 선언(`defineFeatureAdmin`)은 `@isaacwell/kasl/site/admin`에 있다.
 *
 * KASL 서버에 연결된 공개 화면 도구도 여기 있다: 공개 앱과 라우트(`createPublicApp`, `RouterShell`, `PageHeading`,
 * `useApiUrl` 등), 사이트 설정 타입, 섞인 페이지(`DataSection`), 본문 출력본(`BodyHtml`), 슬롯 이미지(`Image`), 팝업존, 갤러리,
 * 공개 폼, 처리방침 화면, 웹 접근성 인증마크, 세션 시계. 이 진입점은 `react-router`와 `@tanstack/react-query`가 있어야 한다.
 * 서버 없이 쓰는 부품은 `@isaacwell/kasl/headless`·`@isaacwell/kasl/ui`다.
 */
export {
  type ContentEndProps,
  type FeatureDefinition,
  type MemberSection,
  type MemberSectionProps,
  type SiteDefinition,
  type SiteDictionary,
  type SiteFooter,
  type SiteLayoutParts,
  type SiteMenuBoard,
  type SiteMenuDeclaration,
  type SiteMenuEntry,
  type SiteMenuGroup,
  type SiteMenuGroupDeclaration,
  type SiteMenuLink,
  type SiteMenuNode,
  type SiteModule,
  type SiteOptions,
  defineFeature,
  defineSite,
  isMenuGroup,
} from './define.ts';
export {
  type SiteContextValue,
  type SiteMenuItem,
  ContentEnd,
  MemberSections,
  menuId,
  useSite,
  useSiteMenu,
} from './context.tsx';
export {
  type KaslCondition,
  type SitePublicApp,
  type SitePublicAppOptions,
  createSitePublicApp,
} from './public.tsx';
// 공개 앱과 라우트
export {
  type PublicApp,
  type PublicAppOptions,
  PRERENDER_ATTRIBUTE,
  createPublicApp,
  servedSiteName,
} from './public-app.tsx';
export {
  type LocaleLink,
  type PageHeadingProps,
  type RouterShellProps,
  type ShellLocale,
  PageHeading,
  RouterShell,
  pageNumberOf,
  useApiUrl,
  useLocaleLinks,
  useLocalePath,
  usePageTitle,
  usePagedTitle,
  useRouteAvailable,
  useSearchTitle,
  useUnavailableLocaleNotice,
  type RouteAvailability,
  type UnavailableLocaleNotice,
} from '../routing/RouterShell.tsx';
export { type PageNavState, pageNavState } from '../routing/page-nav.ts';
export {
  type DataTitle,
  type ManifestRoute,
  type PrerenderRoute,
  type PublicRoute,
  type RouteParams,
  type RouteTitle,
  type ServerRoute,
  dataTitle,
  formatTitle,
  localePrefix,
  localizedPath,
  SEARCH_TITLE_LENGTH,
  searchTitleQuery,
  fallbackLocale,
  routeLocales,
  UNAVAILABLE_LOCALE_PARAM,
} from '../routing/routes.ts';
export {
  type BoardConfig,
  type ImageSlotConfig,
  type PublicDarkMode,
  type SiteConfig,
  defaultImageSlots,
  defaultSiteConfig,
} from '../config/site-config.ts';
// 화면의 코드를 그 화면을 열 때 받는다
export { type LazyPage, lazyPage } from './lazy-page.tsx';
export { type DataSectionProps, DataSection, useHydrated } from './DataSection.tsx';
// 결과를 알리고 다른 화면으로 옮긴다: 낭독기 알림과 옮겨 간 화면의 안내 자리(`KaslNotices`)에 함께
export { useNavigateWithNotice, useNavigationNotice } from './navigation-notice.tsx';
// 글 쓰기처럼 마치지 않은 일이 있는 화면을 떠나기 전에 묻는다
export { useLeaveConfirm } from './leave-confirm.ts';
// 검색 칸에 입력 중인 검색어: 뒤로 가면 그 주소의 검색어로 돌아간다
export { useSearchDraft } from './search-draft.ts';
// 에디터로 쓴 본문(서버의 출력본)을 그린다. 모양은 `@isaacwell/kasl/styles/body.css`
export { type BodyHtmlProps, BodyHtml } from './BodyHtml.tsx';
export type { RenderedHtml } from '../api/rendered-html.ts';
// 사이트 설정의 이미지 슬롯으로 그리는 이미지. 슬롯 없는 반응형 이미지는 `@isaacwell/kasl/headless`의 `ResponsiveImage`
export { type ImageProps, Image, ImageSlotsProvider } from './Image.tsx';
export {
  type TextAlternativeClassNames,
  type TextAlternativeProps,
  TextAlternative,
} from './TextAlternative.tsx';
export type { ImageTextClassNames } from './ImageTextCard.tsx';
export {
  type PopupZoneClassNames,
  type PopupZoneItem,
  type PopupZonePlacement,
  type PopupZoneProps,
  PopupZone,
} from './PopupZone.tsx';
export {
  type GalleryClassNames,
  type GalleryItem,
  type GalleryProps,
  Gallery,
} from './Gallery.tsx';
// 웹 접근성 품질인증 마크: 기본 배치는 푸터에 둔다. 배치를 꺼낸 사이트는 모든 페이지의 같은 자리에 둔다
export {
  type AccessibilityMarkFigureProps,
  type AccessibilityMarkProps,
  ACCESSIBILITY_MARK_URL,
  AccessibilityMark,
  AccessibilityMarkFigure,
} from './AccessibilityMark.tsx';
// 파는 사이트의 사업자 정보와 구매안전서비스
export {
  type BusinessInfoProps,
  type SafePurchaseNoticeProps,
  BUSINESS_INFO_URL,
  BusinessInfo,
  SafePurchaseNotice,
} from './BusinessInfo.tsx';
// 공개 폼(`PublicForm`)은 항목과 함께 동의·국외 이전 안내를 스스로 넣는다
export {
  type PublicFormClassNames,
  type PublicFormProps,
  PublicForm,
  publicFormSubmitUrl,
  publicFormUrl,
} from './PublicForm.tsx';
// 로그인하지 않은 방문자가 부르는 사이트의 쓰기 API(백엔드의 `@PublicWrite`)
export { type PublicWrite, usePublicWrite } from './public-write.ts';
// 1:1 문의의 답변 보기(`/form-reply`): 코어가 공개 라우트에 늘 더한다. `InquiryDetails`는 회원의 "내 문의"도 쓴다
export {
  type FormReplyClassNames,
  type FormReplyPageProps,
  type InquiryDetailsProps,
  FORM_REPLY_LINKS_URL,
  FORM_REPLY_VIEW_URL,
  FormReplyPage,
  InquiryDetails,
} from './FormReply.tsx';
export { FORM_REPLY_PATH, createFormReplyRoutes } from './form-reply-routes.tsx';
// 개인정보 열람·정정·삭제·처리정지 요구(`/privacy-request`): 코어가 공개 라우트에 늘 더한다
export {
  type PrivacyRequestClassNames,
  type PrivacyRequestPageProps,
  PRIVACY_REQUEST_PROFILE_URL,
  PRIVACY_REQUEST_SUBMIT_URL,
  PrivacyRequestPage,
} from './PrivacyRequest.tsx';
export { createPrivacyRequestRoutes } from './privacy-request-routes.tsx';
export { PRIVACY_REQUEST_PATH } from './policy-routes.tsx';
// 처리방침의 공개 화면: 사이트가 공개 라우트 목록에 더한다
export {
  type PrivacyPolicyClassNames,
  type PrivacyPolicyOptions,
  CHILD_PRIVACY_PATH,
  CHILD_PRIVACY_URL,
  PRIVACY_POLICY_COMPARISON_PATH,
  PRIVACY_POLICY_PATH,
  PRIVACY_POLICY_URL,
  PRIVACY_POLICY_VERSION_PATH,
  createPrivacyPolicyRoutes,
  privacyPolicyComparisonUrl,
  privacyPolicyVersionUrl,
} from './PrivacyPolicy.tsx';
// 이용약관의 공개 화면: 회원 모듈의 사이트 묶음(`member()`)이 라우트와 푸터 링크를 더한다
export {
  type TermsOptions,
  TERMS_COMPARISON_PATH,
  TERMS_PATH,
  TERMS_URL,
  TERMS_VERSION_PATH,
  createTermsRoutes,
  termsComparisonUrl,
  termsVersionUrl,
} from './Terms.tsx';
export {
  type SessionStage,
  type SessionTimeout,
  type SessionTimeoutOptions,
  useSessionTimeout,
} from './session.ts';

export { loadEditorStyles, setEditorStyles } from './editor-styles.ts';
