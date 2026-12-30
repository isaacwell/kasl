import {
  type MemberSectionProps,
  type PublicRoute,
  defineFeature,
  lazyPage,
} from '@isaacwell/kasl/site';
import { Loading } from '@isaacwell/kasl/site-ui';
import { i18n } from '../../i18n.ts';
import {
  MEMBER_POSTS_PATH,
  MEMBER_POST_EDIT_PATH,
  MEMBER_POST_PATH,
  MEMBER_POST_WRITE_PATH,
} from './api.ts';

/*
 * 회원 글 견본의 공개 진입 파일: **회원만 보는 콘텐츠**의 견본이다 (`docs/recipes/modules.md` "회원만 보는 콘텐츠").
 * 목록, 글 하나, 글 쓰기, 글 수정이 저마다 화면이다. 관리자 화면은 없다(신고 처리는 신고 모듈의 관리자 화면이 한다).
 */

// 화면의 코드는 그 화면을 열 때 받는다(`docs/recipes/public-screen.md` "화면을 열 때 코드 받기"). 회원만 보는 화면이라 방문자 대부분은
// 열지 않고, 회원·신고 모듈의 화면 부품과 문구를 함께 데려와 정적으로 가져오면 첫 화면이 받는 파일이 크게 는다
const ListPage = lazyPage(
  async () => (await import('./MemberPostPages.tsx')).MemberPostListPage,
  Loading,
);
const DetailPage = lazyPage(
  async () => (await import('./MemberPostPages.tsx')).MemberPostDetailPage,
  Loading,
);
const WritePage = lazyPage(
  async () => (await import('./MemberPostWritePages.tsx')).MemberPostWritePage,
  Loading,
);
const EditPage = lazyPage(
  async () => (await import('./MemberPostWritePages.tsx')).MemberPostEditPage,
  Loading,
);

/**
 * 공개 라우트. 주소는 백엔드 `MemberPostFeature`의 `MemberOnlyPages.of(…)`와 같은 글자다.
 * `render: 'server'`지만 서버는 내용 없는 HTML 템플릿만 내준다(첫 HTML과 sitemap에 글이 나가지 않는다). 그래서 제목도 글의 제목이 아니라
 * 고정 문구다: 글의 제목은 로그인한 회원의 화면에서만 `<h1>`로 보인다.
 */
export const memberPostRoutes: PublicRoute[] = [
  {
    path: MEMBER_POSTS_PATH,
    page: ListPage,
    render: 'server',
    title: i18n.text('site.member-post.title'),
  },
  {
    path: MEMBER_POST_WRITE_PATH,
    page: WritePage,
    render: 'server',
    title: i18n.text('site.member-post.write.title'),
  },
  {
    path: MEMBER_POST_EDIT_PATH,
    page: EditPage,
    render: 'server',
    title: i18n.text('site.member-post.edit.title'),
  },
  {
    path: MEMBER_POST_PATH,
    page: DetailPage,
    render: 'server',
    title: i18n.text('site.member-post.detail.title'),
  },
];

export { MEMBER_POSTS_PATH } from './api.ts';

/** 사이트 선언(`src/site.ts`의 `features`)에 넣는 기능의 공개 쪽 */
export default defineFeature({
  id: 'member-post',
  routes: memberPostRoutes,
  // 회원의 내 정보에 더하는 구역. 제목과 저장한 결과를 알리는 자리는 내 정보 화면이 그린다
  memberSections: [
    {
      id: 'member-post-notice',
      tab: 'records',
      title: i18n.text('site.member-post.notice.title'),
      component: lazyPage<MemberSectionProps>(
        async () => (await import('./MemberPostNotice.tsx')).MemberPostNotice,
      ),
    },
  ],
});
