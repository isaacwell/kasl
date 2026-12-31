import { describe, expect, it } from 'vitest';
import type { SiteConfig } from '../src/config/site-config.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { renderPath, routeManifest } from '../src/prerender/index.tsx';
import {
  type SiteLayoutParts,
  type SiteModule,
  type SiteOptions,
  defineFeature,
  defineSite,
} from '../src/site/define.ts';
import { createSitePublicApp } from '../src/site/public.tsx';
import { DefaultLayout } from '../src/site-ui/DefaultLayout.tsx';
import { createDevHomeGuide } from '../src/site-ui/DevHomeGuide.tsx';

/*
 * 사이트 선언: `defineSite`로 만든 공개 앱의 라우트·조건 보고·기본 배치를 Node(프리렌더와 같은 길)에서 본다.
 */

const config: SiteConfig = {
  i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
  theme: { dark: 'system-with-toggle' },
  imageSlots: {},
};

function About() {
  return <PageHeading>소개</PageHeading>;
}
function Home() {
  return <PageHeading>우리 첫 화면</PageHeading>;
}
function Notices() {
  return <PageHeading>공지</PageHeading>;
}

const about = {
  path: '/about',
  page: About,
  render: 'prerender' as const,
  title: '소개',
  description: '소개 페이지',
  menu: (locale: string) => (locale === 'en' ? 'About' : '소개'),
};
/** 메뉴 이름이 없는 고정 페이지 (메뉴를 `defineSite({ menu })`로 적을 때) */
const plainPage = {
  path: '/about',
  page: About,
  render: 'prerender' as const,
  title: '소개',
  description: '소개 페이지',
};
const notice = defineFeature({
  id: 'notice',
  routes: [{ path: '/notices', page: Notices, render: 'server', title: '공지', menu: '공지' }],
});

function HeaderBadge() {
  return <span data-test-header="">badge</span>;
}
function AfterMain() {
  return <aside aria-label="extra">after</aside>;
}
const fakeModule: SiteModule = {
  id: 'ai',
  routes: [],
  layout: { headerEnd: HeaderBadge, afterMain: AfterMain },
};

describe('createSitePublicApp', () => {
  it('사이트 → 기능 → 모듈 → 코어 순으로 라우트를 모으고 어디서 왔는지 적는다', () => {
    const app = createSitePublicApp(
      defineSite({
        name: '데모문화재단',
        routes: [about],
        features: [notice],
        modules: [fakeModule],
      }),
      { config },
    );
    const sources = app.conditions.map((entry) => `${entry.name} ${entry.source} ${entry.where}`);
    expect(sources[0]).toBe('/about site src/site.ts');
    expect(sources[1]).toBe('/notices site src/features/notice');
    // 코어: 처리방침 넷, 1:1 문의의 답변 보기, 개인정보 요구, 사이트맵(2.4.5), 사이트에 `/`가 없어 더한 기본 첫 화면
    expect(
      app.conditions.filter((entry) => entry.source === 'kasl').map((entry) => entry.name),
    ).toEqual([
      '/privacy',
      '/privacy/children',
      '/privacy/:version',
      '/privacy/:version/comparison',
      '/form-reply',
      '/privacy-request',
      '/site-map',
      '/',
    ]);
    // 개발 서버가 아니면 스타일 가이드는 없다
    expect(app.routeDefs.map((route) => route.path)).not.toContain('/styleguide');
  });

  it('사이트가 `/`를 두면 기본 첫 화면을 더하지 않고, 개발 서버에서는 스타일 가이드를 더한다', () => {
    const home = {
      path: '/',
      page: Home,
      render: 'prerender' as const,
      title: '첫 화면',
      description: '첫 화면',
    };
    const app = createSitePublicApp(defineSite({ name: '데모문화재단', routes: [home] }), {
      config,
      dev: true,
    });
    const root = app.conditions.filter((entry) => entry.name === '/');
    expect(root).toEqual([{ kind: 'route', name: '/', source: 'site', where: 'src/site.ts' }]);
    expect(app.routeDefs.map((route) => route.path)).toContain('/styleguide');
  });

  describe('첫 화면의 개발 안내', () => {
    const homeGuide = createDevHomeGuide({ adminPath: '/admin' });
    const site = defineSite({ name: '데모문화재단', routes: [about] });
    const main = (html: string) => html.slice(html.indexOf('<main'), html.indexOf('</main>'));

    it('개발 서버에서 기본 첫 화면을 쓰면 방문자용 내용 아래에 보인다', async () => {
      const app = createSitePublicApp(site, { config, dev: true, homeGuide });
      const html = main(await renderPath(app, '/'));
      expect(html.indexOf('어서 오세요')).toBeGreaterThan(0);
      expect(html.indexOf('data-kasl-dev-guide')).toBeGreaterThan(html.indexOf('어서 오세요'));
      expect(html).toContain('운영 사이트에는 표시되지 않습니다.');
      expect(html).toContain('href="/admin"');
      expect(html).toContain('build/run-dev/setup-link');
      expect(html).toContain('./kasl new feature &lt;이름&gt; --type post|ordered|page');
      expect(html).toContain('href="/styleguide"');
      // 제목 단계: 페이지 제목(h1) 하나, 안내(h2) 아래에 구역(h3) 넷
      expect(html.match(/<h1[\s>]/g)).toHaveLength(1);
      expect(html.match(/<h3[\s>]/g)).toHaveLength(4);
      expect(html.indexOf('개발 안내</h2>')).toBeLessThan(html.indexOf('<h3'));

      // 다른 언어의 첫 화면은 그 언어의 글과 주소로 보인다
      const english = main(await renderPath(app, '/en'));
      expect(english).toContain('It is not shown on the live site.');
      expect(english).toContain('href="/en/styleguide"');
      expect(await renderPath(app, '/about')).not.toContain('data-kasl-dev-guide');
    });

    it('개발 서버가 아니면 없다', async () => {
      const app = createSitePublicApp(site, { config, dev: false, homeGuide });
      const html = await renderPath(app, '/');
      expect(html).toContain('어서 오세요');
      expect(html).not.toContain('data-kasl-dev-guide');
    });

    it('사이트가 `/`를 두면 개발 서버에서도 없다', async () => {
      const home = { ...plainPage, path: '/', page: Home };
      const app = createSitePublicApp(defineSite({ name: '데모문화재단', routes: [home] }), {
        config,
        dev: true,
        homeGuide,
      });
      const html = await renderPath(app, '/');
      expect(html).toContain('우리 첫 화면');
      expect(html).not.toContain('data-kasl-dev-guide');
    });
  });

  it('기본 배치: 건너뛰기 링크, 라우트의 menu로 만든 주 메뉴, 모듈이 더한 부품, 푸터, 처리방침 링크', async () => {
    const app = createSitePublicApp(
      defineSite({
        name: (locale) => (locale === 'en' ? 'Sample' : '데모문화재단'),
        routes: [about],
        features: [notice],
        modules: [fakeModule],
        footer: { lines: ['주소: 중앙로 1'], links: [{ path: '/about', label: '오시는 길' }] },
      }),
      { config },
    );
    const html = await renderPath(app, '/');
    expect(html.match(/<h1[\s>]/g)).toHaveLength(1);
    expect(html).toContain('본문 바로가기');
    // 주 메뉴는 라우트 선언 순서다
    expect(html.indexOf('href="/about"')).toBeLessThan(html.indexOf('href="/notices"'));
    expect(html).toContain('data-kasl-nav-item');
    expect(html).toContain('data-test-header');
    expect(html).toContain('aria-label="extra"');
    expect(html).toContain('주소: 중앙로 1');
    expect(html.indexOf('오시는 길')).toBeLessThan(html.indexOf('href="/privacy"'));
    // 사이트맵 링크는 처리방침 앞, 모든 페이지의 푸터에 있다 (WCAG 2.4.5)
    expect(html.indexOf('href="/site-map"')).toBeGreaterThan(html.indexOf('오시는 길'));
    expect(html.indexOf('href="/site-map"')).toBeLessThan(html.indexOf('href="/privacy"'));
    for (const landmark of ['header', 'nav', 'main', 'footer']) {
      expect(html, landmark).toMatch(new RegExp(`<${landmark}[\\s>]`));
    }
    // 테마 메뉴는 system-with-toggle에서만. 그 밖의 사이트에는 "선명하게" 토글 버튼만 있다
    expect(html).toContain('aria-haspopup="menu"');
    expect(html).not.toContain('aria-pressed');

    const english = await renderPath(app, '/en/about');
    expect(english).toContain('>Sample<');
    expect(english).toContain('>About<');
    expect(english).toContain('Privacy Policy');
  });

  it('defineSite({ menu })가 라우트의 menu보다 이기고, 지금 언어로 없는 페이지는 메뉴에서 빠진다', async () => {
    const koreanOnly = { ...about, path: '/history', locales: ['ko'] };
    const app = createSitePublicApp(
      defineSite({
        name: '데모문화재단',
        routes: [about, koreanOnly],
        menu: [{ path: '/history', label: '연혁' }, { board: 'notice' }],
      }),
      {
        config: {
          ...config,
          theme: { dark: 'off' },
          boards: [{ slug: 'notice', name: { ko: '공지 게시판', en: 'Notices' } }],
        },
      },
    );
    const korean = await renderPath(app, '/about');
    expect(korean).toContain('연혁');
    // 게시판 항목의 주소와 이름은 설정에서 온다
    expect(korean).toContain('공지 게시판');
    expect(korean).toContain('href="/boards/notice"');
    expect(korean).not.toMatch(/data-kasl-nav-item[^>]*>소개</);
    expect(korean).not.toContain('aria-haspopup="menu"');
    expect(korean).toMatch(/<button[^>]*aria-pressed="false"[^>]*>.*선명하게<\/button>/);
    const english = await renderPath(app, '/en/about');
    expect(english).not.toContain('연혁');
    expect(english).toContain('href="/en/boards/notice"');
    expect(english).toContain('Notices');
  });

  describe('메뉴의 게시판', () => {
    const boards = [
      { slug: 'notice', name: { ko: '공지사항' } },
      { slug: 'archive', name: { ko: '자료실' } },
    ];
    const create = (options: Partial<SiteOptions>) =>
      createSitePublicApp(defineSite({ name: 'x', routes: [about], ...options }), {
        config: { ...config, boards },
      });

    it('설정에 없는 게시판을 가리키면 앱을 만들지 않고 지금 있는 게시판을 알린다', () => {
      expect(() => create({ menu: [{ board: 'news' }] })).toThrow(
        /"news"가 application\.yaml의 kasl\.board\.boards에 없습니다.*notice, archive/,
      );
      expect(() =>
        create({ menu: [{ id: 'more', label: '소식', children: [{ board: 'news' }] }] }),
      ).toThrow(/"news"/);
      expect(() => create({ footer: { links: [{ board: 'news' }] } })).toThrow(/"news"/);
    });

    it('게시판의 주소를 직접 적으면 board로 적으라고 알린다', () => {
      expect(() => create({ menu: [{ path: '/boards/notice', label: '공지' }] })).toThrow(
        /\{ board: 'notice' \}로 적으세요/,
      );
    });

    it('게시판 모듈의 설정이 없으면 무엇을 해야 하는지 알린다', () => {
      expect(() =>
        createSitePublicApp(defineSite({ name: 'x', menu: [{ board: 'notice' }] }), { config }),
      ).toThrow(/kasl-board를 넣고/);
    });

    it('메뉴와 푸터 어디에도 없는 게시판을 찾는다', () => {
      expect(create({ menu: [{ board: 'notice' }] }).boardsWithoutLink).toEqual(['archive']);
      expect(
        create({ menu: [{ board: 'notice' }], footer: { links: [{ board: 'archive' }] } })
          .boardsWithoutLink,
      ).toEqual([]);
    });
  });

  it('없는 페이지: 메뉴에 있는데 아직 만들지 않은 주소만 "준비 중"이라고 알린다', async () => {
    const app = createSitePublicApp(
      defineSite({
        name: '데모문화재단',
        routes: [about],
        menu: [
          { path: '/about', label: '소개' },
          { path: '/planned', label: '준비할 페이지' },
        ],
      }),
      { config },
    );
    const planned = await renderPath(app, '/planned');
    expect(planned).toMatch(/<h1[^>]*>(?:<[^>]+>)*준비 중인 페이지입니다/);
    expect(planned).toContain('메뉴에는 있지만 아직 내용이 등록되지 않았습니다.');
    const missing = await renderPath(app, '/nothing-here');
    expect(missing).toContain('주소가 변경되었거나 삭제된 페이지입니다.');
    expect(missing).not.toContain('준비 중');
  });

  it('파일로 덮어쓴 배치가 defineSite의 배치보다 이기고, 감싼 배치는 자리를 채운다', async () => {
    function SiteLayoutFromFile() {
      return <DefaultLayout parts={{ footerLinks: () => <span data-wrapped="">wrapped</span> }} />;
    }
    function Declared() {
      return <div>declared</div>;
    }
    const app = createSitePublicApp(
      defineSite({ name: '데모문화재단', routes: [about], layout: Declared }),
      { config, layout: SiteLayoutFromFile },
    );
    const html = await renderPath(app, '/about');
    expect(html).toContain('data-wrapped');
    expect(html).not.toContain('declared');
    expect(routeManifest(app).map((route) => route.pattern)).toContain('/en/about');
  });

  it('사이트 이름 앞의 자리(brandMark): 로고가 색 띠를 대신하고 장식으로 감싸지며, 이름은 글자로 남는다', async () => {
    const header = async (parts?: SiteLayoutParts) => {
      const app = createSitePublicApp(
        defineSite({
          name: '데모문화재단',
          routes: [about],
          modules: [
            { ...fakeModule, layout: { brandMark: () => <span data-module-mark="">M</span> } },
          ],
        }),
        parts === undefined
          ? { config }
          : { config, layout: () => <DefaultLayout parts={parts} /> },
      );
      const html = await renderPath(app, '/about');
      return html.slice(html.indexOf('<header'), html.indexOf('</header>'));
    };
    const band = /<span aria-hidden="true" class="bg-primary [^"]*"><\/span>데모문화재단<\/a>/;

    expect(await header()).toMatch(band);
    const marked = await header({ brandMark: () => <img src="/logo.svg" alt="" /> });
    expect(marked).toMatch(
      /<span aria-hidden="true" class="[^"]*"><img src="\/logo\.svg" alt=""\/><\/span>데모문화재단<\/a>/,
    );
    expect(marked).not.toMatch(band);
    // 로고는 사이트의 것 하나다: 모듈의 묶음에 있는 것은 그리지 않는다
    expect(await header()).not.toContain('data-module-mark');
  });

  it('묶음이 있는 메뉴: 주 메뉴는 펼침 버튼과 하위 목록, 언어로 다 빠진 묶음은 숨는다', async () => {
    const history = { ...plainPage, path: '/history' };
    const englishOnly = { ...plainPage, path: '/press', locales: ['en'] };
    const app = createSitePublicApp(
      defineSite({
        name: '데모문화재단',
        routes: [about, history, englishOnly],
        menu: [
          {
            label: '재단 소개',
            id: 'intro',
            children: [
              { path: '/about', label: '소개' },
              { path: '/history', label: '연혁' },
            ],
          },
          { label: '언론', id: 'press', children: [{ path: '/press', label: '보도' }] },
        ],
      }),
      { config },
    );
    const korean = await renderPath(app, '/about');
    expect(korean).toMatch(/<button[^>]*aria-expanded="false"[^>]*>재단 소개/);
    expect(korean).not.toContain('언론');
    const english = await renderPath(app, '/en/about');
    expect(english).toContain('언론');
    expect(english).toContain('href="/en/press"');
  });

  describe('지금 위치', () => {
    const page = (path: string) => ({ ...plainPage, path });
    const nested = createSitePublicApp(
      defineSite({
        name: '데모문화재단',
        routes: [page('/guide'), page('/guide/build'), page('/guide/build/first')],
        menu: [
          { path: '/', label: '첫 화면' },
          { path: '/guide', label: '안내' },
          {
            label: '만들기',
            id: 'build',
            children: [
              { path: '/guide/build', label: '빌드' },
              { path: '/guide/build', label: '빌드 다시', id: 'build-again' },
            ],
          },
          { label: '그 밖', id: 'etc', children: [{ path: '/guide', label: '안내 다시' }] },
        ],
      }),
      { config },
    );
    /** 주 메뉴에서 지금 위치로 표시한 링크와 묶음의 이름 */
    const marked = async (path: string) => {
      const html = await renderPath(nested, path);
      const nav = /<nav aria-label="[^"]*"[^>]*>.*?<\/nav>/s.exec(html)?.[0] ?? '';
      return [
        ...[...nav.matchAll(/<a [^>]*aria-current="page"[^>]*>([^<]*)/g)].map((m) => m[1]),
        ...[...nav.matchAll(/<button [^>]*data-current=""[^>]*>([^<]*)/g)].map((m) => m[1]),
      ];
    };

    it('주소가 포개진 메뉴는 가장 길게 맞는 하나와 그것이 든 묶음만이다', async () => {
      expect(await marked('/guide/build/first')).toEqual(['빌드', '만들기']);
    });

    it('같은 주소가 둘이면 앞의 것이고, 뒤의 것이 든 묶음은 지금 위치가 아니다', async () => {
      expect(await marked('/guide')).toEqual(['안내']);
    });

    it('첫 화면의 메뉴는 첫 화면에서만 지금 위치다. 다른 언어의 첫 화면도 같다', async () => {
      expect(await marked('/en')).toEqual(['첫 화면']);
      expect(await marked('/en/guide')).toEqual(['안내']);
    });
  });

  it('기본 배치의 머리글은 고정이 기본이고 좁은 화면의 메뉴는 접는다. 배치의 속성으로 바꾼다', async () => {
    const render = (layout?: () => React.JSX.Element) =>
      renderPath(
        createSitePublicApp(
          defineSite({
            name: '데모문화재단',
            routes: [about],
            ...(layout === undefined ? {} : { layout }),
          }),
          { config },
        ),
        '/about',
      );
    const basic = await render();
    expect(basic).toMatch(/<header class="site-header-sticky border-line /);
    // 첫 HTML에 메뉴와 버튼이 한 번씩 들어 있고, 접은 버튼이 그것을 가리킨다
    const toggle =
      /<button[^>]*aria-expanded="false"[^>]*aria-controls="([^"]*)"[^>]*data-site-menu-toggle/;
    const panelId = toggle.exec(basic)?.[1] ?? '';
    expect(basic).toContain(`id="${panelId}" class="site-menu-panel"`);
    expect(basic.match(/<nav aria-label="주 메뉴"/g)).toHaveLength(1);
    // 주 메뉴와 언어 전환
    expect(basic.match(/<nav /g)).toHaveLength(2);

    const changed = await render(() => <DefaultLayout stickyHeader={false} collapseMenu={false} />);
    expect(changed).not.toContain('site-header-sticky');
    expect(changed).not.toContain('data-site-menu-toggle');
    expect(changed).not.toContain('class="site-menu-panel"');
  });

  it('사이트맵(/site-map): 첫 HTML에 메뉴의 계층이 중첩 목록으로, 그 밖의 페이지가 함께 있다 (WCAG 2.4.5)', async () => {
    const history = { ...plainPage, path: '/history' };
    const koreanOnly = { ...plainPage, path: '/news', locales: ['ko'] };
    const app = createSitePublicApp(
      defineSite({
        name: '데모문화재단',
        routes: [about, history, koreanOnly],
        menu: [
          {
            label: '재단 소개',
            id: 'intro',
            children: [
              { path: '/about', label: '소개' },
              { path: '/history', label: '연혁' },
            ],
          },
          { path: '/news', label: '소식' },
        ],
        footer: { links: [{ path: '/about', label: '오시는 길' }] },
        // 모듈의 푸터 링크는 데이터라서 푸터와 사이트맵에 함께 나온다
        modules: [
          { id: 'moderation', routes: [], footerLinks: [{ path: '/history', label: '모듈 안내' }] },
        ],
      }),
      { config },
    );
    // 고정 페이지다: 라우트 목록에 언어마다 있다
    const patterns = routeManifest(app).map((route) => route.pattern);
    expect(patterns).toContain('/site-map');
    expect(patterns).toContain('/en/site-map');

    const html = await renderPath(app, '/site-map');
    const main = html.slice(html.indexOf('<main'), html.indexOf('</main>'));
    expect(main.match(/<h1[\s>]/g)).toHaveLength(1);
    expect(main).toContain('사이트맵');
    // 묶음 이름 아래에 하위 목록(ul 안의 ul)
    expect(main).toMatch(/재단 소개<\/span><ul[^>]*>.*href="\/about".*href="\/history"/s);
    expect(main).toContain('href="/news"');
    // 그 밖의 페이지: 첫 화면, 푸터 링크, 처리방침
    expect(main).toContain('href="/"');
    expect(main).toContain('오시는 길');
    expect(main).toContain('모듈 안내');
    expect(main).toContain('href="/privacy"');
    const footer = html.slice(html.indexOf('<footer'), html.indexOf('</footer>'));
    // 푸터의 순서: 사이트의 링크 → 모듈의 링크 → 사이트맵 → 처리방침
    expect(footer.indexOf('오시는 길')).toBeLessThan(footer.indexOf('모듈 안내'));
    expect(footer.indexOf('모듈 안내')).toBeLessThan(footer.indexOf('href="/site-map"'));
    // 건너뛰기 링크와 랜드마크는 다른 페이지와 같다
    expect(html).toContain('본문 바로가기');
    for (const landmark of ['header', 'nav', 'main', 'footer']) {
      expect(html, landmark).toMatch(new RegExp(`<${landmark}[\\s>]`));
    }

    // 메뉴와 같은 규칙: 지금 언어로 없는 페이지는 사이트맵에서도 빠진다
    const english = await renderPath(app, '/en/site-map');
    const englishMain = english.slice(english.indexOf('<main'), english.indexOf('</main>'));
    expect(englishMain).toContain('Site map');
    expect(englishMain).toContain('href="/en/about"');
    expect(englishMain).not.toContain('/news');
  });

  it('사이트가 모듈의 푸터 링크와 같은 주소를 적으면 한 번만, 사이트의 이름으로 나온다', async () => {
    const app = createSitePublicApp(
      defineSite({
        name: '데모문화재단',
        routes: [about],
        footer: { links: [{ path: '/about', label: '저작권 안내(사이트)' }] },
        modules: [
          { id: 'moderation', routes: [], footerLinks: [{ path: '/about', label: '모듈 이름' }] },
        ],
      }),
      { config },
    );
    const html = await renderPath(app, '/site-map');
    const footer = html.slice(html.indexOf('<footer'), html.indexOf('</footer>'));
    expect(footer.match(/href="\/about"/g)).toHaveLength(1);
    expect(footer).toContain('저작권 안내(사이트)');
    expect(html).not.toContain('모듈 이름');
  });

  it('같은 주소의 라우트가 둘이면 앱을 만들 때 막는다', () => {
    const mine = { ...about, path: '/site-map' };
    expect(() =>
      createSitePublicApp(defineSite({ name: '데모문화재단', routes: [mine] }), { config }),
    ).toThrow(/"\/site-map"가 두 곳에 있습니다/);
  });

  it('기능 이름은 폴더 이름 모양이어야 한다', () => {
    expect(() => defineFeature({ id: 'Notice Board', routes: [] })).toThrow(/기능 이름/);
  });

  describe('내 정보의 사이트 구역', () => {
    const memberModule: SiteModule = { id: 'member', routes: [] };
    const feature = (id: string, section: string) =>
      defineFeature({
        id,
        routes: [],
        memberSections: [
          { id: section, tab: 'records', title: '답변 알림', component: () => <p>알림</p> },
        ],
      });
    const build = (features: ReturnType<typeof feature>[], modules: SiteModule[]) =>
      createSitePublicApp(defineSite({ name: '데모문화재단', features, modules }), { config });

    it('회원 모듈이 없으면 앱을 만들지 않고 무엇을 해야 하는지 알린다', () => {
      expect(() => build([feature('question', 'question-notice')], [fakeModule])).toThrow(
        /src\/features\/question의 memberSections.*"question-notice".*member\(\)를 넣거나/,
      );
    });

    it('이름이 겹치면 앱을 만들지 않고 두 기능을 알린다', () => {
      expect(() =>
        build([feature('question', 'notice'), feature('booking', 'notice')], [memberModule]),
      ).toThrow(/"notice"가 두 곳에 있습니다: src\/features\/question, src\/features\/booking/);
    });

    it('조건 보고에 어느 기능이 더했는지 적는다', () => {
      const app = build([feature('question', 'question-notice')], [memberModule]);
      expect(app.conditions).toContainEqual({
        kind: 'slot',
        name: 'memberSections.question-notice',
        source: 'site',
        where: 'src/features/question',
      });
    });

    it('이름은 소문자와 숫자, -만 쓴다', () => {
      expect(() => feature('question', '알림')).toThrow(/내 정보 구역 이름/);
    });
  });
});
