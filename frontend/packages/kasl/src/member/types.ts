import type { PublicKeyCredentialJson } from '../api/types.ts';
import type { components } from './generated/schema.ts';

/*
 * 회원 모듈(`kasl-member`)의 공개 API가 주고받는 모양 (회원 인증, 내 정보).
 *
 * 백엔드의 OpenAPI 명세(`backend/kasl-member/build/openapi/kasl-member.json`)에서 만든 타입(`generated/schema.ts`,
 * `./kasl-repo build`)에 화면이 쓰는 이름을 붙인 곳이다. 화면은 생성 파일을 직접 가져오지 않고 이 파일의 이름만 쓴다.
 * 명세가 모양을 정하지 않는 값(사이트가 정하는 부가 정보)만 여기서 좁힌다.
 */
type Schemas = components['schemas'];

/** 내 문의 목록의 한 줄 (`GET /api/member/me/inquiries`) */
export type MemberInquirySummary = Schemas['InquirySummary'];

/** 가입 방식 (`kasl.member.signup-mode`) */
export type MemberSignupMode = Schemas['MemberSignupOptions']['signupMode'];
/** 만 14세 미만의 처리 (`kasl.member.under-14`) */
export type MemberUnder14 = Schemas['MemberSignupOptions']['under14'];
export type MemberStatus = Schemas['MemberMe']['status'];

/**
 * 선택 수집 항목(동의 항목) 하나. 민감정보 동의는 `sensitive-<부가 정보 이름>`이다.
 * `version`(동의 항목의 버전)은 서버가 글자로 낸다(사이트가 정한 값, 예: "1", "2026-01")
 */
export type MemberConsentOption = Schemas['MemberConsentOption'];

export type MemberExtensionField = Schemas['MemberExtensionField'];

/** 사이트 부가 정보 하나의 틀. `sensitiveConsent`는 민감정보 칸이 있으면 그 동의 항목의 이름(`sensitive-<key>`), 없으면 null */
export type MemberExtensionOption = Schemas['MemberExtensionOption'];

/**
 * `GET /api/member/auth/signup-options`. `policyVersion`은 지금 시행 중인 처리방침의 버전 번호(글자)이고
 * 시행 중인 처리방침이 없으면 null이다. `extensions`는 부가 정보가 없는 사이트에서도 빈 목록으로 온다
 */
export type MemberSignupOptions = Schemas['MemberSignupOptions'];

/** 부가 정보의 값. 모양은 사이트의 record라 코어는 칸 이름 → 값으로만 안다(명세에는 모양이 없다) */
export type MemberExtensionValue = Record<string, unknown>;

/** 명세가 모양을 정하지 않은 부가 정보의 자리를 칸 이름 → 값으로 좁힌다 */
type WithExtensions<Request extends { extensions?: unknown }> = Omit<Request, 'extensions'> & {
  extensions?: Record<string, MemberExtensionValue> | null;
};

/**
 * 가입의 마지막 단계의 요청(이메일은 코드로 확인한 것을 쓴다). `ageOver14`는 만 14세 이상인지 묻기만 한 값이고
 * (생년월일은 받지 않는다) `consents`는 동의한 선택 항목의 이름이다
 */
export type MemberSignupRequest = WithExtensions<Schemas['MemberSignupRequest']>;

export type MemberInviteAcceptRequest = WithExtensions<Schemas['MemberInviteAcceptRequest']>;

/** 가입과 초대 가입이 함께 쓰는 칸 */
export type MemberJoinFields = MemberSignupRequest;

/** 초대 링크의 내용 (`POST /api/member/auth/invite/check`) */
export type MemberInviteView = Schemas['MemberInviteInfo'];

export type MemberConsentView = Schemas['MemberConsentState'];

/**
 * `GET /api/member/me`. `policy`의 버전 번호는 글자로 오고(`"2"`), `policy.reconsentRequired`는 다시 동의가 필요한 변경이
 * 있었는데 아직 확인하지 않았다는 뜻이다. `extensions`는 부가 정보의 값(등록한 순서)이고 아직 적지 않았으면 null이다
 */
export type MemberMe = Omit<Schemas['MemberMe'], 'extensions'> & {
  extensions: Record<string, MemberExtensionValue | null>;
};

/**
 * 서버의 시계로 본 세션 (`keepalive` 응답과 `me.session`). `idleExpiresAt`은 최대 유지 시간(`maxExpiresAt`, 로그인한 때부터 24시간)을
 * 넘지 않는다. `keepLogin`이 참이면 이 기기는 "로그인 유지"를 켰다: 세션이 끝나도 다음 요청에서 새 세션이 열린다
 */
export type MemberSessionClock = Schemas['MemberSessionState'];

/** "로그인 유지"를 켠 기기 하나 (`GET /api/member/me/devices`). `label`은 브라우저·운영체제의 이름이고 모르면 null. IP는 오지 않는다 */
export type MemberKeepLoginDevice = Schemas['MemberKeepLoginDevice'];

/**
 * 내 정보의 열람 안내 (개인정보 보호법 제35조): 내 개인정보를 제3자에게 제공한 현황(운영자가 "보임"으로 고른 것만)과
 * 사이트가 열람을 요구한 누구에게나 보이기로 고른 안내 문구(없으면 null)
 */
export type MemberAccessInfo = Schemas['MemberAccessInfo'];
/** 내 정보의 개인정보 이용·제공 내역 통지: 사이트가 통지 대상인지와 거부한 시각 */
export type MemberUsageNoticeState = Schemas['MemberUsageNoticeState'];
/** 통지 메일의 "받지 않기" 링크 화면의 상태. 링크가 누구의 것인지는 오지 않는다 */
export type MemberUsageNoticeLinkState = Schemas['MemberUsageNoticeLinkState'];
export type MemberProvision = Schemas['MemberProvision'];

/** 탈퇴할 때 내가 쓴 글의 처리. **기본값이 없다**: 화면이 고르게 한다 */
/** 이용이 정지된 회원이 로그인 화면에서 보는 자기 글 (`GET /api/member/auth/suspended/content`) */
export type MemberSuspendedContent = Schemas['MemberSuspendedContent'];
export type MemberSuspendedContentGroup = Schemas['MemberSuspendedContentGroup'];
export type MemberSuspendedContentItem = Schemas['MemberSuspendedContentItem'];

/** 탈퇴 화면에 표시할 기능의 안내 (`GET /api/member/me/withdrawal-notices`). `kept`면 선택과 관계없이 남는 것이고 `count`가 그 수다 */
export type MemberWithdrawalNotice = Schemas['MemberWithdrawalNotice'];

export type MemberContentChoice = Schemas['MemberWithdrawRequest']['contentChoice'];

/** 등록한 패스키 하나 (`GET /api/member/me/passkeys`). `synced`는 여러 기기에 동기화된 패스키인지 */
export type MemberPasskey = Schemas['MemberPasskeyView'];

/** 패스키 등록 요청. `credential`은 브라우저의 `PublicKeyCredential.toJSON()` 결과다 */
export type MemberPasskeyRegisterRequest = Omit<
  Schemas['MemberPasskeyRegisterRequest'],
  'credential'
> & { credential: PublicKeyCredentialJson };

/**
 * 본인인증 상태 (`GET /api/member/me/identity`). DI와 CI는 오지 않는다.
 * `providers`는 이 사이트가 쓰는 본인인증 업체이고 비었으면 본인인증을 쓰지 않는 사이트다
 */
export type MemberIdentityState = Schemas['MemberIdentityState'];

/**
 * 시작한 본인인증 요청 (`POST /api/member/me/identity/start`). 결과는 이 요청에 묶인다: 10분 안에 한 번만 보낼 수 있다.
 * `parameters`는 업체 연동이 만든, 인증 창을 띄울 값이다(이름 → 글자).
 */
export type MemberIdentityStart = Schemas['MemberIdentityStart'];

/** 소셜 계정 연결 상태 (`GET /api/member/me/social`) */
export type MemberSocialState = Schemas['MemberSocialState'];

/** 소셜 로그인·연결의 시작 응답: 화면이 이 주소로 이동한다 */
export type MemberSocialStart = Schemas['MemberSocialStart'];

/** 회원 글 편집기의 설정: 이미지를 넣을 수 있는지, 한도, 동영상 출처 */
export type MemberEditorSettings = Schemas['MemberEditorSettings'];

/** 자기가 올린 이미지를 편집기에 보일 임시 주소 */
export type MemberImageSource = Schemas['MemberImageSource'];

/** 회원 업로드의 사용량 (`GET /api/member/uploads/usage`). 꺼 둔 사이트는 `enabled`가 거짓이다. `slots`는 회원에게 연 이미지 슬롯, `documents`는 받는 문서의 형식과 크기(받지 않으면 null) */
export type MemberUploadUsage = Schemas['MemberUploadStatus'];

/** 회원이 올린 문서 (`POST /api/member/uploads/documents`) */
export type MemberUploadedDocument = Schemas['MemberUploadedDocument'];

/** 회원이 올린 이미지 (`POST /api/member/uploads/images`) */
export type MemberUploadedImage = Schemas['MemberUploadedImage'];

/** 가입 코드를 맞힌 결과: 확인한 주소 (`POST /api/member/auth/signup/code/verify`) */
export type MemberSignupCodeVerified = Schemas['MemberSignupCodeVerified'];

/**
 * 인증 코드의 기한을 늘린 결과 (`POST /api/member/auth/signup/code/extend`, `POST /api/member/me/email/extend`).
 * 화면은 `expiresInSeconds`로 남은 시간을 잰다(이 기기의 시계가 서버와 어긋나도 같다)
 */
export type MemberCodeExtension = Schemas['MemberCodeExtension'];

/** 재설정 링크를 쓸 수 있다: 그 기한 (`POST /api/member/auth/password-reset/check`) */
export type MemberResetCheck = Schemas['MemberResetCheck'];

/** 가입의 결과: 만든 계정의 상태 (`POST /api/member/auth/signup`) */
export type MemberSignupResult = Schemas['MemberSignupResult'];

/** 내 정보 수정 요청 (`PUT /api/member/me`) */
export type MemberProfileRequest = Schemas['MemberProfileRequest'];

/** 로그인하지 않은 화면에서 보호자 동의를 받는 까닭: 가입(`SIGNUP`)과 "만 14세 미만 확인됨" 계정의 되살리기(`RESTORE`) */
export type GuardianPurpose = Schemas['MemberGuardianStartRequest']['purpose'];

/** 보호자 동의의 결과: 가입이면 가입을 마쳐야 하는 기한(`validUntil`), 되살리기면 계정의 새 상태(`status`) */
export type MemberGuardianResult = Schemas['MemberGuardianResult'];

/** 내 정보의 "아동 가입" 표시와 "만 14세가 되었습니다"로 바꾼 시각 */
export type MemberChildState = Schemas['MemberChildState'];

/** 로그인의 두 번째 확인을 기다리는 상태 (`GET /api/member/auth/two-step`). `emailCode`는 이미 보낸, 아직 쓸 수 있는 코드 */
export type MemberTwoStepStatus = Schemas['MemberTwoStepStatus'];

/** 두 번째 확인으로 보낸 코드: 가린 주소와 남은 시간, 연장할 수 있는 수 */
export type MemberTwoStepCode = Schemas['MemberTwoStepCode'];
