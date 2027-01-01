import { createAdminApp } from '../src/admin/index.ts';
import { setFirstLoadsDeadlineForTests } from '../src/api/first-loads.ts';
import { createAiAdmin } from '../src/ai/admin/index.ts';
import { createBoardAdmin } from '../src/board/admin/index.ts';
import { createCommentAdmin } from '../src/comment/admin/index.ts';
import { createCommerceAdmin } from '../src/commerce/admin/index.ts';
import { createMemberAdmin } from '../src/member/admin/index.ts';
import { createModerationAdmin } from '../src/moderation/admin/index.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { mergeExtensions } from '../src/site/admin/index.ts';
import { ADMIN_CONTRAST_STORAGE_KEY, CONTRAST_ATTRIBUTE } from '../src/theme/inline-scripts.ts';
import { applyThemeChoice, readThemeChoice } from '../src/theme/theme.ts';
import { ContentGuide, ContentPreview } from './ContentGuide.tsx';
import { ComponentsPage } from './components/ComponentsPage.tsx';
import { DataSubjectGuide } from './DataSubjectGuide.tsx';
import { EditorGuide } from './EditorGuide.tsx';
import { memberSectionSample } from './MemberSectionSample.tsx';
import { StyleGuide } from './StyleGuide.tsx';

/** 메뉴의 "사이트 기능" 구역과 페이지 이동(제목·초점)을 보기 위한 견본 화면 */
function SamplePage() {
  return (
    <>
      <PageHeading className="text-2xl font-bold">공지 관리</PageHeading>
      <p className="mt-4">사이트 기능 화면의 자리입니다.</p>
    </>
  );
}

// 기본 게시판(선택 모듈)의 관리자 화면. 사이트의 관리자 진입 파일이 하는 것과 같은 등록이다
const board = createBoardAdmin({ locales: ['ko', 'en'] });
// 회원 모듈(선택 모듈)의 관리자 화면: 회원 관리, 유출 통지
const member = createMemberAdmin({ locales: ['ko', 'en'] });
// 신고 모듈(선택 모듈, 회원·댓글 모듈이 데려온다)의 관리자 화면: 신고 처리
const moderation = createModerationAdmin();
// 댓글 모듈(선택 모듈)의 관리자 화면: 댓글 관리, 댓글 설정
const comment = createCommentAdmin();
// 주문·결제 모듈(선택 모듈)의 관리자 화면. 가짜 서버의 메뉴에는 없고, 화면 E2E(`commerce-admin.spec.ts`)가 메뉴와 응답을 정한다
const commerce = createCommerceAdmin();
// AI 모듈(선택 모듈)의 관리자 화면과 코어 화면에 끼우는 부품. 가짜 서버의 처음 상태는 AI가 꺼져 있어 아무것도 보이지 않는다
const ai = createAiAdmin();

// 운영에서는 <head>의 인라인 스크립트가 하는 일이다(테마와 "선명하게")
applyThemeChoice('admin', readThemeChoice('admin'));
if (localStorage.getItem(ADMIN_CONTRAST_STORAGE_KEY) === 'more') {
  document.documentElement.setAttribute(CONTRAST_ATTRIBUTE, 'more');
}

// 화면 E2E가 늦은 응답을 붙잡는 동안 화면의 기다림 기한(4초)이 지나지 않게 길게 둔다(`e2e/late-responses.spec.ts`).
// 이 견본 앱만 읽는다. 사이트의 관리자 앱은 기한을 바꾸는 길이 없다
const e2eDeadline = Number(localStorage.getItem('kasl-e2e-first-loads-deadline-ms') ?? '');
if (Number.isSafeInteger(e2eDeadline) && e2eDeadline > 0)
  setFirstLoadsDeadlineForTests(e2eDeadline);

createAdminApp({
  siteName: '데모문화재단',
  dashboard: StyleGuide,
  // 팝업존의 새 공지에서 언어를 고르는 칸을 보려고 언어를 둘로 둔다
  locales: ['ko', 'en'],
  nav: [
    { to: '/editor', label: '본문 에디터' },
    { to: '/content', label: '콘텐츠 부품' },
    { to: '/components', label: '기본 UI 부품' },
    // 메뉴 키를 적은 항목은 가짜 API(`fake-api.ts`)가 준 메뉴·권한에 따라 보인다
    { to: '/notices', label: '공지 관리', menu: 'notice' },
    { to: '/events', label: '행사 신청 관리', menu: 'event' },
    ...board.nav,
    ...member.nav,
    ...moderation.nav,
    ...comment.nav,
    ...commerce.nav,
    ...ai.nav,
  ],
  routes: [
    { path: '/editor', page: EditorGuide, title: '본문 에디터' },
    { path: '/content', page: ContentGuide, title: '콘텐츠 부품' },
    { path: '/content/preview/:id', page: ContentPreview, title: '미리 보기' },
    { path: '/components', page: ComponentsPage, title: '기본 UI 부품' },
    // 정보주체 찾기 부품의 견본. 메뉴에는 두지 않는다(다른 화면 테스트의 메뉴 목록이 바뀌지 않게)
    { path: '/data-subject-picker', page: DataSubjectGuide, title: '정보주체 찾기 부품' },
    { path: '/notices', page: SamplePage, title: '공지 관리', menu: 'notice' },
    { path: '/events', page: SamplePage, title: '행사 신청 관리', menu: 'event' },
    ...board.routes,
    ...member.routes,
    ...moderation.routes,
    ...comment.routes,
    ...commerce.routes,
    ...ai.routes,
  ],
  // 사이트 앱(`createSiteAdminApp`)처럼 모듈의 부품을 합친다: AI, 게시판 편집의 댓글 요약, 사이트 설정의 저작권 수령인
  extensions: {
    ...mergeExtensions([
      ai.extensions,
      comment.extensions,
      commerce.extensions,
      moderation.extensions,
    ]),
    // 사이트의 기능이 회원 상세에 더하는 구역의 자리
    memberDetailSections: [memberSectionSample],
  },
  // "번역 만들기"가 아는 종류: 게시글
  translations: board.translations,
}).mount();
