import { defineFeature } from '@isaacwell/kasl/site';
import { type PublicRoute, dataTitle } from '@isaacwell/kasl/site';
import { i18n } from '../../i18n.ts';
import {
  EXAMPLE_POSTS_PATH,
  EXAMPLE_POST_PATH,
  EXAMPLE_POST_TAGS_PATH,
  EXAMPLE_POST_TAG_PATH,
  examplePostTagUrl,
  examplePostUrl,
} from './api.ts';
import { ExamplePostDetailPage } from './ExamplePostDetailPage.tsx';
import { ExamplePostListPage } from './ExamplePostListPage.tsx';
import { ExamplePostTagPage, ExamplePostTagsPage } from './ExamplePostTagPages.tsx';
import type { ExamplePostTagPage as TagPageData, ExamplePostView } from './types.ts';

/*
 * 견본 게시물의 공개 진입 파일. 공개 라우트와, 관리자 미리보기가 쓸 공개 상세 부품을 내보낸다.
 * 관리자 쪽(라우트, 메뉴)은 `./admin/index.ts`에 있다. 이 파일은 `admin/` 아래를 가져오지 않는다.
 */

/**
 * 공개 라우트. 주소는 백엔드 `ExamplePostPublicPages`의 패턴과 같은 글자여야 한다(앱이 시작할 때 대조한다).
 * 관리자가 쓰는 글이라 `render: 'server'`다: 요청할 때 서버가 DB 데이터로 첫 HTML을 채운다.
 */
export const examplePostRoutes: PublicRoute[] = [
  {
    path: EXAMPLE_POSTS_PATH,
    page: ExamplePostListPage,
    render: 'server',
    title: i18n.text('site.example-post.title'),
  },
  {
    path: EXAMPLE_POST_PATH,
    page: ExamplePostDetailPage,
    render: 'server',
    // 글의 제목이 탭 제목이다. 화면의 조회와 같은 API 주소라 한 번만 부른다
    title: dataTitle<ExamplePostView>({
      api: (params) => examplePostUrl(params['id']),
      from: (post) => post.title,
    }),
  },
  // 태그 목록과 태그별 목록. 서버가 noindex로 내고 sitemap에 넣지 않는다
  {
    path: EXAMPLE_POST_TAGS_PATH,
    page: ExamplePostTagsPage,
    render: 'server',
    title: i18n.text('site.example-post.tags.title'),
  },
  {
    path: EXAMPLE_POST_TAG_PATH,
    page: ExamplePostTagPage,
    render: 'server',
    title: dataTitle<TagPageData>({
      api: (params) => examplePostTagUrl(params['tag'] ?? '', 1),
      from: (data, locale) => i18n.t(locale, 'site.example-post.tag.title', { tag: data.tag }),
    }),
  },
];

/** 관리자 미리보기가 그리는 공개 상세 부품 */
export { ExamplePostArticle } from './ExamplePostArticle.tsx';
/** 관리자 목록의 "행사 날짜" 열이 그리는 부품 */
export { ExamplePostEventDates } from './ExamplePostEvent.tsx';

/** 사이트 선언(`src/site.ts`의 `features`)에 넣는 기능의 공개 쪽 */
export default defineFeature({ id: 'example-post', routes: examplePostRoutes });
