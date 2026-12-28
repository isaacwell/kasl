import { defineFeatureAdmin } from '@isaacwell/kasl/site/admin';
import type { AdminNavItem, AdminRoute } from '@isaacwell/kasl/admin';
import { i18n } from '../../../i18n.ts';
import { EXAMPLE_PAGE_PATH } from './api.ts';
import { ExamplePageAdminEditPage } from './ExamplePageAdminEditPage.tsx';

/** 서버에 등록한 메뉴 키 (`ExamplePageFeature.TYPE`). 라우트와 메뉴를 이 키로 묶는다 */
const MENU = 'example-page';

/** 관리자 라우트. 레코드가 하나라 화면도 하나다(언어판은 화면 안의 탭) */
export const examplePageAdminRoutes: AdminRoute[] = [
  {
    path: EXAMPLE_PAGE_PATH,
    page: ExamplePageAdminEditPage,
    title: i18n.text('site.example-page.title'),
    menu: MENU,
  },
];

/** 관리자 메뉴 항목. `menu`를 적으면 이름·구역·순서는 서버의 메뉴 등록을 따른다 */
export const examplePageAdminNav: AdminNavItem[] = [
  { to: EXAMPLE_PAGE_PATH, label: i18n.text('site.example-page.menu'), menu: MENU },
];

/**
 * 기능의 관리자 쪽. KASL Vite 플러그인이 만든 관리자 진입 파일이 이 파일의 `default`를 기능 폴더 이름으로 찾아 등록한다.
 * 공개 번들은 이 파일에 닿지 않는다.
 */
export default defineFeatureAdmin({ nav: examplePageAdminNav, routes: examplePageAdminRoutes });
