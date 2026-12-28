import { useKaslAdminT } from '../messages/index.ts';
import { PrivacyRequestReturn } from '../privacy/PrivacyRequestReturn.tsx';
import { useMemo, useState } from 'react';
import type { LocalizedText } from '../../i18n/dictionary.ts';
import { AdminLayout, type AdminNavItem } from '../AdminLayout.tsx';
import { Button, LinkButton } from '../Button.tsx';
import { HeaderActionsSlot, SidePanelSlot, useNavFilterSlot } from '../extensions.tsx';
import { PersonIcon } from '../nav-icons.tsx';
import { ThemeMenu } from '../ThemeSelect.tsx';
import { ACCOUNT_PATH, useAuth, useMe } from './AuthProvider.tsx';
import { resolveNav } from './nav.ts';
import { ALL_MENUS_PATH } from '../AllMenusPage.tsx';
import { MaintenanceNoticeSlot } from '../../site/MaintenanceNotice.tsx';
import { SessionCountdown } from '../SessionTimeoutWarning.tsx';
import { LaunchTrailBar, LaunchTrailProvider } from '../review/LaunchTrail.tsx';

export interface AdminShellProps {
  /** 화면이 가진 메뉴 항목 모두(코어와 사이트). 서버의 메뉴·권한에 따라 걸러 그린다 */
  nav: readonly AdminNavItem[];
  /** 메뉴 키가 없는 코어 화면(휴지통, 시행 중인 내부 관리계획). 보이는 조건은 `resolveNav`가 정한다 */
  coreNav?: readonly AdminNavItem[];
  siteName: LocalizedText;
}

/**
 * 로그인한 뒤의 관리자 배치: 서버가 준 메뉴와 권한으로 메뉴를 그리고, 상단 막대에 전체 메뉴 링크(WCAG 2.4.5)·화면 모드 메뉴·
 * 자동 로그아웃까지 남은 시간과 [연장]·표시 이름·내 계정·로그아웃을 둔다.
 * 상단 막대 아래에는 시스템 점검 예정 안내 자리가 있다. 본문 오른쪽에는 모듈의 곁 패널 자리가 있다.
 */
export function AdminShell({ nav, coreNav, siteName }: AdminShellProps) {
  const t = useKaslAdminT();
  const me = useMe();
  const { logout, client } = useAuth();
  const [leaving, setLeaving] = useState(false);
  // 모듈이 지금 쓸 수 없는 화면(꺼진 AI 기능)을 감춘다. 모듈이 아직 확인하는 중이면(pending) 메뉴의 묶음은 확정된 뒤에 그린다
  const navFilter = useNavFilterSlot();
  const resolved = useMemo(
    () => resolveNav(me, nav, coreNav).filter(navFilter.filter),
    [me, nav, coreNav, navFilter.filter],
  );

  const leave = () => {
    if (leaving) return;
    setLeaving(true);
    // 실패하면(연결 끊김) 버튼을 다시 누를 수 있게만 한다. 세션은 서버에서 15분 뒤 끝난다
    logout().then(
      () => undefined,
      () => {
        setLeaving(false);
      },
    );
  };

  return (
    // 사이트 공개 준비의 따라가기: 준비 목록에서 들어간 화면 위에 막대를 두고, 저장 버튼 곁의 상태 줄도 다음 할 일을 잇는다
    <LaunchTrailProvider>
      <AdminLayout
        siteName={siteName}
        nav={resolved}
        navPending={navFilter.pending}
        // 시스템 점검 예정 안내: 공개 화면과 같은 안내를 관리자에게도 보인다. 공개 API를 화면이 뜰 때와 5분마다 묻는다
        notices={
          <>
            <MaintenanceNoticeSlot client={client} source="api" />
            {/* 정보주체 요구에서 기록의 관리 화면으로 왔으면 그 요구로 돌아가는 링크 */}
            <PrivacyRequestReturn />
          </>
        }
        mainNotices={<LaunchTrailBar />}
        // 곁 패널: 모듈(AI 도우미)이 쓸 수 있을 때만 그린다
        sidePanel={<SidePanelSlot />}
        headerActions={
          <>
            <HeaderActionsSlot />
            {/* 메뉴 말고 화면을 찾는 둘째 길(WCAG 2.4.5): 모든 화면의 같은 자리에 있어 좁은 화면에서 메뉴를 펴지 않아도 보인다 */}
            <LinkButton to={ALL_MENUS_PATH} size="sm">
              {t('kasl.admin.allMenus.title')}
            </LinkButton>
            {/* 공개 홈페이지(새 창): 고친 내용이 방문자에게 어떻게 보이는지 바로 확인한다. 관리자 화면은 홈페이지와 같은 주소에 있다 */}
            <LinkButton href="/" newWindow size="sm" data-kasl-admin-homepage="">
              {t('kasl.admin.homepage')}
            </LinkButton>
            <ThemeMenu />
            <SessionCountdown />
            <span className="flex items-center gap-2 px-1 font-medium">
              <PersonIcon className="text-text-muted size-5 shrink-0" />
              {me.displayName}
            </span>
            <LinkButton to={ACCOUNT_PATH} size="sm">
              {t('kasl.account.title')}
            </LinkButton>
            <Button size="sm" aria-disabled={leaving ? true : undefined} onClick={leave}>
              {t('kasl.auth.logout')}
            </Button>
          </>
        }
      />
    </LaunchTrailProvider>
  );
}
