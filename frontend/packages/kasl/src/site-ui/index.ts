/**
 * `@isaacwell/kasl/site-ui`: 공개 화면의 기본 화면 레이아웃과 부품.
 *
 * 사이트가 덮어쓰지 않으면 이것들이 쓰인다: 배치(`DefaultLayout`), 기본 첫 화면, 404, 스타일 가이드(개발 서버만),
 * 그리고 기능 화면이 가져다 쓰는 부품(제목, 불러오는 중, 쪽 이동, 첨부 목록, 팝업존 자리, 공개 폼, 언어·테마 전환).
 * 모양은 토큰(`src/ui/tokens.css`)과 규칙(`src/ui/site.css`)으로 바꾸고, 그래도 안 되면
 * `./kasl site customize <부품> --wrap|--copy`로 사이트에 꺼낸다(`swizzle.json`).
 * `react-router`와 `@tanstack/react-query`가 있어야 한다(패키지의 선택 peer).
 */
export { DefaultLayout, type DefaultLayoutProps, MAIN_ID } from './DefaultLayout.tsx';
export { type CollapsibleMenuProps, CollapsibleMenu } from './CollapsibleMenu.tsx';
export { type MainMenuProps, MainMenu, mainMenuClassNames } from './MainMenu.tsx';
export { type StickyHeaderProps, StickyHeader } from './StickyHeader.tsx';
export { ConfirmDialog, type ConfirmDialogProps } from './ConfirmDialog.tsx';
export { createDevHomeGuide } from './DevHomeGuide.tsx';
export { DefaultHomePage } from './HomePage.tsx';
export { KaslNotices } from './KaslNotices.tsx';
export {
  type ExposureHiddenNoticeProps,
  type ExposureWarningProps,
  type ExposureWarningState,
  ExposureHiddenNotice,
  ExposureWarning,
  useExposureWarning,
} from './ExposureWarning.tsx';
export { LanguageSwitch } from './LanguageSwitch.tsx';
export { ContrastToggle, ThemeToggle } from './ThemeToggle.tsx';
export {
  type PopupZonePlacementValue,
  type PopupZoneSlotProps,
  PopupZoneSlot,
  popupZoneClassNames,
  popupSlotSize,
  popupZoneUrl,
} from './PopupZoneSlot.tsx';
export { type SiteFormProps, SiteForm } from './SiteForm.tsx';
export {
  type SingleLanguageContentProps,
  SingleLanguageContent,
} from './SingleLanguageContent.tsx';
export { StyleGuidePage } from './StyleGuidePage.tsx';
export {
  type AttachmentItem,
  type AttachmentListProps,
  type DateTextProps,
  type LoadFailedProps,
  type PageNavProps,
  type PageTitleProps,
  type ProseProps,
  type TagListProps,
  AttachmentList,
  DateText,
  LoadFailed,
  Loading,
  NotFoundPage,
  PageNav,
  PageTitle,
  Prose,
  TagList,
  primaryButtonClass,
  dangerButtonClass,
  inputClass,
  isNotFound,
  linkClass,
  standaloneLinkClass,
  subtleButtonClass,
  tagLinkClass,
} from './parts.tsx';
export {
  alertClass,
  checkClass,
  dialogClassNames,
  fieldClassNames,
  fieldErrorClass,
  noticeBoxClass,
  privacyClassNames,
  selectClassNames,
  sharedPageClassNames,
  successClass,
} from './classes.ts';
export { type SiteUiMessageKey, siteUiI18n, useSiteUiT } from './messages/index.ts';
export { type SiteMenuItem, useSite, useSiteMenu } from '../site/context.tsx';
export { SITE_MAP_PATH, SiteMapPage } from './SiteMapPage.tsx';
