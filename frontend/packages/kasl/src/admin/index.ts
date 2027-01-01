/**
 * `@isaacwell/kasl/admin`: 관리자 화면. 모든 사이트에서 같다.
 * 공개 화면 코드에서는 가져오지 않는다(공개 번들에 닿으면 빌드가 실패한다).
 * `react-router`와 `@tanstack/react-query`가 있어야 한다(패키지의 선택 peer).
 *
 * 코어 화면(로그인, 계정·역할, 감사 로그, 사이트 설정 등)은 `createAdminApp`이 모두 넣는다. 여기서는 그 화면과 함께, 사이트가
 * 자기 관리자 화면을 만들 때 쓰는 레이아웃·폼·목록·콘텐츠 관리 부품과 훅을 내보낸다(부품 목록은 `docs/design-guide-kasl.md`).
 * 파일 부품(`ImageUploadField`, `FileDropzone`, `AttachmentList`)은 올리기 함수를 주입받는다.
 * 본문 에디터(`RichTextEditor`)는 구현을 나중에 불러온다(기본 번들에 들어가지 않는다).
 */
export {
  type AdminLayoutProps,
  type AdminNavGroup,
  type AdminNavItem,
  type AdminNavEntry,
  ADMIN_MAIN_ID,
  ADMIN_NAV_GROUPS,
  AdminLayout,
  isNavPath,
  useAdminNav,
} from './AdminLayout.tsx';
export { ALL_MENUS_PATH } from './AllMenusPage.tsx';
// 본문 오른쪽의 곁 패널. 모듈이 `AdminExtensions.sidePanel`에서 `SidePanel`을, `headerActions`에서 `SidePanelToggle`을 그린다
export {
  type SidePanelProps,
  type SidePanelToggleProps,
  ADMIN_SIDE_PANEL_ID,
  SIDE_PANEL_SHORTCUT,
  SidePanel,
  SidePanelToggle,
} from './SidePanel.tsx';
export {
  type AdminApp,
  type AdminAppOptions,
  ADMIN_BASE_META,
  createAdminApp,
  readAdminBase,
} from './admin-app.tsx';
export type { AdminRoute } from '../routing/routes.ts';
// 관리자 화면의 코어 문구. 공개 사전(`kaslI18n`)에 관리자 화면만 쓰는 문구를 더한 사전이다
export {
  type KaslAdminMessageArgs,
  type KaslAdminMessageKey,
  kaslAdminI18n,
  useKaslAdminT,
} from './messages/index.ts';

// 인증: 현재 사용자, 권한, 패스키 호출
export {
  type AuthContextValue,
  type AuthProviderProps,
  type AuthStatus,
  type CanProps,
  type LoginLocationState,
  type SessionEndReason,
  ACCOUNT_PATH,
  ADMIN_SESSION_STORAGE_PREFIX,
  AuthProvider,
  clearAdminSessionStorage,
  Can,
  DEVICE_PATH,
  LOGIN_PATH,
  RECOVERY_PATH,
  SETUP_PATH,
  VERIFY_EMAIL_PATH,
  useAuth,
  useCan,
  useMe,
} from './auth/AuthProvider.tsx';
export { type Permission, can, canViewMenu, hasFeature } from './auth/permissions.ts';
export { resolveNav } from './auth/nav.ts';
export { type AuthApi, type LinkEndpoints, createAuthApi } from './auth/auth-api.ts';
export { describeAuthError } from './auth/errors.ts';
export {
  type SessionClock,
  MAX_LIFETIME_WARNING_BEFORE,
  toSessionClock,
} from './auth/session-clock.ts';
export {
  type WebAuthnFailure,
  WebAuthnError,
  createPasskey,
  getPasskey,
  isWebAuthnSupported,
} from './auth/webauthn.ts';
export { AccountReminders, ForbiddenPage, RequireMenu } from './auth/pages.tsx';
export { type QrCodeProps, QrCode } from './auth/QrCode.tsx';
export { type QrMatrix, encodeQr, qrPath } from './auth/qr.ts';

// 계정·역할 관리 (최고관리자 전용)
export { type ManageApi, createManageApi, useManageApi } from './manage/manage-api.ts';
export {
  DashboardOverview,
  DefaultDashboard,
  UnassignedMenusReminder,
} from './manage/reminders.tsx';
export { type PermissionGridProps, PermissionGrid } from './manage/PermissionGrid.tsx';
export {
  type GroupState,
  type PermissionGridGroup,
  type PermissionSelection,
  GRID_ACTIONS,
  columnState,
  groupMenus,
  permissionOf,
  rowState,
  setCell,
  setColumn,
  setRow,
  toPermissions,
} from './manage/permission-grid.ts';
export { type AccountState, accountStates } from './manage/account-status.tsx';
export { type AdminShellProps, AdminShell } from './auth/AdminShell.tsx';

export {
  type ButtonProps,
  type ButtonSize,
  type ButtonVariant,
  type IconButtonProps,
  type LinkButtonProps,
  type TextLinkProps,
  Button,
  IconButton,
  LinkButton,
  TextLink,
  buttonClass,
} from './Button.tsx';
export {
  type HeldDraft,
  type HeldForm,
  type HeldForms,
  useHeldDraft,
  useHeldForms,
} from './held-forms.ts';
export {
  type AdminFormProps,
  type FormGuard,
  useFormGuard,
  type CheckboxFieldProps,
  type FieldRowProps,
  type FieldWidth,
  type FormSectionProps,
  type RadioGroupFieldProps,
  type RadioOption,
  type SelectFieldProps,
  type SelectOption,
  type SwitchFieldProps,
  type TextAreaFieldProps,
  type TextFieldProps,
  AdminForm,
  CheckboxField,
  FieldRow,
  FormSection,
  NumberField,
  RadioGroupField,
  SelectField,
  SwitchField,
  TextAreaField,
  TextField,
} from './AdminForm.tsx';
export {
  type DateTimeFieldProps,
  type DateTimePairProps,
  type DateTimePart,
  DateTimeField,
  DateTimePair,
} from './DateTimeField.tsx';
// 찾아서 고르는 칸: 폼에는 고른 것과 버튼, 찾기는 대화상자의 표
export { type TargetCandidate, type TargetPickerProps, TargetPicker } from './TargetPicker.tsx';
export {
  type DataTableBulkText,
  type DataTableColumn,
  type DataTablePagination,
  type DataTableProps,
  type DataTableSelection,
  type DataTableSort,
  type SortDirection,
  DataTable,
} from './DataTable.tsx';
export {
  type FilterBarProps,
  FilterApplyButton,
  FilterBar,
  FilterBarControls,
} from './FilterBar.tsx';
export { type SearchPanelProps, SearchPanel } from './SearchPanel.tsx';
export { type FilterDraft, useFilterDraft } from './filter-draft.ts';
export {
  type Paging,
  DEFAULT_PAGE_SIZE,
  PAGE_SIZE_OPTIONS,
  keepSize,
  paginationOf,
  usePagingParams,
  usePagingState,
} from './paging.ts';
export {
  type KnownStatus,
  type StatusBadgeProps,
  type Tone,
  Status,
  StatusBadge,
} from './StatusBadge.tsx';
export {
  type NoticeProps,
  type NoticeTone,
  type NotifyOptions,
  Notice,
  useNotify,
} from './Notice.tsx';
export {
  type PersonalDataNoticeProps,
  PersonalDataDownloadCare,
  PersonalDataNotice,
} from './PersonalDataNotice.tsx';
export {
  type AdminDialogProps,
  type CloseGuard,
  type ConfirmDialogProps,
  type ReasonDialogProps,
  type ReauthPromptProps,
  AdminDialog,
  CloseGuardConfirm,
  ConfirmDialog,
  ReasonDialog,
  ReauthPrompt,
  useCloseGuard,
} from './AdminDialog.tsx';
export { type FormDialogProps, FormDialog } from './FormDialog.tsx';
export { type ReasonVisibility, useReasonHelp } from './reason-help.ts';
export { type ShowFailure, type ShowFailureOptions, useShowFailure } from './Failure.tsx';
export {
  type EmptyStateProps,
  type ErrorStateProps,
  type LoadingStateProps,
  type PageHeaderProps,
  type WhenSettledProps,
  AdminTabs,
  EmptyState,
  ErrorState,
  LoadingState,
  PageHeader,
  WhenSettled,
} from './parts.tsx';
// `WhenSettled`의 `settled`를 얻는 훅
export { useFirstLoadsSettled } from '../api/first-loads.ts';
export { type ReorderListProps, type ReorderMove, ReorderList } from '../ui/ReorderList.tsx';
export { type TabParam, TAB_PARAM, tabPath, useTabParam } from './tab-param.ts';
export { type LocaleTabsProps, LocaleTabs } from './LocaleTabs.tsx';
export {
  type SessionTimeoutWarningProps,
  ADMIN_IDLE_TIMEOUT,
  SessionTimeoutWarning,
} from './SessionTimeoutWarning.tsx';
export { ThemeMenu, ThemeSelect } from './ThemeSelect.tsx';

// 파일 부품: 이미지 올리기, 문서 첨부
export {
  type AltProblem,
  type AltState,
  type ImageDescription,
  ALT_PROBLEM_MESSAGE,
  EMPTY_DESCRIPTION,
  altProblem,
  savedDescription,
} from '../editor/upload/alt.ts';
export {
  type FocalPoint,
  type ImageFieldValue,
  type ImageFileStatus,
  type ImageSlotInfo,
  type UploadContext,
  type UploadDocument,
  type UploadErrorCode,
  type UploadImage,
  type UploadedDocument,
  type UploadedImage,
  EMPTY_IMAGE_FIELD,
  UploadError,
} from '../editor/upload/types.ts';
export { type ImageLimits, DEFAULT_IMAGE_LIMITS } from '../editor/upload/image-file.ts';
export {
  type ImageDescriptionFieldsProps,
  ImageDescriptionFields,
} from './upload/ImageDescriptionFields.tsx';
export {
  type ImageUploadFieldProps,
  IMAGE_ACCEPT,
  ImageUploadField,
} from './upload/ImageUploadField.tsx';
export {
  type FileDropzoneProps,
  DOCUMENT_EXTENSIONS,
  DOCUMENT_MAX_BYTES,
  FileDropzone,
} from './upload/FileDropzone.tsx';
export {
  type Attachment,
  type AttachmentListProps,
  AttachmentList,
} from './upload/AttachmentList.tsx';
// 파일 API를 올리기 부품과 에디터에 잇는 함수 (`/api/admin/files/**`, `/api/admin/image-slots`)
export {
  type DocumentPlace,
  type FileApi,
  createFileApi,
  toSlotInfo,
  uploadErrorFromApi,
} from './upload/file-api.ts';
export * as icons from './icons.tsx';

// 본문 에디터. 구현은 화면에 놓일 때 불러오므로 여기서는 감싸개와 타입만 내보낸다
export { RichTextEditor } from './editor/RichTextEditor.tsx';
export type {
  EditorDocument,
  EditorImageCopyRequest,
  EditorImageCopyResult,
  EditorImageDescription,
  EditorImageSource,
  EditorIssue,
  EditorIssueCode,
  EditorLanguage,
  EditorServices,
  EditorSnapshot,
  EditorVideoProvider,
  RichTextEditorHandle,
  RichTextEditorProps,
} from '../editor/types.ts';
export type { ContentBackground } from '../editor/contrast.ts';

// 콘텐츠 관리: 사이트 기능의 관리자 화면이 조립해 쓰는 부품 (`docs/recipes/`)
export type {
  BodyRequest,
  BodyView,
  ContentAttachment,
  ImageDescriptionRequest,
  ImageDescriptionView,
  PublishState,
  PublishStatus,
  PublishStatusRequest,
} from './content/types.ts';
export {
  type BodyErrorPart,
  type BodyServerError,
  type EditorServicesOptions,
  DESCRIPTION_REQUIRED,
  bodyErrorFromApi,
  createEditorServices,
  describeBodyError,
  descriptionRequiredCount,
  isDescriptionRequired,
  toBodyRequest,
  toEditorDocument,
} from './content/body.ts';
export { useEditorServices, useFileApi } from './content/hooks.ts';
export { type BodyFieldHandle, type BodyFieldProps, BodyField } from './content/BodyField.tsx';
export {
  type KstDateTime,
  instantToKst,
  kstLocal,
  kstLocalInstant,
  kstToEpochMs,
  kstToInstant,
} from './content/kst.ts';
export { type PublishPanelProps, PublishPanel } from './content/PublishPanel.tsx';
export {
  type TagsFieldProps,
  TAG_MAX_COUNT,
  TAG_MAX_LENGTH,
  TagsField,
  cleanTag,
  fetchTagSuggestions,
  tagSuggestionsUrl,
} from './content/TagsField.tsx';
export {
  type PreviewContentProps,
  type PreviewDocument,
  type PreviewFrameProps,
  PreviewContent,
  PreviewFrame,
} from './content/PreviewFrame.tsx';
export {
  type AttachmentsFieldProps,
  type ImageSlotFieldProps,
  AttachmentsField,
  ImageSlotField,
  imageFieldProblem,
  loadImageFieldValue,
  toAttachmentFileIds,
  toAttachments,
  toFocalChoice,
  toFocalCoordinates,
  toImageFieldValue,
  toImageRequest,
} from './content/fields.tsx';
export {
  type ListParams,
  type ListQuery,
  type ListSearchFormProps,
  type PublishStatusCellProps,
  ListSearchForm,
  PublishStatusCell,
  listUrl,
  toKnownStatus,
  useListParams,
} from './content/list.tsx';
export {
  type ConflictNoticeProps,
  type LeaveGuard,
  type MoveToTrashDialogProps,
  type PublishAfterSave,
  type SaveBarProps,
  type SaveFailure,
  type SaveFailureOptions,
  ConflictNotice,
  conflictReason,
  MoveToTrashDialog,
  SaveBar,
  useLeaveGuard,
  useReloadLatest,
  usePublishAfterSave,
  useSaveFailure,
} from './content/edit.tsx';
// 따로 저장하는 폼이 여럿인 화면(탭으로 나눈 화면)의 나가기 확인
export { LeaveGuardScope, useAllowLeave, useUnsavedInput } from './LeaveGuardScope.tsx';
// 글 편집 화면의 두 단 배치와 맨 위 요약 줄
export {
  type EditLayoutProps,
  type EditSummaryProps,
  EditLayout,
  EditSummary,
} from './content/EditLayout.tsx';
// 같은 화면에 머무는 저장의 결과를 버튼 아래에 남기는 상태 줄. `SaveBar`의 `status`로도 넘긴다
export {
  type ActionState,
  type ActionStatusControl,
  type FailOptions,
  ActionStatus,
  useActionStatus,
} from './ActionStatus.tsx';
export { type ReorderSave, type ReorderSaveOptions, useReorderSave } from './content/reorder.ts';
export { BodyHtml } from '../site/BodyHtml.tsx';
export { describeConflict, describeManageError } from './manage/describe-error.ts';
// 처리의 실행: 중복 실행 방지, 결과 알림, 409 뒤 다시 불러오기
export { type ManageAction, type ManageActionOptions, useManageAction } from './manage/actions.ts';

// 번역 묶음과 "번역 만들기" (코어 화면 `/translations/:type/:id/new`). AI 모듈 없이도 동작한다.
// 번역 만들기를 지원하는 기능은 편집 화면에 `TranslationPanel`을 두고 `createAdminApp({ translations })`에 종류를 등록한다
export {
  type AiAssistKind,
  type TranslationApi,
  type TranslationDraftRequest,
  type TranslationEntry,
  type TranslationOriginal,
  type TranslationOverview,
  type TranslationSlot,
  TRANSLATIONS_URL,
  createTranslationApi,
  translationNewPath,
  translationUrl,
  useTranslationApi,
} from './translation/translation-api.ts';
export {
  type TranslationPanelProps,
  TranslationPanel,
  languageName,
} from './translation/TranslationPanel.tsx';
export { type AiAssistBadgeProps, AiAssistBadge } from './translation/AiAssistBadge.tsx';
export {
  type AiAssistChange,
  type AiAssistMarkProps,
  AiAssistMark,
} from './translation/AiAssistMark.tsx';
export { TYPE_NAMES_URL, useLanguageName, useTypeName } from './type-names.ts';
// 목록의 언어 열과 언어 필터 (사이트 언어가 둘 이상이거나 꺼진 언어의 글이 있을 때만)
export {
  type ContentLocalesView,
  type ListLocales,
  type LocaleFilterFieldProps,
  ALL_LOCALES,
  CONTENT_LOCALES_URL,
  LOCALE_FILTER_PARAM,
  LocaleFilterField,
  openPublicPage,
  publicContentPath,
  setLocaleFilter,
  useListLocales,
} from './content/locales.tsx';
// 선택 모듈이 코어 화면에 끼우는 자리. 사이트의 편집 화면은 본문 칸 뒤에 `WritingAssistSlot`(그 화면의 글 `target`과 함께)을 두고,
// 폼을 `ImageContext`(글의 제목과 글)로 감싸 대체 텍스트 제안이 글의 정보를 함께 보내게 한다
export {
  type AdminExtensions,
  type AltTextSuggestProps,
  type BoardCommentSummaryProps,
  type EditTarget,
  type ImageContextProps,
  type NavFilter,
  type PostCommentStatusProps,
  type MemberDetailSection,
  type MemberDetailSectionProps,
  type SettingsSection,
  type TranslationDraftProps,
  type TranslationSuggestion,
  type TranslationType,
  type WritingAssistProps,
  AdminExtensionsProvider,
  BoardCommentSummarySlot,
  ImageContext,
  PostCommentStatusSlot,
  WritingAssistSlot,
} from './extensions.tsx';

// 처리방침, 내부 관리계획, 이용약관, 사이트 설정, 옛 주소 리다이렉트 (코어 화면). 사이트가 링크를 걸 때 쓴다
export {
  type SiteApi,
  INTERNAL_PLAN_DOCUMENTS_PATH,
  INTERNAL_PLAN_PATH,
  POLICY_DOCUMENTS_PATH,
  REDIRECTS_PATH,
  REDIRECT_MENU,
  SETTINGS_PATH,
  SETTING_GROUPS,
  TERMS_DOCUMENTS_PATH,
  createSiteApi,
  policyDocumentPath,
  policyEnforcePath,
  settingsTabPath,
  useSiteApi,
} from './site/site-api.ts';
export {
  type PolicyBlock,
  type PolicyChange,
  type PolicyDiffRow,
  diffPolicy,
  policyBlocks,
} from '../ui/diff/policy-diff.ts';
export { settingFromText, settingToText } from './site/SiteSettingsPage.tsx';

// 휴지통 (코어 화면 `/trash`)
export { TrashPage } from './trash/TrashPage.tsx';
export {
  type TrashApi,
  TRASH_PATH,
  TRASH_URL,
  createTrashApi,
  trashUrl,
  useTrashApi,
} from './trash/trash-api.ts';

// 관리자 화면이 함께 쓰는 headless 도구 (사이트의 관리자 기능이 한곳에서 가져오게)
export { announce, useAnnounce } from '../headless/a11y/live-region.tsx';
export {
  focusByCode,
  useFocusAfterRender,
  useRemountFocus,
  useRemovedItemFocus,
  useRemovedRowFocus,
} from '../headless/a11y/focus.tsx';
export { type FormErrors, type FormState, useForm } from '../headless/form.ts';
export { fieldErrorsFromApi } from '../api/form-errors.ts';
export type { MenuAction } from '../headless/MenuButton.tsx';

// 팝업존 관리 (코어 화면, 메뉴 `popup-zone`). 사이트가 대시보드 등에서 링크를 걸 때 쓴다
export {
  POPUP_ZONE_MENU,
  POPUP_ZONE_NEW_PATH,
  POPUP_ZONE_PATH,
  createPopupZoneApi,
  popupZoneItemPath,
  usePopupZoneApi,
} from './popupzone/popup-zone-api.ts';

// 폼 접수, 감사 로그, 정기 점검, IP 접근 제어 (코어 화면). 사이트의 대시보드가 알림 영역과 링크에 쓴다
export {
  FORMS_PATH,
  FORM_MENU_PREFIX,
  createFormsApi,
  formPath,
  useFormsApi,
} from './forms/forms-api.ts';
export {
  type AuditFilter,
  type AuditRow,
  AUDIT_LOGS_PATH,
  createAuditApi,
  groupAuditRows,
} from './audit/audit-api.ts';
export {
  BlockedSchedules,
  ImageSlotChanges,
  OperatorTasks,
  ReviewAlerts,
} from './review/ReviewAlerts.tsx';
export {
  ACCESS_REVIEW_PATH,
  ACCOUNT_REVIEW_PATH,
  DORMANT_ACCOUNTS_PATH,
  PLAN_REVIEW_PATH,
  PRIVACY_TRAINING_PATH,
  REVIEWS_PATH,
  REVIEW_RECORDS_PATH,
  USAGE_NOTICES_PATH,
  createReviewApi,
  useReviewApi,
} from './review/review-api.ts';
export { ACCESS_RULES_PATH, createAccessApi } from './access/access-api.ts';
