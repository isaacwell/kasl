import { board } from '@isaacwell/kasl/board/site';
import { defineSite } from '@isaacwell/kasl/site';
import notice from './features/notice/index.ts';
import { i18n } from './i18n.ts';
import { AboutPage } from './pages/AboutPage.tsx';

// 사이트 선언 방식의 견본: 이 파일 하나로 모듈·기능·고정 페이지를 정한다. 첫 화면은 KASL의 기본값을 쓴다
export default defineSite({
  name: i18n.text('site.name'),
  i18n,
  modules: [board()],
  features: [notice],
  routes: [
    {
      path: '/about',
      page: AboutPage,
      render: 'prerender',
      title: i18n.text('about.title'),
      description: i18n.text('about.title'),
      menu: i18n.text('about.menu'),
    },
  ],
  footer: { lines: [i18n.text('site.footer')], links: [{ board: 'news' }] },
});
