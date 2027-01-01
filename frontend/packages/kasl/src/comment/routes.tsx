import type { PublicRoute } from '../routing/routes.ts';
import { lazyPage } from '../site/lazy-page.tsx';
import {
  COMMENT_DELETE_PATH,
  COMMENT_EMAIL_REMOVE_PATH,
  COMMENT_NOTICE_OFF_PATH,
  COMMENT_POST_NOTICE_OFF_PATH,
} from './api.ts';
import { commentShellI18n } from './messages/shell.ts';
import type { CommentPagesOptions } from './pages.tsx';

/** 주소 → 문구 묶음(`kasl.comment.<이름>.*`). 화면은 `pages.tsx`가 같은 이름으로 고른다 */
const PAGES = [
  [COMMENT_DELETE_PATH, 'deletePage'],
  [COMMENT_EMAIL_REMOVE_PATH, 'emailRemove'],
  [COMMENT_NOTICE_OFF_PATH, 'noticeOff'],
  [COMMENT_POST_NOTICE_OFF_PATH, 'postNoticeOff'],
] as const;

/** 링크로 여는 댓글 화면의 라우트(프리렌더, 내용은 화면이 그린다) */
export function createCommentRoutes(options: CommentPagesOptions): PublicRoute[] {
  return PAGES.map(([path, text]) => ({
    path,
    page: lazyPage(async () => {
      const { COMMENT_LINK_PAGES } = await import('./pages.tsx');
      const Page = COMMENT_LINK_PAGES[text];
      return () => <Page {...options} />;
    }, options.loading),
    render: 'prerender',
    title: commentShellI18n.text(`kasl.comment.${text}.title`),
    description: commentShellI18n.text(`kasl.comment.${text}.lead`),
    noindex: true,
  }));
}
