import type { MenuGroup, RoleMenu } from '../api/types.ts';

/**
 * 관리자 메뉴의 묶음. 업무로 나눈다. 배치는 아래 `ADMIN_NAV_GROUPS`의 순서로 그린다.
 * - `content` 콘텐츠: 게시판, 사이트 기능의 글, 팝업존, 댓글, 휴지통
 * - `engagement` 소통·접수: 폼 접수, 회원 관리, 신고 처리
 * - `privacy` 개인정보: 정보주체 요구, 개인정보 노출 점검, 유출 사고, 제공 기록, 기록 보존, 처리방침, 내부 관리계획, 이용약관, 법적 보류
 * - `security` 보안·점검: 계정, 역할, 감사 로그, 정기 점검, IP 접근 제어
 * - `settings` 설정: 게시판·댓글 설정, 옛 주소, 번역 용어집, 사이트 설정, 시스템 점검 예정 안내, 운영 주체의 법적 성격, 인증마크, 버전 정보
 * - `site` 사이트 기능: 서버 메뉴도 묶음도 없는 사이트의 화면
 *
 * 서버에 등록한 메뉴(`AdminMenu`)의 화면은 서버가 정한 묶음(`AdminMenuGroup`)에 들어간다. 왼쪽 메뉴와 역할 편집 화면의 권한 표가
 * 같은 값을 쓰므로 둘이 어긋날 수 없다.
 */
export type AdminNavGroup = 'content' | 'engagement' | 'privacy' | 'security' | 'settings' | 'site';

/** 메뉴 묶음의 순서 */
export const ADMIN_NAV_GROUPS: readonly AdminNavGroup[] = [
  'content',
  'engagement',
  'privacy',
  'security',
  'settings',
  'site',
];

/** 메뉴 묶음의 이름(메시지 키). 메뉴, 전체 메뉴 화면(`AllMenusPage`), 권한 표(`PermissionGrid`)가 함께 쓴다 */
export const ADMIN_NAV_GROUP_LABEL = {
  content: 'kasl.admin.nav.group.content',
  engagement: 'kasl.admin.nav.group.engagement',
  privacy: 'kasl.admin.nav.group.privacy',
  security: 'kasl.admin.nav.group.security',
  settings: 'kasl.admin.nav.group.settings',
  site: 'kasl.admin.nav.site',
} as const satisfies Record<AdminNavGroup, string>;

/**
 * 서버 메뉴의 묶음(`AdminMenuGroup`)이 들어갈 메뉴 묶음. 서버에 묶음이 더해지면 만든 API 타입이 바뀌어 여기서 컴파일 오류가 난다
 */
export const NAV_GROUP_OF_MENU = {
  CONTENT: 'content',
  ENGAGEMENT: 'engagement',
  PRIVACY: 'privacy',
  SECURITY: 'security',
  SETTINGS: 'settings',
} as const satisfies Record<MenuGroup, AdminNavGroup>;

/** 서버 메뉴의 순서에 쓰는 값 */
type MenuOrderFields = Pick<RoleMenu, 'key' | 'group' | 'zone' | 'order'>;

/**
 * 서버 메뉴의 순서: 묶음 → 구역(코어가 먼저) → 등록한 순서(`withOrder`) → 키. 서버(`AdminMenus`)가 보내는 순서와 같고,
 * 왼쪽 메뉴(`resolveNav`)와 권한 표(`groupMenus`)가 함께 써서 두 화면의 순서가 같다
 */
export function compareMenus(a: MenuOrderFields, b: MenuOrderFields): number {
  return (
    ADMIN_NAV_GROUPS.indexOf(NAV_GROUP_OF_MENU[a.group]) -
      ADMIN_NAV_GROUPS.indexOf(NAV_GROUP_OF_MENU[b.group]) ||
    (a.zone === b.zone ? 0 : a.zone === 'CORE' ? -1 : 1) ||
    a.order - b.order ||
    (a.key < b.key ? -1 : a.key > b.key ? 1 : 0)
  );
}
