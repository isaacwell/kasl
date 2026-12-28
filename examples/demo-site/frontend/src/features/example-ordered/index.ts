import { defineFeature } from '@isaacwell/kasl/site';
import type { PublicRoute } from '@isaacwell/kasl/site';
import { i18n } from '../../i18n.ts';
import { EXAMPLE_ORDERED_PATH } from './api.ts';
import { ExampleOrderedListPage } from './ExampleOrderedListPage.tsx';

/*
 * 견본 정렬 목록의 공개 진입 파일. 관리자 쪽은 `./admin/index.ts`에 있다.
 * 주소는 백엔드 `ExampleOrderedPublicPages`의 패턴과 같은 글자다.
 */
export const exampleOrderedRoutes: PublicRoute[] = [
  {
    path: EXAMPLE_ORDERED_PATH,
    page: ExampleOrderedListPage,
    render: 'server',
    title: i18n.text('site.example-ordered.title'),
  },
];

/** 사이트 선언(`src/site.ts`의 `features`)에 넣는 기능의 공개 쪽 */
export default defineFeature({ id: 'example-ordered', routes: exampleOrderedRoutes });
