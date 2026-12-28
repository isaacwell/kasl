import type { AdminMe } from '../../api/types.ts';
import type { LocalizedText } from '../../i18n/dictionary.ts';
import type { AdminNavEntry, AdminNavItem } from '../AdminLayout.tsx';
import { NAV_GROUP_OF_MENU, compareMenus } from '../menu-groups.ts';
import { TRASH_PATH } from '../trash/trash-path.ts';

/**
 * 화면이 가진 메뉴 항목(주소)과 서버가 준 메뉴(권한·이름·묶음·순서)를 잇는다.
 * 결과는 보이는 항목의 목록이고, 항목마다 들어갈 메뉴 묶음(`group`)이 채워져 있다. 배치(`AdminLayout`)가 묶음의 순서로
 * 나눠 그리며, 한 묶음 안의 순서는 이 목록의 순서다.
 *
 * 보이는 조건:
 * - `menu` 키가 있는 항목: 서버의 `me.menus`에 그 키가 있을 때만 보인다(조회 권한). 이름·묶음은 서버 값이다
 *   (`ownLabel`이면 이름은 항목의 것이다). 묶음은 역할 편집 화면의 권한 표와 같은 값이다.
 * - `menuPrefix`가 있는 항목: 그 글자로 시작하는 메뉴(폼마다 하나인 `form-<이름>`)를 하나라도 볼 수 있으면 한 번 보인다.
 * - `feature` 키가 있는 항목: `me.superAdminFeatures`에 있을 때만 보이고 이름은 서버 값이다(`ownLabel`이면 항목의 것).
 * - `superAdmin`인 항목: 최고관리자에게만 보인다(이름을 화면이 정하는 화면. 서버의 전용 기능 목록과 관계없다).
 * - 키가 없는 항목과 `coreItems`(코어가 넣는 휴지통·시행 중인 내부 관리계획): 로그인한 누구에게나 보인다.
 *   다만 휴지통은 삭제 권한을 가진 콘텐츠가 하나라도 있을 때만(`me.trash`) 보인다. 보이는 다른 메뉴에 속한 화면
 *   (`currentPaths`)이면 따로 두지 않는다: 최고관리자의 "내부 관리계획"은 관리 화면이고 읽기 화면은 거기서 연다.
 *
 * 묶음 안의 순서: 서버 메뉴(코어 구역 → 사이트 구역, 구역 안은 등록한 순서, `compareMenus`) → 최고관리자 전용 기능(서버 순서)
 * → 최고관리자 화면(선언 순서) → `coreItems` → 키가 없는 사이트 항목. 사이트 항목은 언제나 같은 묶음의 코어 항목 뒤에 오므로
 * 코어 메뉴끼리의 순서는 모든 사이트에서 같다.
 *
 * 서버에 메뉴가 있어도 화면(항목)이 없으면 그리지 않는다. 갈 곳이 없는 링크를 만들지 않기 위해서다.
 */
export function resolveNav(
  me: AdminMe,
  items: readonly AdminNavItem[],
  coreItems: readonly AdminNavItem[] = [],
): AdminNavEntry[] {
  const menuItems: AdminNavEntry[] = [];
  const features: AdminNavEntry[] = [];
  const superAdminItems: AdminNavEntry[] = [];
  const open: AdminNavEntry[] = [];
  const menus = [...me.menus].sort(compareMenus);

  const prefixed = new Set<AdminNavItem>();
  for (const menu of menus) {
    const group = NAV_GROUP_OF_MENU[menu.group];
    for (const item of items) {
      if (item.menuPrefix !== undefined && menu.key.startsWith(item.menuPrefix)) {
        // 앞부분이 맞는 메뉴가 여럿이어도 항목은 한 번만(첫 메뉴의 자리에) 놓는다. 이름은 항목의 것이다
        if (!prefixed.has(item)) {
          prefixed.add(item);
          menuItems.push({ ...item, group });
        }
        continue;
      }
      if (item.menu !== menu.key || item.feature !== undefined) continue;
      menuItems.push({ ...item, label: item.ownLabel === true ? item.label : menu.label, group });
    }
  }
  for (const feature of me.superAdminFeatures) {
    for (const item of items) {
      if (item.feature === feature.key) {
        features.push({
          ...item,
          label: item.ownLabel === true ? item.label : feature.label,
          group: plainGroup(item),
        });
      }
    }
  }
  for (const item of items) {
    if (item.superAdmin === true) {
      if (me.superAdmin) superAdminItems.push({ ...item, group: plainGroup(item) });
      continue;
    }
    if (item.menu === undefined && item.feature === undefined && item.menuPrefix === undefined) {
      open.push({ ...item, group: plainGroup(item) });
    }
  }
  // 휴지통은 삭제 권한을 가진 콘텐츠가 하나도 없으면 늘 비어 있으므로 두지 않는다
  // 보이는 다른 메뉴에 속한 화면은 따로 두지 않는다. 같은 이름의 메뉴가 둘이면 어느 쪽인지 알 수 없다
  const covered = new Set(
    [...menuItems, ...features, ...superAdminItems].flatMap((item) => item.currentPaths ?? []),
  );
  const shown = coreItems.filter(
    (item) => (item.to !== TRASH_PATH || me.trash) && !covered.has(item.to),
  );
  const core = shown.map((item) => ({ ...item, group: plainGroup(item) }));
  return [...menuItems, ...features, ...superAdminItems, ...core, ...open];
}

/** 최고관리자 전용 기능 하나의 이름. `key`는 목록 안에서 겹치지 않는다 */
export interface ExclusiveFeature {
  key: string;
  label: LocalizedText;
}

/**
 * 역할로 나눠 줄 수 없는 기능의 목록(역할 화면의 "최고관리자 전용 기능"): 서버의 전용 기능 뒤에, 그 목록에 없는 최고관리자 메뉴를
 * 메뉴의 순서대로 더한다. 서버의 목록은 코어의 기능만 알아 이용약관(모듈이 있는 사이트만), 모듈과 사이트의 전용 메뉴가 빠진다.
 * 메뉴에서 바로 모으므로 전용 메뉴를 더하면 여기에도 나온다. 같은 화면인지는 주소의 첫 칸과 서버의 키로 본다.
 */
export function exclusiveFeatures(me: AdminMe, nav: readonly AdminNavEntry[]): ExclusiveFeature[] {
  const known = new Set(me.superAdminFeatures.map((feature) => `/${feature.key}`));
  const menus = nav.filter(
    (item) =>
      (item.superAdmin === true || (item.feature !== undefined && item.ownLabel === true)) &&
      !known.has(item.to),
  );
  return [...me.superAdminFeatures, ...menus.map((item) => ({ key: item.to, label: item.label }))];
}

/** 서버 메뉴가 없는 항목의 묶음: 항목이 적은 묶음, 없으면 "사이트 기능" */
function plainGroup(item: AdminNavItem) {
  return item.group ?? 'site';
}
