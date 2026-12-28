import type { PermissionAction, RoleMenu } from '../../api/types.ts';
import {
  ADMIN_NAV_GROUPS,
  type AdminNavGroup,
  NAV_GROUP_OF_MENU,
  compareMenus,
} from '../menu-groups.ts';

/** 표의 열 순서: 조회·등록·수정·삭제·내려받기 */
export const GRID_ACTIONS: readonly PermissionAction[] = [
  'VIEW',
  'CREATE',
  'UPDATE',
  'DELETE',
  'EXPORT',
];

/** 고른 권한(`메뉴:동작`)의 집합 */
export type PermissionSelection = ReadonlySet<string>;

/** 모든 동작·모든 메뉴 선택 칸의 상태: 모두 / 일부 / 없음 */
export type GroupState = 'all' | 'some' | 'none';

/** 권한 표의 행 묶음 하나: 왼쪽 메뉴의 묶음과 그 묶음의 메뉴 */
export interface PermissionGridGroup {
  group: AdminNavGroup;
  menus: RoleMenu[];
}

export const permissionOf = (menu: string, action: PermissionAction): string => `${menu}:${action}`;

/**
 * 메뉴를 왼쪽 메뉴와 같은 묶음·같은 순서로 놓는다: 묶음은 서버 메뉴의 묶음(`AdminMenuGroup`)이고, 묶음 안에서는
 * 코어 메뉴가 먼저이고 등록한 순서다(`compareMenus`, 왼쪽 메뉴의 `resolveNav`와 같은 함수). 빈 묶음은 뺀다
 */
export function groupMenus(menus: readonly RoleMenu[]): PermissionGridGroup[] {
  const sorted = [...menus].sort(compareMenus);
  return ADMIN_NAV_GROUPS.map((group) => ({
    group,
    menus: sorted.filter((menu) => NAV_GROUP_OF_MENU[menu.group] === group),
  })).filter((entry) => entry.menus.length > 0);
}

/**
 * 조회를 끌 수 없는지: 그 메뉴의 다른 동작이 켜져 있으면 조회가 함께 있어야 한다. 조회 없이는 그 메뉴의 화면을 열 수 없어
 * 나머지 권한도 쓰지 못하고, 서버도 그런 역할을 받지 않는다
 */
export function viewLocked(selection: PermissionSelection, menu: RoleMenu): boolean {
  return (
    selection.has(permissionOf(menu.key, 'VIEW')) &&
    menu.actions.some(
      (action) => action !== 'VIEW' && selection.has(permissionOf(menu.key, action)),
    )
  );
}

/**
 * 칸 하나를 켜거나 끈다. 그 메뉴가 쓰지 않는 동작이면 그대로 둔다. 다른 동작을 켜면 조회도 함께 켜고, 다른 동작이 켜져 있는
 * 동안 조회는 끄지 않는다(`viewLocked`)
 */
export function setCell(
  selection: PermissionSelection,
  menu: RoleMenu,
  action: PermissionAction,
  checked: boolean,
): Set<string> {
  const next = new Set(selection);
  if (!menu.actions.includes(action)) return next;
  if (checked) {
    next.add(permissionOf(menu.key, action));
    if (menu.actions.includes('VIEW')) next.add(permissionOf(menu.key, 'VIEW'));
  } else if (action !== 'VIEW' || !viewLocked(selection, menu)) {
    next.delete(permissionOf(menu.key, action));
  }
  return next;
}

/** 모든 동작: 그 메뉴가 쓰는 동작을 모두 켜거나 끈다 */
export function setRow(
  selection: PermissionSelection,
  menu: RoleMenu,
  checked: boolean,
): Set<string> {
  const next = new Set(selection);
  for (const action of menu.actions) {
    if (checked) next.add(permissionOf(menu.key, action));
    else next.delete(permissionOf(menu.key, action));
  }
  return next;
}

/** 모든 메뉴: 그 동작을 쓰는 모든 메뉴에서 켜거나 끈다. 칸마다의 규칙(`setCell`)은 그대로 따른다 */
export function setColumn(
  selection: PermissionSelection,
  menus: readonly RoleMenu[],
  action: PermissionAction,
  checked: boolean,
): Set<string> {
  let next = new Set(selection);
  for (const menu of menus) next = setCell(next, menu, action, checked);
  return next;
}

function stateOf(total: number, selected: number): GroupState {
  if (selected === 0) return 'none';
  return selected === total ? 'all' : 'some';
}

export function rowState(selection: PermissionSelection, menu: RoleMenu): GroupState {
  const selected = menu.actions.filter((action) => selection.has(permissionOf(menu.key, action)));
  return stateOf(menu.actions.length, selected.length);
}

/** 그 동작을 쓰는 메뉴가 하나도 없으면 null(모든 메뉴 칸을 그리지 않는다) */
export function columnState(
  selection: PermissionSelection,
  menus: readonly RoleMenu[],
  action: PermissionAction,
): GroupState | null {
  const using = menus.filter((menu) => menu.actions.includes(action));
  if (using.length === 0) return null;
  const selected = using.filter((menu) => selection.has(permissionOf(menu.key, action)));
  return stateOf(using.length, selected.length);
}

/**
 * 고른 권한을 서버에 보낼 목록으로 만든다: 등록된 메뉴가 쓰는 동작만, 표에 보이는 순서로.
 * 없어진 메뉴의 권한처럼 표에 없는 것은 빠진다(저장하면 서버에서도 지워진다).
 */
export function toPermissions(
  selection: PermissionSelection,
  menus: readonly RoleMenu[],
): string[] {
  return groupMenus(menus).flatMap((group) =>
    group.menus.flatMap((menu) =>
      GRID_ACTIONS.filter(
        (action) => menu.actions.includes(action) && selection.has(permissionOf(menu.key, action)),
      ).map((action) => permissionOf(menu.key, action)),
    ),
  );
}

/** 두 권한 목록이 같은 집합인지 */
export function samePermissions(a: readonly string[], b: readonly string[]): boolean {
  const left = new Set(a);
  return left.size === new Set(b).size && b.every((permission) => left.has(permission));
}
