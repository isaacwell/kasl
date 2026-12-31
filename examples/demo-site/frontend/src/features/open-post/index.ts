import { type PublicRoute, dataTitle, defineFeature, lazyPage } from '@isaacwell/kasl/site';
import { Loading } from '@isaacwell/kasl/site-ui';
import { i18n } from '../../i18n.ts';
import {
  MY_OPEN_POSTS_PATH,
  MY_OPEN_POST_PATH,
  OPEN_POSTS_PATH,
  OPEN_POST_EDIT_PATH,
  OPEN_POST_PATH,
  OPEN_POST_WRITE_PATH,
  type OpenPostDetail,
  publicOpenPostUrl,
} from './api.ts';

/*
 * 회원 이야기 견본의 공개 진입 파일: **비회원에게 공개하는 회원 글**의 견본이다 (`docs/recipes/member-writing.md` "비회원에게 공개하는 회원 글").
 * 목록과 상세는 누구나 열람하고, 등록·내 글·수정은 회원 전용 화면이다. 관리자 화면은 없다(신고 처리는 신고 모듈의 관리자 화면이 한다).
 */

// 화면의 코드는 그 화면을 열 때 받는다: 신고·회원 모듈의 부품과 문구를 함께 가져오므로 첫 화면이 받는 파일에 포함하지 않는다
const ListPage = lazyPage(
  async () => (await import('./OpenPostPages.tsx')).OpenPostListPage,
  Loading,
);
const DetailPage = lazyPage(
  async () => (await import('./OpenPostPages.tsx')).OpenPostDetailPage,
  Loading,
);
const MineListPage = lazyPage(
  async () => (await import('./OpenPostMinePages.tsx')).MyOpenPostListPage,
  Loading,
);
const MinePage = lazyPage(
  async () => (await import('./OpenPostMinePages.tsx')).MyOpenPostPage,
  Loading,
);
const WritePage = lazyPage(
  async () => (await import('./OpenPostWritePages.tsx')).OpenPostWritePage,
  Loading,
);
const EditPage = lazyPage(
  async () => (await import('./OpenPostWritePages.tsx')).OpenPostEditPage,
  Loading,
);

/**
 * 공개 라우트. 목록과 상세는 서버가 글을 첫 HTML에 넣는다. 회원 전용 화면 네 개는 서버가 내용 없는 HTML 템플릿만 제공하므로 제목이
 * 고정 문구다. `/open-posts/new`와 `/open-posts/mine`은 상세(`/open-posts/:id`)보다 앞에 둔다
 */
export const openPostRoutes: PublicRoute[] = [
  {
    path: OPEN_POSTS_PATH,
    page: ListPage,
    render: 'server',
    title: i18n.text('site.open-post.title'),
  },
  {
    path: OPEN_POST_WRITE_PATH,
    page: WritePage,
    render: 'server',
    title: i18n.text('site.open-post.write.title'),
  },
  {
    path: MY_OPEN_POSTS_PATH,
    page: MineListPage,
    render: 'server',
    title: i18n.text('site.open-post.mine.title'),
  },
  {
    path: OPEN_POST_EDIT_PATH,
    page: EditPage,
    render: 'server',
    title: i18n.text('site.open-post.edit.title'),
  },
  {
    path: MY_OPEN_POST_PATH,
    page: MinePage,
    render: 'server',
    title: i18n.text('site.open-post.mine.detail'),
  },
  {
    path: OPEN_POST_PATH,
    page: DetailPage,
    render: 'server',
    // 숨긴 글이면 서버의 첫 HTML과 같은 문구다. 화면의 조회와 같은 API 주소라 한 번만 호출한다
    title: dataTitle<OpenPostDetail>({
      api: (params) => publicOpenPostUrl(params['id']),
      from: (post, locale) =>
        post.title ??
        i18n.t(
          locale,
          post.measure === 'REMOVED' ? 'site.open-post.removed' : 'site.open-post.hidden',
        ),
    }),
  },
];

export { OPEN_POSTS_PATH } from './api.ts';

/** 사이트 선언(`src/site.ts`의 `features`)에 넣는 기능의 공개 쪽 */
export default defineFeature({ id: 'open-post', routes: openPostRoutes });
