import { Link } from 'react-router';
import { useLocalePath } from '../routing/RouterShell.tsx';
import type { SiteModule } from '../site/define.ts';
import {
  LoadFailed,
  Loading,
  primaryButtonClass,
  dangerButtonClass,
  inputClass,
  linkClass,
  subtleButtonClass,
} from '../site-ui/parts.tsx';
import { useSignupEntry } from '../site/served-name.ts';
import { useMinutesLeft } from '../site/session.ts';
import {
  alertClass,
  checkClass,
  dialogClassNames,
  fieldClassNames,
  noticeBoxClass,
  selectClassNames,
} from '../site-ui/classes.ts';
import { TABS_CLASS_NAMES } from '../ui/Tabs.tsx';
import { toggleButtonClass } from '../ui/ToggleButton.tsx';
import { MEMBER_LOGIN_PATH, MEMBER_ME_PATH, MEMBER_SIGNUP_PATH } from './api.ts';
import type { MemberOptions } from './auth-pages.tsx';
import { createMemberRoutes } from './index.ts';
import { useMemberShellT } from './messages/shell.ts';
import { MemberSession, memberCountdown, useMemberHint } from './MemberSession.tsx';
import type { MemberClassNames } from './parts.tsx';
import { MemberTermsBanner } from './TermsBanner.tsx';

/*
 * `@isaacwell/kasl/member/site`: 회원(선택 모듈 `kasl-member`)의 사이트 묶음.
 * `defineSite({ modules: [member()] })`로 넣으면 회원 화면(`/member/…`)이 기본 모양으로 붙고, 기본 배치의 머리글에
 * 로그인·내 정보 링크가, 머리글 아래에 바뀐 이용약관의 동의 안내가, 배치 끝에 세션 만료 예고가 더해진다. 이용약관 화면(`/terms`)과 그 푸터 링크는 함께 넣는 신고 묶음(`moderation()`)이 더한다. 관리자 화면(회원 관리, 초대, 유출 통지)은
 * 관리자 진입 파일이 `@isaacwell/kasl/member/admin`에서 불러온다. 백엔드에 `kasl-member` 의존성이 함께 있어야 한다.
 */

/** 회원 화면의 모양. 신고 대화상자(`ReportDialog`)과 세션 예고(`MemberSession`)도 같은 것을 쓴다 */
export const memberClassNames: MemberClassNames = {
  root: 'flex max-w-xl flex-col gap-6',
  title: 'text-3xl leading-tight font-bold',
  lead: 'text-text-muted text-lg',
  // 칸 배치는 관리자 폼과 같다. 오류는 색만이 아니라 ⊗ 아이콘과 글로 알린다 (KWCAG 5.4.1)
  ...fieldClassNames,
  input: inputClass,
  ...selectClassNames,
  passwordRow: 'flex flex-wrap items-stretch gap-2',
  // 눌린 상태는 기본 UI의 토글 버튼과 같다: 대표 색 테두리 + 고른 바탕 + 굵게
  passwordToggle: toggleButtonClass('md', 'shrink-0'),
  fieldset: 'border-line rounded-card flex flex-col gap-3 border p-4',
  legend: 'px-1 font-bold',
  checkRow: 'flex min-h-10 items-center gap-2',
  // 라디오(24px) + 간격(8px)만큼 들여 레이블 글과 줄을 맞춘다
  choiceDescription: 'ps-8',
  // 라디오와 체크박스도 누르는 요소다: 24px 이상 (KWCAG 6.1.3). 직접 그린 모양과 마우스를 올렸을 때의 바탕을 쓴다
  checkbox: checkClass,
  checkLabel: 'py-2',
  button: primaryButtonClass,
  secondaryButton: subtleButtonClass,
  dangerButton: dangerButtonClass,
  // 본인인증 업체 이름이 든 긴 버튼은 좁은 화면(320px)에서 줄을 바꾼다
  actions: 'flex flex-wrap items-center gap-x-4 gap-y-2 *:max-w-full',
  link: `${linkClass} inline-flex min-h-10 items-center`,
  notice: noticeBoxClass,
  alert: alertClass,
  section: 'border-line flex flex-col gap-4 border-t pt-6',
  sectionTitle: 'text-xl font-bold',
  subsectionTitle: 'text-lg font-bold',
  list: 'flex flex-col gap-2',
  // 항목 이름은 흐리고 작게, 값은 본문 그대로. 값을 이름에 붙여 한 쌍으로 보인다
  term: 'text-text-muted text-sm',
  value: '-mt-2',
  ...dialogClassNames,
  // 내 정보의 탭은 기본 UI의 탭과 같은 모양이다. 탭 줄에 선이 있으므로 내용의 첫 구역에는 위 선을 두지 않는다
  tabs: {
    ...TABS_CLASS_NAMES,
    panel: `${TABS_CLASS_NAMES.panel} flex flex-col gap-6 [&>div>section:first-of-type]:border-t-0 [&>div>section:first-of-type]:pt-0`,
  },
};

export interface MemberLinkProps {
  signupLink?: boolean;
}

/**
 * 머리글의 회원 링크: 이 브라우저에서 로그인한 적이 있으면 "내 정보", 아니면 "로그인"과 "회원 가입"(첫 HTML에서는 언제나 둘).
 * 처음 온 방문자가 가입 입구를 찾게 둘을 함께 둔다. 방문자의 가입을 받지 않는 사이트(가입 방식 닫힘·초대만)에서는
 * "회원 가입"을 보이지 않는다: 서버가 첫 HTML에 적은 것을 읽으므로 화면마다 묻지 않는다(`useSignupEntry`).
 * 로그인해 있으면 옆에 "자동 로그아웃까지 N분 [연장]"을 보인다. 남은 분은 알림 영역이 아니라 보통 글이다
 * (화면 낭독기가 계속 읽지 않게. 읽어 주는 것은 2분 전 예고와 1분 전 경고 대화상자다).
 *
 * @param signupLink "회원 가입"을 보일지. 기본 참. 끄면 가입 입구는 로그인 화면의 링크뿐이다
 */
export function MemberLink({ signupLink = true }: MemberLinkProps) {
  const t = useMemberShellT();
  const to = useLocalePath();
  const member = useMemberHint();
  const signup = useSignupEntry();
  const countdown = memberCountdown.use();
  const left = useMinutesLeft(countdown);
  const extend = countdown?.extend;
  return (
    <>
      {left !== null && (
        <span className="inline-flex items-center gap-2" data-site-member-countdown="">
          <span className="text-text-muted text-sm">
            {t('kasl.session.countdown', { minutes: left })}
          </span>
          {extend !== undefined && (
            <button type="button" className={subtleButtonClass} onClick={extend}>
              {t('kasl.session.countdownExtend')}
            </button>
          )}
        </span>
      )}
      <Link
        to={to(member ? MEMBER_ME_PATH : MEMBER_LOGIN_PATH)}
        className="rounded-control inline-flex min-h-10 items-center px-3 underline-offset-4 hover:underline"
        data-site-member-link=""
      >
        {t(member ? 'kasl.member.me.title' : 'kasl.member.login.title')}
      </Link>
      {!member && signup && signupLink && (
        <Link
          to={to(MEMBER_SIGNUP_PATH)}
          className="rounded-control inline-flex min-h-10 items-center px-3 underline-offset-4 hover:underline"
          data-site-member-signup=""
          data-kasl-signup-entry=""
        >
          {t('kasl.member.signup.title')}
        </Link>
      )}
    </>
  );
}

/** 로그인한 회원에게만 세션 만료를 예고한다. 로그인하지 않은 방문자에게는 아무것도 하지 않는다 */
function MemberSessionNotice() {
  return <MemberSession classNames={memberClassNames} />;
}

/** 바뀐 이용약관에 동의하지 않은 회원에게 모든 화면에서 보이는 띠 */
function MemberTermsNotice() {
  return <MemberTermsBanner classNames={memberClassNames} />;
}

/** `member()`의 옵션: 회원 화면의 옵션(`createMemberRoutes`)과 머리글의 회원 링크를 바꾼다 */
export interface MemberSiteOptions extends Partial<MemberOptions> {
  /** 머리글에 "회원 가입"을 보일지. 기본 참. 끄면 머리글에는 "로그인"만 남고, 방문자는 로그인 화면의 가입 링크로 간다 */
  headerSignup?: boolean;
}

/** 머리글에서 "회원 가입"을 뺀 회원 링크 */
function MemberLinkWithoutSignup() {
  return <MemberLink signupLink={false} />;
}

/** 회원 모듈의 사이트 묶음 */
export function member({ headerSignup = true, ...options }: MemberSiteOptions = {}): SiteModule {
  return {
    id: 'member',
    routes: createMemberRoutes({
      ...options,
      loading: options.loading ?? Loading,
      failed: options.failed ?? LoadFailed,
      classNames: options.classNames ?? memberClassNames,
    }),
    layout: {
      headerEnd: headerSignup ? MemberLink : MemberLinkWithoutSignup,
      notices: MemberTermsNotice,
      end: MemberSessionNotice,
    },
  };
}
