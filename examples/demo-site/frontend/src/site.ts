import { ai } from '@isaacwell/kasl/ai/site';
import { board } from '@isaacwell/kasl/board/site';
import { comment } from '@isaacwell/kasl/comment/site';
import { commerce } from '@isaacwell/kasl/commerce/site';
import { member } from '@isaacwell/kasl/member/site';
import { moderation } from '@isaacwell/kasl/moderation/site';
import { defineSite, lazyPage } from '@isaacwell/kasl/site';
import { Loading } from '@isaacwell/kasl/site-ui';
import clubGrade from './features/club-grade/index.ts';
import estimateSheet from './features/estimate-sheet/index.ts';
import examplePage from './features/example-page/index.ts';
import exampleOrdered from './features/example-ordered/index.ts';
import examplePost from './features/example-post/index.ts';
import memberPost from './features/member-post/index.ts';
import openPost from './features/open-post/index.ts';
import shop, { SHOP_PATH, shopTitles } from './features/shop/index.ts';
import { i18n } from './i18n.ts';
import { DEV_IDENTITY_PROVIDER, devVerifyIdentity } from './member/dev-identity.tsx';
import { DemoAboutPage } from './pages/about/DemoAboutPage.tsx';
import { AssistantPage } from './pages/assistant/AssistantPage.tsx';
import { HistoryPage } from './pages/history/HistoryPage.tsx';
import { HomePage } from './pages/home/HomePage.tsx';

/**
 * 만 14세 미만 가입에서 아동의 정보를 받기 전에 아동에게 알릴 사이트의 이름과 연락처(`GuardianNotice`).
 * 데모의 백엔드는 `kasl.member.under-14: guardian-consent`이고, 보호자의 휴대폰 본인인증은 개발 환경에만 있는
 * 테스트용 업체 연동이 한다(`verifyIdentity`가 여는 가짜 인증 창). 운영 환경의 백엔드에는 업체 연동이 없어
 * 가입 화면이 만 14세 미만 가입을 받을 수 없다고 안내한다. 실제 사이트는 업체의 인증 창을 여는 함수를 넘긴다.
 */
const guardianNotice = { siteName: i18n.text('site.name'), contact: 'privacy@example.org' };

/** 본인인증 업체의 화면 이름. 업체 이름(`dev-test`)이 그대로 보이지 않게 한다. */
const identityLabels = { [DEV_IDENTITY_PROVIDER]: i18n.text('site.devIdentity.provider') };

/**
 * 판매하는 사이트로 빌드하는지(`vite.config.ts`가 정하고, 백엔드의 프로필 `selling`과 함께 전환한다). 데모는 판매하지 않는 사이트가
 * 기본이라 주문·결제 모듈과 상점을 이때만 넣는다. 실제 사이트는 전환하지 않고 `commerce()`를 `modules`에 바로 넣는다.
 */
const selling = import.meta.env['VITE_DEMO_SELLING'] === 'true';

/**
 * 데모 사이트의 선언. 진입 HTML·진입 파일·배치·기본 페이지(404, 스타일 가이드)는 KASL이 주고, 사이트는 여기에
 * 쓰는 모듈·기능·고정 페이지·메뉴·푸터만 적는다. 배치는 `src/ui/SiteLayout.tsx`에서 기본 배치를 감싼다(wrap의 견본).
 *
 * 라우트마다 첫 HTML을 어디서 만드는지(`render`)와 제목을 반드시 적는다 (`docs/recipes/public-screen.md` "라우트 선언"):
 * - `server`: 관리자가 내용을 바꾸는 페이지. 요청할 때 서버가 DB 데이터로 채운다. 백엔드에 같은 주소의 `PublicPageProvider`가 있어야 한다.
 * - `prerender`: 내용이 코드에 있는 페이지. 빌드할 때 켜진 언어마다 HTML로 만든다. 제목과 설명은 사전의 고정 문구다.
 *
 * 한 언어로만 제공하는 페이지는 `locales`에 그 언어를 적는다(없으면 켠 언어 전부). 다른 언어의 주소로 오면
 * 서버와 화면이 제공하는 언어의 같은 주소로 보내고 요청한 언어로 안내하며, 메뉴·sitemap·hreflang에서 빠진다.
 *
 * 코어가 더하는 라우트: 개인정보 처리방침(`/privacy`, `/privacy/:version`, `/privacy/:version/comparison`, `/privacy/children`), 개발 서버의 스타일 가이드.
 * 선택 모듈이 더하는 라우트: 기본 게시판(`/boards/:slug`, `/boards/:slug/:id`), 회원 화면(`/member/…`),
 * 댓글의 메일 링크 화면(`/comment-delete`, `/comment-email-remove`, `/comment-notice-off`, `/comment-post-notice-off`).
 * 회원 모듈은 머리글의 로그인 링크와 세션 만료 예고를, 댓글 모듈은 글 상세의 본문 뒤 댓글(`ContentEnd`)과 내 정보의 댓글 알림 설정을,
 * AI 모듈은 본문 아래의 방문자 AI를 기본 배치에 더한다.
 * 데모에는 소셜 제공자가 없어 `/member/social/callback/:provider`는 404다.
 */
export default defineSite({
  name: i18n.text('site.name'),
  i18n,
  // 백엔드 `build.gradle.kts`의 모듈 의존성과 같다(`checkKaslModules`)
  // 신고 모듈(`moderation()`)은 회원·댓글 모듈이 백엔드에서 데려오므로 함께 넣는다
  modules: [
    board(),
    // 조치에 대한 게시자의 의견을 받는 화면. 백엔드 `kasl.report.objection.page-path`와 같은 주소여야 앱이 시작한다
    moderation({ objectionPath: '/report-objection' }),
    member({ guardianNotice, identityLabels, verifyIdentity: devVerifyIdentity }),
    // 회원만 보는 글(회원 글)의 댓글은 백엔드의 공개 범위를 받아 회원 영역으로 부른다: 여기 따로 적지 않는다
    comment(),
    ai(),
    ...(selling ? [commerce()] : []),
  ],
  // 견적 요청서 만들기는 비회원이 보낸 답으로 파일을 만들어 돌려주는 화면의 견본이다(주 메뉴에 없고 사이트 소개에서 연결한다)
  // 회원 글은 회원만 보는 콘텐츠의 견본이다: 서버는 내용 없는 HTML 템플릿만 내주고 화면이 회원 영역의 API로 내용을 받는다
  // 회원 이야기는 비회원에게 공개하는 회원 글의 견본이다(주 메뉴에 없고 사이트 소개에서 연결한다)
  // 동호회 등급은 관리자 회원 상세에 더하는 구역의 견본이다
  // 상점은 주문·결제 모듈을 사용하는 견본이다
  features: [
    examplePost,
    exampleOrdered,
    examplePage,
    memberPost,
    openPost,
    estimateSheet,
    clubGrade,
    ...(selling ? [shop] : []),
  ],
  routes: [
    {
      path: '/',
      page: HomePage,
      render: 'prerender',
      title: i18n.text('site.home.title'),
      description: i18n.text('site.home.description'),
    },
    {
      path: '/about',
      page: DemoAboutPage,
      render: 'prerender',
      title: i18n.text('site.about.title'),
      description: i18n.text('site.about.description'),
    },
    // 한국어로만 제공하는 고정 페이지의 견본
    {
      path: '/history',
      page: HistoryPage,
      render: 'prerender',
      title: i18n.text('site.history.title'),
      description: i18n.text('site.history.description'),
      locales: ['ko'],
    },
    {
      path: '/contact',
      // 폼의 코드는 이 화면을 열 때 받는다
      page: lazyPage(
        async () => (await import('./pages/contact/ContactPage.tsx')).ContactPage,
        Loading,
      ),
      render: 'prerender',
      title: i18n.text('site.contact.title'),
      description: i18n.text('site.contact.description'),
    },
    {
      path: '/seminar',
      page: lazyPage(
        async () => (await import('./pages/seminar/SeminarPage.tsx')).SeminarPage,
        Loading,
      ),
      render: 'prerender',
      title: i18n.text('site.seminar.title'),
      description: i18n.text('site.seminar.description'),
    },
    // 방문자 AI의 견본(선택 모듈 `kasl-ai`). 사이트가 방문자 AI를 켰을 때만 대화 창이 보인다
    {
      path: '/assistant',
      page: AssistantPage,
      render: 'prerender',
      title: i18n.text('site.assistant.title'),
      description: i18n.text('site.assistant.description'),
      // 꺼져 있으면 문의 링크만 있는 안내라 검색에서 뺀다
      noindex: true,
    },
  ],
  // 주 메뉴. 순서와 이름은 방문자가 외워 쓰는 "화면 구조"다: 유지보수 중에는 바꾸지 않는다
  // 작은 회사 사이트의 흔한 순서를 따른다: 회사 소개(인사말, 연혁), 사업 분야, 알림(행사 안내, 공지사항, 보도자료, 자료실), 참여(동호회 게시판, 문의하기).
  // 주 메뉴는 한 단이라 묶음은 이웃한 순서로 보인다. 이 데모 자체를 설명하는 사이트 소개는 맨 끝에 둔다
  menu: [
    { id: 'example-page', path: '/example-page', label: i18n.text('site.nav.examplePage') },
    // 한국어로만 제공하는 페이지: 영어 화면의 메뉴에서는 빠진다
    { id: 'history', path: '/history', label: i18n.text('site.nav.history') },
    {
      id: 'example-ordered',
      path: '/example-ordered',
      label: i18n.text('site.nav.exampleOrdered'),
    },
    { id: 'example-posts', path: '/example-posts', label: i18n.text('site.nav.examplePosts') },
    // 기본 게시판(선택 모듈)의 게시판. 주소와 이름은 application.yaml의 kasl.board.boards에서 온다
    { id: 'notice', board: 'notice' },
    { id: 'press', board: 'press' },
    { id: 'library', board: 'library' },
    // 회원만 보는 글. 로그인하지 않았으면 로그인 화면으로 간다
    { id: 'member-posts', path: '/member-posts', label: i18n.text('site.nav.memberPosts') },
    ...(selling
      ? [{ id: 'shop', path: SHOP_PATH, label: shopTitles.text('site.shop.title') }]
      : []),
    { id: 'contact', path: '/contact', label: i18n.text('site.nav.contact') },
    { id: 'about', path: '/about', label: i18n.text('site.nav.about') },
  ],
  // 연락처의 위치와 순서는 모든 페이지에서 같다 (KWCAG 7.2.2)
  footer: { lines: [i18n.text('site.footer.address'), i18n.text('site.footer.phone')] },
});
