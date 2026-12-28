import { defineFeatureAdmin } from '@isaacwell/kasl/site/admin';
import type { AdminNavItem, AdminRoute } from '@isaacwell/kasl/admin';
import { i18n } from '../../../i18n.ts';
import { EXAMPLE_ORDERED_NEW_PATH, EXAMPLE_ORDERED_PATH } from './api.ts';
import { ExampleOrderedAdminEditPage } from './ExampleOrderedAdminEditPage.tsx';
import { ExampleOrderedAdminListPage } from './ExampleOrderedAdminListPage.tsx';

/** 서버에 등록한 메뉴 키 (`ExampleOrderedFeature.TYPE`). 라우트와 메뉴를 이 키로 묶는다 */
const MENU = 'example-ordered';

/**
 * 관리자 라우트. 모든 라우트는 제목을 선언한다(이동할 때 `<title>`이 되고 초점이 `<h1>`으로 간다).
 * `menu`를 적으면 그 메뉴의 조회 권한이 없는 사람에게는 화면 대신 "접근 권한 없음"이 나온다.
 */
export const exampleOrderedAdminRoutes: AdminRoute[] = [
  {
    path: EXAMPLE_ORDERED_PATH,
    page: ExampleOrderedAdminListPage,
    title: i18n.text('site.example-ordered.title'),
    menu: MENU,
  },
  {
    path: EXAMPLE_ORDERED_NEW_PATH,
    page: ExampleOrderedAdminEditPage,
    title: i18n.text('site.example-ordered.new'),
    menu: MENU,
  },
  {
    path: `${EXAMPLE_ORDERED_PATH}/:id`,
    page: ExampleOrderedAdminEditPage,
    title: i18n.text('site.example-ordered.edit'),
    menu: MENU,
  },
];

/** 관리자 메뉴 항목. `menu`를 적으면 이름·구역·순서는 서버의 메뉴 등록을 따른다 */
export const exampleOrderedAdminNav: AdminNavItem[] = [
  { to: EXAMPLE_ORDERED_PATH, label: i18n.text('site.example-ordered.menu'), menu: MENU },
];

/**
 * 기능의 관리자 쪽. KASL Vite 플러그인이 만든 관리자 진입 파일이 이 파일의 `default`를 기능 폴더 이름으로 찾아 등록한다.
 * 공개 번들은 이 파일에 닿지 않는다.
 */
export default defineFeatureAdmin({
  nav: exampleOrderedAdminNav,
  routes: exampleOrderedAdminRoutes,
});
