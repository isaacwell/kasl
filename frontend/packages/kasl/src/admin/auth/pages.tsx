import { useKaslAdminT } from '../messages/index.ts';
import { type ReactNode, useContext } from 'react';
import { Navigate, Outlet, useLocation } from 'react-router';
import { LiveRegion } from '../../headless/a11y/live-region.tsx';
import { type LocalizedText, localize } from '../../i18n/dictionary.ts';
import { useLocale } from '../../i18n/react.tsx';
import type { AdminMe } from '../../api/types.ts';
import { PageHeading } from '../../routing/RouterShell.tsx';
import { useAdminSiteName } from '../admin-theme.ts';
import { AdminBrand } from '../AdminLayout.tsx';
import { LinkButton, TextLink } from '../Button.tsx';
import { Notice } from '../Notice.tsx';
import { ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { tabPath } from '../tab-param.ts';
import { ThemeMenu } from '../ThemeSelect.tsx';
import { FEATURE_BUSINESS_INFO } from '../site/site-api.ts';
import {
  ACCOUNT_PATH,
  LOGIN_PATH,
  type LoginLocationState,
  LoginStateContext,
  useAuth,
} from './AuthProvider.tsx';
import { canViewMenu, hasFeature } from './permissions.ts';

export interface AuthLayoutProps {
  siteName: LocalizedText;
}

/**
 * 로그인 전 화면(로그인, 링크로 설정, 기기 추가, 복구, 이메일 확인)의 배치.
 * 관리자 메뉴가 없고 머리글의 "화면 모드" 메뉴와 본문 하나만 있다.
 * 관리자 배치와 같이 상단(`banner`)과 본문(`main`)을 갖는다. 레이아웃의 옅은 바탕 위에 사이트의 로고·이름을 가운데 두고,
 * 그 아래 가운데 판(카드) 하나에 화면의 내용을 담는다(관리자 화면의 "레이아웃 위의 본문 판"과 같은 짜임).
 */
export function AuthLayout({ siteName }: AuthLayoutProps) {
  const name = useAdminSiteName(siteName);
  const locale = useLocale();
  return (
    <div className="bg-canvas text-text flex min-h-screen flex-col">
      <header className="relative flex flex-col items-center gap-3 px-4 pt-3 pb-5 md:pt-14 md:pb-6">
        {/*
         * 화면 모드 메뉴: 로그인 뒤 머리글과 같은 메뉴·같은 저장 값이라 로그인 전에 고른 테마가 로그인 뒤에도 이어진다.
         * 넓은 화면은 로그인 뒤 머리글의 메뉴와 같은 오른쪽 위, 좁은 화면은 사이트 이름 위 한 줄의 끝이다.
         * 읽는 순서와 초점 순서도 보이는 순서와 같게 사이트 이름보다 앞에 둔다.
         */}
        <div className="flex w-full justify-end md:absolute md:end-7 md:top-6 md:w-auto">
          <ThemeMenu />
        </div>
        <AdminBrand name={localize(name, locale)} className="flex-col text-center text-xl" />
      </header>
      <main className="mx-auto flex w-full max-w-lg flex-1 flex-col px-3 pb-10 md:px-4">
        <div className="bg-surface border-line rounded-card flex flex-col gap-5 border p-5 shadow-sm md:p-8">
          <Outlet />
        </div>
      </main>
      <LiveRegion />
    </div>
  );
}

/**
 * 로그인이 필요한 화면의 문지기. 확인하는 동안은 불러오는 중을 보이고, 로그인하지 않았으면 로그인 화면으로 보낸다.
 * 로그인한 뒤 돌아올 수 있게 지금 주소를 함께 넘긴다.
 */
export function RequireAuth({ children }: { children?: ReactNode }) {
  const auth = useAuth();
  const loginState = useContext(LoginStateContext);
  const location = useLocation();
  const t = useKaslAdminT();
  if (auth.status === 'loading') {
    return (
      <main className="bg-surface text-text min-h-screen p-4">
        <LoadingState />
      </main>
    );
  }
  if (auth.status === 'error') {
    return (
      <main className="bg-surface text-text min-h-screen p-4">
        <PageHeading className="mb-4 text-2xl font-bold">{t('kasl.route.error')}</PageHeading>
        <ErrorState
          onRetry={() => {
            void auth.refresh();
          }}
        />
      </main>
    );
  }
  if (auth.status === 'anonymous') {
    const state: LoginLocationState = loginState() ?? {
      from: `${location.pathname}${location.search}`,
    };
    return <Navigate to={LOGIN_PATH} replace state={state} />;
  }
  return children ?? <Outlet />;
}

export interface RequireMenuProps {
  /** 서버에 등록된 메뉴 키. 조회 권한이 있어야 화면을 그린다 */
  menu?: string | undefined;
  /** 메뉴 키의 앞부분. 이 글자로 시작하는 메뉴를 하나라도 볼 수 있어야 화면을 그린다(폼 접수) */
  menuPrefix?: string | undefined;
  /** 최고관리자 전용 기능의 키 */
  feature?: string | undefined;
  /** 최고관리자만 쓰는 화면인지(서버의 전용 기능 목록에 키가 없는 화면) */
  superAdmin?: boolean | undefined;
  children: ReactNode;
}

/** 메뉴의 조회 권한이 없으면 화면 대신 "접근 권한 없음"을 그린다. 주소를 직접 쳐서 들어온 경우다. */
export function RequireMenu({ menu, menuPrefix, feature, superAdmin, children }: RequireMenuProps) {
  const { me } = useAuth();
  const allowed =
    (menu === undefined || canViewMenu(me, menu)) &&
    (menuPrefix === undefined ||
      (me?.menus.some((candidate) => candidate.key.startsWith(menuPrefix)) ?? false)) &&
    (feature === undefined || hasFeature(me, feature)) &&
    (superAdmin !== true || me?.superAdmin === true);
  return allowed ? children : <ForbiddenPage />;
}

/**
 * 접근 권한 없음 화면. 권한이 없는 메뉴의 주소로 들어왔거나, 화면이 API에서 403을 받았을 때 그린다.
 * 무엇을 하면 되는지를 함께 적는다.
 */
export function ForbiddenPage() {
  const t = useKaslAdminT();
  return (
    <>
      <PageHeader
        title={t('kasl.admin.forbidden.title')}
        description={t('kasl.admin.forbidden.body')}
      />
      <LinkButton to="/">{t('kasl.admin.toDashboard')}</LinkButton>
    </>
  );
}

/** 관리자 화면 안의 없는 주소. */
export function AdminNotFoundPage() {
  const t = useKaslAdminT();
  return (
    <>
      <PageHeader title={t('kasl.route.notFound')} description={t('kasl.admin.notFound.body')} />
      <LinkButton to="/">{t('kasl.admin.toDashboard')}</LinkButton>
    </>
  );
}

/** 내 계정 화면의 탭 */
export const ACCOUNT_TAB = { info: 'info', login: 'login', history: 'history' } as const;

/** 내 계정에서 처리할 일: 패스키가 하나뿐인지, 확인할 이메일이 있는지(없거나 확인 전) */
export function accountReminders(me: AdminMe): { passkeyToAdd: boolean; emailToCheck: boolean } {
  return {
    passkeyToAdd: me.passkeyCount <= 1,
    emailToCheck: (me.email ?? null) === null || !me.emailVerified,
  };
}

/** 물건이나 유료 서비스를 파는 사이트에만 있는 화면. 팔지 않는 사이트에서는 없는 주소다(파는지는 서버의 기능 목록이 안다) */
export function SellingOnly({ children }: { children: ReactNode }) {
  const { me } = useAuth();
  return hasFeature(me, FEATURE_BUSINESS_INFO) ? children : <AdminNotFoundPage />;
}

type AccountTab = (typeof ACCOUNT_TAB)[keyof typeof ACCOUNT_TAB];

/**
 * 내 계정에 관한 안내: 패스키가 1개뿐일 때, 이메일을 확인하지 않았을 때. `className`은 바깥 여백(기본 `mb-6`). 대시보드의 계정 안전
 * 구역은 구역의 간격이 이미 있어 빈 값을 준다. 내 계정 화면은 `AccountTabReminders`를 쓴다
 */
export function AccountReminders({
  linkToAccount = true,
  className = 'mb-6',
}: {
  linkToAccount?: boolean;
  className?: string;
}) {
  const t = useKaslAdminT();
  return (
    <Reminders
      className={className}
      link={(tab) =>
        linkToAccount ? (
          <TextLink to={tabPath(ACCOUNT_PATH, tab)}>{t('kasl.account.title')}</TextLink>
        ) : null
      }
    />
  );
}

/**
 * 내 계정 화면의 탭 위에 두는 안내. 안내마다 처리할 탭을 여는 링크가 있고 글자는 그 탭의 이름이다. 보고 있는 탭의 안내에는 링크가 없다.
 *
 * @param onOpen 탭을 바꾸고 초점을 열린 탭으로 옮긴다(누른 링크가 없어진다)
 */
export function AccountTabReminders({
  selected,
  onOpen,
}: {
  selected: AccountTab | undefined;
  onOpen: (tab: AccountTab) => void;
}) {
  const t = useKaslAdminT();
  return (
    <Reminders
      className="mb-6"
      link={(tab) =>
        tab === selected ? null : (
          <TextLink
            to={tabPath(ACCOUNT_PATH, tab)}
            onClick={(event) => {
              // 새 탭으로 여는 누름은 브라우저에 맡긴다
              const newTab = event.metaKey || event.ctrlKey || event.shiftKey || event.altKey;
              if (event.button !== 0 || newTab) return;
              event.preventDefault();
              onOpen(tab);
            }}
          >
            {t(`kasl.account.tab.${tab}`)}
          </TextLink>
        )
      }
    />
  );
}

/** @param link 안내의 글 뒤에 둘 링크. 그 일을 처리할 탭을 받는다. 두지 않으면 null */
function Reminders({
  className,
  link,
}: {
  className: string;
  link: (tab: AccountTab) => ReactNode;
}) {
  const t = useKaslAdminT();
  const { me } = useAuth();
  if (me === null) return null;
  const { passkeyToAdd: single } = accountReminders(me);
  const unverified = (me.email ?? null) !== null && !me.emailVerified;
  // 첫 설정이나 변경에서 넣은 주소는 확인하기 전까지 `pendingEmail`에만 있다: "없음"이 아니라 확인 전으로 알린다
  const pending = (me.email ?? null) === null ? (me.pendingEmail ?? null) : null;
  const noEmail = (me.email ?? null) === null && pending === null;
  if (!single && !unverified && !noEmail && pending === null) return null;
  const notice = (text: string, tab: AccountTab) => (
    <Notice tone="warning">
      {text} {link(tab)}
    </Notice>
  );
  return (
    <section
      aria-label={t('kasl.account.reminders')}
      className={`${className} flex flex-col gap-2`.trim()}
    >
      {single && notice(t('kasl.account.reminder.singlePasskey'), ACCOUNT_TAB.login)}
      {unverified && notice(t('kasl.account.reminder.emailUnverified'), ACCOUNT_TAB.info)}
      {pending !== null &&
        notice(t('kasl.account.reminder.emailPending', { email: pending }), ACCOUNT_TAB.info)}
      {noEmail && notice(t('kasl.account.reminder.noEmail'), ACCOUNT_TAB.info)}
    </section>
  );
}
