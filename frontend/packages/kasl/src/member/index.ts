/*
 * `@isaacwell/kasl/member`: 회원 모듈(선택 모듈 `kasl-member`)의 **공개 화면**: 가입(이메일 인증 코드), 로그인, 비밀번호 재설정,
 * 초대 가입, 내 정보(이메일 변경의 인증 코드, 패스키·소셜 계정 연결·본인인증 포함), 소셜 로그인에서 돌아오는 화면,
 * 세션 만료 예고, 신고 접수, 회원 글의 본문 칸과 이미지 칸 (`docs/recipes/modules.md` "회원").
 * 관리자 화면은 `@isaacwell/kasl/member/admin`에 둔다: 공개 번들에 관리자 코드가 섞이지 않게 진입점을 나눈다.
 *
 * 사이트는 `createMemberRoutes()`가 돌려준 라우트를 공개 라우트 목록에 더하고, 레이아웃에 `<MemberSession />`을 하나 둔다.
 * 모양(클래스, 불러오는 중·실패 화면)은 사이트가 넘긴다.
 */
import { createElement } from 'react';
import { memberShellI18n } from './messages/shell.ts';
import type { PublicRoute } from '../routing/routes.ts';
import { lazyPage } from '../site/lazy-page.tsx';
import {
  MEMBER_INVITE_PATH,
  MEMBER_LOGIN_PATH,
  MEMBER_ME_PATH,
  MEMBER_RESET_PASSWORD_PATH,
  MEMBER_SIGNUP_PATH,
  MEMBER_SOCIAL_CALLBACK_PATH,
  MEMBER_USAGE_NOTICE_PATH,
} from './api.ts';
import type { MemberOptions, PageContext } from './auth-pages.tsx';

/**
 * 회원 화면의 공개 라우트. 메일의 링크가 가리키는 주소(`/member/reset-password`, `/member/invite`,
 * 이용·제공 내역 통지의 `/member/usage-notice`)를 모두 담는다.
 * 만 14세 미만의 보호자 동의는 링크가 아니라 가입·로그인·내 정보 화면 안에서 그 자리에서 받는다.
 * 가입과 이메일 변경은 링크가 아니라 같은 화면에 넣는 인증 코드라 따로 여는 주소가 없다.
 *
 * 내용이 코드에 있는 화면이라 첫 HTML은 빌드할 때 만든다(`prerender`). 토큰과 회원 정보는 브라우저에서만 읽으므로
 * 첫 HTML에는 폼의 틀이나 불러오는 중 화면만 들어간다. 검색에 걸릴 내용이 아니라 모두 `noindex`다.
 * 화면과 그 문구는 그 주소를 열 때 받는다(`lazyPage`): 회원 화면을 열지 않는 방문자가 처음에 받지 않게 한다.
 */
export function createMemberRoutes(options: MemberOptions): PublicRoute[] {
  const page = (load: () => Promise<(props: PageContext) => unknown>) =>
    lazyPage(async () => {
      const [component, { pageContext }] = await Promise.all([load(), import('./auth-pages.tsx')]);
      const context = pageContext(options);
      return () => createElement(component as never, context);
    }, options.loading);
  const route = (path: string, load: () => Promise<(props: PageContext) => unknown>, key: string) =>
    ({
      path,
      page: page(load),
      render: 'prerender',
      title: memberShellI18n.text(`kasl.member.${key}.title` as 'kasl.member.login.title'),
      description: memberShellI18n.text(
        `kasl.member.${key}.description` as 'kasl.member.login.description',
      ),
      noindex: true,
    }) satisfies PublicRoute;
  return [
    route(MEMBER_LOGIN_PATH, async () => (await import('./auth-pages.tsx')).LoginPage, 'login'),
    route(MEMBER_SIGNUP_PATH, async () => (await import('./auth-pages.tsx')).SignupPage, 'signup'),
    route(
      MEMBER_RESET_PASSWORD_PATH,
      async () => (await import('./auth-pages.tsx')).ResetPasswordPage,
      'reset',
    ),
    route(MEMBER_INVITE_PATH, async () => (await import('./auth-pages.tsx')).InvitePage, 'invite'),
    route(
      MEMBER_USAGE_NOTICE_PATH,
      async () => (await import('./usage-notice-link.tsx')).UsageNoticeLinkPage,
      'usageNoticeLink',
    ),
    route(MEMBER_ME_PATH, async () => (await import('./MePage.tsx')).MePage, 'me'),
    // 소셜 제공자가 돌려보내는 주소. 제공자의 이름이 주소에 있어 빌드할 때 만들 수 없다: 서버가 내용 없는 HTML 템플릿을 내준다.
    // 회원 모듈의 백엔드가 이 주소의 제공자를 늘 내놓고, 사이트가 등록하지 않은 제공자의 이름이면 404다
    {
      path: `${MEMBER_SOCIAL_CALLBACK_PATH}/:provider`,
      page: page(async () => (await import('./extras.tsx')).SocialCallbackPage),
      render: 'server',
      title: memberShellI18n.text('kasl.member.socialCallback.title'),
    } satisfies PublicRoute,
  ];
}

export {
  MEMBER_IDLE_TIMEOUT,
  MEMBER_INVITE_PATH,
  MEMBER_LOGIN_PATH,
  MEMBER_ME_PATH,
  MEMBER_ME_TAB_PARAM,
  MEMBER_ME_URL,
  MEMBER_RESET_PASSWORD_PATH,
  MEMBER_SIGNUP_OPTIONS_URL,
  MEMBER_SIGNUP_PATH,
  MEMBER_SOCIAL_CALLBACK_PATH,
  MEMBER_UPLOAD_USAGE_URL,
  MEMBER_USAGE_NOTICE_PATH,
  type MemberApi,
  type MemberMeTab,
  createMemberApi,
  memberMeTabPath,
  inactiveStatusOf,
  memberActivityAt,
} from './api.ts';
export type { MemberOptions } from './auth-pages.tsx';
export { safeNext } from './safe-next.ts';
export { isTermsAgreementRequired, useMemberTermsUnagreed } from '../site/member-terms.ts';
export { useMemberLoginRedirect } from './login-redirect.ts';
// 가입을 받는 사이트인지(서버가 첫 HTML에 적은 것)와 그에 맞춰 보이는 가입 링크
export { useSignupEntry } from '../site/served-name.ts';
export { type SignupLinkProps, SignupLink } from './SignupLink.tsx';
export { type MemberLogout, type MemberLogoutOptions, useMemberLogout } from './logout.ts';
export {
  type MemberBodyFieldHandle,
  type MemberBodyRequest,
  type MemberBodyFieldProps,
  MemberBodyField,
  isMemberBodyError,
  isWriterChanged,
} from './MemberBodyField.tsx';
export {
  type MemberDocument,
  type MemberDocumentUploadProps,
  MemberDocumentUpload,
} from './MemberDocumentUpload.tsx';
export { MemberDocumentCaution } from './MemberDocumentCaution.tsx';
export {
  type MemberImageFieldHandle,
  type MemberImageFieldProps,
  type MemberImageRequest,
  type MemberImageValue,
  MemberImageField,
} from './MemberImageField.tsx';
export {
  type MemberSessionProps,
  MemberSession,
  setMemberHint,
  useMember,
  useMemberHint,
} from './MemberSession.tsx';
export { type MemberClassNames, passwordProblem } from './parts.tsx';
export { GuardianNotice } from './GuardianNotice.tsx';
// 신고 부품은 신고 모듈(@isaacwell/kasl/moderation)에 있다. 회원 글 기능이 한 진입점에서 가져오게 여기서도 내보낸다
export { type ReportDialogProps, ReportDialog } from '../moderation/ReportDialog.tsx';
export { IllegalFilmingNotice } from '../moderation/ReportForm.tsx';
export {
  REPORTS_URL,
  REPORT_FORMAL_URL,
  type IllegalFilmingKind,
  type ReportFormalReceipt,
  type ReportFormalRequest,
  type ReportReason,
  type ReportRequest,
} from '../moderation/api.ts';
export {
  type MemberConsentOption,
  type MemberConsentView,
  type MemberContentChoice,
  type MemberExtensionField,
  type MemberExtensionOption,
  type MemberExtensionValue,
  type GuardianPurpose,
  type MemberChildState,
  type MemberGuardianResult,
  type MemberIdentityStart,
  type MemberIdentityState,
  type MemberInviteAcceptRequest,
  type MemberInviteView,
  type MemberJoinFields,
  type MemberKeepLoginDevice,
  type MemberMe,
  type MemberPasskey,
  type MemberSessionClock,
  type MemberSignupMode,
  type MemberSignupOptions,
  type MemberSignupRequest,
  type MemberSocialState,
  type MemberStatus,
  type MemberUnder14,
  type MemberUploadUsage,
  type MemberUploadedImage,
} from './types.ts';
export { ILLEGAL_FILMING_KINDS, REPORT_REASONS } from '../moderation/api.ts';
// 회원 공개 화면의 문구 (코어 공개 사전 + 이 모듈의 문구). 사이트의 배치가 이 모듈의 문구를 쓸 때도 이것을 쓴다
export { type MemberMessageKey, memberI18n, useMemberT } from './messages/index.ts';
