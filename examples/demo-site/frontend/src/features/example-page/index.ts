import { defineFeature } from '@isaacwell/kasl/site';
import { type PublicRoute, dataTitle } from '@isaacwell/kasl/site';
import { EXAMPLE_PAGE_PATH, EXAMPLE_PAGE_URL } from './api.ts';
import { ExamplePagePage } from './ExamplePagePage.tsx';
import type { ExamplePageView } from './types.ts';

/*
 * 견본 페이지의 공개 진입 파일. 관리자 쪽은 `./admin/index.ts`에 있다.
 * 주소는 백엔드 `ExamplePagePublicPages`의 패턴과 같은 글자다.
 */
export const examplePageRoutes: PublicRoute[] = [
  {
    path: EXAMPLE_PAGE_PATH,
    page: ExamplePagePage,
    render: 'server',
    // 관리자가 정한 제목이 탭 제목이다 (서버의 첫 HTML과 같다)
    title: dataTitle<ExamplePageView>({
      api: () => EXAMPLE_PAGE_URL,
      from: (page) => page.title,
    }),
  },
];

/** 사이트 선언(`src/site.ts`의 `features`)에 넣는 기능의 공개 쪽 */
export default defineFeature({ id: 'example-page', routes: examplePageRoutes });
