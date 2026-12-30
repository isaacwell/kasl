/**
 * `@isaacwell/kasl/headless`: 스타일 없는 동작. 모양은 사이트의 `src/ui/`가 정한다.
 * 접근성 도구(알림 영역, 초점, 움직임, 키 이동), APG 부품(메뉴 버튼, 메뉴 막대, 목록 상자, 콤보 상자, 툴팁, 탭, 대화상자,
 * 디스클로저, 쪽 이동, 캐러셀, 폼 칸, 새 창 링크, 동영상·오디오, 반응형 이미지 등), 부품 기본 문구(문구 사전), 테마 선택과 대비 계산을 담는다.
 * 부품은 WAI-ARIA 작성 방식(APG)을 따르고 모양을 정하지 않는다. 클래스는 `className`·`classNames`로 받는다.
 *
 * **백엔드 없이 쓸 수 있다**: 여기서 가져오는 코드는 react·react-dom과 KASL 문구 사전에만 기댄다.
 * KASL 서버 API, 라우터(React Router), 서버 상태 라이브러리(TanStack Query), 사이트 설정에 기대는 것
 * (공개 앱, 라우트, 공개 폼, 처리방침, 세션 시계, 슬롯 이미지, 팝업존, 갤러리 등)은 `@isaacwell/kasl/site`에 있다.
 * `test/entry-boundaries.test.ts`가 지킨다.
 */
export { VisuallyHidden, visuallyHiddenStyle } from './a11y/VisuallyHidden.tsx';
export {
  type Politeness,
  LIVE_REGION_ATTRIBUTE,
  LiveRegion,
  announce,
  useAnnounce,
  useSteppedAnnounce,
} from './a11y/live-region.tsx';
export {
  type FocusAfterRenderTarget,
  type FocusTrapOptions,
  type RovingOrientation,
  type RovingTabIndex,
  type RovingTabIndexOptions,
  type SkipLinkProps,
  SkipLink,
  clearCodeFocusMark,
  focusByCode,
  isCodeFocusTarget,
  isFocusMovedByCode,
  tabbableElements,
  useFocusAfterRender,
  useHeadingFocus,
  useRemountFocus,
  useRemovedItemFocus,
  useRemovedRowFocus,
  useFocusTrap,
  useInertOthers,
  useRovingTabIndex,
} from './a11y/focus.tsx';
export { motionSafe, prefersReducedMotion, usePrefersReducedMotion } from './a11y/motion.ts';
// 부품을 만드는 도우미: 목록 키 이동, 글자로 찾기, aria-activedescendant, 떠 있는 요소의 자리·닫기, 밖에서 쥘 수 있는 상태
export {
  type ListIndexOptions,
  type ListMove,
  type ListOrientation,
  type TypeaheadOptions,
  type ValueStepOptions,
  listMoveOf,
  matchesTypeahead,
  moveListIndex,
  useTypeahead,
  valueStepOf,
} from './a11y/keys.ts';
export {
  type ActiveDescendant,
  type ActiveDescendantOptions,
  useActiveDescendant,
} from './a11y/active-descendant.ts';
export {
  type PointerHover,
  type PointerPresence,
  type PointerPresenceProps,
  movesActive,
  usePointerHover,
  usePointerPresence,
} from './a11y/pointer.ts';
export {
  type AnchoredPosition,
  type AnchoredPositionOptions,
  type DismissOptions,
  type PopupAlign,
  type PopupSide,
  computePopupPosition,
  useAnchoredPosition,
  useDismiss,
} from './a11y/popup.ts';
export { useControllableState } from './state.ts';
// 회원 모듈의 내 정보에 더하는 구역(`memberSections`)이 저장하지 않은 입력을 알린다. 모으는 쪽은 KASL의 화면만 쓴다
export { useReportUnsaved } from './unsaved.tsx';
export {
  type DialogDescriptionProps,
  type DialogProps,
  type DialogTitleProps,
  Dialog,
  DialogDescription,
  DialogTitle,
} from './Dialog.tsx';
export {
  type ConfirmDialogClassNames,
  type ConfirmDialogProps,
  ConfirmDialog,
} from './ConfirmDialog.tsx';
export {
  type MenuAction,
  type MenuButtonProps,
  type MenuCheckboxItem,
  type MenuClassNames,
  type MenuIcons,
  type MenuItem,
  type MenuRadioGroup,
  type MenuSeparator,
  type MenuSubmenu,
  MenuButton,
} from './MenuButton.tsx';
// 선택과 떠 있는 요소
export {
  type ComboboxClassNames,
  type ComboboxInputProps,
  type ComboboxProps,
  COMBOBOX_ANNOUNCE_DELAY,
  Combobox,
  defaultComboboxFilter,
} from './Combobox.tsx';
export {
  type SelectComboboxAria,
  type SelectComboboxClassNames,
  type SelectComboboxFieldProps,
  type SelectComboboxListboxProps,
  type SelectComboboxOptions,
  type SelectComboboxProps,
  type SelectComboboxState,
  SELECT_CHECK,
  SELECT_CHEVRON,
  SelectCombobox,
  useSelectCombobox,
} from './SelectCombobox.tsx';
export {
  type ListOption,
  type ListboxClassNames,
  type ListboxLabelProps,
  type ListboxMultipleProps,
  type ListboxProps,
  type ListboxSelectionProps,
  type ListboxSingleProps,
  Listbox,
} from './Listbox.tsx';
export {
  type TooltipProps,
  type TooltipTriggerProps,
  TOOLTIP_HIDE_DELAY,
  TOOLTIP_SHOW_DELAY,
  Tooltip,
} from './Tooltip.tsx';
export {
  type MenubarClassNames,
  type MenubarItem,
  type MenubarLabelProps,
  type MenubarProps,
  Menubar,
} from './Menubar.tsx';
export {
  type NavMenuClassNames,
  type NavMenuItem,
  type NavMenuLinkProps,
  type NavMenuProps,
  NavMenu,
} from './NavMenu.tsx';
export { type TabItem, type TabsClassNames, type TabsProps, Tabs } from './Tabs.tsx';
export { type DisclosureProps, Disclosure } from './Disclosure.tsx';
// 입력과 표시
export { type FeedClassNames, type FeedItem, type FeedProps, Feed } from './Feed.tsx';
export {
  type MultiThumbSliderClassNames,
  type MultiThumbSliderProps,
  type ThumbValues,
  MultiThumbSlider,
} from './MultiThumbSlider.tsx';
export {
  type DateInputControl,
  type DateRange,
  type UseDateInputOptions,
  INCOMPLETE_DATE,
  dateErrorText,
  dateRangeText,
  isDateText,
  useDateInput,
} from './date.ts';
export {
  type NumberFormatOptions,
  type NumberInput,
  type NumberRange,
  type UseNumberInputOptions,
  cleanNumberText,
  formatNumberText,
  isNumberText,
  numberErrorText,
  numberRangeText,
  useNumberInput,
} from './number.ts';
export { type SpinbuttonClassNames, type SpinbuttonProps, Spinbutton } from './Spinbutton.tsx';
export {
  type AccordionClassNames,
  type AccordionItem,
  type AccordionProps,
  ACCORDION_REGION_LIMIT,
  Accordion,
} from './Accordion.tsx';
export {
  type PageLinkProps,
  type PaginationClassNames,
  type PaginationProps,
  PAGE_GAP,
  Pagination,
  pageRange,
} from './Pagination.tsx';
export {
  type CarouselButtonContents,
  type CarouselClassNames,
  type CarouselProps,
  type CarouselState,
  type UseCarouselOptions,
  Carousel,
  useCarousel,
} from './Carousel.tsx';
export {
  type CharacterCount,
  type FieldProps,
  type FormErrors,
  type FormFieldBinding,
  type FormState,
  type UseCharacterCountOptions,
  type UseFieldOptions,
  type UseFormOptions,
  UnplacedFieldErrors,
  countCharacters,
  unplacedFieldErrorText,
  useCharacterCount,
  useField,
  useForm,
} from './form.ts';
export { type NewWindowLinkProps, NewWindowLink } from './NewWindowLink.tsx';
// 앱 안의 링크: 부품의 `to`를 그릴 라우터 링크를 앱이 넣는다(없으면 보통 링크)
export {
  type RenderLink,
  type RenderLinkProps,
  RenderLinkProvider,
  useRenderLink,
} from './link.tsx';
// 구조와 탐색: 도구 모음, 트리 보기, 그리드, 트리 그리드, 분할 막대
export {
  type ToolbarName,
  type ToolbarProps,
  type ToolbarRadioGroupProps,
  type ToolbarRadioOption,
  Toolbar,
  ToolbarRadioGroup,
} from './Toolbar.tsx';
export {
  type TreeViewClassNames,
  type TreeViewItemState,
  type TreeViewName,
  type TreeViewNode,
  type TreeViewProps,
  TreeView,
} from './TreeView.tsx';
export {
  type GridCellState,
  type GridClassNames,
  type GridColumn,
  type GridName,
  type GridProps,
  type GridRow,
  Grid,
  gridCellKey,
} from './Grid.tsx';
export {
  type TreegridCellState,
  type TreegridClassNames,
  type TreegridProps,
  type TreegridRow,
  Treegrid,
} from './Treegrid.tsx';
export {
  type WindowSplitterClassNames,
  type WindowSplitterName,
  type WindowSplitterProps,
  WindowSplitter,
} from './WindowSplitter.tsx';
export { type AudioProps, type CaptionTrack, type VideoProps, Audio, Video } from './Media.tsx';
export {
  type ImageLayout,
  type PublicImage,
  type PublicImageVariant,
  type ResponsiveImageProps,
  ResponsiveImage,
  buildSrcSet,
  defaultSizes,
  focalPosition,
  imageCandidates,
} from './Image.tsx';
export { useKaslT } from '../i18n/react.tsx';
export {
  type Dictionary,
  type I18n,
  type LocalizedText,
  type Message,
  type MessageArgs,
  type Messages,
  type PluralForms,
  createI18n,
  defineMessages,
  localize,
  mergeMessages,
} from '../i18n/dictionary.ts';
export {
  type DateInput,
  DISPLAY_TIME_ZONE,
  formatDate,
  formatDateTime,
  formatDateTimeRange,
  formatBytes,
  formatNumber,
  isoDate,
} from '../i18n/format.ts';
export { type KaslMessageKey, kaslI18n } from '../i18n/messages/index.ts';
export { LocaleProvider, useLocale, useT } from '../i18n/react.tsx';
export {
  type ThemeChoice,
  type ThemeScope,
  applyPublicMoreContrast,
  applyThemeChoice,
  readPublicMoreContrast,
  readThemeChoice,
} from '../theme/theme.ts';
export {
  type ViewChoice,
  THEME_CHOICES,
  setViewMoreContrast,
  setViewTheme,
  useViewChoice,
} from '../theme/view-choice.ts';
export { readableTextColor } from '../theme/contrast.ts';
