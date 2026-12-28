import type { AdminMe, PermissionAction } from '../../api/types.ts';

/** 권한 표기: `메뉴:동작` (예: `notice:UPDATE`). 서버의 `@RequiresPermission(menu, action)`과 같은 짝이다 */
export type Permission = `${string}:${PermissionAction}`;

/**
 * 현재 사용자가 그 권한을 가졌는지 본다.
 * 서버가 준 권한 목록(`me.permissions`)만 본다: 최고관리자의 목록에는 등록된 모든 메뉴의 모든 동작이 들어 있다.
 * 화면이 `superAdmin`이면 모두 허용으로 보지 않는다(서버에 등록되지 않은 권한까지 참이 된다). 화면은 편의일 뿐이고 판단은 서버가 한다.
 */
export function can(me: AdminMe | null, permission: Permission): boolean {
  return me?.permissions.includes(permission) ?? false;
}

/** 그 메뉴를 볼 수 있는지(조회 권한). 서버는 볼 수 있는 메뉴만 `menus`에 담아 준다 */
export function canViewMenu(me: AdminMe | null, menu: string): boolean {
  return me?.menus.some((candidate) => candidate.key === menu) ?? false;
}

/** 최고관리자 전용 기능을 쓸 수 있는지 */
export function hasFeature(me: AdminMe | null, feature: string): boolean {
  return me?.superAdminFeatures.some((candidate) => candidate.key === feature) ?? false;
}
