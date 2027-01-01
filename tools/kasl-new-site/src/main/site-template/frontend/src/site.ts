import { defineSite } from '@isaacwell/kasl/site';
import { i18n } from './i18n.ts';
import { AboutPage } from './pages/about/AboutPage.tsx';

/**
 * 사이트 선언. 진입 HTML·진입 파일·배치·첫 화면·404·스타일 가이드는 KASL이 준다. 사이트는 쓰는 모듈·기능·고정 페이지·
 * 메뉴·푸터만 적는다. 바꿀 수 있는 자리는 `.claude/kasl/docs/recipes/overrides.md`에 있다.
 *
 * - `modules`: 켤 선택 모듈(`board()`, `moderation()`, `member()`, `comment()`, `ai()`, `commerce()`). 백엔드 `build.gradle.kts`의
 *   모듈 의존성과 같아야 한다(`checkKaslModules`). 회원·댓글 모듈을 쓰면 신고 모듈도 함께 켜지므로 `moderation()`도 넣는다.
 * - `features`: 기능의 공개 쪽(`src/features/<id>/index.ts`의 `default`). 관리자 쪽(`admin/index.ts`)은 폴더 이름으로 자동 등록된다.
 * - `routes`: 기능 밖의 고정 페이지. 라우트마다 제목과 `render`(`server`·`prerender`)를 적는다. `menu`를 적으면 주 메뉴에 들어간다.
 *   게시판까지 메뉴에 넣으려면 `menu`에 전체 메뉴를 적고 게시판은 `{ board: 'notice' }`로 적는다(이름과 주소는 `application.yaml`에서 온다).
 *   `/`를 적으면 기본 첫 화면을 대신한다. 관리자가 등록한 팝업존 공지가 보이도록 `PopupZoneSlot`을 그 화면에 넣는다.
 */
export default defineSite({
  name: i18n.text('site.name'),
  i18n,
  modules: [],
  features: [],
  routes: [
    {
      path: '/about',
      page: AboutPage,
      render: 'prerender',
      title: i18n.text('site.about.title'),
      description: i18n.text('site.about.description'),
      menu: i18n.text('site.nav.about'),
    },
  ],
  footer: { lines: [i18n.text('site.footer.address'), i18n.text('site.footer.phone')] },
});
