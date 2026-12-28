import { defineFeature } from '@isaacwell/kasl/site';
import type { PublicRoute } from '@isaacwell/kasl/site';
import { i18n } from '../../i18n.ts';
import {
  MEMBER_POSTS_PATH,
  MEMBER_POST_EDIT_PATH,
  MEMBER_POST_PATH,
  MEMBER_POST_WRITE_PATH,
} from './api.ts';
import { MemberPostDetailPage, MemberPostListPage } from './MemberPostPages.tsx';
import { MemberPostEditPage, MemberPostWritePage } from './MemberPostWritePages.tsx';

/*
 * 회원 글 견본의 공개 진입 파일: **회원만 보는 콘텐츠**의 견본이다 (`docs/recipes/modules.md` "회원만 보는 콘텐츠").
 * 목록, 글 하나, 글 쓰기, 글 수정이 저마다 화면이다. 관리자 화면은 없다(신고 처리는 신고 모듈의 관리자 화면이 한다).
 */

/**
 * 공개 라우트. 주소는 백엔드 `MemberPostFeature`의 `MemberOnlyPages.of(…)`와 같은 글자다.
 * `render: 'server'`지만 서버는 내용 없는 HTML 템플릿만 내준다(첫 HTML과 sitemap에 글이 나가지 않는다). 그래서 제목도 글의 제목이 아니라
 * 고정 문구다: 글의 제목은 로그인한 회원의 화면에서만 `<h1>`로 보인다.
 */
export const memberPostRoutes: PublicRoute[] = [
  {
    path: MEMBER_POSTS_PATH,
    page: MemberPostListPage,
    render: 'server',
    title: i18n.text('site.member-post.title'),
  },
  {
    path: MEMBER_POST_WRITE_PATH,
    page: MemberPostWritePage,
    render: 'server',
    title: i18n.text('site.member-post.write.title'),
  },
  {
    path: MEMBER_POST_EDIT_PATH,
    page: MemberPostEditPage,
    render: 'server',
    title: i18n.text('site.member-post.edit.title'),
  },
  {
    path: MEMBER_POST_PATH,
    page: MemberPostDetailPage,
    render: 'server',
    title: i18n.text('site.member-post.detail.title'),
  },
];

export { MEMBER_POSTS_PATH } from './api.ts';

/** 사이트 선언(`src/site.ts`의 `features`)에 넣는 기능의 공개 쪽 */
export default defineFeature({ id: 'member-post', routes: memberPostRoutes });
