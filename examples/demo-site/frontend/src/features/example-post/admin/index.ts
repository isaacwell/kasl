import { defineFeatureAdmin } from '@isaacwell/kasl/site/admin';
import type { AdminNavItem, AdminRoute, TranslationType } from '@isaacwell/kasl/admin';
import { dataTitle } from '@isaacwell/kasl/site';
import { i18n } from '../../../i18n.ts';
import type { ExamplePostView } from '../types.ts';
import {
  EXAMPLE_POSTS_PATH,
  EXAMPLE_POST_NEW_PATH,
  examplePostPath,
  examplePostPreviewUrl,
} from './api.ts';
import { ExamplePostAdminEditPage } from './ExamplePostAdminEditPage.tsx';
import { ExamplePostAdminListPage } from './ExamplePostAdminListPage.tsx';
import { ExamplePostPreviewPage } from './ExamplePostPreviewPage.tsx';

/** 서버에 등록한 메뉴 키 (`ExamplePostFeature.TYPE`). 라우트와 메뉴를 이 키로 묶는다 */
const MENU = 'example-post';

/**
 * 관리자 라우트. 모든 라우트는 제목을 선언한다(이동할 때 `<title>`이 되고 초점이 `<h1>`으로 간다).
 * `menu`를 적으면 그 메뉴의 조회 권한이 없는 사람에게는 화면 대신 "접근 권한 없음"이 나온다.
 */
export const examplePostAdminRoutes: AdminRoute[] = [
  {
    path: EXAMPLE_POSTS_PATH,
    page: ExamplePostAdminListPage,
    title: i18n.text('site.example-post.title'),
    menu: MENU,
  },
  {
    path: EXAMPLE_POST_NEW_PATH,
    page: ExamplePostAdminEditPage,
    title: i18n.text('site.example-post.new'),
    menu: MENU,
  },
  {
    path: `${EXAMPLE_POSTS_PATH}/:id`,
    page: ExamplePostAdminEditPage,
    title: i18n.text('site.example-post.edit'),
    menu: MENU,
  },
  {
    // 미리보기의 제목은 글의 제목이다(화면의 <h1>과 같다). 화면의 조회와 같은 주소라 한 번만 부른다
    path: '/preview/example-post/:id',
    page: ExamplePostPreviewPage,
    title: dataTitle<ExamplePostView>({
      api: (params) => examplePostPreviewUrl(Number(params['id'])),
      from: (post, locale) => i18n.t(locale, 'site.example-post.previewOf', { title: post.title }),
    }),
    menu: MENU,
  },
];

/**
 * "번역 만들기"가 아는 종류 (`docs/recipes/admin-screen.md` "AI 모듈과 번역"). 종류 이름은 백엔드의 콘텐츠 종류 이름과 같다.
 * 관리자 진입 파일이 `createAdminApp({ translations })`에 넘긴다.
 */
export const examplePostTranslation: TranslationType = {
  type: MENU,
  label: i18n.text('site.example-post.kind'),
  editPath: examplePostPath,
};

/** 관리자 메뉴 항목. `menu`를 적으면 이름·구역·순서는 서버의 메뉴 등록을 따른다 */
export const examplePostAdminNav: AdminNavItem[] = [
  { to: EXAMPLE_POSTS_PATH, label: i18n.text('site.example-post.menu'), menu: MENU },
];

/**
 * 기능의 관리자 쪽. KASL Vite 플러그인이 만든 관리자 진입 파일이 이 파일의 `default`를 기능 폴더 이름으로 찾아 등록한다.
 * 공개 번들은 이 파일에 닿지 않는다.
 */
export default defineFeatureAdmin({
  nav: examplePostAdminNav,
  routes: examplePostAdminRoutes,
  translations: [examplePostTranslation],
});
