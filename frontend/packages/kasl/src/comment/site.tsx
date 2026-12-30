import type { ContentEndProps, SiteModule } from '../site/define.ts';
import { lazyPage } from '../site/lazy-page.tsx';
import {
  alertClass,
  checkClass,
  dialogClassNames,
  fieldClassNames,
  noticeBoxClass,
  selectClassNames,
  sharedPageClassNames,
  successClass,
} from '../site-ui/classes.ts';
import {
  Loading,
  primaryButtonClass,
  dangerButtonClass,
  inputClass,
  linkClass,
  subtleButtonClass,
} from '../site-ui/parts.tsx';
import { PAGINATION_CLASS_NAMES } from '../ui/pagination.tsx';
import { CommentsLoading } from './CommentsLoading.tsx';
import type { CommentClassNames } from './parts.tsx';
import { createCommentRoutes } from './routes.tsx';

/*
 * `@isaacwell/kasl/comment/site`: 댓글(선택 모듈 `kasl-comment`)의 사이트 묶음.
 * `defineSite({ modules: [comment()] })`로 넣으면 글 상세의 본문 뒤 자리(`<ContentEnd>`, 기본 게시판의 글 상세가 둔다)에 댓글이 붙고,
 * 메일의 링크로 여는 화면(`/comment-delete`, `/comment-email-remove`, `/comment-notice-off`, `/comment-post-notice-off`)과 회원 내 정보의 "내가 작성한 댓글"·"댓글 알림"이 더해진다.
 * 사이트 기능의 상세 화면은 `<Comments target={{ type, id }} />`(`@isaacwell/kasl/comment`)를 직접 두어도 된다.
 * 회원만 보는 콘텐츠인지는 화면에 적지 않는다: 댓글이 백엔드의 공개 범위(콘텐츠 종류의 `membersOnly(…)`, 신고 대상의 `visibility()`)를
 * 첫 HTML로 받아 회원 영역의 API를 고른다.
 * 관리자 화면(댓글, 댓글 설정)은 관리자 진입 파일이 `@isaacwell/kasl/comment/admin`에서 불러온다. 백엔드에 `kasl-comment` 의존성이 함께 있어야 한다.
 */

/** 댓글의 기본 모양 */
export const commentClassNames: CommentClassNames = {
  ...sharedPageClassNames,
  root: 'border-line mt-12 flex max-w-prose flex-col gap-4 border-t pt-8',
  title: 'text-2xl font-bold',
  // 메일의 링크로 여는 화면은 다른 페이지와 같은 제목 모양이고, 글 아래의 댓글과 달리 위에 선을 긋지 않는다
  page: 'flex max-w-prose flex-col gap-4',
  pageTitle: sharedPageClassNames.title,
  count: 'text-text-muted font-normal',
  lead: 'text-text-muted',
  list: 'flex flex-col gap-4',
  item: 'flex flex-col gap-3',
  article: 'border-line rounded-card flex flex-col gap-2 border p-4',
  header: 'flex flex-wrap items-center gap-x-2 gap-y-1',
  author: 'font-bold',
  // 작성자 종류는 색이 아니라 글자로 알린다 (KWCAG 5.4.1)
  tag: 'border-line rounded-control border px-1 text-sm',
  time: 'text-text-muted text-sm',
  body: 'leading-relaxed',
  footer: 'flex flex-wrap gap-2',
  // 누르는 요소는 24px 이상 (KWCAG 6.1.3). 이름이 긴 버튼("…에 쓴 댓글 삭제")은 좁은 화면에서 줄을 바꿔 줄 밖으로 나가지 않는다
  // (기본 버튼은 줄어들지 않는다: `shrink-0`)
  actionButton: `${subtleButtonClass} max-w-full`,
  // 내 댓글 관리(고치기·지우기)는 작성자 줄의 끝(오른쪽)으로 민다. 좁은 화면에서는 다음 줄로 내려간다
  ownActions: 'ms-auto flex flex-wrap gap-2',
  actionName: 'font-bold',
  replies: 'border-line ms-6 flex flex-col gap-3 border-s ps-4',
  placeholder: 'text-text-muted italic',
  // 칸 배치는 관리자 폼과 같다: 도움말은 `--text-help` 토큰, 글자 수는 도움말 줄 오른쪽
  ...fieldClassNames,
  input: inputClass,
  ...selectClassNames,
  textarea: `${inputClass} min-h-32`,
  checkRow: 'flex min-h-10 items-center gap-2',
  // 직접 그린 모양과 마우스를 올렸을 때의 바탕을 쓴다
  checkbox: checkClass,
  checkLabel: 'py-2',
  fieldset: 'border-line rounded-card flex flex-col gap-3 border p-4',
  legend: 'px-1 font-bold',
  // 글자를 200%로 키운 좁은 화면에서 버튼이 화면 밖으로 나가지 않고 줄을 바꾼다 (WCAG 1.4.4)
  button: `${primaryButtonClass} max-w-full`,
  secondaryButton: `${subtleButtonClass} max-w-full`,
  dangerButton: dangerButtonClass,
  actions: 'flex flex-wrap items-center gap-x-4 gap-y-2',
  link: `${linkClass} inline-flex min-h-10 items-center`,
  notice: noticeBoxClass,
  status: successClass,
  alert: alertClass,
  section: 'border-line flex flex-col gap-4 border-t pt-4',
  sectionTitle: 'text-xl font-bold',
  ...dialogClassNames,
  pagination: { ...PAGINATION_CLASS_NAMES, nav: 'mt-4' },
};

/** `comment()`의 옵션 */
export interface CommentSiteOptions {
  classNames?: CommentClassNames;
}

/** 댓글 모듈의 사이트 묶음 */
export function comment(options: CommentSiteOptions = {}): SiteModule {
  const classNames = options.classNames ?? commentClassNames;
  // 댓글이 있는 글과 내 정보를 열 때 받는다: 다른 화면만 보는 방문자는 댓글의 코드와 문구를 받지 않는다
  const ContentEndComments = lazyPage<ContentEndProps>(
    async () => {
      const { Comments } = await import('./Comments.tsx');
      return ({ type, id }) => <Comments target={{ type, id }} classNames={classNames} />;
    },
    () => <CommentsLoading classNames={classNames} />,
    () => <CommentsLoading classNames={classNames} failed />,
  );
  const MemberCommentSettings = lazyPage(
    async () => {
      const [{ MyComments }, { CommentNoticeSettings }] = await Promise.all([
        import('./MyComments.tsx'),
        import('./NoticeSettings.tsx'),
      ]);
      return () => (
        <>
          <MyComments classNames={classNames} />
          <CommentNoticeSettings classNames={classNames} />
        </>
      );
    },
    undefined,
    () => <CommentsLoading classNames={classNames} failed />,
  );
  return {
    id: 'comment',
    routes: createCommentRoutes({ classNames, loading: Loading }),
    layout: { contentEnd: ContentEndComments, memberSections: MemberCommentSettings },
  };
}
