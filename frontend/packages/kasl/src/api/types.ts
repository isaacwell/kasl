import type { components } from './generated/schema.ts';

/**
 * 관리자 인증 API의 요청·응답 타입.
 *
 * 백엔드의 OpenAPI 명세에서 만든 타입(`generated/schema.ts`, `./kasl-repo build`)에 화면이 쓰는 이름을 붙인 곳이다.
 * 화면은 생성 파일을 직접 가져오지 않고 이 파일의 이름만 쓴다. 명세가 바뀌면 여기서만 맞춘다.
 */
type Schemas = components['schemas'];

/** 서버가 준 시각. ISO 8601 문자열(UTC) */
export type InstantString = string;

/** 메뉴에 줄 수 있는 동작 (`PermissionAction`) */
export type PermissionAction = Schemas['MenuView']['actions'][number];

/** 권한 하나: `메뉴:동작` (예: `notice:UPDATE`) */
export type PermissionString = `${string}:${PermissionAction}`;

/** 세션의 시각 값. `now`는 응답을 만든 서버 시각이고, 화면은 이 값과의 차이로만 계산한다(기기 시계를 믿지 않는다) */
export type AdminSession = Schemas['SessionView'];

/** 볼 수 있는 메뉴 하나와 거기서 할 수 있는 동작 */
export type AdminMenuView = Schemas['MenuView'];

/** 최고관리자 전용 기능 */
export type AdminFeatureView = Schemas['FeatureView'];

/**
 * 현재 사용자 (`GET /api/admin/auth/me`, 로그인 성공 응답).
 * 없을 수 있는 값(`email`, `pendingEmail`, `credentialId`)은 서버가 `null`로 보낸다.
 */
export type AdminMe = Schemas['Me'];

/** WebAuthn 옵션의 JSON 모양. `PublicKeyCredential.parse…OptionsFromJSON()`에 넘기는 값 */
export type PublicKeyOptionsJson = Schemas['PasskeyOptions']['publicKey'];

/** 브라우저의 `PublicKeyCredential.toJSON()` 결과 */
export type PublicKeyCredentialJson = Record<string, unknown>;

/** 패스키 옵션 응답 (로그인, 재인증, 패스키 추가) */
export type PasskeyOptionsResponse = Schemas['PasskeyOptions'];

/** 링크의 종류 (`AdminTokenKind`) */
export type AdminLinkKind = Schemas['SetupOptionsResponse']['kind'];

/** 링크 설정의 옵션 응답 (`POST /api/admin/setup/options`) */
export type SetupOptionsResponse = Schemas['SetupOptionsResponse'];

/** 링크 설정의 등록 요청 (`POST /api/admin/setup/register`) */
export type SetupRegisterRequest = Omit<Schemas['RegisterRequest'], 'credential'> & {
  credential: PublicKeyCredentialJson;
};

/** 링크 설정을 마친 응답. 복구 코드는 이 응답에 한 번만 실린다 */
export type SetupRegisterResponse = Schemas['SetupRegisterResponse'];

/** 내 패스키 하나 (`GET /api/admin/me/passkeys`) */
export type AdminPasskey = Schemas['AdminPasskey'];

/** 다른 세션을 끝낸 결과 */
export type TerminatedSessionsResponse = Schemas['TerminatedResponse'];

/** 목록 응답의 표준 모양 */
export interface PageResponse<Item> {
  items: Item[];
  /** 지금 쪽 (1부터) */
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

/** 기기 추가 링크 (`POST /api/admin/me/device-link`). `url`을 QR 코드와 글자 링크로 보인다 */
export type DeviceLink = Schemas['DeviceLink'];

/** 남은 복구 코드 (`GET /api/admin/me/recovery-codes`) */
export type RecoveryCodeStatus = Schemas['RecoveryCodeStatus'];

/** 새로 발급한 복구 코드. 이 응답에 한 번만 실린다 */
export type RecoveryCodesResponse = Schemas['RecoveryCodesResponse'];

/** 내 로그인 기록 한 줄 (`GET /api/admin/me/login-history`) */
export type LoginRecord = Schemas['LoginRecord'];

/** 복구 확인 링크로 시작한 제한 세션 (`POST /api/admin/auth/recovery/confirm`) */
export type RecoverySession = Schemas['RecoverySessionResponse'];

/** 복구의 제한 세션을 연장한 결과 (`POST /api/admin/auth/recovery/extend`) */
export type RecoveryExtension = Schemas['RecoveryExtension'];

/**
 * 복구로 새 패스키를 등록한 결과 (`POST /api/admin/auth/recovery/register`).
 * 기존 패스키와 이전 복구 코드는 모두 무효가 되고, 새 복구 코드는 이 응답에 한 번만 실린다
 */
export type RecoveryRegisterResponse = Schemas['RecoveryRegisterResponse'];

/** 계정 하나의 관리용 모습 (`/api/admin/accounts/**`) */
export type AdminAccount = Schemas['AdminAccount'];

/** 계정 상태 (`AdminAccountStatus`). 잠금과 사용 기간 만료는 상태가 아니라 `lockedUntil`·`expiresOn`으로 안다 */
export type AdminAccountStatus = AdminAccount['status'];

/** 초대·재설정 링크 메일의 발송 결과 */
export type LinkMailStatus = NonNullable<AdminAccount['linkMailStatus']>;

/** 계정 생성 요청 (`POST /api/admin/accounts`). `expiresOn`은 사용 기간의 마지막 날(`2026-12-31`)이고 없으면 기간 제한이 없다 */
export type AccountCreateRequest = Schemas['CreateRequest'];

/** 계정 수정 요청 (`PATCH /api/admin/accounts/{id}`). `version`은 화면이 읽은 버전이고 다르면 409다 */
export type AccountUpdateRequest = Schemas['UpdateRequest'];

/** 계정의 역할 변경 요청 (`PUT /api/admin/accounts/{id}/role`) */
export type AccountRoleRequest = Schemas['AccountRoleRequest'];

/** 사유만 받는 요청(정지, 정지 해제, 링크 발급·취소, 세션 종료). 정지와 정지 해제에는 `version`을 함께 보낸다 */
export type ReasonRequest = Schemas['ReasonRequest'];

/** 취소한 링크나 끝낸 세션의 수 */
export type CountResponse = Schemas['CountResponse'];

/**
 * 역할 하나 (`/api/admin/roles/**`). 현재 사용자 응답의 역할(`{ id, name }`)은 명세에서 `MeRole`로 따로 있다.
 */
export type AdminRole = Schemas['RoleView'];

/** 역할 생성·수정 요청. `permissions`가 기존 권한을 통째로 대신한다. 수정할 때는 화면이 읽은 `version`을 보낸다 */
export type RoleSaveRequest = Schemas['RoleRequest'];

/** 역할 편집 화면의 메뉴 하나: 이 메뉴가 쓰는 동작 */
export type RoleMenu = Schemas['MenuItem'];

/** 메뉴의 업무 묶음 (`AdminMenuGroup`). 관리자 메뉴와 권한 표가 이 값으로 묶는다 */
export type MenuGroup = RoleMenu['group'];

/** 역할 편집 화면의 메뉴 × 동작 목록 (`GET /api/admin/roles/menus`) */
export type MenuCatalog = Schemas['MenuCatalog'];
export type UnassignedMenu = Schemas['UnassignedMenu'];

/** 올린 이미지 (`POST /api/admin/files/images`, 201). 임시 상태의 파일이고 `previewUrl`은 만료가 있는 서명 주소다 */
export type UploadedImageResponse = Schemas['UploadedImage'];

/** 올린 문서 (`POST /api/admin/files/documents`) */
export type UploadedDocumentResponse = Schemas['UploadedDocument'];

/** 문서를 받는 자리마다의 규칙 (`GET /api/admin/document-rules`) */
export type DocumentRules = Schemas['DocumentRulesView'];

/** 이미지 슬롯과 올리기 한도 (`GET /api/admin/image-slots`) */
export type ImageSlots = Schemas['ImageSlotsView'];

/** 이미지 슬롯 하나의 정의 */
export type ImageSlot = Schemas['SlotView'];

/** 파일의 미리보기 주소 (`GET /api/admin/files/{id}/preview-url`). `expiresAt`은 ISO 8601 문자열이다 */
export type FilePreviewUrl = Schemas['PreviewUrl'];

/** 휴지통의 글 하나 (`GET /api/admin/trash`). `deletedBy`는 옮긴 관리자의 id, `deletedByName`은 그 사람의 지금 이름이다 */
export type TrashedItem = Schemas['TrashedItem'];

/** 휴지통의 종류 하나와 그 종류의 글 수 (`GET /api/admin/trash/types`) */
export type TrashedType = Schemas['TrashedType'];

/** 본문에 넣을 수 있는 동영상 출처 (`GET /api/admin/editor/video-providers`) */
export type VideoProviderView = Schemas['VideoProviderView'];

/** 공개 폼의 정의 (`GET /api/public/forms/{key}`). 문구는 요청의 언어로 푼 글이다 */
export type PublicFormView = Schemas['PublicFormView'];

/** 공개 폼의 항목 하나 */
export type PublicFormField = Schemas['PublicFormField'];

/** 공개 폼 항목의 종류 (`FormFieldType`) */
export type PublicFormFieldType = PublicFormField['type'];

/** 공개 폼 제출 요청 (`POST /api/public/forms/{key}/submissions`). `website`는 사람에게 보이지 않는 칸이다 */
export type FormSubmissionRequest = Schemas['FormSubmissionRequest'];

/** 공개 폼 제출을 받았다는 응답 (201) */
export type FormReceipt = Schemas['FormReceipt'];

/** 방문자의 홈페이지 개인정보 요구 제출 (`POST /api/public/privacy-requests`). `website`는 사람에게 보이지 않는 칸이다 */
export type PrivacyRequestSubmitRequest = Schemas['PrivacyRequestSubmitRequest'];

/** 홈페이지 개인정보 요구의 접수 확인 (201). 자동 등록으로 본 제출이면 `id`가 `null`이다 */
export type PrivacyRequestReceipt = Schemas['PrivacyRequestReceipt'];

/** 홈페이지 개인정보 요구 화면이 기대는 값 (`GET /api/public/privacy-requests/profile`) */
export type PublicPrivacyRequestProfile = Schemas['PublicPrivacyRequestProfile'];

/** 관리자 화면의 폼 하나와 상태별 접수 수 (`GET /api/admin/forms`) */
export type FormSummary = Schemas['FormSummary'];

/** 폼 접수의 처리 상태 (`FormSubmissionStatus`) */
export type FormSubmissionStatus = Schemas['FormSubmissionSummary']['status'];

/** 접수 목록의 한 줄. 제출 내용은 폼 정의가 고른 항목(문의 종류·제목 등)만 싣는다 */
export type FormSubmissionSummary = Schemas['FormSubmissionSummary'];

/** 접수 목록에 값을 보이는 항목 하나: 열의 머리 */
export type FormListColumn = Schemas['FormListColumn'];

/** 접수 목록의 한 행에 보이는 항목 값. 가렸으면 값 대신 까닭(`PERSONAL_DATA`·`ADMIN`)이 온다 */
export type FormListValue = Schemas['FormListValue'];

/** 접수 목록에서 제목을 가리거나 다시 보이는 요청 (`PUT …/submissions/{id}/list-title-hidden`) */
export type FormListTitleHiddenRequest = Schemas['FormListTitleHiddenRequest'];

/** 접수 상세 (개인정보 열람이 감사 로그에 남는다) */
export type FormSubmissionDetail = Schemas['FormSubmissionDetail'];

/** 접수의 처리 상태 변경 요청 */
export type FormStatusRequest = Schemas['FormStatusRequest'];

/** 답변 등록·수정 요청 (`PUT /api/admin/forms/{key}/submissions/{id}/reply`) */
export type FormReplyRequest = Schemas['FormReplyRequest'];

/** 관리자 화면의 답변 */
export type FormReply = Schemas['FormReply'];

/** 문의한 사람이 보는 자기 문의: 질문과 답변 (`POST /api/public/form-replies/view`, 회원의 "내 문의") */
export type InquiryView = Schemas['InquiryView'];

/** 팝업존의 공개 카드 (`GET /api/public/popup-zone`) */
export type PopupZoneCard = Schemas['PopupZoneCard'];

/** 팝업존의 위치 (`PopupZonePlacement`) */
export type PopupZonePlacementValue = PopupZoneCard['placement'];

/** 관리자 화면의 팝업존 공지 (`GET /api/admin/popup-zone-items`) */
export type PopupZoneItemView = Schemas['PopupZoneItemView'];

/** 팝업존 공지의 게시 상태: 예정, 게시 중, 종료. 게시 기간과 지금 시각으로 정해진다 */
export type PopupZoneState = PopupZoneItemView['state'];

/** 팝업존 공지의 등록·수정 요청 */
export type PopupZoneItemRequest = Schemas['PopupZoneItemRequest'];

/** 감사 로그 한 줄 (`GET /api/admin/audit-logs`) */
export type AuditLogItem = Schemas['AuditLogItem'];

/** 감사 로그의 정보주체 하나: 참조, 종류의 이름, 지금 이름 */
export type AuditSubject = Schemas['AuditSubject'];

/** 감사 로그의 상세 값 하나: 이름표와 사람이 읽는 값, 원래 값 */
export type AuditDetail = Schemas['AuditDetail'];

/** 감사 기록 하나의 확인 상태: 가장 최근 판단, 확인 결과 수, 답을 받지 못한 소명 요청 수 */
export type AuditCheckSummary = Schemas['AuditCheckSummary'];

/** 확인 결과의 판단 (`AuditCheckVerdict`) */
export type AuditCheckVerdict = NonNullable<AuditCheckSummary['verdict']>;

/** 감사 기록 하나의 확인 이력과 소명을 요청할 수 있는지 (`GET /api/admin/audit-logs/{id}/checks`) */
export type AuditCheckHistory = Schemas['AuditCheckHistory'];
export type AuditCheckEntry = Schemas['AuditCheckEntry'];
export type AuditCheckRequest = Schemas['AuditCheckRequest'];

/** 확인 결과의 후속 조치 (`AuditCheckFollowUp`) */
export type AuditCheckFollowUp = AuditCheckEntry['followUps'][number];

/** 로그인한 관리자가 받은 소명 요청 (`GET /api/admin/audit-explanations`) */
export type ExplanationRequestView = Schemas['ExplanationRequestView'];

/** 근무 시간 외 판정의 휴일 (`/api/admin/reviews/holidays`) */
export type HolidayList = Schemas['HolidayList'];
export type HolidayView = Schemas['HolidayView'];
export type HolidayKind = HolidayView['kind'];
export type HolidayYearCheck = Schemas['HolidayYearCheck'];
export type SiteHolidayRequest = Schemas['SiteHolidayRequest'];

/** 근무 시간 외 판정에 쓰는 근무 시간과 계정별 제외 (`/api/admin/reviews/work-hours`) */
export type WorkHoursPage = Schemas['WorkHoursPage'];
export type WorkHoursVersion = Schemas['WorkHoursVersion'];
export type WorkDayView = Schemas['WorkDayView'];
export type WorkHoursExemption = Schemas['ExemptionView'];
export type WorkHoursExemptionCandidate = Schemas['ExemptionCandidate'];
export type WorkHoursStatus = Schemas['WorkHoursStatus'];
export type WorkHoursRequest = Schemas['WorkHoursRequest'];
export type WorkHoursExemptionRequest = Schemas['WorkHoursExemptionRequest'];

/** 감사 로그의 행위자 종류 (`ActorType`) */
export type AuditActorType = AuditLogItem['actorType'];

/** 감사 로그 봉인 목록과 보관 기간 */
export type AuditSealList = Schemas['AuditSealList'];
export type AuditSealItem = Schemas['AuditSealItem'];
export type AuditSealVerification = Schemas['AuditSealVerification'];
export type AuditSealCheckStatus = Schemas['AuditSealCheckStatus'];

/** 대시보드의 점검 알림 하나 (`GET /api/admin/dashboard/review-alerts`). `label`·`message`는 서버가 푼 글이다 */
export type ReviewAlertView = Schemas['ReviewAlertView'];

/** 대시보드의 사이트 공개 준비 목록 (`GET /api/admin/dashboard/launch-checklist`) */
export type LaunchChecklistView = Schemas['LaunchChecklistView'];

/** 사이트 공개 준비의 단계 하나 */
export type LaunchStepView = Schemas['LaunchStepView'];

/** 내부 관리계획의 생략 기록 (안전성 확보조치 기준 제4조 ① 단서). 생략하지 않았으면 `omission`이 null */
export type InternalPlanOmissionView = Schemas['InternalPlanOmissionView'];

/** 내부 관리계획을 생략한다고 기록하는 요청 */
export type InternalPlanOmissionRequest = Schemas['InternalPlanOmissionRequest'];

/** 생략하는 사이트가 고른 구분(소상공인·개인·단체) */
export type InternalPlanOmissionGround = NonNullable<InternalPlanOmissionRequest['entity']>;

/** 대시보드의 "이번 주" 숫자 (`GET /api/admin/dashboard/weekly-counts`). 볼 수 있는 메뉴의 건수만 온다 */
export type WeeklyCountsView = Schemas['WeeklyCountsView'];
/** 점검 기록의 보관 기간. 설정 파일 값이라 화면은 보기만 한다 */
export type ReviewRetentionView = Schemas['ReviewRetentionView'];
export type WeeklyCountView = Schemas['WeeklyCountView'];

/** 대시보드의 최근 활동 (`GET /api/admin/dashboard/recent-activity`, 최고관리자). 개인정보 없이 행위와 대상 종류만 */
export type RecentActivity = Schemas['RecentActivity'];

/** 관리자 화면의 로고와 대표 색 (`/api/admin/admin-theme`) */
export type AdminThemeState = Schemas['AdminThemeState'];
export type AdminThemePalette = Schemas['Palette'];
export type AdminThemeColors = Schemas['Colors'];
export type AdminThemeProblem = Schemas['Problem'];
export type AdminThemeColorRequest = Schemas['ColorRequest'];
export type AdminThemeResetRequest = Schemas['ResetRequest'];
export type AdminThemeLogoRequest = Schemas['LogoRequest'];

/** 관리자 로고 삭제: 화면이 읽은 로고의 버전 (`AdminThemeController.LogoRemoveRequest`) */
export type AdminThemeLogoRemoveRequest = Schemas['LogoRemoveRequest'];

/** 예약 시각이 됐지만 공개하지 못한 글 */
export type BlockedScheduleView = Schemas['BlockedScheduleView'];

/** 설명을 기다리는 이미지가 있는 글 (`GET /api/admin/image-descriptions/requested`) */
export type RequestedDescriptionPost = Schemas['RequestedPost'];

/** 정의가 바뀐 이미지 슬롯 */
export type ImageSlotChange = Schemas['ImageSlotChange'];

/** 접속기록 점검의 요약 (`GET /api/admin/reviews/access/summary`) */
export type AccessReviewSummary = Schemas['AccessReviewSummary'];

/** 이상 징후의 종류 (`AccessAnomalyKind`) */
export type AccessAnomalyKind = Schemas['AnomalyCount']['kind'];
export type IpLoginStat = Schemas['IpLoginStat'];
export type AccessReviewRequest = Schemas['AccessReviewRequest'];
export type AccessReviewRecord = Schemas['AccessReviewRecord'];

/** 정기 권한 점검 */
export type AccountReviewCurrent = Schemas['AccountReviewCurrent'];
export type ReviewAccount = Schemas['ReviewAccount'];
export type AccountDecision = Schemas['AccountDecisionRequest']['decision'];
export type AccountReviewRequest = Schemas['AccountReviewRequest'];
export type AccountReviewRecord = Schemas['AccountReviewRecord'];
export type AccountReviewSchedule = Schemas['AccountReviewSchedule'];
export type AccountReviewScheduleRequest = Schemas['AccountReviewScheduleRequest'];

/** 장기 미사용 계정 */
export type DormantAccountList = Schemas['DormantAccountList'];
export type DormantAccount = Schemas['DormantAccount'];
export type DormantKeepRecord = Schemas['DormantKeepRecord'];

/** 내부 관리계획 이행 점검 */
export type PlanReviewRequest = Schemas['PlanReviewRequest'];
export type PlanReviewRecord = Schemas['PlanReviewRecord'];
export type PlanReviewForm = Schemas['PlanReviewForm'];
/** 이행 점검의 다섯 묶음: 묶음마다 지금 값, 확인할 것, 알릴 사실 */
export type PlanChecklistForm = Schemas['PlanChecklistForm'];
export type PlanGroupView = Schemas['PlanGroupView'];
export type PlanValueView = Schemas['PlanValueView'];
export type PlanSectionView = Schemas['PlanSectionView'];
export type PlanAccountView = Schemas['PlanAccountView'];
export type PlanCheckView = Schemas['PlanCheckView'];
export type PlanOmissionView = Schemas['PlanOmissionView'];
/** 지난 점검에서 고치기로 한 것 하나와 그 조치 */
export type PlanCheckLast = Schemas['PlanCheckLast'];
export type PlanGroupRequest = Schemas['PlanGroupRequest'];
export type PlanCheckRequest = Schemas['PlanCheckRequest'];
export type PlanGroupAnswer = NonNullable<PlanGroupRequest['answer']>;
export type PlanReviewDetail = Schemas['PlanReviewDetail'];
export type PlanReviewItemView = Schemas['PlanReviewItemView'];
export type PlanItemStatus = PlanReviewItemView['status'];
export type PlanFollowUp = Schemas['PlanFollowUp'];
export type PlanFollowUpState = PlanFollowUp['state'];
export type PlanActionView = Schemas['PlanActionView'];
export type PlanActionKind = PlanActionView['kind'];
export type PlanActionRequest = Schemas['PlanActionRequest'];
export type PlanFollowUpCounts = Schemas['PlanFollowUpCounts'];
/** 개인정보 이용·제공 내역 통지(보호법 제20조의2)의 대상인지 */
export type UsageNoticeForm = Schemas['UsageNoticeForm'];
export type UsageNoticeTargetAnswer = Schemas['UsageNoticeTargetAnswer'];
export type UsageNoticeTargetRequest = Schemas['UsageNoticeTargetRequest'];
export type UsageNoticeTarget = UsageNoticeTargetAnswer['target'];
/** 규모에 따른 의무(손해배상책임 보장, 정보보호 최고책임자)의 이행 */
export type ScaleDutyView = Schemas['ScaleDutyView'];
export type ScaleDutyRecord = Schemas['ScaleDutyRecord'];
export type ScaleDutyRequest = Schemas['ScaleDutyRequest'];
export type ScaleDuty = ScaleDutyRecord['duty'];
export type ScaleDutyStatus = ScaleDutyRecord['status'];
/** 이용·제공 내역 통지 기록 */
export type UsageNoticeRequest = Schemas['UsageNoticeRequest'];
export type UsageNoticeRecord = Schemas['UsageNoticeRecord'];
export type UsageNoticeMethod = UsageNoticeRecord['method'];

/** 개인정보취급자 교육: 일정, 관리자별 현황, 기록 */
export type PrivacyTrainingOverview = Schemas['PrivacyTrainingOverview'];
export type PrivacyTrainingPerson = Schemas['PrivacyTrainingPerson'];
export type PrivacyTrainingSchedule = Schemas['PrivacyTrainingSchedule'];
export type PrivacyTrainingScheduleRequest = Schemas['PrivacyTrainingScheduleRequest'];
export type PrivacyTrainingRequest = Schemas['PrivacyTrainingRequest'];
export type PrivacyTrainingRecord = Schemas['PrivacyTrainingRecord'];

/** 운영자 정기 작업 (`/api/admin/dashboard/operator-tasks`) */
export type OperatorTaskView = Schemas['OperatorTaskView'];

/** 점검 기록 내보내기의 종류 (`ReviewExportKind`) */
export type ReviewExportKind =
  | 'ACCESS_REVIEW'
  | 'ACCOUNT_REVIEW'
  | 'PLAN_REVIEW'
  | 'PRIVACY_TRAINING'
  | 'USAGE_NOTICE'
  | 'SCALE_DUTY'
  | 'DORMANT_KEEP'
  | 'MALWARE_SCAN'
  | 'DESTRUCTION_REGISTER'
  | 'AUDIT_CHECK';

/** IP 접근 규칙 (`/api/admin/access-rules`) */
export type IpRuleView = Schemas['IpRuleView'];
export type IpRuleKind = IpRuleView['kind'];
export type IpRuleScope = IpRuleView['scope'];
export type IpRuleRequest = Schemas['IpRuleRequest'];
export type IpAccessStatusView = Schemas['IpAccessStatusView'];
export type IpAccessCheckRequest = Schemas['IpAccessCheckRequest'];
export type IpAccessCheckView = Schemas['IpAccessCheckView'];

/** 자동 삭제 보류 (`/api/admin/retention-holds`) */
export type RetentionHoldView = Schemas['RetentionHoldView'];
export type RetentionHoldRequest = Schemas['RetentionHoldRequest'];
export type RetentionHoldTypeView = Schemas['RetentionHoldTypeView'];
export type RetentionHoldCandidateView = Schemas['RetentionHoldCandidateView'];
export type RetentionHoldBasis = RetentionHoldRequest['basis'];
/** 보류의 법적 확인: 사유 유형, 동의 항목, 공개 여부, 동의 철회 때의 안내, 수사기관과 맞춘 것 */
export type RetentionReasonType = NonNullable<RetentionHoldRequest['reasonType']>;
export type RetentionConsentItem = NonNullable<RetentionHoldRequest['consentItems']>[number];
export type RetentionDisclosure = NonNullable<RetentionHoldRequest['disclosure']>;
export type RetentionConsentNotice = NonNullable<RetentionHoldRequest['consentNotice']>;
export type RetentionInvestigation = Schemas['Investigation'];
export type RetentionProfileView = Schemas['RetentionProfileView'];
export type RetentionNoticePreview = Schemas['RetentionNoticePreview'];
/** 등록하면 따로 보관할 내용의 미리 보기 */
export type RetentionSnapshotPreview = Schemas['RetentionSnapshotPreview'];
/** 보류를 걸 때 따로 보관한 사본 하나(내용 없이) */
export type RetentionSnapshotView = Schemas['RetentionSnapshotView'];
/** 연 사본(칸과 파일 목록). 열 때마다 감사 로그와 개인정보 열람 기록에 남는다 */
export type RetentionSnapshotContent = Schemas['RetentionSnapshotContent'];
/** 풀어 낸 사본 파일 하나(Base64). 저장하지 않는다 */
export type RetentionSnapshotFileContent = Schemas['RetentionSnapshotFileContent'];
/** 수사기관에 자료를 넘긴 기록. 저장은 제공 기록·대장 하나다(`/api/admin/privacy-provisions`) */
export type RetentionProvision = Schemas['PrivacyProvision'];
export type RetentionProvisionRequest = Schemas['RetentionProvisionRequest'];
export type RetentionProvisionType = NonNullable<RetentionProvisionRequest['requestType']>;
export type RetentionProvisionVisibility = NonNullable<RetentionProvisionRequest['visibility']>;
/** 제공 근거의 호와 고를 수 있는지 (`/api/admin/privacy-provisions/profile`) */
export type ProvisionProfileView = Schemas['ProvisionProfile'];
/** 보류에 이어진 본인의 열람 요구 (정보주체 요구 기록) */
export type HoldAccessRequestView = Schemas['HoldAccessRequestView'];
export type RetentionAccessRequest = Schemas['RetentionAccessRequest'];
export type RetentionAccessChannel = NonNullable<RetentionAccessRequest['channel']>;
/** 개인정보 열람 요구에 답변할 때 넣는 안내 문구 */
export type AccessResponseNoticeView = Schemas['AccessResponseNoticeView'];
export type AccessResponseNoticeChoice = AccessResponseNoticeView['choice'];

/** 처리방침·내부 관리계획 (`/api/admin/policy-documents`). `version`은 버전 번호, 잠금 값은 `lockVersion`이다 */
export type PolicyKind = Schemas['PolicyDocumentSummary']['kind'];
export type PolicyStatus = Schemas['PolicyDocumentSummary']['status'];
export type PolicyDocumentSummary = Schemas['PolicyDocumentSummary'];
export type PolicyDocumentDetail = Schemas['PolicyDocumentDetail'];
/** 모든 관리자가 읽는 시행 중인 내부 관리계획 */
export type InternalPlanView = Schemas['InternalPlanView'];
export type InternalPlanCurrent = Schemas['InternalPlanCurrent'];
/** 관리자 화면의 버전 정보: KASL 버전과 릴리스 정보만 */
export type SystemInfo = Schemas['SystemInfo'];
/** 오픈소스 고지의 구조: 서버와 화면 */
export type NoticeData = Schemas['NoticeData'];
export type ThirdPartyNotices = Schemas['ThirdPartyNotices'];
export type NoticeText = Schemas['NoticeText'];
export type PolicyApproval = Schemas['PolicyApproval'];
export type PolicyApprovalRequest = Schemas['PolicyApprovalRequest'];
export type PolicyFactView = Schemas['PolicyFactView'];
export type PolicyDraftRequest = Schemas['PolicyDraftRequest'];
/**
 * 처리방침에 적는 사이트의 값: 개인정보처리자 이름, 보호책임자, 열람 청구 접수 부서 (`/api/admin/policy-contacts`, 최고관리자).
 * 세 문서와 내부 관리계획이 같은 값을 쓰고, 바뀌면 시행 중인 문서에 "갱신 필요"가 뜬다
 */
export type PolicyContactsView = Schemas['PolicyContactsView'];
export type PolicyContactsUpdateRequest = Schemas['PolicyContactsUpdateRequest'];
export type PolicyUpdateRequest = Schemas['PolicyUpdateRequest'];
export type PolicyEnforceRequest = Schemas['PolicyEnforceRequest'];
/** 초안을 시행하는 화면의 값 (`GET /api/admin/policy-documents/{id}/enforcement`): 먼저 채울 것, 필수 항목의 판정, 관리자에게 물을 것 */
export type PolicyEnforcementView = Schemas['PolicyEnforcementView'];
export type PolicyEnforceItem = Schemas['PolicyEnforceItem'];
export type PolicyEnforceQuestion = Schemas['PolicyEnforceQuestion'];
export type PolicyEnforceAnswer = PolicyEnforceQuestion['options'][number];
/** 시행한 버전의 기록: 시스템이 확인한 것과 시행한 관리자가 확인한 것 */
export type PolicyEnforcementRecord = Schemas['PolicyEnforcementRecord'];
export type PolicyEnforceRecordAnswer = Schemas['PolicyEnforceRecordAnswer'];
export type PolicyComposeRequest = Schemas['PolicyComposeRequest'];
export type PolicyRenameView = Schemas['PolicyRenameView'];
export type PolicyComparison = Schemas['PolicyComparison'];
export type PolicyComparisonSide = Schemas['PolicyComparisonSide'];
/** 이 사이트의 문서 종류와 아동용 개인정보 안내의 확인 상태 (`GET /api/admin/policy-documents/kinds`) */
export type PolicyKindsView = Schemas['PolicyKindsView'];
/** 켰지만 시행 중인 처리방침이 다루지 않아 받지 않는 기능 */
export type PrivacyPolicyGap = PolicyKindsView['privacyGaps'][number];
/**
 * 초안을 만들기 전의 입력 단계 (`/api/admin/policy-questions`, 최고관리자): 질문, 저장한 답, 다시 묻지 않는 값
 */
export type PolicyQuestionsView = Schemas['PolicyQuestionsView'];
export type PolicyQuestion = Schemas['PolicyQuestion'];
export type PolicyField = Schemas['PolicyField'];
export type PolicyFieldColumn = Schemas['PolicyFieldColumn'];
export type PolicyShowWhen = Schemas['PolicyShowWhen'];
export type PolicyKnownTrustee = Schemas['PolicyKnownTrustee'];
export type PolicyKnownValues = Schemas['PolicyKnownValues'];
export type PolicyVendorExamples = Schemas['PolicyVendorExamples'];
export type PolicyVendorExample = Schemas['PolicyVendorExample'];
export type PolicyOverseasView = Schemas['PolicyOverseasView'];
export type PolicyAnswer = Schemas['PolicyAnswer'];
/** 답으로 초안을 만들기 전에 채워야 하는 것 (`GET /api/admin/policy-questions/missing`, 409 `policy-draft-incomplete`의 `missing`) */
export type PolicyMissingItems = Schemas['PolicyMissingItems'];
export type PolicyMissingQuestion = Schemas['PolicyMissingQuestion'];
export type PolicyPreviewRequest = Schemas['PolicyPreviewRequest'];
export type PolicyPreviewView = Schemas['PolicyPreviewView'];
export type PolicyQuestionPreview = Schemas['PolicyQuestionPreview'];
export type PolicyAnswersUpdateRequest = Schemas['PolicyAnswersUpdateRequest'];
/** 초안의 항목(h2마다)과 다시 만든 모습 (`GET /api/admin/policy-documents/{id}/sections`) */
export type PolicySectionsView = Schemas['PolicySectionsView'];
export type PolicySection = Schemas['PolicySection'];
export type PolicySectionRequest = Schemas['PolicySectionRequest'];
export type ChildPrivacyCheck = Schemas['ChildPrivacyCheck'];

/** 공개 처리방침 (`GET /api/public/privacy-policy`, `…/versions/{version}`) */
export type PublicPolicyView = Schemas['PublicPolicyView'];
export type PublicPolicyVersionView = Schemas['PublicPolicyVersionView'];
export type PublicPolicyPeriod = Schemas['PublicPolicyPeriod'];
/** 버전 하나와 직전 버전의 공개 비교 (`GET /api/public/{privacy-policy,terms}/versions/{version}/comparison`) */
export type PublicPolicyComparisonView = Schemas['PublicPolicyComparisonView'];
export type PublicPolicyUpcoming = Schemas['PublicPolicyUpcoming'];
/** 공개 아동용 개인정보 안내 (`GET /api/public/child-privacy`) */
export type PublicChildPrivacyView = Schemas['PublicChildPrivacyView'];
/** 이용약관의 공개 화면 (`GET /api/public/terms`). 시행한 버전이 없으면 `current`가 null이다 */
export type PublicTermsView = Schemas['PublicTermsView'];

/** 사이트 설정 (`/api/admin/settings`) */
export type SettingItem = Schemas['SettingItem'];
export type SettingCell = Schemas['SettingCell'];
export type SettingUpdateRequest = Schemas['SettingUpdateRequest'];
export type SettingResetRequest = Schemas['SettingResetRequest'];
export type SettingFormItem = Schemas['SettingFormItem'];
export type SettingFormRequest = Schemas['SettingFormRequest'];

/** AI 크롤러 설정의 상태 (`GET /api/admin/settings/ai-crawlers/status`) */
export type AiCrawlerStatus = Schemas['AiCrawlerStatus'];
export type AiCrawlerPolicy = AiCrawlerStatus['policy'];

/** 옛 주소 리다이렉트 (`/api/admin/redirects`) */
export type RedirectRule = Schemas['RedirectRuleView'];

/** 시스템 점검 예정 안내 (`/api/admin/maintenance-schedule`, `GET /api/public/maintenance-notice`) */
export type MaintenanceSchedule = Schemas['MaintenanceSchedule'];
export type MaintenanceScheduleState = Schemas['MaintenanceScheduleState'];
export type MaintenanceScheduleRequest = Schemas['MaintenanceScheduleRequest'];
export type MaintenanceNotice = Schemas['MaintenanceNotice'];
export type MaintenanceNoticeView = Schemas['MaintenanceNoticeView'];

/** 운영 주체의 법적 성격 (`/api/admin/legal-profile`) */
export type LegalProfileView = Schemas['LegalProfileView'];
export type LegalNotices = Schemas['LegalNotices'];
export type OrganizationType = LegalProfileView['organizationType'];
export type ChildProtectionFacility = LegalProfileView['childProtectionFacilities'][number];
export type SensitiveMembership = LegalProfileView['sensitiveMembership'];
export type TelecomBusiness = LegalProfileView['telecomBusiness'];
/** 손해배상책임 보장(개인정보 보호법 제39조의7)의 대상인지 (질문 5) */
export type DamageGuarantee = LegalProfileView['damageGuarantee'];
/** 정보보호 최고책임자의 지정·신고(정보통신망법 제45조의3) (질문 6) */
export type CisoDesignation = LegalProfileView['ciso'];
/** 사전조치의무사업자인지(전기통신사업법 시행령 제30조의6 ①) (질문 7) */
export type PreventiveMeasureOperator = LegalProfileView['preventiveMeasureOperator'];
export type RedirectRequest = Schemas['RedirectRequest'];

/** 웹 접근성 인증마크 (`/api/admin/accessibility-mark`, `GET /api/public/accessibility-mark`) */
export type AccessibilityMark = Schemas['AccessibilityMark'];
export type AccessibilityMarkStatus = AccessibilityMark['status'];
export type AccessibilityMarkState = Schemas['AccessibilityMarkState'];
export type AccessibilityMarkRequest = Schemas['AccessibilityMarkRequest'];
export type AccessibilityMarkNotice = Schemas['AccessibilityMarkNotice'];
export type AccessibilityMarkView = Schemas['AccessibilityMarkView'];

/** 파는 사이트의 사업자 정보 (`/api/admin/business-info`, `GET /api/public/business-info`) */
export type BusinessInfoView = Schemas['BusinessInfoView'];
export type BusinessInfoState = BusinessInfoView['state'];
export type BusinessInfoUpdateRequest = Schemas['BusinessInfoUpdateRequest'];
/** 탈퇴한 구매자의 분리 보관한 거래 기록 (`/api/admin/trade-records`) */
export type TradeRecordSummaryView = Schemas['TradeRecordSummaryView'];
export type TradeRecordDetailView = Schemas['TradeRecordDetailView'];
export type PublicBusinessInfo = Schemas['PublicBusinessInfo'];
export type PublicBusinessInfoView = Schemas['PublicBusinessInfoView'];
