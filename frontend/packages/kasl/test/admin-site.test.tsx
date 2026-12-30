// @vitest-environment jsdom
import { focusManager } from '@tanstack/react-query';
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, onTestFinished, vi } from 'vitest';
import {
  type AdminNavItem,
  resolveNav,
  settingFromText,
  settingToText,
} from '../src/admin/index.ts';
import { defaultExpiresOn } from '../src/admin/site/AccessibilityMarkPage.tsx';
import { nameChangeAsked } from '../src/admin/site/PolicyContactsSection.tsx';
import { draftToPeriod, periodToDraft } from '../src/admin/site/SettingFormSection.tsx';
import {
  formatDurationText,
  isCompleteDuration,
  isCompletePeriod,
  parseDuration,
  parsePeriod,
} from '../src/admin/site/setting-inputs.tsx';
import { MEMBER_ADMIN_MENU } from '../src/admin/auth/LoginPage.tsx';
import { koAdmin as ko } from '../src/admin/messages/ko.ts';
import { tabEntries } from '../src/admin/site/SiteSettingsPage.tsx';
import { REPORTS_ADMIN_MENU } from '../src/admin/site/site-api.ts';
import { mergeExtensions } from '../src/site/admin/index.ts';
import type {
  AccessibilityMark,
  BusinessInfoView,
  AdminThemePalette,
  AdminThemeState,
  AiCrawlerStatus,
  LegalProfileView,
  MaintenanceSchedule,
  PolicyAnswer,
  PolicyDocumentDetail,
  PolicyKind,
  PolicyKindsView,
  PolicyDocumentSummary,
  PolicyField,
  PolicyQuestion,
  PolicyKnownValues,
  PolicyPreviewView,
  PolicyQuestionsView,
  PolicySectionsView,
  RedirectRule,
  ReviewRetentionView,
  SettingItem,
} from '../src/api/types.ts';
import {
  asksBeforeUnload,
  ME,
  actionDone,
  clickMenuLink,
  createBackend,
  empty,
  heading,
  heldRoute,
  json,
  leavingIsAsked,
  loadingShown,
  me,
  mountApp,
  problem,
  openDialog,
} from './admin-fixtures.tsx';
import { formLeaveQuestion } from './close-guard.ts';
import { chooseOption, optionsOf } from './select-helpers.ts';
import { expectOpensRightAfter } from './more-help.ts';
import { unmountAll } from './mounted.ts';
import { AUTO_TEXT, catalogQuestions } from './policy-questions-catalog.ts';
import { rendered } from '../styleguide/rendered-html.ts';

/*
 * 사이트 운영 화면: 옛 주소 연결, 사이트 설정과 AI 크롤러, 처리방침·내부 관리계획.
 * 본문 에디터가 든 초안 편집은 E2E가 본다(jsdom에서는 에디터를 띄우지 않는다).
 */

const notice = async () => within(await screen.findByRole('region', { name: '알림' }));
const page = <Item,>(items: Item[]) => ({
  items,
  page: 1,
  size: 20,
  totalItems: items.length,
  totalPages: 1,
});
/** 최고관리자가 아닌, 리다이렉트 메뉴의 권한을 가진 관리자 */
const redirectAdmin = (actions: ('VIEW' | 'CREATE' | 'DELETE')[]) =>
  me({
    id: 5,
    superAdmin: false,
    superAdminFeatures: [],
    permissions: actions.map((action) => `redirect:${action}` as const),
    menus: [
      {
        key: 'redirect',
        label: '옛 주소 연결',
        group: 'SETTINGS',
        zone: 'CORE',
        order: 800,
        personalData: false,
        actions,
      },
    ],
  });

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('메뉴', () => {
  it('최고관리자 화면은 최고관리자에게만, 같은 묶음의 서버 메뉴와 전용 기능 뒤에 보인다', () => {
    const items: AdminNavItem[] = [
      { to: '/redirects', label: 'x', menu: 'redirect' },
      { to: '/accounts', label: 'x', feature: 'accounts', group: 'security' as const },
      {
        to: '/policy-documents',
        label: '개인정보 처리방침',
        superAdmin: true,
        group: 'privacy' as const,
      },
      { to: '/site-settings', label: '사이트 설정', superAdmin: true, group: 'settings' as const },
    ];
    const admin = me({
      superAdmin: true,
      menus: redirectAdmin(['VIEW']).menus,
      superAdminFeatures: [{ key: 'accounts', label: '계정 관리' }],
    });

    expect(
      resolveNav(admin, items).map((item) => `${item.group ?? ''} ${String(item.label)}`),
    ).toEqual([
      'settings 옛 주소 연결',
      'security 계정 관리',
      'privacy 개인정보 처리방침',
      'settings 사이트 설정',
    ]);
    // 최고관리자가 아니면 최고관리자 화면은 메뉴에 없다
    const resolved = resolveNav(redirectAdmin(['VIEW']), items);
    expect(resolved.map((item) => item.to)).toEqual(['/redirects']);
  });

  it.each([
    ['처리방침', '/policy-documents'],
    ['내부 관리계획', '/internal-plan-documents'],
    ['내부 관리계획의 도우미', '/internal-plan-documents/questions'],
  ])('최고관리자가 아니면 %s 화면의 주소로 들어와도 접근 권한 없음이다', async (_name, path) => {
    const backend = createBackend({ [ME]: () => json(200, redirectAdmin(['VIEW'])) });

    mountApp(backend.client, path);

    await heading('접근 권한이 없습니다');
    expect(backend.calls.some((call) => call.key.includes('policy-documents'))).toBe(false);
  });
});

describe('시행 중인 내부 관리계획', () => {
  const PLAN = 'GET /api/admin/policy-documents/internal-plan/current';

  it('최고관리자가 아니어도 메뉴에서 열어 시행 중인 버전의 본문을 읽는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, redirectAdmin(['VIEW'])),
      [PLAN]: () =>
        json(200, {
          current: {
            version: 3,
            effectiveFrom: '2026-03-02T00:00:00Z',
            renderedHtml: '<h2>1. 보호 조직 구성·운영</h2><p>보호책임자를 둔다.</p>',
          },
          omittedAt: null,
        }),
    });

    mountApp(backend.client, '/');
    const nav = await screen.findByRole('navigation', { name: '관리자 메뉴' });
    clickMenuLink(nav, '내부 관리계획');

    await heading('내부 관리계획');
    expect(await screen.findByText(/^버전 3, 2026.+3.+2.+ 시행$/)).toBeDefined();
    expect(screen.getByRole('heading', { level: 2, name: '1. 보호 조직 구성·운영' })).toBeDefined();
    // 읽기 전용: 고치거나 시행하는 버튼이 없다
    expect(screen.queryByRole('button', { name: /시행|저장|새 버전/ })).toBeNull();
    // 이행 점검 화면에 들어갈 수 없는 관리자에게는 그리로 가는 링크가 없다
    expect(screen.queryByRole('link', { name: '연간 이행 점검 기록 보기' })).toBeNull();
    // 최고관리자가 아니면 관리 화면으로 가는 링크도 없다
    expect(screen.queryByRole('link', { name: '내부 관리계획 목록으로' })).toBeNull();
  });

  it('이행 점검 화면을 쓸 수 있는 관리자에게는 그 화면으로 가는 링크가 보인다', async () => {
    const backend = createBackend({
      [ME]: () =>
        json(
          200,
          me({ superAdmin: true, superAdminFeatures: [{ key: 'reviews', label: '정기 점검' }] }),
        ),
      [PLAN]: () => json(200, { current: null, omittedAt: null }),
    });

    mountApp(backend.client, '/internal-plan');

    await heading('내부 관리계획');
    const link = await screen.findByRole('link', { name: '연간 이행 점검 기록 보기' });
    expect(link.getAttribute('href')).toMatch(/\/reviews\/plan$/);
  });

  it('최고관리자의 메뉴에는 관리 화면 하나만 있고, 읽기 화면에 있을 때도 그 메뉴가 지금 위치다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [PLAN]: () => json(200, { current: null, omittedAt: null }),
    });

    mountApp(backend.client, '/internal-plan');

    await heading('내부 관리계획');
    const nav = await screen.findByRole('navigation', { name: '관리자 메뉴' });
    const links = within(nav).getAllByRole('link', { name: /내부 관리계획/, hidden: true });
    expect(links.map((link) => link.getAttribute('href'))).toEqual([
      expect.stringMatching(/\/internal-plan-documents$/),
    ]);
    expect(links[0]?.getAttribute('aria-current')).toBe('page');
    // 관리 화면으로 돌아가는 링크
    expect(
      screen.getByRole('link', { name: '내부 관리계획 목록으로' }).getAttribute('href'),
    ).toMatch(/\/internal-plan-documents$/);
  });

  it('본문을 보이면 이 관리자가 그 버전을 열었다고 적는다(대시보드의 새 버전 알림이 사라진다)', async () => {
    const READ = 'POST /api/admin/policy-documents/internal-plan/3/read';
    const backend = createBackend({
      [ME]: () => json(200, redirectAdmin(['VIEW'])),
      [PLAN]: () =>
        json(200, {
          current: {
            version: 3,
            effectiveFrom: '2026-03-02T00:00:00Z',
            renderedHtml: '<p>보호책임자를 둔다.</p>',
          },
          omittedAt: null,
        }),
      [READ]: () => new Response(null, { status: 204 }),
    });

    mountApp(backend.client, '/internal-plan');

    await heading('내부 관리계획');
    await waitFor(() => {
      expect(backend.count(READ)).toBe(1);
    });
  });

  it('생략하기로 기록했으면 빈 상태가 생략한 사실과 날짜를 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, redirectAdmin(['VIEW'])),
      [PLAN]: () => json(200, { current: null, omittedAt: '2026-03-02T03:00:00Z' }),
    });

    mountApp(backend.client, '/internal-plan');

    expect(await screen.findByText('이 사이트는 내부 관리계획을 생략했습니다')).toBeDefined();
    expect(
      screen.getByText(/2026.+3.+2.+에 내부 관리계획을 생략한다고 기록했습니다/),
    ).toBeDefined();
    expect(screen.queryByText('아직 시행 중인 내부 관리계획이 없습니다')).toBeNull();
  });

  it('아직 시행한 버전이 없으면(current: null) 빈 상태로 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, redirectAdmin(['VIEW'])),
      [PLAN]: () => json(200, { current: null, omittedAt: null }),
    });

    mountApp(backend.client, '/internal-plan');

    expect(await screen.findByText('아직 시행 중인 내부 관리계획이 없습니다')).toBeDefined();
    expect(screen.queryByRole('button', { name: '다시 시도' })).toBeNull();
  });
});

describe('버전 정보와 오픈소스 고지', () => {
  const INFO = 'GET /api/admin/system/info';
  const NOTICE_DATA = 'GET /api/admin/system/notices/data';
  const apache = 'Apache License\nVersion 2.0, January 2004';
  const noticeData = {
    server: {
      components: [
        { name: 'org.example:sample', version: '1.0.0', license: 'Apache-2.0', texts: ['a1'] },
        { name: 'org.example:bare', version: '2.0.0', license: 'MIT', texts: [] },
      ],
      dataSources: [
        {
          name: '시험용 목록',
          provider: 'org.example:sample',
          description: '만든 날짜: 2026-12-03',
          texts: ['m1'],
        },
      ],
      texts: [
        { id: 'a1', kind: 'Apache-2.0', text: apache, owners: ['org.example:sample 1.0.0'] },
        { id: 'm1', kind: 'MIT', text: 'MIT License\nCopyright (c) 목록', owners: ['시험용 목록'] },
      ],
    },
    browser: {
      components: [{ name: 'react', version: '19.3.1', license: 'MIT', texts: ['a1'] }],
      dataSources: [],
      texts: [{ id: 'a1', kind: 'Apache-2.0', text: apache, owners: ['react 19.3.1'] }],
    },
  };

  it('오픈소스 고지는 탭으로 나뉘고, 표의 원문 링크는 라이선스 원문 탭에서 그 원문을 펼쳐 초점을 옮기고 뒤로 가기로 돌아온다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [NOTICE_DATA]: () => json(200, noticeData),
    });

    mountApp(backend.client, '/system-info/notices');

    await heading('오픈소스 고지');
    // 부모 화면(버전 정보)으로 돌아가는 링크
    expect(await screen.findByRole('link', { name: /버전 정보.*돌아가기/ })).toBeDefined();
    const tabs = within(screen.getByRole('tablist', { name: '오픈소스 고지 내용' }));
    expect(tabs.getAllByRole('tab').map((tab) => tab.textContent)).toEqual([
      '서버에서 사용하는 오픈소스',
      '브라우저에서 사용하는 오픈소스',
      '데이터 출처',
      '라이선스 원문',
    ]);
    // 고지 파일은 어느 탭에서든 내려받는다
    expect(
      screen
        .getByRole('link', { name: '브라우저 오픈소스 고지 파일 다운로드' })
        .getAttribute('href'),
    ).toBe('/assets/licenses.txt');
    expect(screen.getByText('원문 파일 없음')).toBeDefined();
    expect(screen.queryByRole('heading', { name: 'Apache-2.0 (1개)' })).toBeNull();

    // 표의 원문 링크: 원문 탭이 열리고 그 종류만 걸러 그 원문이 펼쳐진다
    const serverTable = () =>
      within(screen.getByRole('table', { name: /^서버에서 사용하는 오픈소스/ }));
    fireEvent.click(serverTable().getByRole('link', { name: 'Apache-2.0 원문' }));
    expect(
      await screen.findByRole('heading', { level: 2, name: 'Apache-2.0 (1개)' }),
    ).toBeDefined();
    expect(tabs.getByRole('tab', { name: '라이선스 원문' }).getAttribute('aria-selected')).toBe(
      'true',
    );
    expect(screen.queryByRole('heading', { name: 'MIT (1개)' })).toBeNull();
    expect(screen.getByRole('combobox', { name: '라이선스 종류' }).textContent).toContain(
      'Apache-2.0 (1개)',
    );
    const details = document.getElementById('kasl-notice-text-a1') as HTMLDetailsElement;
    expect(details.open).toBe(true);
    expect(document.activeElement).toBe(details.querySelector('summary'));
    // 서버와 화면이 같은 원문을 쓰면 한 번만 싣고 쓰는 구성 요소를 모은다
    expect(details.querySelector('summary')?.textContent).toBe('org.example:sample 1.0.0 외 1개');

    fireEvent.click(screen.getByRole('button', { name: '표시된 원문 모두 접기' }));
    expect(details.open).toBe(false);
    fireEvent.click(screen.getByRole('button', { name: '표시된 원문 모두 펼치기' }));
    expect(details.open).toBe(true);

    window.history.back();
    await waitFor(() => {
      expect(document.activeElement).toBe(
        serverTable().getByRole('link', { name: 'Apache-2.0 원문' }),
      );
    });
  });

  it('오픈소스 고지의 표는 이름으로 검색하고 스무 개씩 나눠 보이며, 라이선스 원문은 종류와 이름으로 거른다', async () => {
    const many = Array.from({ length: 25 }, (_, index) => ({
      name: `org.example:part-${String(index + 1).padStart(2, '0')}`,
      version: '1.0.0',
      license: 'MIT',
      texts: [`t${String(index + 1)}`],
    }));
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [NOTICE_DATA]: () =>
        json(200, {
          server: {
            components: many,
            dataSources: [],
            texts: [
              ...many.map((each) => ({
                id: each.texts[0],
                kind: 'MIT',
                text: `MIT License ${each.name}`,
                owners: [`${each.name} 1.0.0`],
              })),
              { id: 'a1', kind: 'Apache-2.0', text: apache, owners: ['org.example:other 1.0.0'] },
            ],
          },
          browser: null,
        }),
    });

    mountApp(backend.client, '/system-info/notices');

    await heading('오픈소스 고지');
    const table = await screen.findByRole('table', { name: /^서버에서 사용하는 오픈소스/ });
    expect(within(table).getAllByRole('row')).toHaveLength(21);
    fireEvent.click(screen.getByRole('button', { name: '2페이지' }));
    expect(within(table).getAllByRole('rowheader')).toHaveLength(5);

    fireEvent.change(screen.getByRole('searchbox', { name: '오픈소스 이름 검색' }), {
      target: { value: 'PART-07' },
    });
    fireEvent.click(screen.getByRole('button', { name: '검색' }));
    expect(
      within(table)
        .getAllByRole('rowheader')
        .map((cell) => cell.textContent),
    ).toEqual([expect.stringContaining('org.example:part-07')]);
    expect(table.querySelector('caption')?.textContent).toContain(
      '이름에 "PART-07"이 들어 있는 오픈소스 1개입니다.',
    );

    // 데이터 출처가 없으면 그 탭도 없다
    expect(screen.queryByRole('tab', { name: '데이터 출처' })).toBeNull();
    fireEvent.click(screen.getByRole('tab', { name: '라이선스 원문' }));
    expect(screen.getByRole('heading', { level: 2, name: 'Apache-2.0 (1개)' })).toBeDefined();
    expect(document.querySelectorAll('details')).toHaveLength(20);
    chooseOption(screen.getByRole('combobox', { name: '라이선스 종류' }), 'MIT (25개)');
    fireEvent.change(screen.getByRole('searchbox', { name: '오픈소스 이름 검색' }), {
      target: { value: 'part-2' },
    });
    fireEvent.click(screen.getByRole('button', { name: '적용' }));
    expect(screen.queryByRole('heading', { name: /^Apache-2.0/ })).toBeNull();
    expect(screen.getByRole('heading', { level: 2, name: 'MIT (6개)' })).toBeDefined();
  });

  it('주소가 원문 하나를 가리키면 그 원문이 있는 쪽을 열어 펼친다', async () => {
    const texts = Array.from({ length: 25 }, (_, index) => ({
      id: `t${String(index + 1)}`,
      kind: 'MIT',
      text: `MIT License ${String(index + 1)}`,
      owners: [`part-${String(index + 1)} 1.0.0`],
    }));
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [NOTICE_DATA]: () =>
        json(200, { server: { components: [], dataSources: [], texts }, browser: null }),
    });

    mountApp(backend.client, '/system-info/notices?tab=texts&text=t23');

    await heading('오픈소스 고지');
    await waitFor(() => {
      expect((document.getElementById('kasl-notice-text-t23') as HTMLDetailsElement).open).toBe(
        true,
      );
    });
    expect(document.getElementById('kasl-notice-text-t1')).toBeNull();
  });

  it('최고관리자는 메뉴에서 기반 소프트웨어 버전과 릴리스 정보를 보고, 그 옆의 링크로 오픈소스 고지를 연다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [INFO]: () =>
        json(200, {
          kaslVersion: '0.3.0',
          siteVersion: '1.4.0',
          releaseTag: 'v1.4.0',
          releaseCommit: 'abc1234',
          noticesAvailable: true,
        }),
      [NOTICE_DATA]: () => json(200, noticeData),
    });

    mountApp(backend.client, '/');
    const nav = await screen.findByRole('navigation', { name: '관리자 메뉴' });
    clickMenuLink(nav, '버전 정보');

    await heading('버전 정보');
    expect(await screen.findByText('0.3.0')).toBeDefined();
    expect(screen.queryByText(/운영 담당자가 서버에서 봅니다/)).toBeNull();
    expect(screen.getByText('기반 소프트웨어 버전')).toBeDefined();
    expect(screen.getByText('v1.4.0')).toBeDefined();
    expect(screen.getByText('abc1234')).toBeDefined();
    fireEvent.click(screen.getByRole('link', { name: '오픈소스 고지' }));
    await heading('오픈소스 고지');
    expect(await screen.findByText('react')).toBeDefined();
  });

  it('개발 빌드는 릴리스 자리에 "개발 빌드"를 보이고, 고지 파일이 없으면 링크를 두지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [INFO]: () =>
        json(200, {
          kaslVersion: '0.3.0',
          siteVersion: null,
          releaseTag: null,
          releaseCommit: null,
          noticesAvailable: false,
        }),
    });

    mountApp(backend.client, '/system-info');

    expect(await screen.findByText('개발 빌드')).toBeDefined();
    expect(screen.queryByRole('link', { name: '오픈소스 고지' })).toBeNull();
  });

  it('최고관리자가 아니면 메뉴에 없고, 주소로 들어와도 접근 권한 없음이다', async () => {
    const backend = createBackend({ [ME]: () => json(200, redirectAdmin(['VIEW'])) });

    mountApp(backend.client, '/system-info');

    await heading('접근 권한이 없습니다');
    expect(backend.count(INFO)).toBe(0);
  });
});

describe('옛 주소 연결', () => {
  const LIST = 'GET /api/admin/redirects?page=1&size=20';
  const ADD = 'POST /api/admin/redirects';
  const rule = (overrides: Partial<RedirectRule> = {}): RedirectRule => ({
    id: 2,
    oldPath: '/intro',
    newPath: '/about',
    prefix: false,
    source: 'admin',
    note: '옛 소개 주소',
    createdBy: 1,
    createdAt: '2026-11-20T01:00:00Z',
    oldPathLive: false,
    newPathKnown: true,
    ...overrides,
  });
  const AUTO = rule({
    id: 3,
    oldPath: '/board/free',
    newPath: '/boards/free',
    prefix: true,
    source: 'board',
    note: null,
  });
  const all = () => redirectAdmin(['VIEW', 'CREATE', 'DELETE']);

  it('규칙의 옛 주소·새 주소·범위·추가한 사람·메모를 표로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, all()),
      [LIST]: () => json(200, page([AUTO, rule()])),
    });

    mountApp(backend.client, '/redirects');
    await heading('옛 주소 연결');

    const table = within(screen.getByRole('table', { name: /연결 규칙/ }));
    const row = (name: string) =>
      within(table.getByRole('rowheader', { name }).closest('tr') as HTMLElement)
        .getAllByRole('cell')
        .map((cell) => cell.textContent);
    expect(row('/board/free').slice(0, 4)).toEqual([
      '새 주소/boards/free',
      '범위아래 주소까지',
      '추가한 사람시스템(게시판)',
      '메모없음',
    ]);
    expect(row('/intro').slice(0, 4)).toEqual([
      '새 주소/about',
      '범위이 주소만',
      '추가한 사람관리자',
      '메모옛 소개 주소',
    ]);
  });

  it('사이트가 만든 기능이 추가한 규칙은 기능의 내부 이름 대신 시스템으로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, all()),
      [LIST]: () => json(200, page([rule({ source: 'program-list' })])),
    });

    mountApp(backend.client, '/redirects');
    await heading('옛 주소 연결');

    const table = within(await screen.findByRole('table', { name: /연결 규칙/ }));
    expect(table.getByText('시스템(자동 추가)')).toBeDefined();
    expect(table.queryByText(/program-list/)).toBeNull();
  });

  it('화면의 검사: 빈 주소, /로 시작하지 않는 주소, 같은 주소는 보내지 않고 첫 오류 칸으로 간다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, all()),
      [LIST]: () => json(200, page([])),
    });

    mountApp(backend.client, '/redirects');
    await heading('옛 주소 연결');
    const form = openDialog('규칙 추가');
    const add = () => {
      fireEvent.click(form.getByRole('button', { name: '규칙 추가' }));
    };

    add();
    expect(form.getByText('옛 주소를 입력해 주세요.')).toBeDefined();
    expect(form.getByText('새 주소를 입력해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(screen.getByLabelText(/옛 주소/));
    fireEvent.change(screen.getByLabelText(/옛 주소/), { target: { value: '/intro' } });
    fireEvent.change(screen.getByLabelText(/새 주소/), {
      target: { value: 'https://other.example/' },
    });
    add();
    expect(form.getByText(/^\/로 시작하는 사이트 안의 주소를 입력해 주세요/)).toBeDefined();
    expect(document.activeElement).toBe(screen.getByLabelText(/새 주소/));
    fireEvent.change(screen.getByLabelText(/새 주소/), { target: { value: '/intro' } });
    add();
    expect(form.getByText('옛 주소와 새 주소가 같습니다.')).toBeDefined();
    expect(backend.count(ADD)).toBe(0);
  });

  it('규칙을 넣으면 서버가 다듬은 경로를 알리고 대화상자를 닫은 뒤 목록을 다시 불러온다', async () => {
    let rules: RedirectRule[] = [];
    const backend = createBackend({
      [ME]: () => json(200, all()),
      [LIST]: () => json(200, page(rules)),
      [ADD]: () => {
        // 끝의 빗금을 떼고 새 주소는 사슬을 따라간 끝으로 바꿔 준다
        rules = [rule({ oldPath: '/intro', newPath: '/about/us' })];
        return json(201, rules[0]);
      },
    });

    mountApp(backend.client, '/redirects');
    await heading('옛 주소 연결');
    const form = openDialog('규칙 추가');
    fireEvent.change(screen.getByLabelText(/옛 주소/), { target: { value: ' /intro/ ' } });
    fireEvent.change(screen.getByLabelText(/새 주소/), { target: { value: '/about' } });
    fireEvent.click(screen.getByLabelText('아래 주소도 함께 변경'));
    fireEvent.change(screen.getByRole('textbox', { name: '메모' }), {
      target: { value: ' 옛 소개 주소 ' },
    });
    fireEvent.click(form.getByRole('button', { name: '규칙 추가' }));

    expect(await actionDone('규칙을 추가했습니다: /intro → /about/us')).toBeDefined();
    expect(backend.bodyOf(ADD)).toEqual({
      oldPath: '/intro/',
      newPath: '/about',
      prefix: true,
      note: '옛 소개 주소',
    });
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(await screen.findByRole('rowheader', { name: '/intro' })).toBeDefined();
    expect(document.activeElement).toBe(screen.getByRole('button', { name: '규칙 추가' }));
    // 다시 열면 앞의 입력이 남아 있지 않다
    openDialog('규칙 추가');
    expect(screen.getByLabelText<HTMLInputElement>(/옛 주소/).value).toBe('');
  });

  it('옛 주소가 지금 사용하는 주소이거나 새 주소가 없는 주소면 추가한 뒤와 목록에서 알린다', async () => {
    let rules: RedirectRule[] = [];
    let added = rule({
      oldPath: '/about',
      newPath: '/abuot',
      oldPathLive: true,
      newPathKnown: false,
    });
    const backend = createBackend({
      [ME]: () => json(200, all()),
      [LIST]: () => json(200, page(rules)),
      [ADD]: () => {
        rules = [added];
        return json(201, added);
      },
    });

    mountApp(backend.client, '/redirects');
    await heading('옛 주소 연결');
    const add = (from: string, to: string) => {
      const form = openDialog('규칙 추가');
      fireEvent.change(screen.getByLabelText(/옛 주소/), { target: { value: from } });
      fireEvent.change(screen.getByLabelText(/새 주소/), { target: { value: to } });
      fireEvent.click(form.getByRole('button', { name: '규칙 추가' }));
    };
    add('/about', '/abuot');

    // 결과와 경고를 상태 줄 하나가 함께 알린다
    await actionDone(
      '규칙을 추가했습니다: /about → /abuot. ' +
        '옛 주소 /about은(는) 지금 사용하고 있는 주소라, 그 페이지가 없어진 뒤부터 이 규칙이 적용됩니다. ' +
        '새 주소 /abuot은(는) 지금 사이트에 없는 주소입니다. 맞는지 확인해 주세요.',
    );
    const row = async () =>
      (await screen.findByRole('rowheader', { name: /^\/about/ })).closest('tr')?.textContent;
    expect(await row()).toContain('지금은 적용되지 않음');
    expect(await row()).toContain('지금 사이트에 없는 주소');

    // 접두 규칙은 그 아래의 없는 주소에는 바로 적용된다
    added = rule({ oldPath: '/about', newPath: '/intro', prefix: true, oldPathLive: true });
    add('/about', '/intro');
    await actionDone(
      '규칙을 추가했습니다: /about → /intro. ' +
        '옛 주소 /about은(는) 지금 사용하고 있는 주소라, 이 규칙은 그 아래의 없는 주소에만 적용됩니다.',
    );
    expect(await row()).toContain('아래의 없는 주소에만 적용');
  });

  it('서버가 거부한 이유는 그 칸 옆에, 같은 옛 주소의 규칙(409)은 옛 주소 칸에 보인다', async () => {
    let reply = () =>
      problem(400, 'validation', {
        errors: [
          {
            field: 'oldPath',
            message:
              '옛 주소는 /en 같은 언어 표시를 제외하고 입력해 주세요. 규칙 하나가 모든 번역본에 적용됩니다.',
          },
        ],
      });
    const backend = createBackend({
      [ME]: () => json(200, all()),
      [LIST]: () => json(200, page([])),
      [ADD]: () => reply(),
    });

    mountApp(backend.client, '/redirects');
    await heading('옛 주소 연결');
    const form = openDialog('규칙 추가');
    fireEvent.change(screen.getByLabelText(/옛 주소/), { target: { value: '/en/intro' } });
    fireEvent.change(screen.getByLabelText(/새 주소/), { target: { value: '/about' } });
    fireEvent.click(form.getByRole('button', { name: '규칙 추가' }));

    expect(await screen.findByText(/^옛 주소는 \/en 같은 언어 표시/)).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByLabelText(/옛 주소/));
    });
    reply = () =>
      problem(409, 'conflict', {
        detail: '같은 옛 주소의 규칙이 이미 있습니다. 먼저 삭제한 뒤 다시 추가해 주세요.',
      });
    fireEvent.click(form.getByRole('button', { name: '규칙 추가' }));

    expect(await screen.findByText(/^같은 옛 주소의 규칙이 이미 있습니다/)).toBeDefined();
    expect(screen.getByLabelText<HTMLInputElement>(/옛 주소/).value).toBe('/en/intro');
  });

  it('권한에 따라 [규칙 추가]와 삭제 동작이 보인다. 삭제는 확인을 거친다', async () => {
    let rules = [rule()];
    const REMOVE = 'DELETE /api/admin/redirects/2';
    const backend = createBackend({
      [ME]: () => json(200, redirectAdmin(['VIEW', 'DELETE'])),
      [LIST]: () => json(200, page(rules)),
      [REMOVE]: () => {
        rules = [];
        return empty();
      },
    });

    mountApp(backend.client, '/redirects');
    await heading('옛 주소 연결');

    expect(screen.queryByRole('button', { name: '규칙 추가' })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '/intro 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '규칙 삭제' }));
    const dialog = within(screen.getByRole('alertdialog', { name: '규칙 삭제' }));
    expect(dialog.getByText(/^\/intro → \/about 규칙을 삭제합니다/)).toBeDefined();
    expect(document.activeElement).toBe(dialog.getByRole('button', { name: '취소' }));
    fireEvent.click(dialog.getByRole('button', { name: '규칙 삭제' }));

    expect((await notice()).getByText('/intro의 규칙을 삭제했습니다.')).toBeDefined();
    expect(await screen.findByText('연결 규칙이 없습니다')).toBeDefined();
  });

  it('조회 권한만 있으면 동작 메뉴가 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, redirectAdmin(['VIEW'])),
      [LIST]: () => json(200, page([rule()])),
    });

    mountApp(backend.client, '/redirects');
    await heading('옛 주소 연결');

    expect(screen.queryByRole('button', { name: '/intro 관리' })).toBeNull();
  });
});

describe('사이트 설정', () => {
  const LIST = 'GET /api/admin/settings';
  const AI = 'GET /api/admin/settings/ai-crawlers/status';
  const item = (overrides: Partial<SettingItem> = {}): SettingItem => ({
    key: 'site.sample.page-size',
    label: '목록의 한 쪽 글 수',
    help: '공개 목록의 한 쪽에 보일 글의 수입니다.',
    moreHelp: null,
    basis: null,
    group: { id: 'sample', title: '견본 기능', order: 600 },
    format: 'integer',
    options: [],
    optionLabels: {},
    localized: false,
    superAdminOnly: true,
    permission: null,
    requiresReauth: false,
    requiresReason: false,
    readOnly: false,
    required: false,
    defaultValue: 20,
    min: null,
    max: null,
    unit: null,
    screen: null,
    form: null,
    values: [
      { locale: null, value: 20, stored: false, version: 0, updatedAt: null, summary: null },
    ],
    ...overrides,
  });
  const NAME = item({
    key: 'kasl.site.name',
    label: '사이트 이름',
    help: null,
    group: { id: 'basic', title: '기본 정보', order: 100 },
    format: 'string',
    localized: true,
    required: true,
    defaultValue: '',
    values: [
      {
        locale: 'ko',
        value: '데모문화재단',
        stored: true,
        version: 3,
        updatedAt: '2026-11-20T01:00:00Z',
        summary: null,
      },
      { locale: 'en', value: '', stored: false, version: 0, updatedAt: null, summary: null },
    ],
  });
  const CRAWLERS = item({
    key: 'kasl.seo.ai-crawlers',
    label: 'AI 크롤러',
    group: { id: 'search', title: '검색·AI 수집', order: 200 },
    format: 'enum',
    options: ['BLOCK', 'ALLOW'],
    // 값의 이름은 서버가 준다
    optionLabels: { BLOCK: '차단', ALLOW: '허용' },
    requiresReauth: true,
    requiresReason: true,
    defaultValue: 'BLOCK',
    values: [
      { locale: null, value: 'BLOCK', stored: false, version: 0, updatedAt: null, summary: null },
    ],
  });
  const DOMESTIC = item({
    key: 'kasl.access.admin-domestic-only',
    label: '관리자 접속은 국내 IP만',
    group: { id: 'security', title: '보안·접근', order: 300 },
    help: '이 값은 IP 접근 제어 화면에서 바꾸세요.',
    format: 'boolean',
    readOnly: true,
    requiresReauth: true,
    requiresReason: true,
    defaultValue: true,
    values: [
      { locale: null, value: true, stored: false, version: 0, updatedAt: null, summary: null },
    ],
  });
  const ai = (overrides: Partial<AiCrawlerStatus> = {}): AiCrawlerStatus => ({
    policy: 'BLOCK',
    customized: false,
    edgeSync: true,
    edgePending: false,
    pendingPolicy: null,
    changedAt: null,
    alertRecipients: 2,
    ...overrides,
  });
  const card = (label: string) => within(screen.getByRole('region', { name: label }));

  it('값의 종류에 맞게 글자와 값을 오간다', () => {
    expect(settingToText('list', ['03-01', '09-01'])).toBe('03-01\n09-01');
    expect(settingToText('json', { a: 1 })).toBe('{\n  "a": 1\n}');
    expect(settingToText('boolean', true)).toBe('true');
    expect(settingFromText('integer', ' 25 ')).toEqual({ value: 25 });
    expect(settingFromText('integer', '2.5')).toEqual({ error: 'integer' });
    expect(settingFromText('boolean', 'false')).toEqual({ value: false });
    expect(settingFromText('duration', 'pt15m')).toEqual({ value: 'PT15M' });
    expect(settingFromText('duration', '15분')).toEqual({ error: 'duration' });
    // 시간 칸은 일을 P2D로 적고, 서버의 Duration 글(시간)로 바꿔 보낸다
    expect(settingFromText('duration', 'P2D')).toEqual({ value: 'PT48H' });
    expect(settingFromText('period', 'P1Y')).toEqual({ value: 'P1Y' });
    expect(settingFromText('period', 'PT1H')).toEqual({ error: 'period' });
    expect(settingFromText('list', ' 03-01 \n\n09-01\n')).toEqual({ value: ['03-01', '09-01'] });
    expect(settingFromText('json', '{"a":1}')).toEqual({ value: { a: 1 } });
    expect(settingFromText('json', '{a:1}')).toEqual({ error: 'json' });
    expect(settingFromText('string', '  이름 ')).toEqual({ value: '이름' });
  });

  it('시간 칸은 [숫자][분·시간·일]과 서버의 시간 글을 오간다', () => {
    expect(parseDuration('PT15M')).toEqual({ amount: '15', unit: 'M' });
    expect(parseDuration('pt8h')).toEqual({ amount: '8', unit: 'H' });
    expect(parseDuration('P1D')).toEqual({ amount: '1', unit: 'D' });
    // 서버가 돌려주는 형식은 그대로 둔다(48시간), 섞인 값은 나머지 없이 나눠지는 가장 큰 단위로
    expect(parseDuration('PT48H')).toEqual({ amount: '48', unit: 'H' });
    expect(parseDuration('PT1H30M')).toEqual({ amount: '90', unit: 'M' });
    expect(parseDuration('PT2H0M')).toEqual({ amount: '2', unit: 'H' });
    expect(parseDuration('P1DT24H')).toEqual({ amount: '2', unit: 'D' });
    // 숫자를 지우는 중의 글도 나눈다
    expect(parseDuration('PTM')).toEqual({ amount: '', unit: 'M' });
    // 잘못 입력한 숫자도 칸에 남아 있어야 오류를 보고 고칠 수 있다. 저장할 수는 없다
    expect(parseDuration('PT1.5H')).toEqual({ amount: '1.5', unit: 'H' });
    expect(isCompleteDuration('PT1.5H')).toBe(false);
    expect(parsePeriod('P1.5Y')).toEqual({ unset: false, amount: '1.5', unit: 'Y' });
    expect(isCompletePeriod('P1.5Y', false)).toBe(false);
    // 초가 남는 값과 다른 모양은 나눌 수 없다
    expect(parseDuration('PT90S')).toBeNull();
    expect(parseDuration('P1M')).toBeNull();
    expect(parseDuration('15분')).toBeNull();
    expect(formatDurationText({ amount: '15', unit: 'M' })).toBe('PT15M');
    expect(formatDurationText({ amount: '3', unit: 'D' })).toBe('P3D');
    expect(isCompleteDuration('PT15M')).toBe(true);
    expect(isCompleteDuration('PTM')).toBe(false);
    expect(isCompleteDuration('PT1.5H')).toBe(false);
  });

  it('기간 칸은 [숫자][년·개월·일]과 "아직 고르지 않음"(P0D)을 서버 값과 오간다', () => {
    expect(periodToDraft('P0D')).toEqual({ set: false, amount: '', unit: 'M' });
    expect(periodToDraft('P3Y')).toEqual({ set: true, amount: '3', unit: 'Y' });
    expect(periodToDraft('P1Y6M')).toEqual({ set: true, amount: '18', unit: 'M' });
    expect(periodToDraft('P90D')).toEqual({ set: true, amount: '90', unit: 'D' });
    expect(draftToPeriod({ set: false, amount: '5', unit: 'Y' })).toBe('P0D');
    expect(draftToPeriod({ set: true, amount: ' 6 ', unit: 'M' })).toBe('P6M');
    expect(draftToPeriod({ set: true, amount: '0', unit: 'M' })).toBeNull();
    expect(draftToPeriod({ set: true, amount: '1.5', unit: 'Y' })).toBeNull();
  });

  it('같은 묶음 폼의 키는 첫 키의 자리에 한 덩어리로 모이고, 모듈의 전용 구역은 이어 붙인다', () => {
    const form = { id: 'limits', title: '한도', help: null, basis: [], inactive: null };
    const a = item({ key: 'a', form });
    const b = item({ key: 'b' });
    const c = item({ key: 'c', form });
    expect(tabEntries([a, b, c]).map((entry) => entry.items.map((each) => each.key))).toEqual([
      ['a', 'c'],
      ['b'],
    ]);
    const Part = () => null;
    const merged = mergeExtensions([
      { settingsSections: [{ group: 'x', keys: ['k1'], component: Part }] },
      { headerActions: Part, settingsSections: [{ group: 'y', keys: ['k2'], component: Part }] },
    ]);
    expect(merged.settingsSections?.map((section) => section.group)).toEqual(['x', 'y']);
    expect(merged.headerActions).toBe(Part);
  });

  it('묶음 폼은 범위·단위를 보이고 사유 하나로 함께 저장하며, 거부된 칸은 그 칸에 잇는다', async () => {
    const form = {
      id: 'ai-admin-limits',
      title: '관리자 AI 사용 한도',
      help: '비용이 늘지 않게 제한하는 한도입니다.',
      basis: [],
      inactive: null,
    };
    const limit = (key: string, label: string, value: number) =>
      item({
        key,
        label,
        help: null,
        group: { id: 'ai', title: 'AI', order: 500 },
        readOnly: true,
        requiresReason: true,
        min: 1,
        max: 200,
        unit: '회',
        form,
        defaultValue: value,
        values: [
          { locale: null, value, stored: false, version: 0, updatedAt: null, summary: null },
        ],
      });
    const DAILY = limit('kasl.ai.admin-daily-requests', '하루 요청 수', 100);
    const MESSAGES = limit('kasl.ai.admin-assistant.max-messages', '대화 하나의 질문 수', 20);
    const SAVE = 'PUT /api/admin/settings/forms/ai-admin-limits';
    let reject = true;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [DAILY, MESSAGES]),
      [SAVE]: () =>
        reject
          ? problem(400, 'validation', {
              errors: [
                { field: 'kasl.ai.admin-assistant.max-messages', message: '200까지입니다.' },
              ],
            })
          : json(200, [DAILY, MESSAGES]),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const section = within(screen.getByRole('region', { name: '관리자 AI 사용 한도' }));
    // 키마다 카드가 아니라 한 폼이다
    expect(screen.queryByRole('region', { name: '하루 요청 수' })).toBeNull();
    expect(section.getAllByText('1~200회 사이로 입력합니다.').length).toBe(2);

    fireEvent.change(section.getByRole('textbox', { name: /^대화 하나의 질문 수/ }), {
      target: { value: '300' },
    });
    fireEvent.click(section.getByRole('button', { name: '관리자 AI 사용 한도 저장' }));
    expect(backend.count(SAVE)).toBe(0);
    expect(
      (await section.findAllByText(/^이 설정을 변경하려면 사유를 입력해야 합니다/)).length,
    ).toBeGreaterThan(0);

    fireEvent.change(section.getByRole('textbox', { name: /^사유/ }), {
      target: { value: '비용 조정' },
    });
    fireEvent.click(section.getByRole('button', { name: '관리자 AI 사용 한도 저장' }));
    expect(await section.findByText('200까지입니다.')).toBeDefined();
    expect(
      section.getByRole('textbox', { name: /^대화 하나의 질문 수/ }).getAttribute('aria-invalid'),
    ).toBe('true');
    expect(backend.bodyOf(SAVE)).toEqual({
      values: { 'kasl.ai.admin-daily-requests': 100, 'kasl.ai.admin-assistant.max-messages': 300 },
      versions: { 'kasl.ai.admin-daily-requests': 0, 'kasl.ai.admin-assistant.max-messages': 0 },
      reason: '비용 조정',
    });

    reject = false;
    fireEvent.change(section.getByRole('textbox', { name: /^대화 하나의 질문 수/ }), {
      target: { value: '30' },
    });
    fireEvent.click(section.getByRole('button', { name: '관리자 AI 사용 한도 저장' }));
    expect(await actionDone('"관리자 AI 사용 한도"를 저장했습니다.')).toBeDefined();
  });

  it('묶음 폼도 다른 관리자가 먼저 바꿨으면(409) 고치던 값을 남기고, 누를 때만 지금 값으로 다시 채운다', async () => {
    const form = { id: 'limits', title: '사용 한도', help: null, basis: [], inactive: null };
    const limit = (value: number, version: number) =>
      item({
        key: 'site.sample.limit',
        label: '하루 요청 수',
        readOnly: true,
        form,
        values: [{ locale: null, value, stored: true, version, updatedAt: null, summary: null }],
      });
    const SAVE = 'PUT /api/admin/settings/forms/limits';
    let current = limit(100, 1);
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [current]),
      [SAVE]: () => {
        current = limit(50, 2);
        return problem(409, 'conflict', { detail: '다른 관리자가 먼저 수정했습니다.' });
      },
    });
    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const section = within(screen.getByRole('region', { name: '사용 한도' }));
    const input = () => section.getByRole<HTMLInputElement>('textbox', { name: /^하루 요청 수/ });
    fireEvent.change(input(), { target: { value: '70' } });
    fireEvent.click(section.getByRole('button', { name: '사용 한도 저장' }));

    const reload = await section.findByRole('button', { name: '최신 내용 다시 불러오기' });
    expect(input().value).toBe('70');
    expect(backend.bodyOf(SAVE)).toMatchObject({ versions: { 'site.sample.limit': 1 } });
    fireEvent.click(reload);
    await waitFor(() => {
      expect(input().value).toBe('50');
    });
  });

  it('폼이 지금 쓰이지 않으면 칸 대신 그 이유 한 줄만 보인다', async () => {
    const form = {
      id: 'ai-visitor-limits',
      title: '방문자 AI 질문 한도',
      help: null,
      basis: [],
      inactive: '방문자 AI가 비활성화되어 있습니다.',
    };
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () =>
        json(200, [item({ key: 'kasl.ai.visitor-assistant.ip-per-day', readOnly: true, form })]),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const section = within(screen.getByRole('region', { name: '방문자 AI 질문 한도' }));
    expect(section.getByText('방문자 AI가 비활성화되어 있습니다.')).toBeDefined();
    expect(section.queryByRole('textbox')).toBeNull();
  });

  it('전용 화면에서 바꾸는 키는 서버의 요약과 화면 링크를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () =>
        json(200, [
          item({
            key: 'kasl.ai.translation.glossary',
            label: 'AI 번역 용어집',
            format: 'json',
            readOnly: true,
            screen: '/ai/glossary',
            values: [
              {
                locale: null,
                value: { terms: [], keep: [] },
                stored: false,
                version: 0,
                updatedAt: null,
                summary: '용어 3개, 번역하지 않을 용어 1개',
              },
            ],
          }),
        ]),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const glossary = card('AI 번역 용어집');
    expect(glossary.getByText('용어 3개, 번역하지 않을 용어 1개')).toBeDefined();
    expect(
      glossary
        .getByRole('link', { name: '"AI 번역 용어집"을 변경하는 화면으로' })
        .getAttribute('href'),
    ).toMatch(/\/ai\/glossary$/);
  });

  it('바꿀 수 있는 설정이 없으면 빈 상태를 보이고, 최고관리자가 아니면 AI 크롤러 상태를 부르지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: false, superAdminFeatures: [] })),
      [LIST]: () => json(200, []),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');

    expect(screen.getByText('변경할 수 있는 설정이 없습니다')).toBeDefined();
    expect(backend.count(AI)).toBe(0);
  });

  it('설정을 묶음별 탭으로 나눈다: 묶음의 순서대로, 기타는 맨 뒤, 처음에는 첫 탭', async () => {
    const OTHER = item({
      key: 'site.sample.retention',
      label: '문의 보관 기간',
      group: { id: 'other', title: '기타', order: 2147483647 },
    });
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [OTHER, item(), DOMESTIC, CRAWLERS, NAME]),
      [AI]: () => json(200, ai()),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const tablist = within(screen.getByRole('tablist', { name: '설정 묶음' }));

    expect(tablist.getAllByRole('tab').map((tab) => tab.textContent)).toEqual([
      '기본 정보',
      '검색·AI 수집',
      '보안·접근',
      '견본 기능',
      '기타',
    ]);
    expect(tablist.getByRole('tab', { name: '기본 정보' }).getAttribute('aria-selected')).toBe(
      'true',
    );
    const panel = within(screen.getByRole('tabpanel', { name: '기본 정보' }));
    expect(panel.getByRole('region', { name: '사이트 이름' })).toBeDefined();
    expect(screen.queryByRole('region', { name: 'AI 크롤러' })).toBeNull();
  });

  it('개인정보 처리방침 탭은 기본 정보 다음이고, 열람 요구에 답변할 때 넣는 안내 문구를 선택지 위에 보이고 기본값 없이 골라 사유 없이 저장한다', async () => {
    const NOTICE = 'GET /api/admin/retention-holds/access-response-notice';
    const NOTICE_SAVE = 'PUT /api/admin/retention-holds/access-response-notice';
    const undecided = {
      choice: 'UNDECIDED' as const,
      text: '관련 법률이 공개를 금지하거나 제한하는 정보는 포함되지 않을 수 있습니다.',
      defaultText: '관련 법률이 공개를 금지하거나 제한하는 정보는 포함되지 않을 수 있습니다.',
      customized: false,
    };
    const choiceKey = item({
      key: 'kasl.retention.access-response-notice',
      label: '개인정보 열람 요구의 안내 문구를 표시하는 방법',
      group: { id: 'privacy', title: '개인정보 처리방침', order: 150 },
      format: 'enum',
      options: ['UNDECIDED', 'INCLUDE', 'OMIT'],
      readOnly: true,
      defaultValue: 'UNDECIDED',
    });
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [CRAWLERS, choiceKey, NAME]),
      [AI]: () => json(200, ai()),
      [NOTICE]: () => json(200, undecided),
      [NOTICE_SAVE]: () => json(200, { ...undecided, choice: 'INCLUDE' }),
    });

    mountApp(backend.client, '/site-settings?tab=privacy');
    await heading('사이트 설정');
    const tablist = within(screen.getByRole('tablist', { name: '설정 묶음' }));
    expect(tablist.getAllByRole('tab').map((tab) => tab.textContent)).toEqual([
      '기본 정보',
      '개인정보 처리방침',
      '검색·AI 수집',
    ]);
    const panel = within(screen.getByRole('tabpanel', { name: '개인정보 처리방침' }));
    const section = within(
      await panel.findByRole('region', {
        name: '개인정보 열람 요구에 답변할 때 추가하는 안내 문구',
      }),
    );
    // 구역이 다루는 키는 따로 카드로 보이지 않는다
    expect(
      screen.queryByRole('region', { name: '개인정보 열람 요구의 안내 문구를 표시하는 방법' }),
    ).toBeNull();

    // 고르기 전에도 안내 문구의 전문이 선택지 위에 보인다
    const quote = section.getByRole('blockquote');
    expect(quote.textContent).toBe(undecided.text);
    const include = section.getByRole<HTMLInputElement>('radio', {
      name: '위 안내 문구를 누구에게나 항상 안내합니다',
    });
    const omit = section.getByRole<HTMLInputElement>('radio', {
      name: '위 안내 문구를 숨긴 내역이 있는 사람에게만 안내합니다',
    });
    expect(quote.compareDocumentPosition(include) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect([include.checked, omit.checked]).toEqual([false, false]);
    // 두 선택지의 설명과 장단점이 선택지의 설명으로 읽힌다
    const description = (radio: HTMLElement) =>
      document
        .getElementById(radio.getAttribute('aria-describedby') ?? '')
        ?.textContent.split('\n');
    expect(description(include)).toEqual([
      '개인정보 열람을 요구한 사람에게 답변할 때, 숨긴 내역이 있든 없든 항상 위 안내 문구를 표시합니다.',
      '개인정보 처리방침에도 같은 내용을 표시합니다.',
      '장점: 모두에게 같은 문구를 안내하므로, 당사자가 수사 사실을 알아채기 어렵습니다.',
      '단점: 숨긴 내역이 없는 사람도 숨겨진 내역이 있다고 오해할 수 있습니다.',
    ]);
    expect(description(omit)).toEqual([
      '개인정보 열람을 요구한 사람에게 답변할 때, 숨긴 내역이 있는 경우에만 위 안내 문구를 표시합니다.',
      '장점: 숨긴 내역이 없는 사람은 안내 문구를 받지 않으므로 오해할 일이 없습니다.',
      '단점: 당사자만 안내 문구를 받으므로, 수사 사실을 알아챌 수 있습니다.',
    ]);
    // 사유는 묻지 않는다
    expect(section.queryByRole('textbox')).toBeNull();
    fireEvent.click(section.getByRole('button', { name: '안내 문구 설정 저장' }));
    expect(section.getByText('하나를 선택해 주세요.')).toBeDefined();
    expect(backend.count(NOTICE_SAVE)).toBe(0);

    // 답변에 자동으로 들어가는 곳과 직접 적을 곳은 누구에게나 안내하기로 고를 때만 보인다
    fireEvent.click(omit);
    expect(section.queryByText(/^자동으로 들어가는 곳/)).toBeNull();
    fireEvent.click(include);
    expect(
      section.getByText(
        '자동으로 들어가는 곳: 새로 만드는 개인정보 처리방침 초안, 회원의 "내 정보" 화면(회원 기능이 있는 사이트)',
      ),
    ).toBeDefined();
    expect(
      section.getByText(
        '직접 입력할 곳: 이메일이나 서면으로 보내는 답변(위 문구를 복사해 붙입니다)',
      ),
    ).toBeDefined();
    // 고치는 칸은 [안내 문구 수정]을 눌러야 열리고, 취소하면 적은 것을 버리고 닫힌다
    const edit = () => section.getByRole('button', { name: '안내 문구 수정' });
    const field = () => section.getByRole('textbox', { name: /^안내 문구/ });
    expect(section.queryByRole('textbox')).toBeNull();
    fireEvent.click(edit());
    expect(document.activeElement).toBe(field());
    expect(section.queryByRole('button', { name: '기본 문구로 되돌리기' })).toBeNull();
    fireEvent.change(field(), { target: { value: '버릴 안내입니다.' } });
    // 입력한 것이 있으면 버리기 전에 묻는다
    fireEvent.click(section.getByRole('button', { name: '수정 취소' }));
    fireEvent.click(within(await formLeaveQuestion()).getByRole('button', { name: '계속 입력' }));
    expect(field()).toHaveProperty('value', '버릴 안내입니다.');
    fireEvent.click(section.getByRole('button', { name: '수정 취소' }));
    fireEvent.click(
      within(await formLeaveQuestion()).getByRole('button', { name: '저장하지 않고 닫기' }),
    );
    expect(section.queryByRole('textbox')).toBeNull();
    expect(document.activeElement).toBe(edit());
    expect(quote.textContent).toBe(undecided.text);
    // 비우고 저장하면 칸에 알리고 보내지 않는다. 기본 문구는 버튼 하나로 되돌린다
    fireEvent.click(edit());
    fireEvent.change(field(), { target: { value: ' ' } });
    fireEvent.click(section.getByRole('button', { name: '안내 문구 설정 저장' }));
    expect(section.getByText(/^문구를 입력해 주세요\./)).toBeDefined();
    expect(document.activeElement).toBe(field());
    expect(backend.count(NOTICE_SAVE)).toBe(0);
    fireEvent.click(section.getByRole('button', { name: '기본 문구로 되돌리기' }));
    expect(quote.textContent).toBe(undecided.text);
    // 고치는 대로 위의 문구도 바뀐다
    fireEvent.change(field(), { target: { value: '고친 안내입니다.' } });
    expect(quote.textContent).toBe('고친 안내입니다.');
    fireEvent.click(section.getByRole('button', { name: '안내 문구 설정 저장' }));

    expect(await actionDone('안내 문구 설정을 저장했습니다.')).toBeDefined();
    expect(backend.bodyOf(NOTICE_SAVE)).toEqual({ choice: 'INCLUDE', text: '고친 안내입니다.' });
    expect(section.queryByRole('textbox')).toBeNull();
  });

  it('화면을 연 뒤 다른 관리자가 문서를 시행해 서버가 이름이 변경된 사유를 물으면(400) 다시 읽어 사유 칸을 그리고 초점을 옮긴다', async () => {
    const CONTACTS = 'GET /api/admin/policy-contacts';
    const SAVE = 'PUT /api/admin/policy-contacts';
    const contacts = {
      organizationType: 'nonprofit',
      processorName: '데모재단',
      processorNameStored: true,
      configuredProcessorName: null,
      processorNameInEffect: false,
      officerName: '김보호',
      officerTitle: '사무국장',
      officerPhone: '02-000-0000',
      officerEmail: 'privacy@example.org',
      officerDepartment: '사무국',
      accessDepartment: '사무국',
      accessContact: '02-000-0000',
      noDepartment: false,
      missingRequired: [],
      missingRecommended: [],
      version: '1',
    };
    let inEffect = false;
    let saves = 0;
    const message = '이름이 변경된 사유를 골라 주세요.';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [NAME, CRAWLERS]),
      [AI]: () => json(200, ai()),
      [CONTACTS]: () => json(200, { ...contacts, processorNameInEffect: inEffect }),
      [SAVE]: () => {
        saves += 1;
        if (saves === 1) {
          // 화면을 연 뒤 다른 관리자가 처리방침을 시행했다
          inEffect = true;
          return problem(400, 'validation', { errors: [{ field: 'nameChange', message }] });
        }
        return json(200, {
          ...contacts,
          processorName: '예시재단',
          processorNameInEffect: true,
          version: '2',
        });
      },
    });

    mountApp(backend.client, '/site-settings?tab=privacy');
    await heading('사이트 설정');
    const name = await screen.findByRole('textbox', { name: /법인·단체 이름/ });
    fireEvent.change(name, { target: { value: '예시재단' } });
    expect(screen.queryByRole('radiogroup', { name: /^이름이 변경된 사유/ })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }));

    const reason = await screen.findByRole('radiogroup', { name: /^이름이 변경된 사유/ });
    expect(backend.count(CONTACTS)).toBe(2);
    expect(within(reason).getByText(message)).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(within(reason).getAllByRole('radio')[0]);
    });
    // 적은 이름은 그대로 남는다
    expect((name as HTMLInputElement).value).toBe('예시재단');

    fireEvent.click(within(reason).getByRole('radio', { name: /상호\(명칭\)만/ }));
    fireEvent.click(screen.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }));
    expect(await actionDone('저장했습니다.')).toBeDefined();
    expect(backend.bodyOf(SAVE)).toMatchObject({
      processorName: '예시재단',
      version: '1',
      nameChange: 'rename',
    });
  });

  it('사유를 묻는 400 뒤 다시 읽은 연락처의 version이 바뀌었으면 보낸 값으로 덮어쓰지 않고 쓰던 값을 둔 채 알린다. 누를 때만 지금 값으로 다시 채운다', async () => {
    const CONTACTS = 'GET /api/admin/policy-contacts';
    const SAVE = 'PUT /api/admin/policy-contacts';
    const contacts = {
      organizationType: 'nonprofit',
      processorName: '데모재단',
      processorNameStored: true,
      configuredProcessorName: null,
      processorNameInEffect: false,
      officerName: '김보호',
      officerTitle: '사무국장',
      officerPhone: '02-000-0000',
      officerEmail: 'privacy@example.org',
      officerDepartment: '사무국',
      accessDepartment: '사무국',
      accessContact: '02-000-0000',
      noDepartment: false,
      missingRequired: [],
      missingRecommended: [],
      version: '1',
    };
    let current = contacts;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [NAME, CRAWLERS]),
      [AI]: () => json(200, ai()),
      [CONTACTS]: () => json(200, current),
      [SAVE]: () => {
        current = {
          ...contacts,
          processorName: '견본재단',
          processorNameInEffect: true,
          version: '2',
        };
        return problem(400, 'validation', {
          errors: [{ field: 'nameChange', message: '이름이 변경된 사유를 골라 주세요.' }],
        });
      },
    });

    mountApp(backend.client, '/site-settings?tab=privacy');
    await heading('사이트 설정');
    const name = await screen.findByRole('textbox', { name: /법인·단체 이름/ });
    fireEvent.change(name, { target: { value: '예시재단' } });
    fireEvent.click(screen.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }));

    expect(
      await screen.findByText(/^저장하지 못했습니다: 다른 관리자가 이 정보를 먼저 변경했습니다/, {
        selector: '[data-kasl-action-status="failed"] *',
      }),
    ).toBeDefined();
    expect((name as HTMLInputElement).value).toBe('예시재단');
    // 다시 눌러도 새 버전으로 덮어쓰지 않는다
    fireEvent.click(screen.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }));
    await waitFor(() => {
      expect(backend.count(SAVE)).toBe(2);
    });
    expect(backend.bodyOf(SAVE)).toMatchObject({ processorName: '예시재단', version: '1' });
    fireEvent.click(await screen.findByRole('button', { name: '최신 내용 다시 불러오기' }));
    await waitFor(() => {
      expect(screen.getByRole<HTMLInputElement>('textbox', { name: /법인·단체 이름/ }).value).toBe(
        '견본재단',
      );
    });
    expect(screen.queryByRole('radiogroup', { name: /^이름이 변경된 사유/ })).toBeNull();
  });

  it('공공기관으로 설정한 사이트의 처리자 이름 칸은 비영리와 같은 이름이다', async () => {
    const CONTACTS = 'GET /api/admin/policy-contacts';
    const contacts = {
      organizationType: 'public',
      processorName: '데모재단',
      processorNameStored: true,
      configuredProcessorName: null,
      processorNameInEffect: false,
      officerName: '김보호',
      officerTitle: '사무국장',
      officerPhone: '02-000-0000',
      officerEmail: 'privacy@example.org',
      officerDepartment: '사무국',
      accessDepartment: '사무국',
      accessContact: '02-000-0000',
      noDepartment: false,
      missingRequired: [],
      missingRecommended: [],
      version: '1',
    };
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [NAME, CRAWLERS]),
      [AI]: () => json(200, ai()),
      [CONTACTS]: () => json(200, contacts),
    });

    mountApp(backend.client, '/site-settings?tab=privacy');
    await heading('사이트 설정');

    const name = await screen.findByRole('textbox', { name: /법인·단체 이름/ });
    expect((name as HTMLInputElement).value).toBe('데모재단');
  });

  it('처리방침에 적는 정보는 필수 항목이 남으면 상태 줄로 알리고, 저장을 누른 뒤에만 묶음 설명 아래에 오류로 알려 두 칸의 설명에 잇는다', async () => {
    const CONTACTS = 'GET /api/admin/policy-contacts';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [NAME]),
      [AI]: () => json(200, ai()),
      [CONTACTS]: () =>
        json(200, {
          organizationType: 'nonprofit',
          processorName: '데모재단',
          processorNameStored: true,
          configuredProcessorName: null,
          processorNameInEffect: false,
          officerName: '',
          officerTitle: '',
          officerPhone: '02-000-0000',
          officerEmail: '',
          officerDepartment: '',
          accessDepartment: '',
          accessContact: '',
          noDepartment: false,
          missingRequired: ['officerIdentity'],
          missingRecommended: ['officerName', 'officerDepartment', 'officerEmail'],
          version: '1',
        }),
    });

    mountApp(backend.client, '/site-settings?tab=privacy');
    await heading('사이트 설정');
    const section = within(
      await screen.findByRole('region', { name: '개인정보 처리방침에 기재하는 정보' }),
    );
    expect(
      section
        .getByText('필수 항목이 남았습니다: 성명이나 담당부서 이름.')
        .closest('[data-kasl-notice]')?.textContent,
    ).toMatch(/^주의: /);
    // 필수가 남아 있는 동안에는 권장(선택)을 함께 말하지 않는다
    expect(section.queryByText(/까지 입력하면 더 좋습니다/)).toBeNull();
    const group = section.getByRole('group', { name: '개인정보 보호책임자와 담당부서' });
    expect(group.getAttribute('aria-describedby')).toBeTruthy();
    // 둘 가운데 하나인 칸에는 필수 표시가 없고, 남은 일 안내가 두 칸의 설명으로 읽힌다
    const name = section.getByRole<HTMLInputElement>('textbox', { name: /^성명/ });
    const department = section.getByRole<HTMLInputElement>('textbox', {
      name: /^개인정보 보호 담당부서/,
    });
    expect(name.required).toBe(false);
    const identity = '성명이나 담당부서 이름 가운데 하나를 입력해 주세요.';
    // 아무것도 누르지 않았으면 오류로 보이지 않고 묶음의 설명만 안내한다
    expect(section.queryByText(identity)).toBeNull();
    fireEvent.click(
      section.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }),
    );
    const hint = section.getByText(identity);
    expect(hint.className).toContain('text-danger');
    for (const input of [name, department]) {
      expect(input.getAttribute('aria-describedby')?.split(' ')).toContain(hint.id);
    }
    // 연락처는 채웠으므로 그 안내는 없다
    expect(section.queryByText('전화번호나 이메일 가운데 하나를 입력해 주세요.')).toBeNull();
    // 하나를 입력하면 오류가 바로 사라진다
    fireEvent.change(name, { target: { value: '김하늘' } });
    expect(section.queryByText(identity)).toBeNull();
  });

  it('처리방침에 적는 정보에서 "담당부서가 따로 없습니다"를 고르면 담당부서 칸만 비워 쓸 수 없게 하고, 저장 전에 풀면 되살리며, 열람 청구 접수 부서는 그대로 보낸다', async () => {
    const CONTACTS = 'GET /api/admin/policy-contacts';
    const CONTACTS_SAVE = 'PUT /api/admin/policy-contacts';
    const contacts = {
      organizationType: 'commercial',
      processorName: '데모상회',
      processorNameStored: true,
      configuredProcessorName: null,
      processorNameInEffect: false,
      officerName: '김하늘',
      officerTitle: '대표',
      officerPhone: '02-000-0000',
      officerEmail: 'privacy@example.org',
      officerDepartment: '',
      accessDepartment: '민원실',
      accessContact: '02-000-0000',
      noDepartment: false,
      missingRequired: [],
      missingRecommended: ['officerDepartment'],
      version: '1',
    };
    const privacyKey = item({
      key: 'kasl.retention.access-response-notice',
      label: '개인정보 열람 요구의 안내 문구를 표시하는 방법',
      group: { id: 'privacy', title: '개인정보 처리방침', order: 150 },
      format: 'enum',
      options: ['UNDECIDED', 'INCLUDE', 'OMIT'],
      readOnly: true,
      defaultValue: 'UNDECIDED',
    });
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [privacyKey, NAME]),
      [AI]: () => json(200, ai()),
      [CONTACTS]: () => json(200, contacts),
      [CONTACTS_SAVE]: () =>
        json(200, {
          ...contacts,
          accessDepartment: '고객지원팀',
          noDepartment: true,
          missingRecommended: [],
          version: '2',
        }),
    });

    mountApp(backend.client, '/site-settings?tab=privacy');
    await heading('사이트 설정');
    const section = within(
      await screen.findByRole('region', { name: '개인정보 처리방침에 기재하는 정보' }),
    );
    const box = (name: RegExp) => section.getByRole<HTMLInputElement>('textbox', { name });
    const department = box(/^개인정보 보호 담당부서/);
    const none = section.getByRole<HTMLInputElement>('checkbox', {
      name: /^담당부서가 따로 없습니다/,
    });
    // 체크박스는 담당부서 칸보다 앞에 있다
    expect(
      none.compareDocumentPosition(department) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
    expect(department.disabled).toBe(false);
    // 소상공인은 따로 지정하지 않으면 대표자가 보호책임자라는 안내 (법 제31조 ②)
    expect(section.getByText(/사업주나 대표자가 보호책임자가 되므로/)).toBeDefined();

    // 저장한 값의 판정을 글로 보인다: 법정 최소는 채웠고 권장하는 부서 이름이 남았다
    expect(
      section.getByText(
        '필수 항목은 모두 입력했습니다. 담당부서 이름까지 입력하면 더 좋습니다(선택).',
      ),
    ).toBeDefined();

    fireEvent.change(department, { target: { value: '총무팀' } });
    fireEvent.click(none);
    // 칸은 그대로 보이고 비어 있으며 쓸 수 없다. 열람 청구 접수 부서의 두 칸은 값과 함께 그대로 쓸 수 있다
    expect(box(/^개인정보 보호 담당부서/)).toBe(department);
    expect(department.disabled).toBe(true);
    expect(department.value).toBe('');
    expect(box(/^부서 이름/).disabled).toBe(false);
    expect(box(/^연락처/).disabled).toBe(false);
    expect(box(/^연락처/).value).toBe('02-000-0000');

    // 저장하기 전에 풀면 고르기 전에 적은 값이 돌아온다
    fireEvent.click(none);
    expect(department.disabled).toBe(false);
    expect(department.value).toBe('총무팀');

    fireEvent.click(none);
    fireEvent.change(box(/^부서 이름/), { target: { value: '고객지원팀' } });

    fireEvent.click(
      section.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }),
    );
    await waitFor(() => {
      expect(backend.count(CONTACTS_SAVE)).toBe(1);
    });
    // 쓸 수 없는 담당부서 칸은 비워 보내고 열람 청구 접수 부서는 적은 대로 보낸다
    expect(backend.bodyOf(CONTACTS_SAVE)).toMatchObject({
      noDepartment: true,
      officerDepartment: '',
      accessDepartment: '고객지원팀',
      accessContact: '02-000-0000',
      accessByOfficer: false,
      version: '1',
    });
    expect(none.checked).toBe(true);
    expect(await section.findByText('필수 항목과 권장 항목을 모두 입력했습니다.')).toBeDefined();
    expect(box(/^부서 이름/).value).toBe('고객지원팀');

    // 저장한 뒤에 풀면 되살리지 않는다
    fireEvent.click(none);
    expect(department.disabled).toBe(false);
    expect(department.value).toBe('');
  });

  it('초안 작성 도우미에서 답한 내용은 개인정보 처리방침 탭에 카드로 보이지 않는다', async () => {
    const answers = item({
      key: 'kasl.legal.policy-answers',
      label: '개인정보 처리방침 초안을 만들 때 답한 내용',
      group: { id: 'privacy', title: '개인정보 처리방침', order: 150 },
      readOnly: true,
      screen: '/policy-documents/questions',
    });
    const other = item({
      key: 'kasl.test.privacy-other',
      label: '같은 탭의 다른 설정',
      group: { id: 'privacy', title: '개인정보 처리방침', order: 150 },
    });
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: false })),
      [LIST]: () => json(200, [answers, other, NAME]),
      [AI]: () => json(200, ai()),
    });

    mountApp(backend.client, '/site-settings?tab=privacy');
    await heading('사이트 설정');

    // 같은 탭의 다른 카드는 보인다: 탭을 그린 뒤에 센다
    expect(await screen.findByRole('region', { name: '같은 탭의 다른 설정' })).toBeDefined();
    expect(
      screen.queryByRole('region', { name: '개인정보 처리방침 초안을 만들 때 답한 내용' }),
    ).toBeNull();
    expect(screen.queryByText('개인정보 처리방침 초안을 만들 때 답한 내용')).toBeNull();
  });

  it('열람 청구 접수 부서의 연락처만 있어 서버가 거부하면 부서 이름 칸에 오류를 보이고 그 칸으로 초점을 옮긴다', async () => {
    const message =
      '부서 이름을 입력해 주세요. 따로 받는 부서가 없으면 "개인정보 보호책임자(담당부서)의 연락처로 함께 받습니다"를 선택해 주세요.';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [NAME]),
      [AI]: () => json(200, ai()),
      'GET /api/admin/policy-contacts': () =>
        json(200, {
          organizationType: 'nonprofit',
          processorName: '데모재단',
          processorNameStored: true,
          configuredProcessorName: null,
          processorNameInEffect: false,
          officerName: '김하늘',
          officerTitle: '',
          officerPhone: '02-000-0000',
          officerEmail: '',
          officerDepartment: '',
          accessDepartment: '',
          accessContact: '',
          noDepartment: true,
          missingRequired: [],
          missingRecommended: ['officerEmail'],
          version: '1',
        }),
      'PUT /api/admin/policy-contacts': () =>
        problem(400, 'validation', { errors: [{ field: 'accessDepartment', message }] }),
    });

    mountApp(backend.client, '/site-settings?tab=privacy');
    await heading('사이트 설정');
    const section = within(
      await screen.findByRole('region', { name: '개인정보 처리방침에 기재하는 정보' }),
    );
    const department = section.getByRole<HTMLInputElement>('textbox', { name: /^부서 이름/ });
    // 접수 부서가 비어 있으면 보호책임자의 연락처로 함께 받는 것이라 골라져 있고 두 칸은 쓸 수 없다
    const byOfficer = section.getByRole<HTMLInputElement>('checkbox', {
      name: /^개인정보 보호책임자\(담당부서\)의 연락처로 함께 받습니다/,
    });
    expect(byOfficer.checked).toBe(true);
    expect(department.disabled).toBe(true);
    fireEvent.click(byOfficer);
    expect(department.disabled).toBe(false);
    expect(department.required).toBe(true);
    fireEvent.change(section.getByRole('textbox', { name: /^연락처/ }), {
      target: { value: '02-000-0001' },
    });
    fireEvent.click(
      section.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }),
    );

    await waitFor(() => {
      expect(document.activeElement).toBe(department);
    });
    expect(department.getAttribute('aria-invalid')).toBe('true');
    const described = (department.getAttribute('aria-describedby') ?? '')
      .split(' ')
      .map((id) => document.getElementById(id)?.textContent ?? '')
      .join(' ');
    expect(described).toContain(message);
    expect(section.getByRole<HTMLInputElement>('textbox', { name: /^연락처/ }).value).toBe(
      '02-000-0001',
    );
    expect(backend.bodyOf('PUT /api/admin/policy-contacts')).toMatchObject({
      accessDepartment: '',
      accessContact: '02-000-0001',
      accessByOfficer: false,
    });

    // 다시 고르면 오류와 값이 사라지고, 저장하기 전에 풀면 적은 값이 돌아온다
    const contact = section.getByRole<HTMLInputElement>('textbox', { name: /^연락처/ });
    fireEvent.click(byOfficer);
    expect(department.getAttribute('aria-invalid')).not.toBe('true');
    expect(contact.value).toBe('');
    fireEvent.click(byOfficer);
    expect(contact.value).toBe('02-000-0001');
    fireEvent.click(byOfficer);
    fireEvent.click(
      section.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }),
    );
    await waitFor(() => {
      expect(backend.count('PUT /api/admin/policy-contacts')).toBe(2);
    });
    expect(backend.bodyOf('PUT /api/admin/policy-contacts')).toMatchObject({
      accessDepartment: '',
      accessContact: '',
      accessByOfficer: true,
    });
  });

  it('처리방침에 적는 정보에서 "담당부서가 따로 없습니다"를 고르면 담당부서 칸의 오류와 "둘 가운데 하나" 안내의 연결을 지운다', async () => {
    const CONTACTS = 'GET /api/admin/policy-contacts';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [NAME]),
      [AI]: () => json(200, ai()),
      [CONTACTS]: () =>
        json(200, {
          organizationType: 'nonprofit',
          processorName: '데모재단',
          processorNameStored: true,
          configuredProcessorName: null,
          processorNameInEffect: false,
          officerName: '',
          officerTitle: '',
          officerPhone: '',
          officerEmail: '',
          officerDepartment: '',
          accessDepartment: '',
          accessContact: '',
          noDepartment: false,
          missingRequired: ['officerIdentity', 'officerContact'],
          missingRecommended: ['officerName', 'officerDepartment', 'officerPhone', 'officerEmail'],
          version: '1',
        }),
      'PUT /api/admin/policy-contacts': () =>
        problem(400, 'validation', {
          errors: [{ field: 'officerDepartment', message: '쓸 수 없는 글자가 있습니다.' }],
        }),
    });

    mountApp(backend.client, '/site-settings?tab=privacy');
    await heading('사이트 설정');
    const section = within(
      await screen.findByRole('region', { name: '개인정보 처리방침에 기재하는 정보' }),
    );
    const department = section.getByRole<HTMLInputElement>('textbox', {
      name: /^개인정보 보호 담당부서/,
    });
    const describedBy = (element: HTMLElement) =>
      (element.getAttribute('aria-describedby') ?? '').split(' ');

    fireEvent.change(department, { target: { value: '[총무팀]' } });
    fireEvent.click(
      section.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }),
    );
    expect(await section.findByText('쓸 수 없는 글자가 있습니다.')).toBeDefined();
    expect(department.getAttribute('aria-invalid')).toBe('true');

    fireEvent.click(section.getByRole('checkbox', { name: /^담당부서가 따로 없습니다/ }));
    expect(section.queryByText('쓸 수 없는 글자가 있습니다.')).toBeNull();
    expect(department.getAttribute('aria-invalid')).not.toBe('true');
    const hintId = section.getByText('성명이나 담당부서 이름 가운데 하나를 입력해 주세요.').id;
    expect(describedBy(department)).not.toContain(hintId);
    expect(describedBy(section.getByRole('textbox', { name: /^성명/ }))).toContain(hintId);
  });

  it('화살표로 탭을 옮기면 바로 열리고, 주소의 ?tab=에 남되 기록은 쌓지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [NAME, CRAWLERS, DOMESTIC]),
      [AI]: () => json(200, ai()),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const before = window.history.length;
    const first = screen.getByRole('tab', { name: '기본 정보' });
    first.focus();
    fireEvent.keyDown(first, { key: 'ArrowRight' });

    const search = screen.getByRole('tab', { name: '검색·AI 수집' });
    expect(search.getAttribute('aria-selected')).toBe('true');
    expect(document.activeElement).toBe(search);
    expect(window.location.search).toBe('?tab=search');
    expect(window.history.length).toBe(before);
    const panel = within(screen.getByRole('tabpanel', { name: '검색·AI 수집' }));
    expect(panel.getByRole('region', { name: 'AI 크롤러' })).toBeDefined();
    // AI 크롤러의 반영 상태 구역도 이 탭에 있다
    expect(await panel.findByRole('region', { name: 'AI 크롤러 설정의 반영 상태' })).toBeDefined();

    fireEvent.keyDown(search, { key: 'End' });
    expect(screen.getByRole('tab', { name: '보안·접근' }).getAttribute('aria-selected')).toBe(
      'true',
    );
    expect(window.location.search).toBe('?tab=security');
  });

  it('주소의 ?tab=이 가리키는 탭을 연다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [NAME, CRAWLERS, DOMESTIC]),
      [AI]: () => json(200, ai()),
    });

    mountApp(backend.client, '/site-settings?tab=security');
    await heading('사이트 설정');
    expect(screen.getByRole('tab', { name: '보안·접근' }).getAttribute('aria-selected')).toBe(
      'true',
    );
    expect(screen.getByRole('region', { name: '관리자 접속은 국내 IP만' })).toBeDefined();
  });

  it('주소의 ?tab=이 틀리면 첫 탭을 연다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [NAME, CRAWLERS]),
      [AI]: () => json(200, ai()),
    });

    mountApp(backend.client, '/site-settings?tab=nothing');
    await heading('사이트 설정');

    expect(screen.getByRole('tab', { name: '기본 정보' }).getAttribute('aria-selected')).toBe(
      'true',
    );
  });

  it('빈 값의 표시: 꼭 채울 값은 경고 배지 "입력하지 않음 (필수)", 선택 값은 다른 상태와 같은 회색 글 줄 "비어 있음(선택)"이다', async () => {
    const empty = {
      locale: 'ko',
      value: '',
      stored: false,
      version: 0,
      updatedAt: null,
      summary: null,
    };
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () =>
        json(200, [
          { ...NAME, values: [empty, { ...empty, locale: 'en' }] },
          item({
            key: 'kasl.seo.google-site-verification',
            label: 'Google 소유 확인 값',
            group: { id: 'basic', title: '기본 정보', order: 100 },
            format: 'string',
            defaultValue: '',
            values: [{ ...empty, locale: null }],
          }),
        ]),
      [AI]: () => json(200, ai()),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const name = card('사이트 이름');
    const google = card('Google 소유 확인 값');

    const requiredState = name
      .getByText('입력하지 않음 (필수)')
      .closest('[data-kasl-setting-state]');
    const optionalState = google.getByText('비어 있음(선택)').closest('[data-kasl-setting-state]');
    expect([
      requiredState?.getAttribute('data-kasl-setting-state'),
      optionalState?.getAttribute('data-kasl-setting-state'),
      // 기본 언어가 아닌 값은 필수로 보지 않는다
      name.getAllByText(/^(입력하지 않음|비어 있음)/).map((node) => node.textContent),
      requiredState?.querySelector('span.rounded-full') !== null,
      // 선택 값은 배지·아이콘 없이 회색 글이다
      optionalState?.querySelector('span.rounded-full, svg') ?? null,
      optionalState?.className.includes('text-text-muted'),
    ]).toEqual([
      'empty-required',
      'empty',
      ['입력하지 않음 (필수)', '비어 있음(선택)'],
      true,
      null,
      true,
    ]);
  });

  it('언어별 값은 언어마다 칸과 저장 버튼이 따로 있고, 저장하면 그 언어의 값만 버전과 함께 보낸다', async () => {
    const PUT = 'PUT /api/admin/settings/kasl.site.name';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [NAME]),
      [AI]: () => json(200, ai()),
      [PUT]: () =>
        json(200, {
          ...NAME,
          values: [
            NAME.values[0],
            {
              locale: 'en',
              value: 'Sample',
              stored: true,
              version: 1,
              updatedAt: '2026-11-27T01:00:00Z',
            },
          ],
        }),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const name = card('사이트 이름');

    // 칸의 이름은 설정의 이름이고 언어별 값이면 언어를 붙인다
    expect(name.getByLabelText<HTMLInputElement>('사이트 이름 (한국어)').value).toBe(
      '데모문화재단',
    );
    expect(name.getByText(/^변경한 값 · /)).toBeDefined();
    // 바꾸지 않았고 기본값이 비었으면 "비어 있음(선택)". 꼭 채울 값이어도 기본 언어가 아닌 값은 비우면 기본 언어를 쓰므로 회색 글이다
    expect(name.getByText('비어 있음(선택)')).toBeDefined();
    expect(name.queryByText('입력하지 않음 (필수)')).toBeNull();
    // 꼭 채울 값인데 기본값이 비었으면 되돌릴 수 없고, 저장하지 않은 값에도 [기본값으로]가 없다
    expect(name.queryByRole('button', { name: /기본값으로/ })).toBeNull();
    fireEvent.change(name.getByLabelText('사이트 이름 (영어)'), { target: { value: ' Sample ' } });
    fireEvent.click(name.getByRole('button', { name: '사이트 이름 (영어) 저장' }));

    expect(await actionDone('"사이트 이름"의 영어 값을 저장했습니다.')).toBeDefined();
    expect(backend.bodyOf(PUT)).toEqual({ value: 'Sample', locale: 'en', version: 0 });
    expect(name.getAllByText(/^변경한 값 · /)).toHaveLength(2);
  });

  it('저장하지 않은 값이 있으면 떠나기 전에 묻고, 탭을 옮길 때와 저장하거나 되돌린 뒤에는 묻지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [NAME, item()]),
      [AI]: () => json(200, ai()),
      'PUT /api/admin/settings/kasl.site.name': () =>
        json(200, {
          ...NAME,
          values: [{ ...NAME.values[0], value: '새이름재단', version: 4 }, NAME.values[1]],
        }),
    });
    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const value = () => card('사이트 이름').getByLabelText('사이트 이름 (한국어)');
    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(value(), { target: { value: '새이름재단' } });
    await leavingIsAsked(screen.getByRole('link', { name: /대시보드/ }));

    fireEvent.click(screen.getByRole('tab', { name: '견본 기능' }));
    expect(screen.queryByRole('alertdialog')).toBeNull();
    // 다른 탭에 있어도 앞 탭의 입력은 남아 있으므로 묻는다
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(screen.getByRole('tab', { name: '기본 정보' }));
    fireEvent.change(value(), { target: { value: '데모문화재단' } });
    expect(asksBeforeUnload()).toBe(false);

    fireEvent.change(value(), { target: { value: '새이름재단' } });
    fireEvent.click(card('사이트 이름').getByRole('button', { name: '사이트 이름 (한국어) 저장' }));
    await actionDone('"사이트 이름"의 한국어 값을 저장했습니다.');
    expect(asksBeforeUnload()).toBe(false);
  });

  it('사이트 이름을 저장하면 새로 고침 없이 머리글과 창 제목이 저장한 이름으로 바뀐다', async () => {
    const saved = { ...NAME.values[0], value: '새이름재단', version: 4 };
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [NAME]),
      [AI]: () => json(200, ai()),
      'PUT /api/admin/settings/kasl.site.name': () =>
        json(200, { ...NAME, values: [saved, NAME.values[1]] }),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const header = within(screen.getByRole('banner'));
    expect(header.queryByText('새이름재단')).toBeNull();
    const name = card('사이트 이름');
    fireEvent.change(name.getByLabelText('사이트 이름 (한국어)'), {
      target: { value: '새이름재단' },
    });
    fireEvent.click(name.getByRole('button', { name: '사이트 이름 (한국어) 저장' }));

    expect(await header.findByText('새이름재단')).toBeDefined();
    await waitFor(() => {
      expect(document.title).toBe('사이트 설정 - 새이름재단');
    });
  });

  it('형식이 틀리면 보내지 않고, 서버가 값을 거부하면 그 칸 옆에 서버의 글을 보인다', async () => {
    const PUT = 'PUT /api/admin/settings/site.sample.page-size';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [item()]),
      [AI]: () => json(200, ai()),
      [PUT]: () =>
        problem(400, 'validation', {
          errors: [{ field: 'value', message: '5에서 50 사이의 수를 넣어 주세요.' }],
        }),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const size = card('목록의 한 쪽 글 수');
    const input = size.getByLabelText<HTMLInputElement>('목록의 한 쪽 글 수');
    // 설정의 안내가 칸의 설명이다(칸에 닿으면 함께 읽힌다)
    expect(input.getAttribute('aria-describedby')?.split(' ')).toContain(
      size.getByText('공개 목록의 한 쪽에 보일 글의 수입니다.').id,
    );
    // 바꾸지 않았고 기본값이 있으면 그 값을 보인다
    expect(size.getByText('기본값: 20')).toBeDefined();

    fireEvent.change(input, { target: { value: '' } });
    fireEvent.click(size.getByRole('button', { name: '목록의 한 쪽 글 수 저장' }));
    expect(size.getByText('숫자를 입력해 주세요. 예: 20')).toBeDefined();
    expect(backend.count(PUT)).toBe(0);
    expect(document.activeElement).toBe(input);

    fireEvent.change(input, { target: { value: '500' } });
    fireEvent.click(size.getByRole('button', { name: '목록의 한 쪽 글 수 저장' }));
    expect(await size.findByText('5에서 50 사이의 수를 넣어 주세요.')).toBeDefined();
    expect(backend.bodyOf(PUT)).toEqual({ value: 500, version: 0 });
    expect(input.value).toBe('500');
  });

  it('사유가 필요한 설정은 사유 없이 보내지 않고, 저장하면 AI 크롤러의 반영 상태를 다시 부른다', async () => {
    const PUT = 'PUT /api/admin/settings/kasl.seo.ai-crawlers';
    let pending = false;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [CRAWLERS]),
      [AI]: () =>
        json(
          200,
          pending
            ? ai({
                policy: 'ALLOW',
                customized: true,
                edgePending: true,
                pendingPolicy: 'ALLOW',
                changedAt: '2026-11-27T01:00:00Z',
              })
            : ai(),
        ),
      [PUT]: () => {
        pending = true;
        return json(200, {
          ...CRAWLERS,
          values: [
            {
              locale: null,
              value: 'ALLOW',
              stored: true,
              version: 1,
              updatedAt: '2026-11-27T01:00:00Z',
            },
          ],
        });
      },
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const status = within(
      await screen.findByRole('region', { name: 'AI 크롤러 설정의 반영 상태' }),
    );
    expect(status.getByText(/^현재 설정은 "차단"입니다\(사이트의 기본값\)/)).toBeDefined();
    const crawlers = card('AI 크롤러');
    const select = crawlers.getByRole('combobox', { name: 'AI 크롤러' });
    expect(optionsOf(select).map((option) => option.textContent)).toEqual(['차단', '허용']);
    expect(crawlers.getByText('저장할 때 본인 확인')).toBeDefined();

    chooseOption(select, 'ALLOW');
    fireEvent.click(crawlers.getByRole('button', { name: 'AI 크롤러 저장' }));
    expect(crawlers.getByText(/^이 설정을 변경하려면 사유를 입력해야 합니다/)).toBeDefined();
    expect(backend.count(PUT)).toBe(0);
    expect(document.activeElement).toBe(crawlers.getByLabelText(/사유/));

    fireEvent.change(crawlers.getByLabelText(/사유/), { target: { value: '이사회 결정' } });
    fireEvent.click(crawlers.getByRole('button', { name: 'AI 크롤러 저장' }));
    expect(await actionDone('"AI 크롤러"를 저장했습니다.')).toBeDefined();
    expect(backend.bodyOf(PUT)).toEqual({ value: 'ALLOW', reason: '이사회 결정', version: 0 });
    expect(await status.findByText('CDN·웹 방화벽 설정 반영을 기다리는 중입니다')).toBeDefined();
    expect(status.getByText(/"허용"으로 맞춘 뒤 \[반영 완료\]를 눌러 주세요/)).toBeDefined();
  });

  it('기간 칸: [숫자][년·개월·일]로 고르고, 기본값이 "아직 고르지 않음"이면 그 선택지가 있다', async () => {
    const KEY = 'sample.records-retention';
    const PUT = `PUT /api/admin/settings/${KEY}`;
    const RETENTION = item({
      key: KEY,
      label: '견본 기록의 보관 기간',
      help: '처리가 끝난 때부터 둘 기간입니다.',
      format: 'period',
      defaultValue: 'P0D',
      values: [
        { locale: null, value: 'P0D', stored: false, version: 0, updatedAt: null, summary: null },
      ],
    });
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [RETENTION]),
      [AI]: () => json(200, ai()),
      [PUT]: () =>
        json(200, {
          ...RETENTION,
          values: [
            {
              locale: null,
              value: 'P3M',
              stored: true,
              version: 1,
              updatedAt: '2026-12-14T01:00:00Z',
              summary: null,
            },
          ],
        }),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const retention = card('견본 기록의 보관 기간');
    const group = retention.getByRole('group', { name: '견본 기록의 보관 기간' });
    const unset = within(group).getByRole<HTMLInputElement>('checkbox', {
      name: '아직 선택하지 않음',
    });

    // 기본값이 비었으므로(아직 고르지 않음) "비어 있음(선택)"을 보인다
    expect(retention.getByText('비어 있음(선택)')).toBeDefined();
    expect(unset.checked).toBe(true);
    expect(within(group).queryByRole('textbox', { name: '숫자' })).toBeNull();

    fireEvent.click(unset);
    const amount = within(group).getByRole<HTMLInputElement>('textbox', { name: '숫자' });
    expect(amount.value).toBe('1');
    fireEvent.change(amount, { target: { value: '' } });
    fireEvent.click(retention.getByRole('button', { name: '견본 기록의 보관 기간 저장' }));
    expect(
      retention.getByText('기간을 1 이상의 숫자로 입력하고 단위를 선택해 주세요.'),
    ).toBeDefined();
    expect(backend.count(PUT)).toBe(0);
    expect(document.activeElement).toBe(amount);

    fireEvent.change(amount, { target: { value: '3' } });
    chooseOption(within(group).getByRole('combobox', { name: '단위' }), '개월');
    fireEvent.click(retention.getByRole('button', { name: '견본 기록의 보관 기간 저장' }));
    expect(await actionDone('"견본 기록의 보관 기간"을 저장했습니다.')).toBeDefined();
    expect(backend.bodyOf(PUT)).toEqual({ value: 'P3M', version: 0 });
  });

  it('시간 칸: [숫자][분·시간·일]로 고르고 서버의 시간 글로 보낸다. 시간 글을 적게 하지 않는다', async () => {
    const KEY = 'site.idle-timeout';
    const PUT = `PUT /api/admin/settings/${KEY}`;
    const IDLE = item({
      key: KEY,
      label: '대기 시간',
      help: null,
      format: 'duration',
      defaultValue: 'PT15M',
      values: [
        { locale: null, value: 'PT15M', stored: false, version: 0, updatedAt: null, summary: null },
      ],
    });
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [IDLE]),
      [AI]: () => json(200, ai()),
      [PUT]: () => json(200, IDLE),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const idle = card('대기 시간');
    const group = within(idle.getByRole('group', { name: '대기 시간' }));
    expect(idle.getByText('기본값: 15분')).toBeDefined();
    expect(idle.queryByText(/PT/)).toBeNull();
    const amount = group.getByRole<HTMLInputElement>('textbox', { name: '숫자' });
    const unit = group.getByRole('combobox', { name: '단위' });
    expect(amount.value).toBe('15');
    expect(unit.textContent).toBe('분');

    fireEvent.change(amount, { target: { value: '' } });
    fireEvent.click(idle.getByRole('button', { name: '대기 시간 저장' }));
    expect(idle.getByText('시간을 0 이상의 숫자로 입력하고 단위를 선택해 주세요.')).toBeDefined();
    expect(backend.count(PUT)).toBe(0);
    expect(document.activeElement).toBe(amount);

    fireEvent.change(amount, { target: { value: '2' } });
    chooseOption(unit, '일');
    fireEvent.click(idle.getByRole('button', { name: '대기 시간 저장' }));
    await waitFor(() => {
      expect(backend.bodyOf(PUT)).toEqual({ value: 'PT48H', version: 0 });
    });
  });

  it('월-일 목록 칸: 날짜마다 [월][일]을 고르고 [날짜 추가]·[지우기]로 고친다', async () => {
    const KEY = 'kasl.account-review.dates';
    const PUT = `PUT /api/admin/settings/${KEY}`;
    const DATES = item({
      key: KEY,
      label: '정기 권한 점검 날짜',
      help: null,
      format: 'list',
      defaultValue: [],
      values: [
        {
          locale: null,
          value: ['03-01'],
          stored: true,
          version: 2,
          updatedAt: null,
          summary: null,
        },
      ],
    });
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [DATES]),
      [AI]: () => json(200, ai()),
      [PUT]: () => json(200, DATES),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const dates = card('정기 권한 점검 날짜');
    const first = within(dates.getByRole('group', { name: '날짜 1' }));
    expect(first.getByRole('combobox', { name: '월' }).textContent).toBe('3월');
    expect(first.getByRole('combobox', { name: '일' }).textContent).toBe('1일');

    fireEvent.click(dates.getByRole('button', { name: '날짜 추가' }));
    const second = within(dates.getByRole('group', { name: '날짜 2' }));
    await waitFor(() => {
      expect(document.activeElement).toBe(second.getByRole('combobox', { name: '월' }));
    });
    chooseOption(second.getByRole('combobox', { name: '월' }), '2월');
    // 2월은 28일까지다(2월 29일은 쓸 수 없다)
    expect(optionsOf(second.getByRole('combobox', { name: '일' }))).toHaveLength(28);
    chooseOption(second.getByRole('combobox', { name: '일' }), '28일');
    fireEvent.click(first.getByRole('button', { name: '날짜 1 삭제' }));
    fireEvent.click(dates.getByRole('button', { name: '정기 권한 점검 날짜 저장' }));

    await waitFor(() => {
      expect(backend.bodyOf(PUT)).toEqual({ value: ['02-28'], version: 2 });
    });
  });

  it('켬·끔 설정은 저장 버튼과 함께 쓰는 라디오이고, JSON 설정은 칸을 그리지 않는다', async () => {
    const PUT = 'PUT /api/admin/settings/site.sample.flag';
    const FLAG = item({
      key: 'site.sample.flag',
      label: '차단된 글의 제목 보이기',
      format: 'boolean',
      defaultValue: false,
      values: [
        { locale: null, value: false, stored: false, version: 0, updatedAt: null, summary: null },
      ],
    });
    const STRUCTURED = item({
      key: 'site.sample.structured',
      label: '번역 용어집',
      format: 'json',
      defaultValue: {},
      values: [
        { locale: null, value: {}, stored: false, version: 0, updatedAt: null, summary: null },
      ],
    });
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [FLAG, STRUCTURED]),
      [AI]: () => json(200, ai()),
      [PUT]: () => json(200, FLAG),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const flag = card('차단된 글의 제목 보이기');
    const radios = within(flag.getByRole('radiogroup', { name: '차단된 글의 제목 보이기' }));
    expect(flag.getByText('기본값: 사용하지 않음')).toBeDefined();
    fireEvent.click(radios.getByRole('radio', { name: '사용' }));
    fireEvent.click(flag.getByRole('button', { name: '차단된 글의 제목 보이기 저장' }));
    await waitFor(() => {
      expect(backend.bodyOf(PUT)).toEqual({ value: true, version: 0 });
    });

    const structured = card('번역 용어집');
    expect(structured.getByText(/전용 화면에서 수정합니다\.$/)).toBeDefined();
    expect(structured.queryByRole('textbox')).toBeNull();
    expect(structured.queryByRole('button', { name: /저장$/ })).toBeNull();
  });

  it('숫자 칸은 서버의 범위·단위를 도움말로 보이고, 전용 화면이 있는 키는 요약과 링크만 보인다', async () => {
    const LIMIT = item({
      key: 'site.sample.limit',
      label: '하루 질문 수',
      help: '모든 방문자의 질문을 함께 셉니다.',
      min: 1,
      max: 100000,
      unit: '회',
    });
    const DATES = item({
      key: 'kasl.account-review.dates',
      label: '정기 권한 점검 날짜',
      help: '해마다 정기 권한 점검을 하는 날짜입니다.',
      format: 'list',
      defaultValue: ['01-02'],
      screen: '/reviews/accounts',
      values: [
        {
          locale: null,
          value: ['01-02'],
          stored: false,
          version: 0,
          updatedAt: null,
          summary: '1월 2일, 7월 1일',
        },
      ],
    });
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [LIMIT, DATES]),
      [AI]: () => json(200, ai()),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const limit = card('하루 질문 수');
    const input = limit.getByRole('textbox', { name: '하루 질문 수' });
    const described = (input.getAttribute('aria-describedby') ?? '')
      .split(' ')
      .map((id) => document.getElementById(id)?.textContent ?? '')
      .join(' ');
    expect(described).toMatch(/모든 방문자의 질문을 함께 셉니다\. 1~100,000회 사이로 입력합니다\./);

    const dates = card('정기 권한 점검 날짜');
    expect(dates.getByText('1월 2일, 7월 1일')).toBeDefined();
    expect(dates.getByRole('link', { name: /정기 권한 점검 날짜/ }).getAttribute('href')).toMatch(
      /\/reviews\/accounts$/,
    );
    expect(dates.queryByRole('combobox')).toBeNull();
    expect(dates.queryByRole('button', { name: /저장$/ })).toBeNull();
  });

  it('[반영 완료]를 누르면 대기가 풀리고 초점이 구역의 제목으로 간다. 알림을 받는 사람이 없으면 알린다', async () => {
    const CONFIRM = 'POST /api/admin/settings/ai-crawlers/confirm';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [CRAWLERS]),
      [AI]: () =>
        json(
          200,
          ai({
            policy: 'ALLOW',
            customized: true,
            edgePending: true,
            pendingPolicy: 'ALLOW',
            alertRecipients: 0,
          }),
        ),
      [CONFIRM]: () => json(200, ai({ policy: 'ALLOW', customized: true, alertRecipients: 0 })),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const status = within(
      await screen.findByRole('region', { name: 'AI 크롤러 설정의 반영 상태' }),
    );
    expect(status.getByText(/^운영 알림 이메일을 받는 사람이 없습니다/)).toBeDefined();
    fireEvent.click(status.getByRole('button', { name: '반영 완료' }));

    expect((await notice()).getByText('CDN·웹 방화벽 설정 반영을 확인했습니다.')).toBeDefined();
    expect(status.queryByRole('button', { name: '반영 완료' })).toBeNull();
    expect(document.activeElement).toBe(
      screen.getByRole('heading', { name: 'AI 크롤러 설정의 반영 상태' }),
    );
  });

  it('앞단 맞추기를 켠 사이트는 AI 크롤러 안내에 운영자에게 자동으로 알린다고 적는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [CRAWLERS]),
      [AI]: () => json(200, ai()),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const crawlers = card('AI 크롤러');

    expect(
      await crawlers.findByText(/변경하면 운영 담당자에게 이메일로 자동으로 알립니다\.$/),
    ).toBeDefined();
    expect(crawlers.queryByText(/운영 담당자에게 알리지 않습니다/)).toBeNull();
  });

  it('앞단 맞추기를 끈 사이트는 운영자에게 알린다고 말하지 않고, 받는 사람이 없다는 경고도 띄우지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [CRAWLERS]),
      [AI]: () => json(200, ai({ edgeSync: false, alertRecipients: 0 })),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const crawlers = card('AI 크롤러');

    expect(
      await crawlers.findByText(/robots\.txt만 변경되고 운영 담당자에게 알리지 않습니다/),
    ).toBeDefined();
    expect(crawlers.queryByText(/자동으로 알립니다/)).toBeNull();
    const status = within(screen.getByRole('region', { name: 'AI 크롤러 설정의 반영 상태' }));
    expect(status.queryByText(/^운영 알림 이메일을 받는 사람이 없습니다/)).toBeNull();
  });

  it('전용 화면에서 바꾸는 설정은 값만 보이고 그 화면으로 가는 링크를 둔다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [DOMESTIC]),
      [AI]: () => json(200, ai()),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const domestic = card('관리자 접속은 국내 IP만');

    expect(domestic.getByText('여기서는 볼 수만 있음')).toBeDefined();
    expect(domestic.getByText('사용', { exact: true })).toBeDefined();
    expect(domestic.queryByRole('button')).toBeNull();
    expect(
      domestic
        .getByRole('link', { name: '"관리자 접속은 국내 IP만"을 변경하는 화면으로' })
        .getAttribute('href'),
    ).toBe('/manage-7f3a/access-rules');
  });

  const PAGE_SIZE = item({
    label: '목록의 한 쪽 글 수',
    values: [
      {
        locale: null,
        value: 30,
        stored: true,
        version: 3,
        updatedAt: '2026-11-20T01:00:00Z',
        summary: null,
      },
    ],
  });
  /** 되돌리기를 눌러 뜬 확인 창 */
  const resetDialog = (label: string, button: string) => {
    fireEvent.click(card(label).getByRole('button', { name: button }));
    return within(screen.getByRole('alertdialog', { name: '기본값으로 되돌리기' }));
  };

  it('켬·끔 설정의 기본값과 되돌리기 안내는 서버가 준 값의 이름을 쓴다(사용 안 함이 켜짐인 설정도 거꾸로 보이지 않는다)', async () => {
    const PAUSED = item({
      key: 'kasl.ai.paused',
      label: 'AI 기능',
      format: 'boolean',
      optionLabels: { true: '사용하지 않음', false: '사용' },
      defaultValue: false,
    });
    const cell = PAUSED.values[0]!;
    let stored = false;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () =>
        json(200, [
          {
            ...PAUSED,
            values: [
              stored
                ? {
                    ...cell,
                    value: true,
                    stored: true,
                    version: 1,
                    updatedAt: '2026-11-20T01:00:00Z',
                  }
                : { ...cell, value: false },
            ],
          },
        ]),
      [AI]: () => json(200, ai()),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    expect(card('AI 기능').getByText('기본값: 사용')).toBeDefined();

    unmountAll();
    cleanup();
    stored = true;
    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    expect(
      resetDialog('AI 기능', 'AI 기능 기본값으로 되돌리기').getByText(
        '"AI 기능"을 기본값(사용)으로 되돌립니다.',
      ),
    ).toBeDefined();
  });

  it('기본값이 빈 설정을 되돌리면 값을 지운다고 알리고, 다른 언어의 값이면 기본 언어의 값을 쓴다고 알린다', async () => {
    const DELETE = 'DELETE /api/admin/settings/kasl.seo.google-site-verification';
    const GOOGLE = item({
      key: 'kasl.seo.google-site-verification',
      label: 'Google 소유 확인 값',
      group: { id: 'basic', title: '기본 정보', order: 100 },
      format: 'string',
      defaultValue: '',
      values: [
        {
          locale: null,
          value: 'token',
          stored: true,
          version: 1,
          updatedAt: '2026-11-20T01:00:00Z',
          summary: null,
        },
      ],
    });
    const english = {
      locale: 'en',
      value: 'Sample',
      stored: true,
      version: 1,
      updatedAt: '2026-11-20T01:00:00Z',
      summary: null,
    };
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [{ ...NAME, values: [NAME.values[0], english] }, GOOGLE]),
      [AI]: () => json(200, ai()),
      [DELETE]: () =>
        json(200, {
          ...GOOGLE,
          values: [{ ...GOOGLE.values[0], value: '', stored: false, version: 0, updatedAt: null }],
        }),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const name = resetDialog('사이트 이름', '사이트 이름 (영어) 기본값으로 되돌리기');
    expect(
      name.getByText('"사이트 이름"의 영어 값을 삭제합니다. 영어 화면에는 한국어 값이 표시됩니다.'),
    ).toBeDefined();
    fireEvent.click(name.getByRole('button', { name: '취소' }));

    const google = resetDialog('Google 소유 확인 값', 'Google 소유 확인 값 기본값으로 되돌리기');
    expect(
      google.getByText('"Google 소유 확인 값"의 값을 삭제합니다. 기본값이 없는 설정입니다.'),
    ).toBeDefined();
    fireEvent.click(google.getByRole('button', { name: '기본값으로 되돌리기' }));
    expect(await actionDone('"Google 소유 확인 값"의 값을 삭제했습니다.')).toBeDefined();
  });

  it('꼭 채울 값인데 기본값이 비었으면 기본 언어에는 되돌리기가 없고, 저장된 값이 비었으면 경고로 보인다', async () => {
    const cell = NAME.values[0]!;
    const english = { ...cell, locale: 'en', value: 'Sample' };
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [{ ...NAME, values: [{ ...cell, value: '' }, english] }]),
      [AI]: () => json(200, ai()),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const name = card('사이트 이름');

    expect(name.getByText('입력하지 않음 (필수)')).toBeDefined();
    expect(
      name
        .getAllByRole('button', { name: /기본값으로 되돌리기$/ })
        .map((button) => button.getAttribute('aria-label')),
    ).toEqual(['사이트 이름 (영어) 기본값으로 되돌리기']);
  });

  it('기본값으로 되돌려 그 버튼이 사라지면 초점이 같은 값의 [저장]으로 간다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [PAGE_SIZE]),
      [AI]: () => json(200, ai()),
      'DELETE /api/admin/settings/site.sample.page-size': () => json(200, item()),
    });
    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const dialog = resetDialog('목록의 한 쪽 글 수', '목록의 한 쪽 글 수 기본값으로 되돌리기');
    fireEvent.click(dialog.getByRole('button', { name: '기본값으로 되돌리기' }));

    await waitFor(() => {
      expect(screen.queryByRole('button', { name: /기본값으로 되돌리기/ })).toBeNull();
    });
    await waitFor(() => {
      expect(document.activeElement).toBe(
        screen.getByRole('button', { name: /목록의 한 쪽 글 수.*저장/ }),
      );
    });
  });

  it('쓰는 중에 설정을 다시 받지 못해도 입력한 값이 남는다', async () => {
    let failing = false;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => (failing ? problem(500, 'internal') : json(200, [PAGE_SIZE])),
      [AI]: () => json(200, ai()),
    });
    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const input = await screen.findByRole<HTMLInputElement>('textbox', {
      name: /^목록의 한 쪽 글 수/,
    });
    fireEvent.change(input, { target: { value: '35' } });
    failing = true;
    act(() => {
      focusManager.setFocused(false);
      focusManager.setFocused(true);
    });
    onTestFinished(() => {
      focusManager.setFocused(undefined);
    });
    await waitFor(() => {
      expect(backend.count(LIST)).toBe(2);
    });
    await act(() => new Promise((resolve) => setTimeout(resolve, 20)));
    expect(input.isConnected).toBe(true);
    expect(input.value).toBe('35');
  });

  it('기본값으로 되돌리기는 확인을 거치고, 다른 사람이 먼저 바꿨으면(409) 알리고 다시 불러온다', async () => {
    const RESET = 'DELETE /api/admin/settings/site.sample.page-size';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [PAGE_SIZE]),
      [AI]: () => json(200, ai()),
      [RESET]: () => problem(409, 'conflict', { detail: '다른 사람이 먼저 수정했습니다.' }),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const dialog = resetDialog('목록의 한 쪽 글 수', '목록의 한 쪽 글 수 기본값으로 되돌리기');
    expect(dialog.getByText('"목록의 한 쪽 글 수"를 기본값(20)으로 되돌립니다.')).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: '기본값으로 되돌리기' }));

    expect(
      await screen.findByText(/^처리하지 못했습니다: 다른 사람이 먼저 수정했습니다\./, {
        selector: '[data-kasl-action-status="failed"] *',
      }),
    ).toBeDefined();
    expect(backend.bodyOf(RESET)).toEqual({ version: 3 });
    await waitFor(() => {
      expect(backend.count(LIST)).toBe(2);
    });
  });

  it('다른 관리자가 먼저 바꿨으면(409) 고치던 값을 남기고, 다시 눌러도 덮어쓰지 않으며, 누를 때만 지금 값으로 다시 채운다', async () => {
    const PUT = 'PUT /api/admin/settings/site.sample.page-size';
    let current = PAGE_SIZE;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [current]),
      [AI]: () => json(200, ai()),
      [PUT]: () => {
        current = {
          ...PAGE_SIZE,
          values: PAGE_SIZE.values.map((cell) => ({ ...cell, value: 40, version: 4 })),
        };
        return problem(409, 'conflict', { detail: '다른 관리자가 먼저 수정했습니다.' });
      },
    });
    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const input = () =>
      screen.getByRole<HTMLInputElement>('textbox', { name: /^목록의 한 쪽 글 수/ });
    fireEvent.change(input(), { target: { value: '35' } });
    fireEvent.click(screen.getByRole('button', { name: '목록의 한 쪽 글 수 저장' }));

    const reload = await screen.findByRole('button', { name: '최신 내용 다시 불러오기' });
    // [최신 내용 다시 불러오기]는 최신 값이 오면 바로 보이고, 저장은 실패를 알릴 때 끝난다. 그 전에 누른 [저장]은 무시된다
    await screen.findByText(/^저장하지 못했습니다: /, {
      selector: '[data-kasl-action-status="failed"] *',
    });
    expect(input().value).toBe('35');
    fireEvent.click(screen.getByRole('button', { name: '목록의 한 쪽 글 수 저장' }));
    await waitFor(() => {
      expect(backend.count(PUT)).toBe(2);
    });
    expect(backend.bodyOf(PUT)).toEqual({ value: 35, version: 3 });
    fireEvent.click(reload);
    await waitFor(() => {
      expect(input().value).toBe('40');
    });
    expect(screen.queryByRole('button', { name: '최신 내용 다시 불러오기' })).toBeNull();
  });

  it('값과 사유가 함께 틀렸으면 두 칸의 오류를 한 번에 보이고 첫 칸으로 간다', async () => {
    const SIZE = { ...PAGE_SIZE, requiresReason: true };
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, [SIZE]),
      [AI]: () => json(200, ai()),
    });
    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const size = card('목록의 한 쪽 글 수');
    const input = size.getByRole('textbox', { name: /^목록의 한 쪽 글 수/ });
    fireEvent.change(input, { target: { value: '' } });
    fireEvent.click(size.getByRole('button', { name: '목록의 한 쪽 글 수 저장' }));

    expect(await size.findByText(/숫자를 입력해 주세요/)).toBeDefined();
    const reason = size.getByRole('textbox', { name: /사유/ });
    expect(reason.getAttribute('aria-invalid')).toBe('true');
    expect(input.getAttribute('aria-invalid')).toBe('true');
    expect(document.activeElement).toBe(input);
    expect(backend.count('PUT /api/admin/settings/site.sample.page-size')).toBe(0);
  });

  describe('정기 점검 탭의 점검 기록 보관 기간', () => {
    const RETENTION = 'GET /api/admin/reviews/retention';
    const DATES = item({
      key: 'kasl.account-review.dates',
      label: '정기 권한 점검 날짜',
      group: { id: 'review', title: '정기 점검', order: 400 },
      format: 'list',
      defaultValue: [],
      values: [
        { locale: null, value: [], stored: false, version: 0, updatedAt: null, summary: null },
      ],
    });
    const retention = (overrides: Partial<ReviewRetentionView> = {}): ReviewRetentionView => ({
      chosenYears: 3,
      accountReviewYears: 3,
      accountReviewFloorYears: 3,
      reason: '이행 점검이 한 번 늦어져도 직전 기록이 남게 하기 위해',
      auditLogYears: 3,
      lastChange: null,
      ...overrides,
    });
    const open = async (view: ReviewRetentionView) => {
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [LIST]: () => json(200, [DATES]),
        [AI]: () => json(200, ai()),
        [RETENTION]: () => json(200, view),
      });
      mountApp(backend.client, '/site-settings?tab=review');
      await heading('사이트 설정');
      return within(await screen.findByRole('region', { name: '점검 기록 보관 기간' }));
    };

    it('3년이면 고른 값과 이유, 감사 로그의 기간을 보이고 하한·영향 문장은 없다. 바꾸는 폼도 없다', async () => {
      const section = await open(retention());

      // 점검 기록과 감사 로그의 두 줄
      expect(await section.findAllByText('3년')).toHaveLength(2);
      expect(
        section.getByText('선택한 이유: 이행 점검이 한 번 늦어져도 직전 기록이 남게 하기 위해'),
      ).toBeDefined();
      expect(
        section.getByText('3년. 내용이 감사 로그에도 남아 감사 로그와 같이 삭제합니다.'),
      ).toBeDefined();
      expect(section.queryByText(/정기 권한 점검은 법에 따라/)).toBeNull();
      expect(section.queryByText(/다음 점검 기한이 되는 날 직전 기록이 삭제됩니다/)).toBeNull();
      expect(section.getByText('처음 정한 뒤로 변경된 적이 없습니다.')).toBeDefined();
      expect(section.getByText(/시스템 설정에서 정합니다/)).toBeDefined();
      // 권장 햇수는 화면에 적지 않는다
      expect(section.queryByText(/권장/)).toBeNull();
      expect(section.queryByRole('textbox')).toBeNull();
      expect(section.queryByRole('button', { name: /저장/ })).toBeNull();
    });

    it('1년이면 고른 값과 정기 권한 점검의 법정 하한(적용 값)을 함께 보이고, 기록이 끊기는 영향을 알린다', async () => {
      const section = await open(
        retention({
          chosenYears: 1,
          accountReviewYears: 3,
          lastChange: {
            changedAt: '2026-11-20T01:00:00Z',
            setting: 'kasl.legal.review-records-retention-years',
            before: '3',
            after: '1',
          },
        }),
      );

      expect(
        await section.findByText('선택한 값 1년, 정기 권한 점검은 법에 따라 3년'),
      ).toBeDefined();
      expect(section.getByText(/권한 내역은 최소 3년 보관해야 합니다/)).toBeDefined();
      expect(section.getByText(/^다음 점검 기한이 되는 날 직전 기록이 삭제됩니다/)).toBeDefined();
      expect(section.getByText(/^마지막 변경: .*이전 값 3, 새 값 1$/)).toBeDefined();
    });

    it('2년이면 법정 하한은 보이지만 영향 문장은 없다(한 번 늦어져도 직전 기록이 남는다)', async () => {
      const section = await open(retention({ chosenYears: 2, accountReviewYears: 3 }));

      expect(
        await section.findByText('선택한 값 2년, 정기 권한 점검은 법에 따라 3년'),
      ).toBeDefined();
      expect(section.queryByText(/다음 점검 기한이 되는 날 직전 기록이 삭제됩니다/)).toBeNull();
    });

    it('왜 화면에서 바꿀 수 없는지와 근거는 (?)를 눌러야 보인다', async () => {
      const section = await open(retention());
      await section.findAllByText('3년');

      const shown = (text: RegExp) => section.getByText(text).closest('[hidden]') === null;
      expect(shown(/관리자 계정을 다른 사람이 사용하게 되더라도/)).toBe(false);
      fireEvent.click(section.getByRole('button', { name: '점검 기록 보관 기간 도움말' }));
      expect(shown(/관리자 계정을 다른 사람이 사용하게 되더라도/)).toBe(true);

      fireEvent.click(section.getByRole('button', { name: '점검 기록 보관 기간의 근거 도움말' }));
      expect(shown(/질서위반행위규제법 제19조 ①/)).toBe(true);
    });
  });
});

describe('관리자 화면 모양', () => {
  const LIST = 'GET /api/admin/settings';
  const STATE = 'GET /api/admin/admin-theme';
  const CHECK = 'POST /api/admin/admin-theme/check';
  const COLOR = 'PUT /api/admin/admin-theme/color';
  const LOGO = 'PUT /api/admin/admin-theme/logo';
  const SLOTS = 'GET /api/admin/image-slots';
  // 채움·링크·초점은 대표 색과 같게 둔다(어두운 테마 나눔의 계산은 서버 테스트 AdminThemeTest가 본다)
  const colors = (primary: string, onPrimary: string, selected: string) => ({
    primary,
    onPrimary,
    fill: primary,
    onFill: onPrimary,
    selected,
    link: primary,
    focus: primary,
  });
  const palette = (overrides: Partial<AdminThemePalette> = {}): AdminThemePalette => ({
    color: '#177245',
    darkColor: null,
    focusColor: null,
    light: colors('#177245', '#ffffff', '#e3eee9'),
    dark: colors('#3c9061', '#000000', '#22332c'),
    problems: [],
    suggestion: null,
    focusSuggestion: null,
    notes: [],
    ...overrides,
  });
  const state = (overrides: Partial<AdminThemeState> = {}): AdminThemeState => ({
    primaryColor: '#177245',
    defaultPrimaryColor: '#177245',
    version: null,
    darkPrimaryColor: null,
    darkVersion: null,
    focusColor: null,
    focusVersion: null,
    palette: palette(),
    logo: null,
    logoVersion: null,
    logoImage: null,
    stylesheetVersion: '177245',
    editable: true,
    ...overrides,
  });
  const PRIMARY = {
    key: 'kasl.admin-theme.primary-color',
    label: '관리자 화면의 대표 색',
    help: null,
    moreHelp: null,
    basis: null,
    group: { id: 'basic', title: '기본 정보', order: 100 },
    format: 'string',
    options: [],
    optionLabels: {},
    localized: false,
    superAdminOnly: true,
    permission: null,
    requiresReauth: false,
    requiresReason: false,
    readOnly: true,
    required: false,
    defaultValue: '#177245',
    min: null,
    max: null,
    unit: null,
    screen: null,
    form: null,
    values: [
      { locale: null, value: '#177245', stored: false, version: 0, updatedAt: null, summary: null },
    ],
  } satisfies SettingItem;
  const SLOT_LIST = {
    available: true,
    limits: {
      maxBytes: 25_000_000,
      jpegPixels: 60_000_000,
      progressiveJpegPixels: 20_000_000,
      pngPixels: 40_000_000,
    },
    slots: [
      {
        name: 'logo',
        displayWidth: 240,
        storeWidth: 480,
        storeHeight: null,
        maxHeight: null,
        rule: 'FREE',
        aspect: null,
        aspectMin: null,
        aspectMax: null,
        format: 'png',
        variants: [240, 480],
        recommendedWidth: 480,
      },
    ],
    changedSlots: [],
  };
  const section = async () =>
    within(await screen.findByRole('region', { name: '관리자 화면 모양' }));
  const logoSection = async () =>
    within(await screen.findByRole('region', { name: '사이트 로고' }));

  it('관리자 화면 모양이 늦게 와도 탭 위쪽에 붙어 설정 카드를 밀지 않게 모두 온 뒤 한 번에 보인다', async () => {
    const NAME = {
      ...PRIMARY,
      key: 'kasl.site.name',
      label: '사이트 이름',
      readOnly: false,
      defaultValue: '',
      values: [
        {
          locale: null,
          value: '데모문화재단',
          stored: true,
          version: 1,
          updatedAt: null,
          summary: null,
        },
      ],
    } satisfies SettingItem;
    const held = heldRoute(() => json(200, state()));
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [LIST]: () => json(200, [PRIMARY, NAME]),
      [STATE]: held.route,
      [SLOTS]: () => json(200, SLOT_LIST),
    });
    mountApp(backend.client, '/site-settings');
    await waitFor(() => {
      expect(backend.count(STATE)).toBe(1);
    });
    // 설정은 왔지만 관리자 화면 모양을 기다리는 동안은 불러오는 중만 보인다(기한 4초보다 짧게 본다)
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('region', { name: '사이트 이름', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('region', { name: '사이트 이름' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      held.release();
      await Promise.resolve();
    });
    await heading('사이트 설정');
    // 카드가 보일 때 위의 관리자 화면 모양 구역은 이미 그려져 있다
    expect(screen.getByRole('region', { name: '사이트 이름' })).toBeDefined();
    expect(screen.getByRole('region', { name: '관리자 화면 모양' })).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('최고관리자는 고른 색의 대비를 저장 전에 보고, 모자라면 이유와 제안 색을 받는다', async () => {
    const pale = palette({
      color: '#a0d0a0',
      light: colors('#a0d0a0', '#1a1c20', '#f5faf5'),
      problems: [{ code: 'light-background', ratio: 1.58, required: 3 }],
      suggestion: '#4f674f',
    });
    const sent: unknown[] = [];
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [LIST]: () => json(200, [PRIMARY]),
      [STATE]: () => json(200, state()),
      [SLOTS]: () => json(200, SLOT_LIST),
      [CHECK]: (body) =>
        json(
          200,
          (body as { primaryColor: string }).primaryColor === '#a0d0a0'
            ? pale
            : palette({ color: '#4f674f', light: colors('#4f674f', '#ffffff', '#eef1ee') }),
        ),
      [COLOR]: (body) => {
        sent.push(body);
        return json(
          200,
          state({ primaryColor: '#4f674f', version: 0, stylesheetVersion: '4f674f' }),
        );
      },
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const theme = await section();
    // 대표 색은 설정 카드로 따로 그리지 않는다(이 구역이 다룬다)
    expect(screen.queryByRole('region', { name: '관리자 화면의 대표 색' })).toBeNull();
    // 거의 바꾸지 않는 값이라 접혀 있고, 접힌 줄에 현재 대표 색이 보인다. 대비는 결과 한 줄과 펼치는 수치다
    const edit = theme.getByText('대표 색 보기·변경 (현재 대표 색 #177245)').closest('details');
    expect(edit?.open).toBe(false);
    expect(theme.getAllByText(/^대비: (모두 기준 통과|기준 미달 \d개)$/)).toHaveLength(2);
    // 폼 위의 "현재 …" 줄 대신 칸이 지금 값을 보이고, 대비는 항목마다 값·기준·결과를 글로 적는다
    expect(theme.getByRole<HTMLInputElement>('textbox', { name: /^대표 색/ }).value).toBe(
      '#177245',
    );
    expect(theme.getAllByText(/^버튼 글자 \d+\.\d:1 \(기준 4\.5:1, (통과|미달)\)$/).length).toBe(2);
    expect(theme.getByText('밝은 화면')).toBeDefined();
    expect(theme.getByText('어두운 화면')).toBeDefined();

    // 색 칸의 (?)도 버튼 바로 다음, 색 입력 앞에 펼쳐진다
    expectOpensRightAfter(theme.getByRole('button', { name: /^대표 색.* 도움말$/ }), [
      theme.getByRole('textbox', { name: /^대표 색/ }),
    ]);

    fireEvent.change(theme.getByRole('textbox', { name: /^대표 색/ }), {
      target: { value: '#A0D0A0' },
    });
    expect(await theme.findByText('이 색으로는 저장할 수 없습니다')).toBeDefined();
    expect(theme.getByText(/대비가 1\.58:1입니다/)).toBeDefined();
    expect(theme.getByText(/#4f674f/)).toBeDefined();
    expect(theme.getByRole('button', { name: '대표 색 저장' }).getAttribute('aria-disabled')).toBe(
      'true',
    );
    fireEvent.click(theme.getByRole('button', { name: '제안 색 사용' }));
    expect(theme.getByRole<HTMLInputElement>('textbox', { name: /^대표 색/ }).value).toBe(
      '#4f674f',
    );
    await waitFor(() => {
      expect(
        theme.getByRole('button', { name: '대표 색 저장' }).getAttribute('aria-disabled'),
      ).toBeNull();
    });

    fireEvent.click(theme.getByRole('button', { name: '대표 색 저장' }));
    expect(
      await actionDone('대표 색을 저장했습니다. 관리자 화면에 바로 적용됩니다.'),
    ).toBeDefined();
    expect(sent).toEqual([
      {
        primaryColor: '#4f674f',
        version: null,
        darkPrimaryColor: '',
        darkVersion: null,
        focusColor: '',
        focusVersion: null,
      },
    ]);
  });

  it('형식이 틀린 색이 여럿이면 모두 표시하고 첫 칸으로 간다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [LIST]: () => json(200, []),
      [STATE]: () => json(200, state()),
      [SLOTS]: () => json(200, SLOT_LIST),
      [CHECK]: () => json(200, palette()),
    });
    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const theme = await section();
    const primary = theme.getByRole('textbox', { name: /^대표 색/ });
    const focus = theme.getByRole('textbox', { name: /^초점 색/ });
    fireEvent.change(primary, { target: { value: '초록' } });
    fireEvent.change(focus, { target: { value: '노랑' } });
    fireEvent.click(theme.getByRole('button', { name: '대표 색 저장' }));

    await waitFor(() => {
      expect(primary.getAttribute('aria-invalid')).toBe('true');
    });
    expect(focus.getAttribute('aria-invalid')).toBe('true');
    expect(document.activeElement).toBe(primary);
    expect(backend.count(COLOR)).toBe(0);
  });

  it('어두운 화면의 대표 색과 초점 색은 고르지 않아도 되고, 왜 묻는지와 Windows 고대비 안내를 보인다', async () => {
    const sent: unknown[] = [];
    const checks: unknown[] = [];
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [LIST]: () => json(200, [PRIMARY]),
      [STATE]: () => json(200, state()),
      [SLOTS]: () => json(200, SLOT_LIST),
      [CHECK]: (body) => {
        checks.push(body);
        return json(
          200,
          palette({
            focusColor: '#187346',
            light: { ...colors('#177245', '#ffffff', '#e3eee9'), focus: '#187346' },
            notes: ['focus-like-primary'],
          }),
        );
      },
      [COLOR]: (body) => {
        sent.push(body);
        return json(
          200,
          state({ focusColor: '#187346', focusVersion: 1, stylesheetVersion: '177245-f187346' }),
        );
      },
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const theme = await section();
    // 비운 선택 칸은 계산한 색을 글로 보인다
    expect(theme.getAllByText(/^대표 색에서 계산: #[0-9a-f]{6}$/).length).toBe(2);
    const focus = theme.getByRole('textbox', { name: /^초점 색/ });
    // 묻는 이유와 Windows 고대비 안내는 칸의 설명으로 읽힌다
    expect(focus.getAttribute('aria-describedby')).not.toBeNull();
    expect(
      theme.getByText(/Windows 고대비 테마를 활성화한 사람에게는 이 색 대신 기기 색이 사용됩니다/),
    ).toBeDefined();
    expect(theme.getByText(/계산한 색이 원래 사용하던 색과 다르게 보일 때만/)).toBeDefined();

    fireEvent.change(focus, { target: { value: '#187346' } });
    expect(await theme.findByText('초점 색이 대표 색과 거의 같습니다')).toBeDefined();
    expect(checks).toEqual([
      { primaryColor: '#177245', darkPrimaryColor: '', focusColor: '#187346' },
    ]);
    await waitFor(() => {
      expect(
        theme.getByRole('button', { name: '대표 색 저장' }).getAttribute('aria-disabled'),
      ).toBeNull();
    });
    fireEvent.click(theme.getByRole('button', { name: '대표 색 저장' }));
    expect(
      await actionDone('대표 색을 저장했습니다. 관리자 화면에 바로 적용됩니다.'),
    ).toBeDefined();
    expect(sent).toEqual([
      {
        primaryColor: '#177245',
        version: null,
        darkPrimaryColor: '',
        darkVersion: null,
        focusColor: '#187346',
        focusVersion: null,
      },
    ]);
  });

  it('로고는 대체 텍스트 없이 보내지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [LIST]: () => json(200, []),
      [STATE]: () => json(200, state()),
      [SLOTS]: () => json(200, SLOT_LIST),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const logo = await logoSection();
    fireEvent.click(await logo.findByRole('button', { name: '로고 저장' }));
    expect(
      (await logo.findAllByText('업로드할 로고 이미지를 선택해 주세요.')).length,
    ).toBeGreaterThan(0);
    expect(backend.count(LOGO)).toBe(0);
  });

  const LOGO_VIEW = {
    fileId: 'f_logo',
    altState: 'DESCRIBED',
    alt: '데모문화재단 로고',
    longDescription: '',
    focalPoint: null,
  } as const;

  it('로고는 대체 텍스트만 받으므로 장식용·설명 요청을 묻지 않고, 읽은 버전과 함께 저장한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [LIST]: () => json(200, []),
      [STATE]: () => json(200, state({ logo: LOGO_VIEW, logoVersion: 'v1' })),
      [SLOTS]: () => json(200, SLOT_LIST),
      [LOGO]: () =>
        json(200, state({ logo: { ...LOGO_VIEW, alt: '데모문화재단' }, logoVersion: 'v2' })),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const logo = await logoSection();
    const alt = await logo.findByRole('textbox', { name: /^대체 텍스트/ });
    expect(logo.queryAllByRole('radio')).toHaveLength(0);
    fireEvent.change(alt, { target: { value: '데모문화재단' } });
    fireEvent.click(logo.getByRole('button', { name: '로고 저장' }));

    await waitFor(() => {
      expect(backend.bodyOf(LOGO)).toMatchObject({
        version: 'v1',
        logo: { fileId: 'f_logo', altState: 'DESCRIBED', alt: '데모문화재단' },
      });
    });
  });

  it('다른 사람이 먼저 로고를 바꿨으면(409) 덮어쓰지 않고 적던 글을 남긴 채 알린다. 누를 때만 지금 로고로 다시 채운다', async () => {
    let current = state({ logo: LOGO_VIEW, logoVersion: 'v1' });
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [LIST]: () => json(200, []),
      [STATE]: () => json(200, current),
      [SLOTS]: () => json(200, SLOT_LIST),
      [LOGO]: () => {
        current = state({ logo: { ...LOGO_VIEW, alt: '데모재단' }, logoVersion: 'v2' });
        return problem(409, 'conflict', { detail: '다른 곳에서 먼저 수정했습니다.' });
      },
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const logo = await logoSection();
    fireEvent.change(await logo.findByRole('textbox', { name: /^대체 텍스트/ }), {
      target: { value: '내가 적은 이름' },
    });
    fireEvent.click(logo.getByRole('button', { name: '로고 저장' }));

    expect(await logo.findByText(/다른 곳에서 먼저 수정했습니다\./)).toBeDefined();
    const alt = () => logo.getByRole<HTMLInputElement>('textbox', { name: /^대체 텍스트/ }).value;
    expect(alt()).toBe('내가 적은 이름');
    fireEvent.click(await logo.findByRole('button', { name: '최신 내용 다시 불러오기' }));
    await waitFor(() => {
      expect(alt()).toBe('데모재단');
    });
    expect(backend.count(LOGO)).toBe(1);
  });

  it('최고관리자가 아니면 같은 구역이 읽기 전용으로 보이고 바꾸는 칸과 단추가 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: false, superAdminFeatures: [] })),
      [LIST]: () => json(200, []),
      [STATE]: () =>
        json(
          200,
          state({
            editable: false,
            primaryColor: '#0b57d0',
            palette: palette({ color: '#0b57d0', light: colors('#0b57d0', '#ffffff', '#e7eefb') }),
            logoImage: {
              url: '/media/logo.png',
              width: 240,
              height: 60,
              variants: [],
              alt: '데모문화재단 로고',
              longDescription: null,
              focalPoint: null,
            },
          }),
        ),
    });

    mountApp(backend.client, '/site-settings');
    await heading('사이트 설정');
    const theme = await section();
    expect(theme.getByText('최고관리자만 변경할 수 있습니다')).toBeDefined();
    expect(theme.getAllByText(/#0b57d0/).length).toBeGreaterThan(0);
    const logo = await logoSection();
    expect(logo.getByText('최고관리자만 변경할 수 있습니다')).toBeDefined();
    expect(logo.getByRole('img', { name: '데모문화재단 로고' })).toBeDefined();
    expect(logo.queryByRole('button')).toBeNull();
    expect(theme.queryByRole('textbox')).toBeNull();
    expect(theme.queryByRole('button')).toBeNull();
    expect(backend.count(CHECK)).toBe(0);
    expect(backend.count(SLOTS)).toBe(0);
  });
});

/** 대화상자가 `aria-describedby`로 읽어 주는 설명 안에 이 요소가 없다 */
function expectOutsideDescription(element: HTMLElement): void {
  const ids = element.closest('[role="alertdialog"]')?.getAttribute('aria-describedby') ?? '';
  expect(ids).not.toBe('');
  for (const id of ids.split(' ')) {
    expect(document.getElementById(id)?.contains(element)).toBe(false);
  }
}

describe('개인정보 처리방침과 내부 관리계획', () => {
  const CHANGED_FACT: PolicyDocumentDetail['facts'][number] = {
    key: 'form.contact.retention',
    label: '"문의" 폼의 보관 기간',
    value: 'P1Y',
    valueLabel: '1년',
    currentValue: 'P2Y',
    currentValueLabel: '2년',
    changed: true,
  };
  const PRIVACY = 'GET /api/admin/policy-documents?page=1&size=20&kind=PRIVACY_POLICY';
  const PLAN = 'GET /api/admin/policy-documents?page=1&size=20&kind=INTERNAL_PLAN';
  const CREATE = 'POST /api/admin/policy-documents';
  const summary = (overrides: Partial<PolicyDocumentSummary> = {}): PolicyDocumentSummary => ({
    id: 2,
    kind: 'PRIVACY_POLICY',
    version: 2,
    status: 'CURRENT',
    effectiveFrom: '2026-08-01T15:00:00Z',
    effectiveTo: null,
    majorChange: false,
    reconsentRequired: false,
    approval: null,
    createdAt: '2026-07-20T01:00:00Z',
    updatedAt: '2026-07-25T01:00:00Z',
    lockVersion: 4,
    readiness: null,
    changedSettings: [],
    ...overrides,
  });
  const detail = (overrides: Partial<PolicyDocumentDetail> = {}): PolicyDocumentDetail => ({
    ...summary(),
    bodyHtml: '<h2>처리 목적</h2><p>문의 응대</p>',
    renderedHtml: rendered('<h2>처리 목적</h2><p>문의 응대</p>'),
    placeholders: 0,
    facts: [],
    outdated: false,
    previousVersion: 1,
    createdBy: 1,
    processorName: '데모재단',
    processorNameMissing: false,
    missingContacts: [],
    currentProcessorName: null,
    renameFrom: null,
    composed: true,
    enforcement: null,
    pending: null,
    termsAudience: overrides.kind === 'TERMS' ? 'MEMBERS' : null,
    ...overrides,
  });

  it('초안에 들어갈 연락처가 비었으면 초안을 만들기 전에 사이트 설정에서 먼저 입력하라고 안내한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PRIVACY]: () => json(200, page([])),
      [PLAN]: () => json(200, page([])),
      'GET /api/admin/policy-contacts': () =>
        json(200, {
          organizationType: 'nonprofit',
          processorName: '데모재단',
          processorNameStored: true,
          configuredProcessorName: null,
          processorNameInEffect: false,
          officerName: '',
          officerTitle: '',
          officerPhone: '',
          officerEmail: '',
          officerDepartment: '',
          accessDepartment: '사무국',
          accessContact: '02-000-0000',
          noDepartment: false,
          missingRequired: ['officerIdentity', 'officerContact'],
          missingRecommended: ['officerName', 'officerDepartment', 'officerPhone', 'officerEmail'],
          version: '1',
        }),
    });

    mountApp(backend.client, '/policy-documents');
    await heading('개인정보 처리방침');
    // 법정 최소만 알린다(서버의 판정)
    expect(
      await screen.findByText(
        /^초안을 만들기 전에 사이트 설정에서 보호책임자의 성명이나 담당부서 이름, 보호책임자의 전화번호나 이메일을 먼저 입력해 주세요/,
      ),
    ).toBeDefined();
    expect(screen.getByRole('link', { name: '사이트 설정에서 입력' }).getAttribute('href')).toMatch(
      /#kasl-policy-contacts$/,
    );
  });

  it('처리방침을 시행하기 전에는 작성 순서와 버튼 설명을 펴 두고, 시행한 뒤에는 접는다', async () => {
    let privacy = page<PolicyDocumentSummary>([]);
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PRIVACY]: () => json(200, privacy),
      [PLAN]: () => json(200, page([])),
    });
    mountApp(backend.client, '/policy-documents');
    await heading('개인정보 처리방침');
    await screen.findByRole('region', { name: '버전 관리' });
    expect(document.querySelector('[data-kasl-policy-guide-folded]')).toBeNull();
    expect(screen.getByText(/^\[초안 작성 도우미로 시작\]을 누르면/)).toBeDefined();

    privacy = page([summary()]);
    mountApp(backend.client, '/policy-documents');
    await heading('개인정보 처리방침');
    const folded = await waitFor(() => {
      const found = document.querySelector('[data-kasl-policy-guide-folded]');
      expect(found).not.toBeNull();
      return found as HTMLDetailsElement;
    });
    expect(folded.open).toBe(false);
    expect(within(folded).getByText('작성 순서와 버튼 설명 보기').tagName).toBe('SUMMARY');
    // 이 화면의 종류만 본다: 처리방침이 시행 중이면 내부 관리계획이 없어도 [새 버전 만들기]의 설명이다
    expect(within(folded).getByText(/^시행 중인 버전이 있으면 \[새 버전 만들기\]가/)).toBeDefined();
  });

  it('종류마다 버전의 목록을 보이고, 시행 중인 버전이 없는 종류는 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PRIVACY]: () =>
        json(
          200,
          page([
            summary(),
            summary({
              id: 1,
              version: 1,
              status: 'ARCHIVED',
              effectiveFrom: '2025-01-01T15:00:00Z',
              effectiveTo: '2026-08-01T15:00:00Z',
            }),
          ]),
        ),
      [PLAN]: () => json(200, page([])),
    });

    mountApp(backend.client, '/policy-documents');
    await heading('개인정보 처리방침');

    const privacy = within(
      await screen.findByRole('table', { name: /개인정보 처리방침의 버전 목록/ }),
    );
    const row = within(
      privacy
        .getByRole('rowheader', { name: '개인정보 처리방침 버전 2' })
        .closest('tr') as HTMLElement,
    );
    expect(row.getByText('시행 중')).toBeDefined();
    // 2026-08-01T15:00Z = 8월 2일 0시 KST
    expect(row.getAllByRole('cell')[1]?.textContent).toMatch(/2026\. 8\. 2\./);
    expect(
      privacy.getByRole('link', { name: '개인정보 처리방침 버전 1' }).getAttribute('href'),
    ).toBe('/manage-7f3a/policy-documents/1');
    // 시행 중인 버전이 있으면 [새 버전 만들기](복사)가, 없으면 [초안 작성 도우미로 시작]이 주 버튼이다
    expect(
      screen.queryByRole('button', { name: '개인정보 처리방침: 초안 작성 도우미로 시작' }),
    ).toBeNull();
    expect(
      screen.getByRole('button', {
        name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)',
      }),
    ).toBeDefined();
    // 내부 관리계획은 자기 메뉴의 화면에만 있다
    expect(document.querySelector('[data-kasl-policy-kind="INTERNAL_PLAN"]')).toBeNull();
    expect(backend.count(PLAN)).toBe(0);
    cleanup();

    mountApp(backend.client, '/internal-plan-documents');
    await heading('내부 관리계획');
    expect(document.querySelector('[data-kasl-policy-kind="PRIVACY_POLICY"]')).toBeNull();
    expect(
      await screen.findByText('시행 중인 내부 관리계획이 없습니다. 초안을 작성해 시행해 주세요.'),
    ).toBeDefined();
    expect(
      screen.getByRole('link', { name: '내부 관리계획: 초안 작성 도우미로 시작' }).className,
    ).toContain('kasl-button-fill');
    expect(screen.getByRole('button', { name: '내부 관리계획: 빈 화면으로 시작' })).toBeDefined();
    expect(
      screen.queryByRole('button', { name: '내부 관리계획: 새 버전 만들기(지금 버전을 바탕으로)' }),
    ).toBeNull();
    // 읽을 버전이 없으면 읽기 화면으로 가는 링크도 없다
    expect(screen.queryByRole('link', { name: '시행 중인 버전 읽기' })).toBeNull();
  });

  it('시행 중인 내부 관리계획이 있으면 관리 화면에 읽기 화면으로 가는 링크가 있다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PLAN]: () => json(200, page([summary({ id: 5, kind: 'INTERNAL_PLAN' })])),
    });

    mountApp(backend.client, '/internal-plan-documents');

    await heading('내부 관리계획');
    const link = await screen.findByRole('link', { name: '시행 중인 버전 읽기' });
    expect(link.getAttribute('href')).toMatch(/\/internal-plan$/);
  });

  describe('갱신이 필요한 문서', () => {
    const mountList = async (items: PolicyDocumentSummary[]) => {
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [PRIVACY]: () => json(200, page(items)),
        [PLAN]: () => json(200, page([summary({ id: 5, kind: 'INTERNAL_PLAN' })])),
      });
      mountApp(backend.client, '/policy-documents');
      await heading('개인정보 처리방침');
      await screen.findByRole('table', { name: /개인정보 처리방침의 버전 목록/ });
    };
    const notices = () => [
      ...document.querySelectorAll<HTMLElement>('[data-kasl-policy-list-outdated]'),
    ];

    it('어느 문서가 왜 갱신 대상인지 목록에서 바로 보이고, 고칠 것이 없는 문서에는 보이지 않는다', async () => {
      await mountList([summary({ changedSettings: ['"문의" 폼의 보관 기간', '백업 보관 날수'] })]);

      expect(notices()).toHaveLength(1);
      const notice = within(notices()[0]!);
      expect(notice.getByText('개인정보 처리방침: 갱신이 필요합니다')).toBeDefined();
      expect(notice.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
        '"문의" 폼의 보관 기간',
        '백업 보관 날수',
      ]);
      expect(notice.getByText(/^\[새 버전 만들기\]를 눌러/)).toBeDefined();
      expect(
        notice.getByRole('link', { name: '버전 2에서 달라진 내용 보기' }).getAttribute('href'),
      ).toBe('/manage-7f3a/policy-documents/2');
      expect(screen.getAllByText('갱신 필요')).toHaveLength(1);
    });

    it('달라진 설정이 많으면 다섯 개까지 보이고 나머지는 수로 알리며, 초안이 있으면 그 초안에 반영하라고 한다', async () => {
      await mountList([
        summary({ id: 3, version: 3, status: 'DRAFT', effectiveFrom: null }),
        summary({ changedSettings: ['가', '나', '다', '라', '마', '바', '사'] }),
      ]);

      const notice = within(notices()[0]!);
      expect(notice.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
        '가',
        '나',
        '다',
        '라',
        '마',
        '그 밖의 설정 2개',
      ]);
      expect(notice.getByText(/^작성 중인 초안\(버전 3\)에/)).toBeDefined();
    });

    it('시행을 예약한 버전이 다르면 예약을 취소하고 고치라고 한다', async () => {
      await mountList([
        summary({ id: 3, version: 3, status: 'SCHEDULED', changedSettings: ['백업 보관 날수'] }),
        summary(),
      ]);

      const notice = within(notices()[0]!);
      expect(notice.getByText(/시행 예약을 취소하고/)).toBeDefined();
      expect(notice.getByRole('link', { name: '버전 3에서 달라진 내용 보기' })).toBeDefined();
    });
  });

  it('내부 관리계획 화면에 생략할 수 있는 곳의 안내를 보이고, 생략 기록이 있으면 "시행 중인 버전 없음" 대신 기록과 [생략 기록 취소]를 보인다', async () => {
    const OMISSION = 'GET /api/admin/policy-documents/internal-plan/omission';
    const CANCEL = 'DELETE /api/admin/policy-documents/internal-plan/omission';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PLAN]: () => json(200, page([])),
      [OMISSION]: () =>
        json(200, {
          omission: {
            entity: 'SMALL_BUSINESS',
            recordedAt: '2026-12-21T01:00:00Z',
            recordedByName: '김관리',
          },
        }),
      [CANCEL]: () => json(200, { omission: null }),
    });

    mountApp(backend.client, '/internal-plan-documents');
    await heading('내부 관리계획');
    const panel = within(
      await screen.findByRole('region', { name: '내부 관리계획을 생략할 수 있는 곳' }),
    );
    expect(panel.getByText(/1만 명 미만의 정보주체의 개인정보를 처리하는/)).toBeDefined();
    expect(panel.getByText(/내부 관리계획을 세우기를 권장합니다/)).toBeDefined();
    expect(panel.getByText(/개인정보취급자 교육의 의무는 그대로입니다/)).toBeDefined();
    expect(panel.getByText('생략함')).toBeDefined();
    expect(
      panel.getByText('2026. 12. 21. 김관리 님이 기록했습니다(구분: 소상공인).'),
    ).toBeDefined();
    expect(
      screen.queryByText('시행 중인 내부 관리계획이 없습니다. 초안을 작성해 시행해 주세요.'),
    ).toBeNull();

    fireEvent.click(panel.getByRole('button', { name: '생략 기록 취소' }));
    await waitFor(() => {
      expect(backend.count(CANCEL)).toBe(1);
    });
  });

  it('시행 중이거나 시행을 예약한 내부 관리계획이 있으면 [생략함으로 기록] 대신 그 계획이 적용된다고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PLAN]: () => json(200, page([summary({ kind: 'INTERNAL_PLAN' })])),
      'GET /api/admin/policy-documents/internal-plan/omission': () =>
        json(200, { omission: null, organizationType: 'NONPROFIT', planExists: true }),
    });

    mountApp(backend.client, '/internal-plan-documents');
    const panel = within(
      await screen.findByRole('region', { name: '내부 관리계획을 생략할 수 있는 곳' }),
    );

    expect(panel.getByText(/그 계획이 적용되며/)).toBeDefined();
    expect(panel.queryByRole('button', { name: '내부 관리계획 생략함으로 기록' })).toBeNull();
  });

  it('생략을 기록한 뒤에 계획을 시행했으면 "생략함" 대신 계획이 적용된다고 알리고, 취소해도 다시 할 일이 된다고 하지 않는다', async () => {
    const recorded = {
      entity: 'SMALL_BUSINESS',
      recordedAt: '2026-12-21T01:00:00Z',
      recordedByName: '김관리',
    };
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PLAN]: () => json(200, page([summary({ kind: 'INTERNAL_PLAN' })])),
      'GET /api/admin/policy-documents/internal-plan/omission': () =>
        json(200, { omission: recorded, organizationType: 'NONPROFIT', planExists: true }),
      'DELETE /api/admin/policy-documents/internal-plan/omission': () =>
        json(200, { omission: null, organizationType: 'NONPROFIT', planExists: true }),
    });

    mountApp(backend.client, '/internal-plan-documents');
    const panel = within(
      await screen.findByRole('region', { name: '내부 관리계획을 생략할 수 있는 곳' }),
    );
    expect(panel.getByText(/지금은 생략 기록이 아니라 그 계획이 적용됩니다/)).toBeDefined();
    expect(panel.queryByText('생략함')).toBeNull();

    fireEvent.click(panel.getByRole('button', { name: '생략 기록 취소' }));
    expect(
      await screen.findByText(
        '생략 기록을 취소했습니다. 시행 중이거나 시행을 예약한 내부 관리계획이 그대로 적용됩니다.',
      ),
    ).toBeDefined();
  });

  it('생략 기록이 없으면 내부 관리계획 화면의 [생략함으로 기록]이 공개 준비 목록과 같은 API로 두 조건을 보낸다', async () => {
    const OMISSION = 'GET /api/admin/policy-documents/internal-plan/omission';
    const RECORD = 'PUT /api/admin/policy-documents/internal-plan/omission';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PLAN]: () => json(200, page([])),
      [OMISSION]: () => json(200, { omission: null, organizationType: 'NONPROFIT' }),
      [RECORD]: () =>
        json(200, {
          omission: {
            entity: 'INDIVIDUAL',
            recordedAt: '2026-12-21T01:00:00Z',
            recordedByName: '김관리',
          },
          organizationType: 'NONPROFIT',
        }),
    });

    mountApp(backend.client, '/internal-plan-documents');
    await heading('내부 관리계획');
    const panel = within(
      await screen.findByRole('region', { name: '내부 관리계획을 생략할 수 있는 곳' }),
    );
    fireEvent.click(panel.getByRole('button', { name: '내부 관리계획 생략함으로 기록' }));
    const dialog = within(
      await screen.findByRole('dialog', { name: '내부 관리계획을 생략함으로 기록' }),
    );
    fireEvent.click(dialog.getByRole('radio', { name: '개인' }));
    fireEvent.click(dialog.getByRole('checkbox', { name: /1만 명 미만입니다/ }));
    fireEvent.click(dialog.getByRole('button', { name: '생략함으로 기록' }));
    await waitFor(() => {
      expect(backend.bodyOf(RECORD)).toEqual({ entity: 'INDIVIDUAL', underTenThousand: true });
    });
    // 기록하면 여는 버튼이 사라진다. 초점은 문서 처음이 아니라 이 구역의 제목으로 간다
    await waitFor(() => {
      expect(document.activeElement?.textContent).toBe('내부 관리계획을 생략할 수 있는 곳');
    });
  });

  it('주 조회 없이 종류마다 따로 오는 목록이 모두 온 뒤 한 번에 보여 위 구역이 늘어 아래 버튼을 밀지 않는다', async () => {
    const CHILD = 'GET /api/admin/policy-documents?page=1&size=20&kind=CHILD_PRIVACY';
    const privacy = heldRoute(() => json(200, page([summary()])));
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PRIVACY]: privacy.route,
      'GET /api/admin/policy-documents/kinds': () =>
        json(200, {
          kinds: ['PRIVACY_POLICY', 'CHILD_PRIVACY', 'INTERNAL_PLAN'],
          childPrivacyCheck: null,
        }),
      [CHILD]: () => json(200, page([])),
    });
    mountApp(backend.client, '/policy-documents');
    await waitFor(() => {
      expect(backend.count(PRIVACY)).toBe(1);
    });
    // 아동용 안내의 목록은 왔지만 위의 처리방침 목록을 기다리는 동안은 불러오는 중만 보인다(기한 4초보다 짧게 본다)
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(
        screen.getByRole('button', {
          name: '아동용 개인정보 안내: 빈 화면으로 시작',
          hidden: true,
        }),
      ).toBeDefined();
    });
    expect(
      screen.queryByRole('button', { name: '아동용 개인정보 안내: 빈 화면으로 시작' }),
    ).toBeNull();
    expect(screen.queryByRole('heading', { level: 1 })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      privacy.release();
      await Promise.resolve();
    });
    await heading('개인정보 처리방침');
    // 아래 구역의 버튼이 보일 때 위 구역의 표는 이미 그려져 있다
    expect(
      screen.getByRole('button', { name: '아동용 개인정보 안내: 빈 화면으로 시작' }),
    ).toBeDefined();
    expect(screen.getByRole('table', { name: /개인정보 처리방침의 버전 목록/ })).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('만 14세 미만 가입을 켠 사이트는 처리방침 다음에 아동용 개인정보 안내를 보인다', async () => {
    const CHILD = 'GET /api/admin/policy-documents?page=1&size=20&kind=CHILD_PRIVACY';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      'GET /api/admin/policy-documents/kinds': () =>
        json(200, {
          kinds: ['PRIVACY_POLICY', 'CHILD_PRIVACY', 'INTERNAL_PLAN'],
          childPrivacyCheck: null,
        }),
      [PRIVACY]: () => json(200, page([summary()])),
      [CHILD]: () => json(200, page([])),
      [PLAN]: () => json(200, page([])),
    });

    mountApp(backend.client, '/policy-documents');
    await heading('개인정보 처리방침');

    await screen.findByRole('heading', { level: 2, name: '아동용 개인정보 안내' });
    const kinds = [...document.querySelectorAll('[data-kasl-policy-kind]')].map((section) =>
      section.getAttribute('data-kasl-policy-kind'),
    );
    expect(kinds).toEqual(['PRIVACY_POLICY', 'CHILD_PRIVACY']);
    expect(
      await screen.findByText(
        '시행 중인 아동용 개인정보 안내가 없습니다. 초안을 작성해 시행해 주세요.',
      ),
    ).toBeDefined();
    expect(
      screen.getByRole('button', { name: '아동용 개인정보 안내: 빈 화면으로 시작' }),
    ).toBeDefined();
    expect(backend.count(CHILD)).toBe(1);
  });

  it('만 14세 미만 가입을 켜지 않은 사이트에는 아동용 안내가 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      'GET /api/admin/policy-documents/kinds': () =>
        json(200, {
          kinds: ['PRIVACY_POLICY', 'INTERNAL_PLAN'],
          childPrivacyCheck: null,
          termsAudience: null,
          guestCommentsBlocked: false,
          privacyGaps: [],
        }),
      [PRIVACY]: () => json(200, page([summary()])),
      [PLAN]: () => json(200, page([])),
    });

    mountApp(backend.client, '/policy-documents');
    await heading('개인정보 처리방침');
    await screen.findByRole('table', { name: /개인정보 처리방침의 버전 목록/ });

    expect(screen.queryByRole('heading', { level: 2, name: '아동용 개인정보 안내' })).toBeNull();
  });

  it('처리방침이 바뀔 예정이면 아동용 안내에 확인 안내를 보이고, [확인함]을 누르면 사라진다', async () => {
    const KINDS = 'GET /api/admin/policy-documents/kinds';
    const CHECK = 'POST /api/admin/policy-documents/child-privacy/check';
    const CHILD = 'GET /api/admin/policy-documents?page=1&size=20&kind=CHILD_PRIVACY';
    const kinds = ['PRIVACY_POLICY', 'CHILD_PRIVACY', 'INTERNAL_PLAN'];
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [KINDS]: () =>
        json(200, {
          kinds,
          childPrivacyCheck: {
            childVersion: 1,
            privacyVersion: 3,
            privacyStatus: 'SCHEDULED',
            // 2027년 1월 1일 0시 KST
            privacyEffectiveFrom: '2026-12-31T15:00:00Z',
            checkedPrivacyVersion: 2,
          },
        }),
      [CHECK]: () =>
        json(200, {
          kinds,
          childPrivacyCheck: null,
          termsAudience: null,
          guestCommentsBlocked: false,
          privacyGaps: [],
        }),
      [PRIVACY]: () => json(200, page([summary()])),
      [CHILD]: () => json(200, page([summary({ id: 5, kind: 'CHILD_PRIVACY', version: 1 })])),
      [PLAN]: () => json(200, page([])),
    });

    mountApp(backend.client, '/policy-documents');
    await heading('개인정보 처리방침');

    expect(
      await screen.findByText(
        /^처리방침의 새 버전\(버전 3\)이 2027\. 1\. 1\.에 시행됩니다\. 아동용 개인정보 안내도 맞는지 확인하고/,
      ),
    ).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '확인함 (수정할 것 없음)' }));

    expect((await notice()).getByText('아동용 개인정보 안내를 확인했습니다.')).toBeDefined();
    await waitFor(() => {
      expect(screen.queryByRole('button', { name: '확인함 (수정할 것 없음)' })).toBeNull();
    });
    expect(backend.count(CHECK)).toBe(1);
  });

  it('진행 중인 버전이 있으면 새로 만드는 버튼 대신 그 초안을 고치거나 시행하는 링크를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PRIVACY]: () =>
        json(
          200,
          page([summary({ id: 3, version: 3, status: 'DRAFT', effectiveFrom: null }), summary()]),
        ),
      [PLAN]: () => json(200, page([])),
    });

    mountApp(backend.client, '/policy-documents');
    await heading('개인정보 처리방침');

    expect(
      (
        await screen.findByRole('link', { name: '개인정보 처리방침 버전 3 초안 수정' })
      ).getAttribute('href'),
    ).toBe('/manage-7f3a/policy-documents/3');
    expect(
      screen.queryByRole('button', { name: /^개인정보 처리방침: .*새 버전 만들기/ }),
    ).toBeNull();
  });

  it('버튼의 설명은 지금 보이는 버튼의 것만 보인다', async () => {
    const mount = (status: 'CURRENT' | 'DRAFT') => {
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [PRIVACY]: () => json(200, page([summary({ status })])),
        [PLAN]: () => json(200, page([summary({ id: 5, kind: 'INTERNAL_PLAN', status: 'DRAFT' })])),
      });
      mountApp(backend.client, '/policy-documents');
    };
    mount('CURRENT');
    expect(await screen.findByText(/^시행 중인 버전이 있으면 \[새 버전 만들기\]가/)).toBeDefined();
    expect(screen.queryByText(/^\[초안 작성 도우미로 시작\]을 누르면/)).toBeNull();
    cleanup();

    mount('DRAFT');
    await screen.findAllByRole('table');
    expect(screen.queryByText(/^시행 중인 버전이 있으면 \[새 버전 만들기\]가/)).toBeNull();
    expect(screen.queryByText(/^\[초안 작성 도우미로 시작\]을 누르면/)).toBeNull();
  });

  it('시행 중인 버전이 없으면 [초안 작성 도우미로 시작]은 초안을 만들지 않고 도우미만 연다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PLAN]: () => json(200, page([])),
    });

    mountApp(backend.client, '/internal-plan-documents');
    await heading('내부 관리계획');
    fireEvent.click(
      await screen.findByRole('link', { name: '내부 관리계획: 초안 작성 도우미로 시작' }),
    );

    await waitFor(() => {
      expect(window.location.pathname).toBe('/manage-7f3a/internal-plan-documents/questions');
    });
    expect(window.location.search).toBe('');
    expect(backend.count(CREATE)).toBe(0);
    expect(screen.queryByText(/초안을 만들었습니다/)).toBeNull();
  });

  it.each([
    [
      '새 버전 만들기(지금 버전을 바탕으로)',
      'PREVIOUS',
      '시행 중인 내용을 복사해 버전 3의 초안을 만들었습니다.',
    ],
    ['빈 화면으로 시작', 'BLANK', '버전 3의 빈 초안을 만들었습니다.'],
  ])('[%s]은 무엇으로 시작한 초안인지 알린다', async (button, source, message) => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PRIVACY]: () => json(200, page([summary()])),
      [PLAN]: () => json(200, page([])),
      [CREATE]: () => json(201, detail({ id: 9, version: 3, status: 'DRAFT' })),
      'GET /api/admin/policy-documents/9': () =>
        json(200, detail({ id: 9, version: 3, status: 'DRAFT' })),
    });

    mountApp(backend.client, '/policy-documents');
    await heading('개인정보 처리방침');
    fireEvent.click(await screen.findByRole('button', { name: `개인정보 처리방침: ${button}` }));

    await heading('개인정보 처리방침 버전 3');
    expect((await notice()).getByText(message)).toBeDefined();
    expect(backend.bodyOf(CREATE)).toEqual({ kind: 'PRIVACY_POLICY', source });
  });

  it('새 초안을 만들면 그 버전의 화면으로 간다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PRIVACY]: () => json(200, page([summary()])),
      [PLAN]: () => json(200, page([])),
      [CREATE]: () => json(201, detail({ id: 9, version: 3, status: 'SCHEDULED' })),
      'GET /api/admin/policy-documents/9': () =>
        json(
          200,
          detail({ id: 9, version: 3, status: 'SCHEDULED', effectiveFrom: '2026-12-31T15:00:00Z' }),
        ),
    });

    mountApp(backend.client, '/policy-documents');
    await heading('개인정보 처리방침');
    fireEvent.click(
      await screen.findByRole('button', {
        name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)',
      }),
    );

    await heading('개인정보 처리방침 버전 3');
    // 처리자 이름은 사이트 설정의 값을 서버가 넣는다: 종류와 무엇으로 시작할지만 보낸다
    expect(backend.bodyOf(CREATE)).toEqual({ kind: 'PRIVACY_POLICY', source: 'PREVIOUS' });
    expect(window.location.pathname).toBe('/manage-7f3a/policy-documents/9');
    // 문서 제목에도 종류와 버전 번호가 들어간다. 목록으로 돌아가면 라우트의 제목이다
    await waitFor(() => {
      expect(document.title).toContain('개인정보 처리방침 버전 3');
    });
    fireEvent.click(screen.getByRole('link', { name: '개인정보 처리방침 목록으로' }));
    await heading('개인정보 처리방침');
    await waitFor(() => {
      expect(document.title).not.toContain('버전 3');
    });
  });

  it('목록에는 처리자 이름 칸이 없고, 초안은 옛 이름과 비어 있는 공용 값을 알리며 사이트 설정으로 가는 링크를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PRIVACY]: () => json(200, page([])),
      [PLAN]: () => json(200, page([])),
      'GET /api/admin/policy-documents/9': () =>
        json(
          200,
          detail({
            id: 9,
            version: 3,
            status: 'DRAFT',
            effectiveFrom: null,
            processorName: '데모재단',
            currentProcessorName: '예시재단',
            processorNameMissing: true,
            missingContacts: ['officerIdentity', 'officerContact'],
          }),
        ),
    });

    mountApp(backend.client, '/policy-documents');
    await heading('개인정보 처리방침');
    const section = within(await screen.findByRole('region', { name: '버전 관리' }));
    expect(section.queryByRole('textbox')).toBeNull();

    mountApp(backend.client, '/policy-documents/9');
    await heading('개인정보 처리방침 버전 3');
    expect(
      await screen.findByText(/지금의 개인정보처리자 이름 "예시재단"이 없습니다/),
    ).toBeDefined();
    expect(
      screen.getByText(
        /^사이트 설정에 아직 입력하지 않은 값이 있습니다: 보호책임자의 성명이나 담당부서 이름, 보호책임자의 전화번호나 이메일/,
      ),
    ).toBeDefined();
    expect(screen.getByRole('link', { name: '사이트 설정에서 입력' }).getAttribute('href')).toBe(
      '/manage-7f3a/site-settings?tab=privacy#kasl-policy-contacts',
    );
  });

  describe('초안 작성 도우미와 편집기', () => {
    const QUESTIONS = 'GET /api/admin/policy-questions?kind=PRIVACY_POLICY';
    const MISSING = 'GET /api/admin/policy-questions/missing?kind=PRIVACY_POLICY';
    const ANSWERS = 'PUT /api/admin/policy-questions';
    const DRAFT = 'GET /api/admin/policy-documents/9';
    const COMPOSE = 'POST /api/admin/policy-documents/9/compose';
    const SECTIONS = 'GET /api/admin/policy-documents/9/sections';
    const REGENERATE = 'POST /api/admin/policy-documents/9/sections/regenerate';
    const RENAME = 'GET /api/admin/policy-documents/9/processor-rename';
    const field = (
      id: string,
      kind: string,
      overrides: Partial<PolicyField> = {},
    ): PolicyField => ({
      id,
      kind,
      options: [],
      required: true,
      showWhen: null,
      max: 0,
      columns: [],
      ...overrides,
    });
    const when = (fieldId: string, ...values: string[]) => ({
      question: null,
      field: fieldId,
      values,
      negate: false,
    });
    /** 칸으로 나누지 않은 선택 질문: 선택지와, 글이 필요한 선택지를 고르면 나타나는 글 칸 */
    const choiceFields = (options: { id: string; needsText: boolean }[]): PolicyField[] => {
      const needs = options.filter((option) => option.needsText).map((option) => option.id);
      return [
        field('choice', 'choice', { options: options.map((option) => option.id) }),
        ...(needs.length === 0
          ? []
          : [field('text', 'text', { max: 1000, showWhen: when('choice', ...needs) })]),
      ];
    };
    /** 목록의 표에서 그 행(0부터)과, 항목을 추가·수정하는 대화상자 */
    const tableRow = (index: number) =>
      document
        .querySelector<HTMLElement>(`[data-kasl-policy-row="${String(index)}"]`)!
        .closest('tr')!;
    const tableRows = () => document.querySelectorAll('[data-kasl-policy-row]');
    const rowDialog = () => within(screen.getByRole('dialog'));
    const editRow = (index: number) => {
      fireEvent.click(within(tableRow(index)).getByRole('button', { name: /수정$/u }));
    };
    const applyRow = () => {
      fireEvent.click(rowDialog().getByRole('button', { name: /^표에 (추가|반영)$/u }));
    };
    const fillRow = (cells: readonly (readonly [RegExp, string])[]) => {
      for (const [name, value] of cells) {
        fireEvent.change(rowDialog().getByRole('textbox', { name }), { target: { value } });
      }
    };

    const rowFields = (nameRequired = true) => [
      field('choice', 'choice', { options: ['none', 'rows'] }),
      field('rows', 'rows', {
        showWhen: when('choice', 'rows'),
        columns: [
          {
            id: 'name',
            kind: 'text',
            options: [],
            required: nameRequired,
            max: 200,
            showWhen: null,
            alsoWhen: null,
            auto: null,
          },
          {
            id: 'task',
            kind: 'text',
            options: [],
            required: true,
            max: 200,
            showWhen: null,
            alsoWhen: null,
            auto: null,
          },
        ],
      }),
    ];
    /** 내부 관리계획의 질문: 고르는 칸 하나 */
    const planChoice = (
      id: string,
      name: string,
      options: string[],
      overrides: Partial<PolicyQuestion> = {},
    ): PolicyQuestion =>
      question({
        id,
        kinds: ['INTERNAL_PLAN'],
        fields: [field(name, 'choice', { options })],
        ...overrides,
      });
    const answerOf = (fields: Record<string, unknown>, reason: string | null = null) => ({
      fields,
      reason,
    });
    const question = (overrides: Partial<PolicyQuestion> & { id: string }): PolicyQuestion => ({
      lawGap: false,
      fields: choiceFields([]),
      answer: null,
      kinds: ['PRIVACY_POLICY'],
      rev: 1,
      changes: [],
      added: false,
      state: 'unanswered',
      derivedFrom: null,
      derivedAnswer: null,
      examples: [],
      ...overrides,
    });
    const known = {
      processorName: '데모재단',
      officer: null,
      officerTitleMissing: false,
      accessRequest: null,
      accessContactMissing: false,
      backupDays: '0',
      privacyRecords: 'P3Y',
      reportRecords: null,
      accessLogDays: '90',
      aiProvider: null,
      aiRecipient: null,
      aiTraining: null,
      aiRetention: null,
      trustees: [] as PolicyKnownValues['trustees'],
      plan: null as PolicyKnownValues['plan'],
      terms: null as PolicyKnownValues['terms'],
    };
    const view = (answer: PolicyAnswer | null = null): PolicyQuestionsView => ({
      kind: 'PRIVACY_POLICY',
      questions: [
        question({
          id: 'invite-basis',
          lawGap: true,
          fields: choiceFields([
            { id: 'consent', needsText: false },
            { id: 'law', needsText: true },
            { id: 'vital-interest', needsText: false },
            { id: 'legitimate-interest', needsText: false },
          ]),
          answer,
          state: answer === null ? 'unanswered' : 'answered',
        }),
        question({
          id: 'trustees',
          kinds: ['PRIVACY_POLICY', 'INTERNAL_PLAN'],
          fields: rowFields(),
        }),
      ],
      known,
      planAgency: null,
      version: 4,
      updatedAt: null,
    });
    const draft = (overrides: Partial<PolicyDocumentDetail> = {}) =>
      detail({
        id: 9,
        version: 3,
        status: 'DRAFT',
        effectiveFrom: null,
        placeholders: 1,
        bodyHtml: '<h2>처리 목적</h2><p>[작성 필요: 처리 목적]</p>',
        renderedHtml: rendered('<h2>처리 목적</h2><p>[작성 필요: 처리 목적]</p>'),
        ...overrides,
      });
    /** 초안을 만들기 전에 채울 것이 없다 */
    const nothingMissing = () => json(200, { questions: [], settings: [] });
    const blankDraft = draft({
      bodyHtml: '',
      renderedHtml: rendered(''),
      placeholders: 0,
      composed: false,
    });
    const sections = (edited: boolean): PolicySectionsView => ({
      id: 9,
      lockVersion: 4,
      numbersDiffer: false,
      renderedHtml: rendered('<h2>처리 목적</h2><p>문의 응대와 직접 적은 문단</p>'),
      regeneratedHtml: rendered('<h2>처리 목적</h2><p>문의 응대</p>'),
      sections: [
        {
          heading: '처리 목적',
          renderedHtml: rendered('<h2>처리 목적</h2><p>문의 응대와 직접 적은 문단</p>'),
          regeneratedHtml: rendered('<h2>처리 목적</h2><p>문의 응대</p>'),
          edited,
          differs: true,
          placeholders: 0,
          state: 'PRESENT',
        },
        {
          heading: '처리위탁',
          renderedHtml: rendered('<h2>처리위탁</h2><p>[작성 필요: 수탁자]</p>'),
          regeneratedHtml: null,
          edited: false,
          differs: false,
          placeholders: 1,
          state: 'OWN',
        },
      ],
    });
    const HELPER = '/policy-documents/questions?kind=PRIVACY_POLICY&draft=9';
    /** 초안을 만들거나 바꾸는 주 버튼은 마지막 단계에만 있다: 마지막 단계까지 간다 */
    const toLastStep = () => {
      for (;;) {
        const next = screen.queryByRole('button', { name: '다음 단계' });
        if (next === null) return;
        fireEvent.click(next);
      }
    };

    it('새 초안은 빈 본문의 편집기로 열고, [초안 작성 도우미]와 [미리 보기]를 둔다. 미리 보기는 펼친 제목으로 초점을 옮기고 작성할 자리를 칠한다', async () => {
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [DRAFT]: () => json(200, blankDraft),
      });

      mountApp(backend.client, '/policy-documents/9');
      await heading('개인정보 처리방침 버전 3');
      expect(screen.getByRole('heading', { level: 2, name: '초안 편집' })).toBeDefined();
      expect(screen.getByText(/^본문이 비어 있습니다\. \[초안 작성 도우미\]로/)).toBeDefined();
      expect(screen.getByRole('link', { name: '초안 작성 도우미' }).getAttribute('href')).toBe(
        `/manage-7f3a${HELPER}`,
      );
      // 단계로 나눠 묻는 것은 초안 작성 도우미뿐이다
      expect(screen.queryByRole('heading', { name: /^\d+\/\d+단계: / })).toBeNull();

      const toggle = screen.getByRole('button', { name: '미리 보기' });
      expect(toggle.getAttribute('aria-expanded')).toBe('false');
      fireEvent.click(toggle);
      const title = await screen.findByRole('heading', { level: 3, name: '미리 보기' });
      expect(document.activeElement).toBe(title);
      expect(screen.getByText('저장한 본문이 비어 있습니다.')).toBeDefined();
      expect(
        screen.getByRole('button', { name: '미리 보기 닫기' }).getAttribute('aria-expanded'),
      ).toBe('true');
    });

    it('목록에 다녀온 사이 다른 관리자가 초안을 고쳤으면 그 본문으로 편집기를 연다(옛 본문을 새 잠금 값으로 저장하지 않는다)', async () => {
      // Given: 초안을 열었다가 목록으로 나갔고, 그사이 다른 관리자가 저장했다
      const SAVE = 'PUT /api/admin/policy-documents/9';
      let current = draft();
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [DRAFT]: () => json(200, current),
        [SAVE]: () => json(200, current),
      });
      mountApp(backend.client, '/policy-documents/9');
      await heading('개인정보 처리방침 버전 3');
      fireEvent.click(screen.getByRole('link', { name: '문서 목록으로' }));
      await heading('개인정보 처리방침');
      current = draft({ bodyHtml: '<h2>처리 목적</h2><p>다른 관리자의 문단</p>', lockVersion: 5 });

      // When: 다시 열어 저장한다
      act(() => {
        window.history.back();
      });
      await heading('개인정보 처리방침 버전 3');
      await waitFor(() => {
        expect(backend.count(DRAFT)).toBe(2);
        // 편집기는 나중에 불러온다
        expect(document.querySelector('[contenteditable="true"]')).not.toBeNull();
      });
      fireEvent.click(screen.getByRole('button', { name: '저장' }));

      // Then
      await waitFor(() => {
        expect(backend.count(SAVE)).toBe(1);
      });
      expect(backend.bodyOf(SAVE)).toMatchObject({
        bodyHtml: '<h2>처리 목적</h2><p>다른 관리자의 문단</p>',
        lockVersion: 5,
      });
    });

    it('편집기에 다녀온 사이 다른 관리자가 답을 저장했으면 도우미를 그 답으로 연다(옛 답을 새 버전 번호로 저장하지 않는다)', async () => {
      // Given: 도우미를 열었다가 편집기로 나갔고, 그사이 다른 관리자가 답을 저장했다
      let current = view(answerOf({ choice: 'consent' }, '가입 조건'));
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [QUESTIONS]: () => json(200, current),
        [ANSWERS]: () => json(200, current),
        [DRAFT]: () => json(200, draft()),
      });
      mountApp(backend.client, HELPER);
      await heading('개인정보 처리방침 초안 작성 도우미');
      fireEvent.click(screen.getAllByRole('link', { name: /편집기/ })[0]!);
      await heading('개인정보 처리방침 버전 3');
      current = {
        ...view(answerOf({ choice: 'vital-interest' }, '다른 관리자의 사유')),
        version: 5,
      };

      // When: 다시 열어 저장한다
      fireEvent.click(screen.getByRole('link', { name: '초안 작성 도우미' }));
      await heading('개인정보 처리방침 초안 작성 도우미');
      await waitFor(() => {
        expect(backend.count(QUESTIONS)).toBe(2);
      });
      fireEvent.click(await screen.findByRole('button', { name: '임시 저장' }));

      // Then
      await waitFor(() => {
        expect(backend.count(ANSWERS)).toBe(1);
      });
      const body = backend.bodyOf(ANSWERS) as { version: number; answers: Record<string, unknown> };
      expect(body.version).toBe(5);
      expect(body.answers['invite-basis']).toMatchObject({
        fields: { choice: 'vital-interest' },
        reason: '다른 관리자의 사유',
      });
    });

    it('항목 선택 화면을 다시 열면 그사이 바뀐 항목의 차이를 보이고, 보인 내용의 잠금 값으로 다시 만든다', async () => {
      // Given
      let lock = 4;
      const changed = '<h2>처리 목적</h2><p>다른 관리자의 문단</p>';
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [DRAFT]: () => json(200, draft({ lockVersion: lock })),
        [SECTIONS]: () => {
          const base = sections(true);
          if (lock === 4) return json(200, base);
          const [first, ...rest] = base.sections;
          return json(200, {
            ...base,
            lockVersion: lock,
            sections: [{ ...first!, renderedHtml: changed }, ...rest],
          });
        },
        [REGENERATE]: () => json(200, draft({ lockVersion: lock + 1 })),
      });
      const REGENERATE_BUTTON = { name: '처리 목적: 이 항목 다시 만들기' };
      mountApp(backend.client, '/policy-documents/9/sections');
      await screen.findByRole('button', REGENERATE_BUTTON);
      fireEvent.click(screen.getAllByRole('link', { name: '편집기로 돌아가기' })[0]!);
      await heading('개인정보 처리방침 버전 3');
      lock = 5;

      // When
      act(() => {
        window.history.back();
      });
      fireEvent.click(await screen.findByRole('button', REGENERATE_BUTTON));

      // Then
      const dialog = within(await screen.findByRole('alertdialog'));
      expect(dialog.getByRole('table').textContent).toContain('다른 관리자의 문단');
      fireEvent.click(dialog.getByRole('button', { name: '다시 만들기' }));
      await waitFor(() => {
        expect(backend.count(REGENERATE)).toBe(1);
      });
      expect(backend.bodyOf(REGENERATE)).toEqual({ heading: '처리 목적', lockVersion: 5 });
    });

    it('편집기를 열었다가 도우미로 초안을 바꾸면 편집기는 새 본문과 새 잠금 값을 함께 쓴다', async () => {
      // Given: 빈 초안의 편집기를 먼저 열었다
      const SAVE = 'PUT /api/admin/policy-documents/9';
      const composed = draft({
        bodyHtml: '<h2>처리 목적</h2><p>답으로 만든 문단</p>',
        lockVersion: 6,
      });
      let current = blankDraft;
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [QUESTIONS]: () => json(200, view(answerOf({ choice: 'consent' }, '가입 조건'))),
        [ANSWERS]: () => json(200, view(answerOf({ choice: 'consent' }, '가입 조건'))),
        [MISSING]: nothingMissing,
        [DRAFT]: () => json(200, current),
        [COMPOSE]: () => {
          current = composed;
          return json(200, composed);
        },
        [SAVE]: () => json(200, composed),
      });
      mountApp(backend.client, '/policy-documents/9');
      await heading('개인정보 처리방침 버전 3');

      // When
      fireEvent.click(screen.getByRole('link', { name: '초안 작성 도우미' }));
      await heading('개인정보 처리방침 초안 작성 도우미');
      toLastStep();
      fireEvent.click(screen.getByRole('button', { name: '저장하고 초안에 반영' }));
      await heading('개인정보 처리방침 버전 3');
      await waitFor(() => {
        expect(document.querySelector('[contenteditable="true"]')).not.toBeNull();
      });
      fireEvent.click(screen.getByRole('button', { name: '저장' }));

      // Then
      await waitFor(() => {
        expect(backend.count(SAVE)).toBe(1);
      });
      expect(backend.bodyOf(SAVE)).toMatchObject({
        bodyHtml: '<h2>처리 목적</h2><p>답으로 만든 문단</p>',
        lockVersion: 6,
      });
    });

    it('미리 보기는 저장한 본문의 작성할 자리를 칠한다', async () => {
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [DRAFT]: () => json(200, draft()),
      });

      mountApp(backend.client, '/policy-documents/9');
      await heading('개인정보 처리방침 버전 3');
      fireEvent.click(screen.getByRole('button', { name: '미리 보기' }));

      await screen.findByRole('heading', { level: 3, name: '미리 보기' });
      expect(document.querySelector('.kasl-policy-preview mark.kasl-fill-in')?.textContent).toBe(
        '[작성 필요: 처리 목적]',
      );
    });

    it('도우미: 이미 정한 값은 다시 묻지 않고, 법의 빈틈은 정해진 문장과 사유를 받으며, 빈 본문이면 저장한 답으로 바로 초안을 채우고 편집기로 돌아간다', async () => {
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [QUESTIONS]: () => json(200, view()),
        [ANSWERS]: () => json(200, view(answerOf({ choice: 'consent' }, '가입 조건'))),
        [MISSING]: nothingMissing,
        [DRAFT]: () => json(200, blankDraft),
        [COMPOSE]: () => json(200, draft()),
      });

      mountApp(backend.client, HELPER);
      await heading('개인정보 처리방침 초안 작성 도우미');
      expect(screen.getByText('데모재단')).toBeDefined();
      expect(screen.getByText('백업하지 않음')).toBeDefined();
      expect(screen.getByText('3년')).toBeDefined();

      const basis = screen.getByRole('radiogroup', {
        name: /^회원 가입 초대를 받을 사람의 이메일을/u,
      });
      expect(
        within(basis).getByText(/법령에 정해진 기준이 없어 직접 정해야 하는 항목입니다/),
      ).toBeDefined();
      expect(screen.queryByRole('textbox', { name: /이렇게 정한 사유/ })).toBeNull();
      // 급박한 경우에만 인정되는 근거(제15조 ① 5호)는 안내를 붙인다
      fireEvent.click(within(basis).getByRole('radio', { name: /급박한 이익/ }));
      expect(screen.getByText(/급박하거나 긴급한 경우에만 인정되는 근거입니다/)).toBeDefined();
      fireEvent.click(within(basis).getByRole('radio', { name: /정보주체의 동의/ }));
      expect(screen.queryByText(/급박하거나 긴급한 경우에만 인정되는 근거입니다/)).toBeNull();
      fireEvent.change(screen.getByRole('textbox', { name: /이렇게 정한 사유/ }), {
        target: { value: '가입 조건' },
      });
      // 수탁자는 처리 위탁 단계에 있고, 내부 관리계획과 함께 쓰는 답이다
      fireEvent.click(screen.getByRole('button', { name: '다음 단계' }));
      expect(
        screen.getByText('이 답변은 개인정보 처리방침, 내부 관리계획에 함께 사용됩니다.'),
      ).toBeDefined();
      // 수탁자가 없으면 "수탁자 없음"을 고른다(행 칸이 나오지 않는다)
      const trustees = screen.getByRole('radiogroup', { name: /^서버 운영이나 이메일 발송같이/u });
      fireEvent.click(within(trustees).getByRole('radio', { name: /수탁자가 있습니다/ }));
      expect(screen.getByRole('button', { name: '수탁자 추가' })).toBeDefined();
      fireEvent.click(within(trustees).getByRole('radio', { name: /수탁자 없음/ }));
      expect(screen.queryByRole('button', { name: '수탁자 추가' })).toBeNull();
      toLastStep();
      fireEvent.click(screen.getByRole('button', { name: '저장하고 초안에 반영' }));

      await waitFor(() => {
        expect(window.location.pathname + window.location.search).toBe(
          '/manage-7f3a/policy-documents/9',
        );
      });
      expect(backend.bodyOf(ANSWERS)).toEqual({
        kind: 'PRIVACY_POLICY',
        version: 4,
        answers: {
          'invite-basis': { fields: { choice: 'consent' }, reason: '가입 조건' },
          trustees: { fields: { choice: 'none' }, reason: null },
        },
      });
      expect(backend.bodyOf(COMPOSE)).toEqual({ lockVersion: 4 });
      // 편집기에서 채울 자리가 남았으면 그 수를 덧붙인다
      expect(
        (await notice()).getByText(
          '답변으로 만든 초안을 본문에 반영했습니다. [작성 필요] 1곳이 남아 있습니다. 편집기에서 채워 주세요.',
        ),
      ).toBeDefined();
    });

    describe('내용이 있는 초안에 반영하는 방법을 고르는 대화상자', () => {
      const applying = (overrides: Parameters<typeof createBackend>[0] = {}) =>
        createBackend({
          [ME]: () => json(200, me()),
          [QUESTIONS]: () => json(200, view()),
          [ANSWERS]: () => json(200, view()),
          [MISSING]: nothingMissing,
          [DRAFT]: () => json(200, draft()),
          [SECTIONS]: () => json(200, sections(true)),
          [COMPOSE]: () => json(200, draft({ placeholders: 0 })),
          [REGENERATE]: () => json(200, draft()),
          ...overrides,
        });
      /** 마지막 단계의 주 버튼을 눌러 대화상자를 연다 */
      const openDialog = async (backend: ReturnType<typeof createBackend>) => {
        mountApp(backend.client, HELPER);
        await heading('개인정보 처리방침 초안 작성 도우미');
        toLastStep();
        const button = screen.getByRole('button', { name: '저장하고 초안에 반영' });
        button.focus();
        fireEvent.click(button);
        return within(await screen.findByRole('dialog', { name: '초안에 반영' }));
      };
      /** 전체 변경을 골라 차이를 보는 걸음까지 간다 */
      const toWhole = async (backend: ReturnType<typeof createBackend>) => {
        const dialog = await openDialog(backend);
        fireEvent.click(dialog.getByRole('radio', { name: /^전체 변경/ }));
        fireEvent.click(dialog.getByRole('button', { name: '다음' }));
        return within(await screen.findByRole('dialog', { name: '본문 전체 변경' }));
      };

      it('전체 변경은 같은 대화상자에서 차이를 보이고 새 제목으로 초점을 옮기며, 확인한 뒤에 바꾼다', async () => {
        const backend = applying();
        const first = await openDialog(backend);
        expect(
          first.getByText(
            '답변을 저장했습니다. 편집기에 이미 내용이 있어 반영하는 방법을 선택해야 합니다.',
          ),
        ).toBeDefined();
        await waitFor(() => {
          expect(document.activeElement).toBe(first.getByRole('radio', { name: /^전체 변경/ }));
        });
        expect(backend.count(ANSWERS)).toBe(1);
        expect(backend.count(COMPOSE)).toBe(0);
        fireEvent.click(first.getByRole('radio', { name: /^전체 변경/ }));
        fireEvent.click(first.getByRole('button', { name: '다음' }));

        const dialog = within(await screen.findByRole('dialog', { name: '본문 전체 변경' }));
        expect(screen.getAllByRole('dialog')).toHaveLength(1);
        expect(document.activeElement).toBe(
          dialog.getByRole('heading', { name: '본문 전체 변경' }),
        );
        expect(dialog.getByRole('table').textContent).toContain('문의 응대와 직접 적은 문단');
        expect(backend.count(COMPOSE)).toBe(0);
        fireEvent.click(dialog.getByRole('button', { name: '전체 변경' }));

        await waitFor(() => {
          expect(window.location.pathname).toBe('/manage-7f3a/policy-documents/9');
        });
        expect(backend.bodyOf(COMPOSE)).toEqual({ lockVersion: 4 });
        // 남은 자리가 없으면 덧붙이지 않는다
        expect(
          (await notice()).getByText('답변으로 만든 초안을 본문에 반영했습니다.'),
        ).toBeDefined();
      });

      it('고르지 않고 [다음]을 누르면 칸 오류를 보이고 첫 선택지로 초점을 옮긴다', async () => {
        const backend = applying();
        const dialog = await openDialog(backend);
        fireEvent.click(dialog.getByRole('button', { name: '다음' }));

        expect(dialog.getByText('반영하는 방법을 선택해 주세요.')).toBeDefined();
        expect(document.activeElement).toBe(dialog.getByRole('radio', { name: /^전체 변경/ }));
        expect(backend.count(SECTIONS)).toBe(0);
        fireEvent.click(dialog.getByRole('radio', { name: /^전체 변경/ }));
        expect(dialog.queryByText('반영하는 방법을 선택해 주세요.')).toBeNull();
      });

      it.each([
        ['[취소]', 'cancel'],
        ['Esc', 'escape'],
      ])('%s: 답은 저장된 채 도우미에 남고 초점은 누른 버튼으로 돌아간다', async (_, how) => {
        const backend = applying();
        const dialog = await openDialog(backend);
        if (how === 'cancel') fireEvent.click(dialog.getByRole('button', { name: '취소' }));
        else fireEvent.keyDown(dialog.getByRole('button', { name: '취소' }), { key: 'Escape' });

        await waitFor(() => {
          expect(screen.queryByRole('dialog')).toBeNull();
        });
        await waitFor(() => {
          expect(document.activeElement).toBe(
            screen.getByRole('button', { name: '저장하고 초안에 반영' }),
          );
        });
        await actionDone('답변을 저장했습니다');
        expect(backend.count(COMPOSE)).toBe(0);
        expect(window.location.pathname).toBe('/manage-7f3a/policy-documents/questions');
      });

      it('[이전]은 고른 것을 둔 채 방법을 고르는 내용으로 돌아가고 제목으로 초점을 옮긴다', async () => {
        const dialog = await toWhole(applying());
        fireEvent.click(dialog.getByRole('button', { name: '이전' }));

        const first = within(await screen.findByRole('dialog', { name: '초안에 반영' }));
        expect(document.activeElement).toBe(first.getByRole('heading', { name: '초안에 반영' }));
        expect(first.getByRole<HTMLInputElement>('radio', { name: /^전체 변경/ }).checked).toBe(
          true,
        );
      });

      it('차이가 없으면 그 사실을 알리고 변경 버튼과 표를 두지 않는다', async () => {
        const same = '<h2>처리 목적</h2><p>문의 응대</p>';
        const dialog = await toWhole(
          applying({
            [SECTIONS]: () =>
              json(200, { ...sections(false), renderedHtml: same, regeneratedHtml: same }),
          }),
        );
        expect(dialog.getByText('답변으로 만든 본문이 현재 본문과 같습니다.')).toBeDefined();
        expect(dialog.queryByRole('button', { name: '전체 변경' })).toBeNull();
        expect(dialog.queryByRole('table')).toBeNull();
        expect(dialog.getByRole('button', { name: '취소' })).toBeDefined();
      });

      it('실패는 열린 대화상자 안에 보이고, 다시 누를 수 있다', async () => {
        let failed = false;
        const backend = applying({
          [COMPOSE]: () => {
            if (failed) return json(200, draft());
            failed = true;
            return problem(500, 'internal');
          },
        });
        const dialog = await toWhole(backend);
        fireEvent.click(dialog.getByRole('button', { name: '전체 변경' }));

        await waitFor(() => {
          expect(document.querySelector('[role="dialog"] [data-kasl-alert]')).not.toBeNull();
        });
        expect(screen.getAllByRole('dialog')).toHaveLength(1);
        fireEvent.click(dialog.getByRole('button', { name: '전체 변경' }));
        await waitFor(() => {
          expect(window.location.pathname).toBe('/manage-7f3a/policy-documents/9');
        });
      });

      it('그사이 다른 관리자가 초안을 고쳤으면 지금 본문과의 차이를 다시 보이고, 그 잠금 값으로 바꾼다', async () => {
        let lock = 4;
        const backend = applying({
          [SECTIONS]: () =>
            json(200, {
              ...sections(true),
              lockVersion: lock,
              renderedHtml: `<h2>처리 목적</h2><p>잠금 ${String(lock)}의 문단</p>`,
            }),
          [COMPOSE]: () => {
            if (lock === 5) return json(200, draft());
            lock = 5;
            return problem(409, 'conflict', { detail: '다른 관리자가 먼저 고쳤습니다.' });
          },
        });
        const dialog = await toWhole(backend);
        expect(dialog.getByRole('table').textContent).toContain('잠금 4의 문단');
        fireEvent.click(dialog.getByRole('button', { name: '전체 변경' }));

        await waitFor(() => {
          expect(dialog.getByRole('table').textContent).toContain('잠금 5의 문단');
        });
        expect(
          await dialog.findByText(/다른 관리자가 먼저 고쳤습니다\./, {
            selector: '[data-kasl-alert] *',
          }),
        ).toBeDefined();
        fireEvent.click(dialog.getByRole('button', { name: '전체 변경' }));
        await waitFor(() => {
          expect(backend.count(COMPOSE)).toBe(2);
        });
        expect(backend.bodyOf(COMPOSE)).toEqual({ lockVersion: 5 });
      });

      it('변경되는 항목만 선택해 반영는 도우미를 떠나 항목마다 차이를 보이고 확인을 받은 뒤 다시 만든다. 템플릿에 없는 항목은 이유를 보인다', async () => {
        const backend = applying();
        const first = await openDialog(backend);
        fireEvent.click(first.getByRole('radio', { name: /^변경되는 항목만 선택해 반영/ }));
        fireEvent.click(first.getByRole('button', { name: '다음' }));

        await heading('변경되는 항목만 선택해 반영');
        expect(window.location.pathname).toBe('/manage-7f3a/policy-documents/9/sections');
        // 도우미의 입력란은 함께 있지 않다
        expect(document.querySelector('[data-kasl-policy-question]')).toBeNull();
        const regenerate = await screen.findByRole('button', {
          name: '처리 목적: 이 항목 다시 만들기',
        });
        expect(screen.queryByRole('button', { name: '처리위탁: 이 항목 다시 만들기' })).toBeNull();
        expect(screen.getByText(/이 제목의 항목이 없어 다시 만들 수 없습니다/)).toBeDefined();
        fireEvent.click(regenerate);
        const dialog = within(
          await screen.findByRole('alertdialog', { name: '직접 수정한 항목 다시 만들기' }),
        );
        expect(dialog.getByRole('table').textContent).toContain('문의 응대와 직접 적은 문단');
        expect(backend.count(REGENERATE)).toBe(0);
        fireEvent.click(dialog.getByRole('button', { name: '다시 만들기' }));

        await waitFor(() => {
          expect(backend.count(REGENERATE)).toBe(1);
        });
        expect(backend.bodyOf(REGENERATE)).toEqual({ heading: '처리 목적', lockVersion: 4 });
        expect(await screen.findByText(/"처리 목적" 항목을 다시 만들었습니다/)).toBeDefined();
        // 머리의 링크와 화면 끝의 링크
        expect(screen.getAllByRole('link', { name: '편집기로 돌아가기' })).toHaveLength(2);
      });

      it('직접 고치지 않은 항목도 바뀌는 내용을 보고 확인한 뒤 다시 만든다', async () => {
        const backend = applying({ [SECTIONS]: () => json(200, sections(false)) });
        mountApp(backend.client, '/policy-documents/9/sections');
        fireEvent.click(
          await screen.findByRole('button', { name: '처리 목적: 이 항목 다시 만들기' }),
        );
        const dialog = within(
          await screen.findByRole('alertdialog', { name: '이 항목 다시 만들기' }),
        );
        expect(dialog.getByText('"처리 목적" 항목이 아래 표처럼 변경됩니다.')).toBeDefined();
        expect(dialog.getByRole('table')).toBeDefined();
        expect(backend.count(REGENERATE)).toBe(0);
        fireEvent.click(dialog.getByRole('button', { name: '다시 만들기' }));
        await waitFor(() => {
          expect(backend.count(REGENERATE)).toBe(1);
        });
      });

      it('다시 만들어도 내용이 같은 항목은 "변경 없음"만 적고 버튼을 두지 않는다', async () => {
        const base = sections(false);
        const [first, ...rest] = base.sections;
        const backend = applying({
          [SECTIONS]: () =>
            json(200, { ...base, sections: [{ ...first!, differs: false }, ...rest] }),
        });
        mountApp(backend.client, '/policy-documents/9/sections');

        expect(await screen.findByText('변경 없음')).toBeDefined();
        expect(screen.queryByRole('button', { name: /이 항목 다시 만들기$/ })).toBeNull();
      });

      it('초안에 없는 항목은 처음에 이름을 알리고 넣을 자리에 보이며, 넣을 내용을 보고 확인하면 넣는다. 번호가 다르면 확인하라고 알린다', async () => {
        // Given
        const base = sections(false);
        const added = {
          heading: '제18조(비회원이 쓴 댓글)',
          renderedHtml: '',
          regeneratedHtml: '<h2>제18조(비회원이 쓴 댓글)</h2><p>비회원 댓글에도 적용합니다.</p>',
          edited: false,
          differs: true,
          placeholders: 0,
          state: 'MISSING' as const,
        };
        let inserted = false;
        const backend = applying({
          [SECTIONS]: () =>
            json(200, {
              ...base,
              numbersDiffer: true,
              sections: [
                ...base.sections,
                inserted
                  ? {
                      ...added,
                      renderedHtml: added.regeneratedHtml,
                      differs: false,
                      state: 'PRESENT',
                    }
                  : added,
              ],
            }),
          [REGENERATE]: () => {
            inserted = true;
            return json(200, draft({ lockVersion: 5 }));
          },
        });
        mountApp(backend.client, '/policy-documents/9/sections');

        // When
        const insert = await screen.findByRole('button', {
          name: '제18조(비회원이 쓴 댓글): 이 항목 추가',
        });
        expect(
          screen.getByText('초안에 없는 항목이 1개 있습니다: 제18조(비회원이 쓴 댓글).'),
        ).toBeDefined();
        expect(screen.getByText(/^항목 번호가 현재 설정으로 만든 초안과 다릅니다/)).toBeDefined();
        fireEvent.click(insert);
        const dialog = within(await screen.findByRole('alertdialog', { name: '이 항목 추가' }));
        expect(dialog.getByRole('table').textContent).toContain('비회원 댓글에도 적용합니다.');
        expect(backend.count(REGENERATE)).toBe(0);
        fireEvent.click(dialog.getByRole('button', { name: '추가' }));

        // Then
        expect(
          await screen.findByText(/"제18조\(비회원이 쓴 댓글\)" 항목을 추가했습니다/),
        ).toBeDefined();
        expect(backend.bodyOf(REGENERATE)).toEqual({
          heading: '제18조(비회원이 쓴 댓글)',
          lockVersion: 4,
        });
        expect(screen.queryByText(/^초안에 없는 항목이/)).toBeNull();
      });

      const REMOVE = 'POST /api/admin/policy-documents/9/sections/remove';
      const retired = (edited: boolean): PolicySectionsView => {
        const base = sections(false);
        const [first, own] = base.sections;
        return {
          ...base,
          sections: [
            first!,
            {
              ...own!,
              heading: '회원 정보',
              renderedHtml: rendered('<h2>회원 정보</h2><p>회원의 이메일</p>'),
              edited,
              state: 'RETIRED',
            },
            own!,
          ],
        };
      };
      const row = (heading: string) =>
        document.querySelector(`[data-kasl-policy-section="${heading}"]`)!;

      it('설정이 바뀌어 템플릿에서 없어진 항목은 확인을 받아 지우고, 초점을 그 자리에 온 항목으로 옮긴다. 직접 추가한 항목은 지우지 않는다', async () => {
        // Given
        let removed = false;
        const backend = applying({
          [SECTIONS]: () => json(200, removed ? sections(false) : retired(true)),
          [REMOVE]: () => {
            removed = true;
            return json(200, draft({ lockVersion: 5 }));
          },
        });
        mountApp(backend.client, '/policy-documents/9/sections');
        const remove = await screen.findByRole('button', { name: '회원 정보: 이 항목 삭제' });
        expect(row('회원 정보').textContent).toContain('필요하지 않으면 삭제해 주세요');
        expect(row('처리위탁').querySelector('button')).toBeNull();

        // When
        fireEvent.click(remove);
        const dialog = within(screen.getByRole('alertdialog', { name: '이 항목 삭제' }));
        expect(dialog.getByText(/직접 수정한 내용이 있습니다/)).toBeDefined();
        expect(dialog.getByRole('table').textContent).toContain('회원의 이메일');
        // 아직 삭제하기 전이다
        expect(dialog.getAllByText('삭제할 내용').length).toBeGreaterThan(0);
        expect(dialog.queryByText('삭제됨')).toBeNull();
        fireEvent.click(dialog.getByRole('button', { name: '삭제' }));

        // Then
        const result = await screen.findByText(/"회원 정보" 항목을 삭제했습니다/);
        expect(row('처리위탁').contains(result)).toBe(true);
        expect(backend.bodyOf(REMOVE)).toEqual({ heading: '회원 정보', lockVersion: 4 });
        expect(screen.queryByRole('button', { name: '회원 정보: 이 항목 삭제' })).toBeNull();
        await waitFor(() => {
          expect(row('처리위탁').contains(document.activeElement)).toBe(true);
        });
      });

      it('맨 아래 항목을 지우면 결과와 초점이 앞 항목으로 간다', async () => {
        let removed = false;
        const view = retired(false);
        const last = { ...view, sections: [view.sections[0]!, view.sections[1]!] };
        const backend = applying({
          [SECTIONS]: () =>
            json(200, removed ? { ...last, sections: last.sections.slice(0, 1) } : last),
          [REMOVE]: () => {
            removed = true;
            return json(200, draft({ lockVersion: 5 }));
          },
        });
        mountApp(backend.client, '/policy-documents/9/sections');
        fireEvent.click(await screen.findByRole('button', { name: '회원 정보: 이 항목 삭제' }));
        fireEvent.click(
          within(screen.getByRole('alertdialog', { name: '이 항목 삭제' })).getByRole('button', {
            name: '삭제',
          }),
        );

        const result = await screen.findByText(/"회원 정보" 항목을 삭제했습니다/);
        const landing = result.closest('[data-kasl-policy-section]');
        expect(landing?.getAttribute('data-kasl-policy-section')).toBe(view.sections[0]!.heading);
        await waitFor(() => {
          expect(landing?.contains(document.activeElement)).toBe(true);
        });
      });

      it('초안이 아닌 버전에는 항목을 고르는 화면이 없다', async () => {
        const backend = applying({ [DRAFT]: () => json(200, draft({ status: 'CURRENT' })) });
        mountApp(backend.client, '/policy-documents/9/sections');
        await heading('페이지를 찾을 수 없습니다');
        expect(backend.count(SECTIONS)).toBe(0);
      });
    });

    describe('초안을 만들기 전에 채워야 하는 항목', () => {
      const missing = {
        questions: [
          { id: 'trustees', kind: 'PRIVACY_POLICY', state: 'unanswered', field: 'choice' },
          { id: 'invite-basis', kind: 'PRIVACY_POLICY', state: 'incomplete', field: 'reason' },
        ],
        settings: ['OFFICER', 'ACCESS_NOTICE', 'RECIPIENT_RETENTION'],
      };
      const list = async () => {
        await waitFor(() => {
          expect(document.querySelector('[data-kasl-policy-missing-items]')).not.toBeNull();
        });
        return within(document.querySelector<HTMLElement>('[data-kasl-policy-missing-items]')!);
      };
      const label = (id: 'trustees' | 'invite-basis') => ko[`kasl.policy.questions.q.${id}.short`];
      const incomplete = (overrides: Parameters<typeof createBackend>[0] = {}) =>
        createBackend({
          [ME]: () => json(200, me()),
          [QUESTIONS]: () => json(200, view()),
          [ANSWERS]: () => json(200, view(answerOf({ choice: 'consent' }))),
          [MISSING]: () => json(200, missing),
          [DRAFT]: () => json(200, blankDraft),
          [COMPOSE]: () => json(200, draft()),
          ...overrides,
        });
      it('답하기 전에 빈 설정과 그 화면으로 가는 링크를 첫 단계 위에 알린다. 답하지 않은 질문은 적지 않는다', async () => {
        // Given
        const backend = incomplete();

        // When
        mountApp(backend.client, HELPER);
        await heading('개인정보 처리방침 초안 작성 도우미');

        // Then
        const box = document.querySelector<HTMLElement>('[data-kasl-policy-missing-settings]')!;
        expect(box.textContent).toContain('먼저 입력할 설정이 있습니다.');
        expect(
          within(box)
            .getAllByRole('link')
            .map((link) => link.getAttribute('aria-label')),
        ).toEqual(
          (['OFFICER', 'ACCESS_NOTICE', 'RECIPIENT_RETENTION'] as const).map(
            (item) => `${ko[`kasl.policy.questions.missing.setting.${item}`]}: 설정으로 가기`,
          ),
        );
        expect(within(box).queryByRole('button')).toBeNull();
        expect(document.querySelector('[data-kasl-policy-missing-items]')).toBeNull();
      });

      it('빈 설정이 없거나 받지 못하면 처음의 안내를 두지 않고 질문을 보인다', async () => {
        for (const reply of [nothingMissing, () => problem(500, 'internal')]) {
          const backend = incomplete({ [MISSING]: reply });
          mountApp(backend.client, HELPER);
          await heading('개인정보 처리방침 초안 작성 도우미');
          expect(document.querySelector('[data-kasl-policy-missing-settings]')).toBeNull();
          cleanup();
        }
      });

      const press = async (backend: ReturnType<typeof createBackend>) => {
        mountApp(backend.client, HELPER);
        await heading('개인정보 처리방침 초안 작성 도우미');
        fireEvent.click(
          within(
            screen.getByRole('radiogroup', { name: ko['kasl.policy.questions.q.invite-basis'] }),
          ).getByRole('radio', { name: /정보주체의 동의/ }),
        );
        toLastStep();
        fireEvent.click(screen.getByRole('button', { name: '저장하고 초안에 반영' }));
      };

      it('답은 저장하고 초안은 그대로 두며, 질문은 화면 차례로 설정은 화면마다 묶어 버튼 아래에 보인다', async () => {
        const backend = incomplete();
        await press(backend);
        const items = await list();
        expect(items.getByText('초안을 만들려면 다음 항목을 채워 주세요.')).toBeDefined();
        expect(items.getByText('답하지 않은 질문 2개')).toBeDefined();
        expect(items.getAllByRole('button').map((each) => each.getAttribute('aria-label'))).toEqual(
          [
            `1단계: ${label('invite-basis')}: 답하러 가기`,
            expect.stringMatching(/^\d단계: /) as string,
          ],
        );
        expect(items.getByText('사이트 설정에서 입력할 항목 2개')).toBeDefined();
        expect(
          items.getByText(`${ko['kasl.provisionRecipients.title']}에서 입력할 항목 1개`),
        ).toBeDefined();
        expect(items.getAllByRole('link').map((each) => each.getAttribute('href'))).toEqual([
          '/manage-7f3a/site-settings?tab=privacy#kasl-policy-contacts',
          '/manage-7f3a/site-settings?tab=privacy#kasl-retention-access-response',
          expect.stringContaining('/manage-7f3a/') as string,
        ]);
        await actionDone('답변을 저장했습니다');
        expect(backend.count(ANSWERS)).toBe(1);
        expect(backend.count(COMPOSE)).toBe(0);
        // 버튼은 비활성이 아니고 상태 줄이 목록보다 앞에 있다
        const button = screen.getByRole('button', { name: '저장하고 초안에 반영' });
        expect(button.hasAttribute('disabled')).toBe(false);
        expect(button.getAttribute('aria-disabled')).toBeNull();
      });

      it('[답하러 가기]는 그 단계를 열고 그 질문의 첫 빈 칸으로 초점을 옮긴다', async () => {
        await press(incomplete());
        fireEvent.click(
          (await list()).getByRole('button', {
            name: `1단계: ${label('invite-basis')}: 답하러 가기`,
          }),
        );
        await waitFor(() => {
          expect(document.activeElement).toBe(
            screen.getByRole('textbox', { name: /이렇게 정한 사유/ }),
          );
        });
      });

      it('표에 더 입력할 항목이 남았으면 [답하러 가기]가 그 행의 대화상자를 열고, 닫으면 그 행의 [수정]으로 돌아간다', async () => {
        const written = (answer?: PolicyAnswer) => {
          const base = answer === undefined ? view() : view(answer);
          return {
            ...base,
            questions: base.questions.map((item) =>
              item.id === 'trustees'
                ? {
                    ...item,
                    answer: answerOf({
                      choice: 'rows',
                      rows: [
                        { name: '가나클라우드', task: '서버 운영' },
                        { name: '다라메일', task: '' },
                      ],
                    }),
                  }
                : item,
            ),
          };
        };
        await press(
          incomplete({
            [QUESTIONS]: () => json(200, written()),
            [ANSWERS]: () => json(200, written(answerOf({ choice: 'consent' }))),
            [MISSING]: () =>
              json(200, {
                questions: [
                  { id: 'trustees', kind: 'PRIVACY_POLICY', state: 'incomplete', field: 'rows' },
                ],
                settings: [],
              }),
          }),
        );
        fireEvent.click((await list()).getByRole('button', { name: /답하러 가기$/u }));
        await waitFor(() => {
          expect(document.activeElement).toBe(
            rowDialog().getByRole('textbox', { name: /^위탁 업무/u }),
          );
        });
        expect(screen.getByRole('dialog', { name: '2번째 수탁자(다라메일) 수정' })).toBeDefined();
        fireEvent.click(rowDialog().getByRole('button', { name: '취소' }));
        expect(document.activeElement).toBe(
          screen.getByRole('button', { name: '2번째 수탁자(다라메일) 수정' }),
        );
      });

      it('묻고 넣는 사이에 답이나 설정이 비었으면(409) 서버가 준 목록을 보인다', async () => {
        const backend = incomplete({
          [MISSING]: nothingMissing,
          [COMPOSE]: () => problem(409, 'policy-draft-incomplete', { missing }),
        });
        await press(backend);
        expect((await list()).getByText('답하지 않은 질문 2개')).toBeDefined();
        await actionDone('답변을 저장했습니다');
        expect(window.location.pathname).toBe('/manage-7f3a/policy-documents/questions');
      });

      it('[임시 저장]은 빠진 항목을 묻지 않는다', async () => {
        const backend = incomplete();
        mountApp(backend.client, HELPER);
        await heading('개인정보 처리방침 초안 작성 도우미');
        // 열 때 빈 설정을 알리려고 한 번 묻는다
        expect(backend.count(MISSING)).toBe(1);
        toLastStep();
        fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));
        await actionDone('답변을 저장했습니다');
        expect(backend.count(MISSING)).toBe(1);
        expect(document.querySelector('[data-kasl-policy-missing-items]')).toBeNull();
      });
    });

    describe('이용약관의 도우미', () => {
      const TERMS_LIST = 'GET /api/admin/policy-documents?page=1&size=20&kind=TERMS';
      const TERMS_QUESTIONS = 'GET /api/admin/policy-questions?kind=TERMS';
      const TERMS_MISSING = 'GET /api/admin/policy-questions/missing?kind=TERMS';
      const member = {
        routes: [{ path: '/members', page: () => null, title: '회원', menu: MEMBER_ADMIN_MENU }],
      };
      // 회원 없이 신고 처리 화면만 등록한 앱(비회원 댓글만 받는 사이트)
      const reports = {
        routes: [{ path: '/reports', page: () => null, title: '신고', menu: REPORTS_ADMIN_MENU }],
      };
      const termsKnown = {
        siteName: '데모재단 누리집',
        signupMode: 'open',
        under14: 'block',
        approvalRetention: null,
        dormantPurge: 'P1Y',
        comments: true,
        guestComments: false,
        uploads: false,
        audience: 'MEMBERS' as const,
        sales: null,
      };
      const termsView = (
        terms: Partial<NonNullable<PolicyKnownValues['terms']>> = {},
        answer: PolicyAnswer | null = null,
      ): PolicyQuestionsView => ({
        ...view(),
        kind: 'TERMS',
        questions: [
          question({
            id: 'terms-automated-signup',
            kinds: ['TERMS'],
            fields: [field('choice', 'choice', { options: ['disallow', 'allow'] })],
            answer,
          }),
        ],
        known: { ...known, officer: '윤정호', terms: { ...termsKnown, ...terms } },
      });
      const open = async (
        questions: PolicyQuestionsView,
        extra: Parameters<typeof createBackend>[0] = {},
        app: Parameters<typeof mountApp>[2] = member,
      ) => {
        const backend = createBackend({
          [ME]: () => json(200, me()),
          [TERMS_LIST]: () => json(200, page([])),
          [TERMS_QUESTIONS]: () => json(200, questions),
          ...extra,
        });
        mountApp(backend.client, '/terms-documents/questions', app);
        await heading('이용약관 초안 작성 도우미');
        return backend;
      };
      const note = () =>
        document.querySelector<HTMLElement>('[data-kasl-terms-automated-note]')!.textContent;

      it('AI·자동 프로그램 질문은 아무것도 고르지 않은 채로 묻고, 답으로 만든 초안을 이용약관 메뉴의 편집기로 연다', async () => {
        const created = draft({ kind: 'TERMS', version: 1, placeholders: 0 });
        const answer = answerOf({ choice: 'disallow' });
        const backend = await open(termsView(), {
          [ANSWERS]: () => json(200, termsView({}, answer)),
          [TERMS_MISSING]: nothingMissing,
          [CREATE]: () => json(201, created),
          [DRAFT]: () => json(200, created),
        });
        const [disallow, allow] = ['허용하지 않음', '허용함'].map((name) =>
          screen.getByRole<HTMLInputElement>('radio', { name }),
        );
        expect(disallow?.checked).toBe(false);
        expect(allow?.checked).toBe(false);
        expect(screen.getByText(/공정거래위원회의 표준약관이 아닙니다/)).toBeDefined();

        fireEvent.click(disallow!);
        fireEvent.click(screen.getByRole('button', { name: '저장하고 초안 만들기' }));

        await heading('이용약관 버전 1');
        expect(window.location.pathname).toBe('/manage-7f3a/terms-documents/9');
        expect(backend.bodyOf(ANSWERS)).toMatchObject({
          kind: 'TERMS',
          answers: {
            'terms-automated-signup': { fields: { choice: 'disallow' } },
          },
        });
        expect(backend.bodyOf(CREATE)).toEqual({ kind: 'TERMS', source: 'ANSWERS' });
      });

      it('이미 정한 항목에는 약관에 들어가는 값만 보인다', async () => {
        await open(termsView({ signupMode: 'approval', approvalRetention: 'P30D' }));

        const rows = [...document.querySelectorAll('[data-kasl-policy-known] dl > div')].map(
          (row) => [row.querySelector('dt')?.textContent, row.querySelector('dd')?.textContent],
        );
        expect(rows).toEqual([
          ['개인정보처리자의 이름', '데모재단'],
          ['개인정보 보호책임자', '윤정호'],
          ['사이트 이름', '데모재단 누리집'],
          ['백업 보관 날수', '백업하지 않음'],
          ['가입 방식', '승인제 (관리자가 승인한 뒤 가입)'],
          ['만 14세 미만의 가입', '받지 않음'],
          ['승인을 기다리는 가입 신청의 보관 기간', '30일'],
          ['오래 이용하지 않은 계정을 삭제하기까지의 기간', '1년'],
          ['회원의 이미지 업로드', '사용하지 않음'],
          ['회원의 댓글 작성', '사용함'],
        ]);
      });

      it.each([
        ['댓글 설정을 열 수 있으면 그 화면으로 잇는다', true],
        ['댓글 설정을 열 수 없으면 권한이 있는 관리자에게 요청하라고 한다', false],
      ])('댓글의 값은 개발자에게 요청하라고 하지 않는다: %s', async (_name, allowed) => {
        const app = {
          nav: [{ to: '/comment-settings', label: '댓글 설정', menu: 'comment-settings' }],
          routes: [
            ...member.routes,
            {
              path: '/comment-settings',
              page: () => null,
              title: '댓글 설정',
              menu: 'comment-settings',
            },
          ],
        };
        await open(
          termsView(),
          {
            [ME]: () => {
              const all = me();
              const settings = {
                ...all.menus[0]!,
                key: 'comment-settings',
                label: '댓글 설정',
              };
              return json(200, allowed ? { ...all, menus: [...all.menus, settings] } : all);
            },
          },
          app,
        );
        const group = screen.getByText('회원의 댓글 작성').closest('div[class], section')!
          .parentElement!.parentElement!;
        expect(group.textContent).not.toContain('개발자');
        expect(within(group).queryByRole('link', { name: '댓글 설정에서 변경' }) !== null).toBe(
          allowed,
        );
      });

      it('약관에 적지 않는 보호책임자의 직위는 비어도 빠졌다고 하지 않는다', async () => {
        const terms = termsView();
        await open({ ...terms, known: { ...terms.known, officerTitleMissing: true } });
        const value = screen.getByText('개인정보 보호책임자', { selector: 'dt' })
          .nextElementSibling as HTMLElement;
        expect(value.textContent).toBe('윤정호');
      });

      it('회원 모듈이 없는 사이트에는 가입에 관한 값과 안내가 없고, 신고 화면만 있어도 도우미가 열린다', async () => {
        const guests: PolicyQuestionsView = {
          ...termsView({
            signupMode: null,
            under14: null,
            dormantPurge: null,
            comments: false,
            guestComments: true,
            audience: 'GUESTS',
          }),
          questions: [],
        };
        await open(guests, {}, reports);

        expect(
          screen.getByText(/^이 초안의 게시물에 관한 조항은 가입하지 않은 방문자가/),
        ).toBeDefined();
        expect(document.querySelector('[data-kasl-terms-automated-note]')).toBeNull();
        const names = [...document.querySelectorAll('[data-kasl-policy-known] dt')].map(
          (term) => term.textContent,
        );
        expect(names).toEqual([
          '개인정보처리자의 이름',
          '개인정보 보호책임자',
          '사이트 이름',
          '백업 보관 날수',
          '비회원의 댓글 작성',
        ]);
      });

      const sales = {
        kinds: ['goods', 'digital'],
        buyers: 'anyone',
        recurring: 'prorated-refund',
        escrow: 'deposit',
        contact: '02-0000-0000, shop@example.org',
      };
      const withdrawal = question({
        id: 'terms-sales-withdrawal',
        kinds: ['TERMS'],
        fields: [
          field('choice', 'choice', { options: ['statutory', 'longer'] }),
          field('withdrawal-days', 'number', {
            max: 365,
            showWhen: { question: null, field: 'choice', values: ['longer'], negate: false },
          }),
        ],
      });

      it('회원도 게시물도 없이 파는 사이트에는 청약철회 기간만 묻고, 판매의 값과 다루지 않는 판매를 알린다', async () => {
        const buyers: PolicyQuestionsView = {
          ...termsView({
            signupMode: null,
            under14: null,
            dormantPurge: null,
            comments: false,
            audience: 'BUYERS',
            sales,
          }),
          questions: [withdrawal],
        };
        await open(
          buyers,
          {
            [ME]: () =>
              json(
                200,
                me({ superAdminFeatures: [{ key: 'business-info', label: '사업자 정보' }] }),
              ),
          },
          undefined,
        );

        expect(
          screen.getByText(
            /것\(배송하는 물건, 디지털 콘텐츠\)의 주문, 결제, 공급, 청약철회와 환급, 정기/,
          ),
        ).toBeDefined();
        expect(screen.getByText(/^다음은 이 초안이 다루지 않습니다/)).toBeDefined();
        expect(screen.queryByText(/회원에 관한 조항|게시물에 관한 조항/)).toBeNull();
        const rows = [...document.querySelectorAll('[data-kasl-policy-known] dl > div')].map(
          (row) => [row.querySelector('dt')?.textContent, row.querySelector('dd')?.textContent],
        );
        expect(rows).toEqual([
          ['개인정보처리자의 이름', '데모재단'],
          ['사이트 이름', '데모재단 누리집'],
          ['구매자의 문의를 받는 연락처', '02-0000-0000, shop@example.org'],
          ['구매안전서비스', '결제대금 예치(에스크로)'],
          ['판매하는 것', '배송하는 물건, 디지털 콘텐츠'],
          ['주문할 수 있는 사람', '가입하지 않은 방문자도'],
          ['정기 결제', '사용함(해지하면 바로 끝나고 이용하지 않은 만큼 환급)'],
        ]);
        expect(screen.queryByRole('textbox', { name: /^청약철회를 할 수 있는 기간/ })).toBeNull();
        fireEvent.click(screen.getByRole('radio', { name: '더 길게' }));
        expect(screen.getByRole('textbox', { name: /^청약철회를 할 수 있는 기간/ })).toBeDefined();
      });

      it('정기 결제를 해지하는 두 방법이 있으면 두 방법을 모두 보인다', async () => {
        await open(termsView({ sales: { ...sales, recurring: 'period-end-or-refund' } }));

        const row = screen.getByText('정기 결제', { selector: 'dt' }).nextElementSibling!;
        expect(row.textContent).toBe(
          '사용함(해지하면 결제한 기간까지 이용하거나, 구매자가 원하면 바로 끝나고 이용하지 않은 만큼 환급)',
        );
      });

      it('팔지 않는 사이트의 도우미에는 판매의 값이 없고, 팔게 되면 누구에게 알릴지를 적는다', async () => {
        await open(termsView());

        expect(screen.getByText(/판매하게 되면 사이트 개발자에게/)).toBeDefined();
        expect(document.querySelector('[data-kasl-policy-known]')!.textContent).not.toMatch(
          /판매하는 것|주문할 수 있는 사람|정기 결제|구매안전서비스/,
        );
      });

      it('파는 사이트에 사업자 정보가 비어 있으면 연락처를 입력하는 화면으로 보낸다', async () => {
        await open(termsView({ sales: { ...sales, contact: null } }));

        const text = document.querySelector('[data-kasl-policy-known-missing]')!.textContent;
        expect(text).toContain('구매자의 문의를 받는 연락처');
        expect(
          screen
            .getAllByRole('link')
            .some((link) => link.getAttribute('href') === '/manage-7f3a/business-info'),
        ).toBe(true);
      });

      it('회원과 비회원 댓글을 모두 쓰면 이미 정한 항목에 비회원의 댓글도 보인다', async () => {
        await open(termsView({ guestComments: true }));

        const names = [...document.querySelectorAll('[data-kasl-policy-known] dt')].map(
          (term) => term.textContent,
        );
        expect(names.slice(-3)).toEqual([
          '회원의 이미지 업로드',
          '회원의 댓글 작성',
          '비회원의 댓글 작성',
        ]);
      });

      it('비어 있는 설정의 값을 개수와 함께 이름으로 보인다', async () => {
        await open(termsView({ siteName: null }));

        const text = document.querySelector('[data-kasl-policy-known-missing]')!.textContent;
        expect(text).toContain('1개');
        expect(text).toContain('사이트 이름');
      });

      it('답하지 않은 채 만들기를 누르면 빠진 칸마다 오류를 보이고, 답하면 그 오류를 뗀다', async () => {
        const backend = await open(termsView(), {
          [ANSWERS]: () => json(200, termsView()),
          [TERMS_MISSING]: () =>
            json(200, {
              questions: [{ id: 'terms-automated-signup', field: 'choice', state: 'unanswered' }],
              settings: [],
            }),
        });
        fireEvent.click(screen.getByRole('button', { name: '저장하고 초안 만들기' }));

        await waitFor(() => {
          expect(screen.getAllByText('초안을 만들려면 답해 주세요.')).toHaveLength(1);
        });
        // 스크롤하거나 초점을 옮기지 않는다. [답하러 가기]가 그 칸으로 보낸다
        expect(document.activeElement).not.toBe(
          screen.getByRole('radio', { name: '허용하지 않음' }),
        );
        expect(backend.count(CREATE)).toBe(0);

        fireEvent.click(screen.getByRole('radio', { name: '허용하지 않음' }));
        expect(screen.queryByText('초안을 만들려면 답해 주세요.')).toBeNull();
      });

      it.each([
        ['open', '지금 가입 방식: 누구나 가입.', '지금 가입 방식은'],
        ['closed', '지금 가입 방식: 가입을 받지 않음.', '지금 가입 방식은'],
        ['approval', '지금 가입 방식은 승인제라', '지금 가입 방식:'],
        ['invite', '지금 가입 방식은 초대제라', '지금 가입 방식:'],
      ])(
        'AI·자동 프로그램 질문의 안내는 가입 방식에 맞춘다: %s',
        async (signupMode, shown, hidden) => {
          await open(termsView({ signupMode }));

          expect(note()).toContain('가입을 기술적으로 차단하는 장치가 아닙니다');
          expect(note()).toContain(shown);
          expect(note()).not.toContain(hidden);
        },
      );

      it('사이트 이름이 없으면 초안을 만들지 않고, 사이트 이름을 정하는 설정으로 가는 링크를 보인다', async () => {
        const backend = await open(termsView({ siteName: null }), {
          [ANSWERS]: () => json(200, termsView({ siteName: null })),
          [TERMS_MISSING]: () => json(200, { questions: [], settings: ['SITE_NAME'] }),
        });
        fireEvent.click(screen.getByRole('button', { name: '저장하고 초안 만들기' }));

        const link = await screen.findByRole('link', { name: '사이트 이름: 설정으로 가기' });
        expect(link.getAttribute('href')).toBe('/manage-7f3a/site-settings?tab=basic');
        expect(backend.count(CREATE)).toBe(0);
      });

      it('처리방침 메뉴의 주소로는 열리지 않고, 회원 모듈이 없는 앱에는 없다', async () => {
        const backend = createBackend({ [ME]: () => json(200, me()) });
        mountApp(backend.client, '/policy-documents/questions?kind=TERMS', member);
        await heading('페이지를 찾을 수 없습니다');
        cleanup();

        mountApp(backend.client, '/terms-documents/questions');
        await heading('페이지를 찾을 수 없습니다');
      });
    });

    describe('초안·예약·시행 중인 버전이 없는 문서의 도우미', () => {
      const NEW_HELPER = '/policy-documents/questions?kind=PRIVACY_POLICY';
      const created = () => draft({ version: 1, placeholders: 0 });

      it('[저장하고 초안 만들기]는 답을 저장하고 답으로 채운 초안을 만든 뒤 편집기로 가서 알린다', async () => {
        const backend = createBackend({
          [ME]: () => json(200, me()),
          [PRIVACY]: () => json(200, page([])),
          [QUESTIONS]: () => json(200, view()),
          [ANSWERS]: () => json(200, view(answerOf({ choice: 'consent' }))),
          [MISSING]: nothingMissing,
          [CREATE]: () => json(201, created()),
          [DRAFT]: () => json(200, created()),
        });

        mountApp(backend.client, NEW_HELPER);
        await heading('개인정보 처리방침 초안 작성 도우미');
        // 여는 것만으로는 아무것도 만들지 않고, 초안이 없다는 안내도 없다
        expect(backend.count(CREATE)).toBe(0);
        expect(screen.queryByText(/^편집 중인 초안이 없어/)).toBeNull();
        toLastStep();
        fireEvent.click(screen.getByRole('button', { name: '저장하고 초안 만들기' }));

        await heading('개인정보 처리방침 버전 1');
        expect(window.location.pathname).toBe('/manage-7f3a/policy-documents/9');
        expect(backend.count(ANSWERS)).toBe(1);
        expect(backend.bodyOf(CREATE)).toEqual({ kind: 'PRIVACY_POLICY', source: 'ANSWERS' });
        expect(
          (await notice()).getByText('답한 내용으로 버전 1의 초안을 만들었습니다.'),
        ).toBeDefined();
      });

      it('중간 단계에는 초안을 만드는 버튼이 없고 [임시 저장]만 줄의 끝에 있다. 마지막 단계의 차례는 이전 단계, 주 버튼, 임시 저장이다', async () => {
        const backend = createBackend({
          [ME]: () => json(200, me()),
          [PRIVACY]: () => json(200, page([])),
          [QUESTIONS]: () => json(200, view()),
        });

        mountApp(backend.client, NEW_HELPER);
        await heading('개인정보 처리방침 초안 작성 도우미');
        const names = () =>
          within(document.querySelector<HTMLElement>('[data-kasl-policy-actions]') as HTMLElement)
            .getAllByRole('button')
            .map((button) => button.textContent);
        expect(names()).toEqual(['다음 단계', '임시 저장']);
        toLastStep();
        expect(names()).toEqual(['이전 단계', '저장하고 초안 만들기', '임시 저장']);
      });

      it.each([
        ['초안을 만드는 도우미', [], '저장하고 초안 만들기'],
        ['초안을 만들지 않는 도우미(시행 중인 버전이 있음)', [summary()], '임시 저장'],
      ])(
        '%s: 주 버튼은 단계마다 하나이고, 마지막 단계 전에는 [다음 단계], 마지막에는 마지막 동작이다',
        async (_, versions, last) => {
          const backend = createBackend({
            [ME]: () => json(200, me()),
            [PRIVACY]: () => json(200, page(versions)),
            [QUESTIONS]: () => json(200, view()),
          });
          mountApp(backend.client, NEW_HELPER);
          await heading('개인정보 처리방침 초안 작성 도우미');
          const primaries = () =>
            [...document.querySelectorAll('main button')]
              .filter((button) => button.classList.contains('bg-primary-fill'))
              .map((button) => button.textContent);

          const seen: (string | null)[][] = [];
          for (;;) {
            seen.push(primaries());
            const next = screen.queryByRole('button', { name: '다음 단계' });
            if (next === null) break;
            fireEvent.click(next);
          }

          expect(seen.length).toBeGreaterThan(1);
          expect(seen).toEqual([...seen.slice(1).map(() => ['다음 단계']), [last]]);
        },
      );

      it.each([
        ['초안이 없는 문서', '/policy-documents/questions?kind=PRIVACY_POLICY'],
        ['초안을 연 도우미', '/policy-documents/questions?kind=PRIVACY_POLICY&draft=9'],
      ])(
        '%s: 중간 단계에서 폼이 제출되면(Enter) 임시 저장과 같고 초안을 만들거나 바꾸지 않는다',
        async (_, path) => {
          const backend = createBackend({
            [ME]: () => json(200, me()),
            [PRIVACY]: () => json(200, page([])),
            [QUESTIONS]: () => json(200, view()),
            [ANSWERS]: () => json(200, view()),
            [DRAFT]: () => json(200, blankDraft),
          });

          mountApp(backend.client, path);
          await heading('개인정보 처리방침 초안 작성 도우미');
          fireEvent.submit(
            screen.getByRole('button', { name: '임시 저장' }).closest('form') as HTMLFormElement,
          );

          await actionDone('답변을 저장했습니다');
          expect(backend.count(ANSWERS)).toBe(1);
          expect(backend.count(CREATE)).toBe(0);
          expect(backend.count(COMPOSE)).toBe(0);
          expect(window.location.pathname).toBe('/manage-7f3a/policy-documents/questions');
        },
      );

      it('마지막 단계의 [임시 저장]도 초안을 바꾸지 않는다', async () => {
        const backend = createBackend({
          [ME]: () => json(200, me()),
          [QUESTIONS]: () => json(200, view()),
          [ANSWERS]: () => json(200, view()),
          [DRAFT]: () => json(200, blankDraft),
        });

        mountApp(backend.client, HELPER);
        await heading('개인정보 처리방침 초안 작성 도우미');
        toLastStep();
        fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));

        await actionDone('답변을 저장했습니다');
        expect(backend.count(COMPOSE)).toBe(0);
        expect(window.location.pathname).toBe('/manage-7f3a/policy-documents/questions');
      });

      it('단계가 하나뿐인 아동용 안내는 처음부터 주 버튼과 [임시 저장]이 같은 줄에 있다', async () => {
        const backend = createBackend({
          [ME]: () => json(200, me()),
          'GET /api/admin/policy-documents?page=1&size=20&kind=CHILD_PRIVACY': () =>
            json(200, page([])),
          'GET /api/admin/policy-questions?kind=CHILD_PRIVACY': () =>
            json(200, { ...view(), kind: 'CHILD_PRIVACY' }),
        });

        mountApp(backend.client, '/policy-documents/questions?kind=CHILD_PRIVACY');
        await heading('아동용 개인정보 안내 초안 작성 도우미');
        const primary = screen.getByRole('button', { name: '저장하고 초안 만들기' });
        expect(primary.nextElementSibling?.textContent).toBe('임시 저장');
        expect(
          screen.getByText('[임시 저장]은 답변만 저장하고 초안은 변경하지 않습니다.'),
        ).toBeDefined();
      });

      it('[임시 저장]은 초안을 만들지 않고 도우미에 머문다', async () => {
        const backend = createBackend({
          [ME]: () => json(200, me()),
          [PRIVACY]: () => json(200, page([])),
          [QUESTIONS]: () => json(200, view()),
          [ANSWERS]: () => json(200, view()),
        });

        mountApp(backend.client, NEW_HELPER);
        await heading('개인정보 처리방침 초안 작성 도우미');
        fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));

        await actionDone('답변을 저장했습니다');
        expect(backend.count(CREATE)).toBe(0);
        expect(window.location.pathname).toBe('/manage-7f3a/policy-documents/questions');
      });

      it('그사이 다른 관리자가 초안을 만들었으면 이유를 알리고 도우미에 머물며, 그 초안의 도우미로 가는 링크를 보인다', async () => {
        let others: PolicyDocumentSummary[] = [];
        const backend = createBackend({
          [ME]: () => json(200, me()),
          [PRIVACY]: () => json(200, page(others)),
          [QUESTIONS]: () => json(200, view()),
          [ANSWERS]: () => json(200, view(answerOf({ choice: 'consent' }))),
          [MISSING]: nothingMissing,
          [CREATE]: () => {
            others = [summary({ id: 7, version: 1, status: 'DRAFT', effectiveFrom: null })];
            return problem(409, 'conflict', { detail: '진행 중인 버전이 이미 있습니다.' });
          },
        });

        mountApp(backend.client, NEW_HELPER);
        await heading('개인정보 처리방침 초안 작성 도우미');
        toLastStep();
        fireEvent.click(screen.getByRole('button', { name: '저장하고 초안 만들기' }));

        // 누른 버튼 아래 상태 줄이 이유를 알린다
        expect(
          await screen.findByText(/진행 중인 버전이 이미 있습니다\./, {
            selector: '[data-kasl-action-status="failed"] *',
          }),
        ).toBeDefined();
        expect(backend.count(ANSWERS)).toBe(1);
        expect(
          (
            await screen.findByRole('link', { name: '그 초안의 초안 작성 도우미 열기' })
          ).getAttribute('href'),
        ).toBe('/manage-7f3a/policy-documents/questions?kind=PRIVACY_POLICY&draft=7');
        // 이제 초안이 있으므로 만드는 버튼은 없다
        expect(screen.queryByRole('button', { name: '저장하고 초안 만들기' })).toBeNull();
      });
    });

    it('도우미: 질문이 바뀌어 확인이 필요한 답은 확인하거나 고친 것만 보내고, 새 질문은 표시한다', async () => {
      const stored = answerOf({ choice: 'consent' }, '가입 조건');
      const changed: PolicyQuestionsView = {
        ...view(),
        questions: [
          question({
            id: 'invite-basis',
            lawGap: true,
            fields: choiceFields([{ id: 'consent', needsText: false }]),
            answer: stored,
            state: 'confirm',
            rev: 2,
          }),
          question({ id: 'other-processing', fields: rowFields(), added: true }),
        ],
      };
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [PRIVACY]: () => json(200, page([summary()])),
        [QUESTIONS]: () => json(200, changed),
        [ANSWERS]: () => json(200, changed),
      });

      mountApp(backend.client, '/policy-documents/questions?kind=PRIVACY_POLICY');
      await heading('개인정보 처리방침 초안 작성 도우미');
      // 시행 중인 버전이 있는데 초안 없이 열면(점검 알림 등) 답만 저장한다
      expect(screen.getByText(/^편집 중인 초안이 없어 답변만 저장합니다/)).toBeDefined();
      expect(screen.queryByRole('button', { name: '저장하고 초안에 반영' })).toBeNull();
      expect(screen.getByText('질문이 변경되어 확인이 필요합니다')).toBeDefined();
      // 새 질문(사이트 밖에서 받는 개인정보)은 다음 단계에 있다
      fireEvent.click(screen.getByRole('button', { name: '다음 단계' }));
      expect(screen.getByText('새 질문')).toBeDefined();
      fireEvent.click(screen.getByRole('button', { name: '이전 단계' }));

      fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));
      await actionDone('답변을 저장했습니다');
      expect(backend.bodyOf(ANSWERS)).toEqual({
        kind: 'PRIVACY_POLICY',
        version: 4,
        answers: { 'other-processing': { fields: {}, reason: null } },
      });

      fireEvent.click(screen.getByRole('checkbox', { name: '이 답변이 변경된 질문에도 맞습니다' }));
      fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));
      await waitFor(() => {
        expect(backend.count(ANSWERS)).toBe(2);
      });
      expect(
        (backend.bodyOf(ANSWERS) as { answers: Record<string, unknown> }).answers['invite-basis'],
      ).toEqual(stored);
    });

    it('도우미: 법의 빈틈은 고른 선택지에 맞는 사유를 채워 그대로 저장할 수 있고, 직접 고친 사유는 선택지를 바꿔도 덮어쓰지 않는다', async () => {
      // Given
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [QUESTIONS]: () => json(200, view()),
        [ANSWERS]: () => json(200, view()),
      });
      mountApp(backend.client, HELPER);
      await heading('개인정보 처리방침 초안 작성 도우미');
      const basis = screen.getByRole('radiogroup', {
        name: /^회원 가입 초대를 받을 사람의 이메일을/u,
      });
      const choose = (name: RegExp) => {
        fireEvent.click(within(basis).getByRole('radio', { name }));
      };
      const reason = () =>
        screen.getByRole<HTMLInputElement>('textbox', { name: /이렇게 정한 사유/u });
      const sentence = (option: 'consent' | 'law' | 'legitimate-interest') =>
        ko[`kasl.policy.questions.q.invite-basis.o.${option}.reason`];

      // 고르기 전에는 없는 사유 칸을 찾지 않게, 선택한 뒤에 나타난다고 알린다
      const later = '선택하면 사유를 입력하는 입력란이 나타납니다.';
      expect(document.body.textContent).toContain(later);
      // When / Then: 미리 선택하지 않고, 고른 선택지의 문장으로 채우며 다른 선택지로 바꾸면 따라 바뀐다
      expect(within(basis).queryByRole('radio', { checked: true })).toBeNull();
      choose(/정보주체의 동의/u);
      expect(document.body.textContent).not.toContain(later);
      expect(reason().value).toBe(sentence('consent'));
      choose(/정당한 이익/u);
      expect(reason().value).toBe(sentence('legitimate-interest'));
      fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));
      await waitFor(() => {
        expect(backend.count(ANSWERS)).toBe(1);
      });
      expect(backend.bodyOf(ANSWERS)).toMatchObject({
        answers: { 'invite-basis': { reason: sentence('legitimate-interest') } },
      });

      // 직접 고친 글은 그대로 둔다
      fireEvent.change(reason(), { target: { value: '우리 단체의 회원만 초대합니다.' } });
      choose(/법령상 의무/u);
      expect(reason().value).toBe('우리 단체의 회원만 초대합니다.');
      // 비운 칸은 다시 채운다
      fireEvent.change(reason(), { target: { value: '' } });
      choose(/정보주체의 동의/u);
      expect(reason().value).toBe(sentence('consent'));
    });

    it('도우미: 고르는 까닭과 선택지마다의 안내가 라디오 묶음과 선택지의 설명으로 읽힌다', async () => {
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [QUESTIONS]: () => json(200, view()),
      });

      mountApp(backend.client, HELPER);
      await heading('개인정보 처리방침 초안 작성 도우미');
      const basis = screen.getByRole('radiogroup', {
        name: /^회원 가입 초대를 받을 사람의 이메일을/u,
        description:
          /아직 회원이 아닌 사람의 이메일을.*법령에 정해진 기준이 없어 직접 정해야 하는/u,
      });
      // 초대 화면은 동의를 받지 않는다는 사실을 동의 선택지에서 알린다
      expect(
        within(basis).getByRole('radio', {
          name: /정보주체의 동의/u,
          description: /초대 화면은 초대할 사람에게 동의를 받지 않으므로,/u,
        }),
      ).toBeDefined();
      const law = within(basis).getByRole('radio', {
        name: /법령상 의무/u,
        description: '법에 따라 그 사람을 회원으로 받아야 할 때 선택합니다. 드문 경우입니다.',
      });
      // 법령을 적는 칸은 무엇을 적는지와 예가 늘 보이고 칸의 설명으로 읽힌다
      fireEvent.click(law);
      expect(
        screen.getByRole('textbox', {
          name: /근거 법령과 조문/u,
          description: /법령의 이름과 조문을 입력합니다\. 예: /u,
        }),
      ).toBeDefined();
      expect(
        screen.getByRole('textbox', {
          name: /이렇게 정한 사유/u,
          description: /변경 기록에도 남습니다\. 왜 이 근거를 선택했는지 입력합니다\. 예: /u,
        }),
      ).toBeDefined();
      // 긴 질문문 대신 짧은 이름으로 답을 지운다
      expect(
        screen.getByRole('button', {
          name: '초대받는 사람의 이메일을 처리하는 근거: 답변 삭제',
        }),
      ).toBeDefined();
    });

    it('도우미: 추가한 항목은 표로 보이고, 추가와 수정은 대화상자에서 한다. 취소하면 바뀌지 않고, 삭제하면 다음 행의 [수정]으로 간다', async () => {
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [QUESTIONS]: () => json(200, view()),
        [ANSWERS]: () => json(200, view()),
      });
      mountApp(backend.client, HELPER);
      await heading('개인정보 처리방침 초안 작성 도우미');
      fireEvent.click(screen.getByRole('button', { name: '다음 단계' }));
      fireEvent.click(screen.getByRole('radio', { name: /수탁자가 있습니다/ }));
      const table = () => screen.getByRole('table', { name: '개인정보 처리업무의 수탁자' });
      const add = () => screen.getByRole('button', { name: '수탁자 추가' });
      expect(table().textContent).toContain('아직 추가한 항목이 없습니다.');
      expect(screen.queryByRole('textbox')).toBeNull();

      // 아무것도 적지 않으면 추가하지 않는다. 칸의 안내는 대화상자에서 늘 보인다
      fireEvent.click(add());
      expect(
        rowDialog().getByRole('textbox', {
          name: /위탁 업무/,
          description: /그 업체에 맡긴 일을 입력합니다\. 예: /u,
        }),
      ).toBeDefined();
      applyRow();
      const name = rowDialog().getByRole('textbox', { name: /^수탁자 이름/u });
      expect(name.getAttribute('aria-invalid')).toBe('true');
      expect(document.activeElement).toBe(name);

      // 필수 칸을 비워 두면 추가하되, 무엇을 더 입력할지 글로 알린다. 대화상자의 제출은 답을 저장하지 않는다
      fillRow([[/^수탁자 이름/u, '가나클라우드']]);
      applyRow();
      expect(screen.queryByRole('dialog')).toBeNull();
      expect(document.activeElement).toBe(add());
      expect(backend.count(ANSWERS)).toBe(0);
      expect(tableRow(0).textContent).toContain('입력할 항목 있음위탁 업무');

      // 그 행의 [수정]은 채울 칸으로 데려간다. 입력하고 취소하면 묻고, 버리면 그대로다
      editRow(0);
      const task = () => rowDialog().getByRole('textbox', { name: /^위탁 업무/u });
      await waitFor(() => {
        expect(document.activeElement).toBe(task());
      });
      fillRow([[/^위탁 업무/u, '서버 운영']]);
      fireEvent.click(rowDialog().getByRole('button', { name: '취소' }));
      fireEvent.click(rowDialog().getByRole('button', { name: ko['kasl.dialog.discard.confirm'] }));
      expect(tableRow(0).textContent).toContain('입력할 항목 있음위탁 업무');
      editRow(0);
      fillRow([[/^위탁 업무/u, '서버 운영']]);
      applyRow();
      expect(tableRow(0).textContent).toContain('서버 운영');
      expect(tableRow(0).textContent).toContain('입력 완료');
      const edit = (row: string) => screen.getByRole('button', { name: `${row} 수정` });
      expect(document.activeElement).toBe(edit('1번째 수탁자(가나클라우드)'));

      for (const vendor of ['다라메일', '마바백업']) {
        fireEvent.click(add());
        fillRow([
          [/^수탁자 이름/u, vendor],
          [/^위탁 업무/u, '업무'],
        ]);
        applyRow();
      }
      const remove = (row: string) => {
        fireEvent.click(screen.getByRole('button', { name: `${row} 삭제` }));
      };
      remove('2번째 수탁자(다라메일)');
      expect(document.activeElement).toBe(edit('2번째 수탁자(마바백업)'));
      remove('2번째 수탁자(마바백업)');
      expect(document.activeElement).toBe(edit('1번째 수탁자(가나클라우드)'));
      fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));
      await waitFor(() => {
        expect(backend.count(ANSWERS)).toBe(1);
      });
      expect(backend.bodyOf(ANSWERS)).toMatchObject({
        answers: {
          trustees: { fields: { rows: [{ name: '가나클라우드', task: '서버 운영' }] } },
        },
      });
      remove('1번째 수탁자(가나클라우드)');
      expect(document.activeElement).toBe(add());
    });

    it('도우미: 사이트 밖에서 받는 개인정보의 법적 근거는 행마다 상황을 설명하는 라디오이고, 법령 칸은 법에서 정한 처리에만 나온다', async () => {
      // Given
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [QUESTIONS]: () =>
          json(200, {
            ...view(),
            questions: catalogQuestions().filter((item) => item.id === 'other-processing'),
          }),
        [ANSWERS]: () => json(200, view()),
      });
      mountApp(backend.client, HELPER);
      await heading('개인정보 처리방침 초안 작성 도우미');
      fireEvent.click(screen.getByRole('radio', { name: '있습니다' }));
      const basis = () => within(rowDialog().getByRole('radiogroup', { name: /^법적 근거/u }));
      const lawName = /^근거 법령과 조문/u;
      const add = () => {
        fireEvent.click(screen.getByRole('button', { name: /사이트 밖에서 받는 개인정보 추가/u }));
      };

      // When / Then: 흔한 상황부터 보이고 미리 고르지 않으며, 설명은 선택지의 설명으로 읽힌다
      add();
      expect(
        basis()
          .getAllByRole('radio')
          .map((option) => option.getAttribute('value')),
      ).toEqual([
        'contract',
        'consent',
        'legitimate-interest',
        'law',
        'vital-interest',
        'public-safety',
      ]);
      expect(basis().queryByRole('radio', { checked: true })).toBeNull();
      expect(
        basis().getByRole('radio', {
          name: '동의를 받아 처리할 때 (정보주체의 동의, 제1호)',
          description: /실제로 동의를 받고 있을 때만/u,
        }),
      ).toBeDefined();
      expect(rowDialog().queryByRole('textbox', { name: lawName })).toBeNull();
      fireEvent.click(basis().getByRole('radio', { name: /^신청이나 주문/u }));
      applyRow();

      // 항목마다 따로 고른다
      add();
      await waitFor(() => {
        expect(document.activeElement).toBe(
          rowDialog().getByRole('textbox', { name: /^처리 목적/u }),
        );
      });
      fireEvent.click(basis().getByRole('radio', { name: /^법에서 보관/u }));
      const law = rowDialog().getByRole<HTMLInputElement>('textbox', { name: lawName });
      expect(law.required || law.getAttribute('aria-required') === 'true').toBe(true);
      applyRow();
      expect(tableRow(0).textContent).not.toContain('근거 법령과 조문');
      expect(tableRow(1).textContent).toContain('근거 법령과 조문');

      // 앞 행을 지우면 남은 행의 답이 그대로다
      fireEvent.click(within(tableRow(0)).getByRole('button', { name: /삭제$/u }));
      expect(tableRows()).toHaveLength(1);
      editRow(0);
      expect(basis().getByRole('radio', { checked: true })).toHaveProperty('value', 'law');
      fireEvent.click(basis().getByRole('radio', { name: /^신청이나 주문/u }));
      expect(rowDialog().queryByRole('textbox', { name: lawName })).toBeNull();
    });

    it('도우미: 되풀이 목록의 칸에 서버의 오류가 오면 그 행의 [수정]으로 초점을 옮기고, 대화상자의 그 칸에 보이며, 고치면 표의 오류도 사라진다', async () => {
      // Given
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [QUESTIONS]: () =>
          json(200, {
            ...view(),
            questions: catalogQuestions().filter((item) => item.id === 'other-processing'),
          }),
        [ANSWERS]: () =>
          problem(400, 'validation', {
            errors: [
              { field: 'answers.other-processing.rows[0].basis', message: '하나를 선택해 주세요.' },
            ],
          }),
      });
      mountApp(backend.client, HELPER);
      await heading('개인정보 처리방침 초안 작성 도우미');
      fireEvent.click(screen.getByRole('radio', { name: '있습니다' }));
      fireEvent.click(screen.getByRole('button', { name: /사이트 밖에서 받는 개인정보 추가/u }));
      fillRow([[/^처리 목적/u, '행사 신청 접수']]);
      applyRow();

      // When
      fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));

      // Then
      await waitFor(() => {
        expect(document.activeElement).toBe(
          within(tableRow(0)).getByRole('button', {
            name: /수정$/u,
            description:
              /수정할 항목 있음.*법적 근거\(「개인정보 보호법」 제15조 제1항\): 하나를 선택해 주세요/u,
          }),
        );
      });
      editRow(0);
      const basis = rowDialog().getByRole('radiogroup', {
        name: /^법적 근거/u,
        description: /하나를 선택해 주세요/u,
      });
      expect(basis.getAttribute('aria-invalid')).toBe('true');
      fireEvent.click(within(basis).getByRole('radio', { name: /^신청이나 주문/u }));
      expect(basis.getAttribute('aria-invalid')).not.toBe('true');
      applyRow();
      expect(tableRow(0).textContent).not.toContain('하나를 선택해 주세요');
    });

    describe('해외로 보내는 개인정보', () => {
      const catalog = (id: string) => catalogQuestions().find((each) => each.id === id)!;
      const EXAMPLES: PolicyQuestion['examples'] = [
        {
          field: 'rows',
          maxRows: 30,
          items: [
            {
              id: 'storage',
              vendor: '○○',
              choice: null,
              label: '○○ 저장소',
              cells: {
                recipient: 'Example Storage, Inc.',
                contact: 'privacy@example.com',
                country: 'other',
                'country-text': '미국, 일본',
                'country-text-en': 'United States, Japan',
              },
              notes: [{ column: 'retention', text: '담당자에게 물어봐 주세요.' }],
              sources: ['https://example.com/terms'],
              checkedOn: '2026-12-25',
            },
          ],
        },
      ];
      const open = async (questions: PolicyQuestion[], aiProvider: string | null = null) => {
        const backend = createBackend({
          [ME]: () => json(200, me()),
          [QUESTIONS]: () => json(200, { ...view(), questions, known: { ...known, aiProvider } }),
          [ANSWERS]: () => json(200, { ...view(), questions }),
        });
        mountApp(backend.client, HELPER);
        await heading('개인정보 처리방침 초안 작성 도우미');
        return backend;
      };
      const box = (name: RegExp) => rowDialog().getByRole<HTMLInputElement>('textbox', { name });
      const add = () => {
        fireEvent.click(screen.getByRole('button', { name: /추가$/u }));
      };

      it('용도마다 따로 묻고, AI 기능을 쓰는 사이트에는 AI로 보내는 것은 묻지 않는다고 단계 머리에 알린다', async () => {
        const both = [catalog('overseas-backup'), catalog('identity-basis')];
        await open(both);
        fireEvent.click(screen.getByRole('button', { name: '다음 단계' }));

        expect(screen.getByRole('heading', { name: '백업을 해외에 보관하나요?' })).toBeDefined();
        expect(
          screen.getByRole('radiogroup', { name: /^접속기록도 서버 밖의 해외 저장소에/u }),
        ).toBeDefined();
        const intro = () => document.querySelector('[data-kasl-policy-step-intro]')!.textContent;
        expect(intro()).toMatch(/방문자와 회원의 개인정보가 해외로 갑니다/u);
        expect(intro()).not.toMatch(/AI 기능에 입력한/u);
        expect(intro()).not.toMatch(/KASL|권장 인프라|권장 구성/u);
        cleanup();

        await open(both, 'anthropic');
        fireEvent.click(screen.getByRole('button', { name: '다음 단계' }));
        expect(intro()).toMatch(/AI 기능에 입력한 내용을 AI 업체로 보내는 일은/u);
        // 설정 파일의 공급자 이름은 관리자가 모르는 값이라 보이지 않고, 적지 않은 법인 이름을 알린다
        expect(document.body.textContent).not.toContain('anthropic');
        expect(document.querySelector('[data-kasl-policy-known-missing]')!.textContent).toContain(
          'AI 서비스 제공 업체',
        );
      });

      it('나라는 선택하고, 목록에 없으면 직접 입력하는 칸이 나타난다', async () => {
        await open([catalog('overseas-relay')]);
        fireEvent.click(screen.getByRole('radio', { name: '예' }));
        add();
        expect(rowDialog().queryByRole('textbox', { name: /^받는 나라: 직접 입력/u })).toBeNull();

        chooseOption(
          rowDialog().getByRole('combobox', { name: /^받는 나라/u }),
          '그 밖에(직접 입력)',
        );

        expect(box(/^받는 나라: 직접 입력/u)).toBeDefined();
        expect(box(/^받는 나라 \(영어\)/u)).toBeDefined();
        // 표에는 "그 밖에"가 아니라 직접 적은 나라를 보인다
        fillRow([[/^받는 나라: 직접 입력/u, '칠레']]);
        applyRow();
        expect(within(tableRow(0)).getByText('칠레')).toBeDefined();
      });

      it('자동으로 적는 문장은 보이기만 하고, 고친 칸만 답으로 보낸다', async () => {
        const backend = await open([catalog('overseas-relay')]);
        fireEvent.click(screen.getByRole('radio', { name: '예' }));
        add();
        fillRow([[/^받는 업체의 이름/u, 'Example, Inc.']]);
        const cells = screen
          .getByRole('dialog')
          .querySelector<HTMLElement>('[data-kasl-policy-auto-cells]')!;
        expect(within(cells).getAllByText(new RegExp(AUTO_TEXT, 'u'))).toHaveLength(4);
        expect(within(cells).queryByRole('textbox')).toBeNull();
        const edit = (name: RegExp) => within(cells).getByRole('button', { name });

        fireEvent.click(edit(/받는 업체의 이용 목적 직접 수정$/u));
        const purpose = box(/^받는 업체의 이용 목적/u);
        expect(purpose.value).toBe(AUTO_TEXT);
        expect(document.activeElement).toBe(purpose);
        // 문장을 고치기 전에는 영어 글을 묻지 않는다
        expect(within(cells).queryByRole('textbox', { name: /이용 목적 \(영어\)/u })).toBeNull();
        fireEvent.click(edit(/보내는 시기와 방법 직접 수정$/u));
        fireEvent.change(box(/^보내는 시기와 방법/u), { target: { value: '매일 한 번 전송' } });
        expect(box(/^보내는 시기와 방법 \(영어\)/u)).toBeDefined();
        applyRow();
        fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));

        await waitFor(() => {
          expect(backend.count(ANSWERS)).toBe(1);
        });
        const sent = backend.bodyOf(ANSWERS) as { answers: Record<string, PolicyAnswer> };
        const rows = sent.answers['overseas-relay']!.fields['rows'] as Record<string, string>[];
        expect(rows).toHaveLength(1);
        expect(rows[0]).toMatchObject({
          recipient: 'Example, Inc.',
          purpose: '',
          'when-how': '매일 한 번 전송',
        });
      });

      it('[자동 문장으로 되돌리기]를 누르면 입력란을 닫고 그 버튼으로 초점을 돌려준다', async () => {
        await open([catalog('overseas-relay')]);
        fireEvent.click(screen.getByRole('radio', { name: '예' }));
        add();
        fireEvent.click(screen.getByRole('button', { name: /보내는 정보 직접 수정$/u }));
        // 다 지워도 입력란은 그대로 있다
        fireEvent.change(box(/^보내는 정보/u), { target: { value: '' } });
        expect(box(/^보내는 정보/u)).toBeDefined();

        fireEvent.click(
          screen.getByRole('button', { name: /보내는 정보 자동 문장으로 되돌리기$/u }),
        );

        expect(rowDialog().queryByRole('textbox', { name: /^보내는 정보/u })).toBeNull();
        expect(document.activeElement).toBe(
          screen.getByRole('button', { name: /보내는 정보 직접 수정$/u }),
        );
      });

      const item = (id: string, vendor: string, task: string) => ({
        id,
        vendor,
        label: `${vendor}: ${task}`,
        cells: { name: `${vendor} 주식회사`, task },
        notes: [{ column: 'name', text: '계약서의 이름과 같은지 확인합니다.' }],
        choice: null,
        sources: [`https://example.com/${id}`],
        checkedOn: '2026-12-25',
      });
      const opener = () => screen.getByRole('button', { name: /예시로 채우기$/u });
      const dialog = () => within(screen.getByRole('dialog'));

      it('답을 고르기 전에는 예시가 있는 업체와 어느 답의 예시인지 알리고, 답을 고르면 버튼으로 바뀐다', async () => {
        await open([
          {
            ...catalog('trustees'),
            examples: [
              {
                field: 'rows',
                maxRows: 30,
                items: [
                  item('a1', '가나', '서버'),
                  item('a2', '가나', '이메일 발송'),
                  item('b1', '다라', '백업 보관'),
                ],
              },
            ],
          },
        ]);
        expect(
          screen.getByText(
            '답변이 "수탁자가 있습니다"인 경우 다음 업체의 정보를 예시로 채울 수 있습니다: 가나, 다라',
          ),
        ).toBeDefined();
        expect(screen.queryByRole('button', { name: /예시로 채우기$/u })).toBeNull();

        fireEvent.click(screen.getByRole('radio', { name: /^수탁자가 있습니다/u }));

        expect(document.querySelector('[data-kasl-policy-examples-hint]')).toBeNull();
        expect(opener()).toBeDefined();
        expect(screen.getByText('예시가 있는 업체: 가나, 다라')).toBeDefined();
      });

      it('예시를 여러 개 선택해 한 번에 채운다. 취소하면 바뀌지 않고, 적은 행은 그대로 두며, 이미 입력된 예시는 선택할 수 없다', async () => {
        await open([
          {
            ...catalog('trustees'),
            examples: [
              {
                field: 'rows',
                maxRows: 3,
                items: [
                  item('a1', '가나', '서버'),
                  item('a2', '가나', '이메일 발송'),
                  item('b1', '다라', '백업 보관'),
                ],
              },
            ],
          },
        ]);
        fireEvent.click(screen.getByRole('radio', { name: /^수탁자가 있습니다/u }));
        add();
        fillRow([[/^수탁자 이름/u, '마바']]);
        applyRow();

        // 선택하지 않고 누르면 첫 체크박스에 오류를 연결하고 채우지 않는다
        opener().focus();
        fireEvent.click(opener());
        const pick = (name: string) => dialog().getByRole('checkbox', { name });
        fireEvent.click(dialog().getByRole('button', { name: '선택한 예시로 채우기' }));
        expect(document.activeElement).toBe(pick('가나: 서버'));
        expect(pick('가나: 서버').getAttribute('aria-invalid')).toBe('true');
        expect(dialog().getByText('채울 예시를 하나 이상 선택해 주세요.')).toBeDefined();

        // 남은 자리(두 개)보다 많이 선택하면 하나도 채우지 않는다
        for (const name of ['가나: 서버', '가나: 이메일 발송', '다라: 백업 보관']) {
          fireEvent.click(pick(name));
        }
        fireEvent.click(dialog().getByRole('button', { name: '선택한 예시로 채우기' }));
        expect(dialog().getByText(/^이 목록에는 3개까지 추가할 수 있어/u)).toBeDefined();

        fireEvent.click(dialog().getByRole('button', { name: '취소' }));
        fireEvent.click(dialog().getByRole('button', { name: '저장하지 않고 닫기' }));
        expect(screen.queryByRole('dialog')).toBeNull();
        expect(document.activeElement).toBe(opener());
        expect(tableRows()).toHaveLength(1);

        fireEvent.click(opener());
        fireEvent.click(pick('가나: 서버'));
        fireEvent.click(pick('다라: 백업 보관'));
        fireEvent.click(dialog().getByRole('button', { name: '선택한 예시로 채우기' }));
        expect(
          [...tableRows()].map(
            (_, index) => within(tableRow(index)).getByRole('rowheader').textContent,
          ),
        ).toEqual(['수탁자 이름마바', '수탁자 이름가나 주식회사', '수탁자 이름다라 주식회사']);
        expect(document.activeElement).toBe(
          screen.getByRole('button', { name: '2번째 수탁자(가나 주식회사) 수정' }),
        );
        const result = document.querySelector<HTMLElement>('[data-kasl-policy-example-result]')!;
        expect(result.textContent).toContain('예시 2개로 채웠습니다: 2번째 수탁자, 3번째 수탁자');
        expect(within(result).getAllByRole('link', { hidden: true })).toHaveLength(2);

        fireEvent.click(opener());
        expect(pick('가나: 서버')).toHaveProperty('disabled', true);
        expect(dialog().getByText('이미 입력되어 있습니다: 2번째 수탁자')).toBeDefined();
        expect(pick('가나: 이메일 발송')).toHaveProperty('disabled', false);
      });

      it('저장소의 위치처럼 더 고르는 것은 그 예시에서만 묻고, 고르지 않거나 이미 입력된 값이면 그 칸에 오류를 연결한다', async () => {
        const [list] = EXAMPLES;
        const place = (id: string, label: string, country: string) => ({
          id,
          label,
          cells: { country },
        });
        await open([
          {
            ...catalog('overseas-backup'),
            examples: [
              {
                ...list!,
                items: [
                  {
                    ...list!.items[0]!,
                    cells: { recipient: 'Example Storage, Inc.' },
                    choice: {
                      label: '저장소의 위치',
                      help: '담당자에게 물어봐 주세요.',
                      options: [place('us', '미국에 지정', 'us'), place('jp', '일본에 지정', 'jp')],
                    },
                  },
                ],
              },
            ],
          },
        ]);
        fireEvent.click(screen.getAllByRole('radio', { name: '예' })[0]!);
        fireEvent.click(opener());
        const where = () => dialog().getByRole('combobox', { name: /^저장소의 위치/u });
        fireEvent.click(dialog().getByRole('button', { name: '이 예시로 채우기' }));
        expect(where().getAttribute('aria-invalid')).toBe('true');
        expect(document.activeElement).toBe(where());

        chooseOption(where(), '미국에 지정');
        expect(where().getAttribute('aria-invalid')).not.toBe('true');
        fireEvent.click(dialog().getByRole('button', { name: '이 예시로 채우기' }));
        expect(tableRow(0).textContent).toContain('미국');

        // 같은 위치는 다시 채우지 않고, 다른 위치는 다른 저장소이므로 새 행을 더한다
        fireEvent.click(opener());
        chooseOption(where(), '미국에 지정');
        expect(where().getAttribute('aria-invalid')).toBe('true');
        fireEvent.click(dialog().getByRole('button', { name: '이 예시로 채우기' }));
        expect(tableRows()).toHaveLength(1);
        chooseOption(where(), '일본에 지정');
        fireEvent.click(dialog().getByRole('button', { name: '이 예시로 채우기' }));
        expect(tableRows()).toHaveLength(2);
      });

      it('예시가 하나면 체크박스 없이 내용을 보이고, 채운 행을 더해 그 행의 [수정]으로 간다. 적은 내용이 예시와 다르면 새 행을 더한다', async () => {
        await open([{ ...catalog('overseas-backup'), examples: EXAMPLES }]);
        fireEvent.click(screen.getAllByRole('radio', { name: '예' })[0]!);
        fireEvent.click(opener());
        expect(dialog().queryByRole('checkbox')).toBeNull();
        const content = screen.getByRole('dialog').textContent;
        expect(content).toContain('받는 업체의 이름: Example Storage, Inc.');
        expect(content).toContain('받는 업체가 보관하는 기간: 담당자에게 물어봐 주세요.');
        expect(content).toMatch(/2026\. 12\. 25\..*업체가 공개한/u);
        expect(dialog().getByRole('link').getAttribute('href')).toBe('https://example.com/terms');
        expect(tableRows()).toHaveLength(0);

        fireEvent.click(dialog().getByRole('button', { name: '이 예시로 채우기' }));
        const filled = tableRow(0);
        expect(filled.textContent).toContain('Example Storage, Inc.');
        expect(filled.textContent).toContain('미국, 일본');
        expect(filled.textContent).toMatch(/입력할 항목 있음받는 업체가 보관하는 기간/u);
        expect(document.activeElement).toBe(within(filled).getByRole('button', { name: /수정$/u }));
        editRow(0);
        expect(box(/^받는 나라 \(영어\)/u).value).toBe('United States, Japan');
        const retention = /^받는 업체가 보관하는 기간(?! \()/u;
        await waitFor(() => {
          expect(document.activeElement).toBe(box(retention));
        });

        // 같은 내용이 있으면 어느 행에 있는지만 알리고 채우는 버튼을 두지 않는다
        fillRow([[retention, '60일']]);
        applyRow();
        fireEvent.click(opener());
        expect(
          dialog().getByText('이미 입력되어 있습니다: 백업을 보관하는 해외 업체 1번째'),
        ).toBeDefined();
        expect(dialog().queryByRole('button', { name: '이 예시로 채우기' })).toBeNull();
        fireEvent.click(dialog().getAllByRole('button', { name: '닫기' }).at(-1)!);

        editRow(0);
        fillRow([[/^받는 업체의 연락처/u, 'other@example.com']]);
        applyRow();
        fireEvent.click(opener());
        fireEvent.click(dialog().getByRole('button', { name: '이 예시로 채우기' }));
        expect(tableRow(0).textContent).toContain('60일');
        expect(tableRow(1).textContent).toContain('Example Storage, Inc.');
        expect(tableRows()).toHaveLength(2);
      });

      it('서버가 한국에 있다고 답하면 맡긴 업체는 수탁자 질문에 적는다고 알린다', async () => {
        await open([catalog('overseas-hosting')]);
        const note = /한국에 있는 서버만 사용하더라도 수탁자 질문에/u;
        expect(screen.queryByText(note)).toBeNull();

        fireEvent.click(screen.getByRole('radio', { name: /^아니요/u }));

        expect(screen.getByText(note).closest('[role="status"]')).not.toBeNull();
      });
    });

    it('도우미: 재위탁이 있으면 공개한 페이지의 목록과 직접 적는 목록을 함께 쓰고, 행이 없을 때는 필수 칸 없이 [추가]만 보인다', async () => {
      const when = { question: null, field: 'choice', values: ['rows'], negate: false };
      const column = (id: string): PolicyField['columns'][number] => ({
        id,
        kind: id === 'url' || id === 'trustee' ? id : 'text',
        options: [],
        required: true,
        max: 200,
        showWhen: null,
        alsoWhen: null,
        auto: null,
      });
      const [choice, rows] = rowFields();
      const list = (id: string, columns: string[]): PolicyField => ({
        ...(rows as PolicyField),
        id,
        required: false,
        showWhen: when,
        columns: columns.map(column),
      });
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [QUESTIONS]: () =>
          json(200, {
            ...view(),
            questions: [
              question({
                id: 'subcontract',
                fields: [
                  choice as PolicyField,
                  list('links', ['trustee', 'url']),
                  list('rows', ['trustee', 'subcontractor', 'task']),
                ],
              }),
            ],
          }),
      });
      mountApp(backend.client, HELPER);
      await heading('개인정보 처리방침 초안 작성 도우미');

      fireEvent.click(screen.getByRole('radio', { name: '있습니다' }));

      expect(screen.queryAllByRole('textbox')).toHaveLength(0);
      const addLink = screen.getByRole('button', { name: '재수탁자를 공개한 페이지 추가' });
      const addRow = screen.getByRole('button', { name: '직접 입력하는 재수탁자 추가' });
      expect(
        addLink.compareDocumentPosition(addRow) & Node.DOCUMENT_POSITION_FOLLOWING,
      ).toBeTruthy();

      fireEvent.click(addLink);
      expect(rowDialog().getAllByRole('textbox')).toHaveLength(1);
      fillRow([[/./u, 'https://gana.example/list']]);
      applyRow();
      // 적은 주소가 맞는지 표에서 새 창으로 열어 본다
      const link = within(tableRow(0)).getByRole('link', { name: /gana\.example/u });
      expect(link.getAttribute('href')).toBe('https://gana.example/list');
      expect(link.getAttribute('target')).toBe('_blank');

      fireEvent.click(addRow);
      expect(rowDialog().getAllByRole('textbox')).toHaveLength(2);
      const select = rowDialog().getByRole('combobox');
      await waitFor(() => {
        expect(document.activeElement).toBe(select);
      });
      fillRow([[/^재수탁자 이름/u, '다라호스팅']]);
      applyRow();
      // 마지막 한 행도 지울 수 있다: 이 목록은 비워 두어도 된다
      fireEvent.click(
        screen.getByRole('button', { name: '직접 입력하는 재수탁자 1번째(다라호스팅) 삭제' }),
      );
      expect(document.activeElement).toBe(addRow);
    });

    it.each([
      ['재위탁만 물으면 "재위탁"', ['subcontract'], '재위탁'],
      ['AI 학습만 물으면 "AI 학습"', ['ai-training-role'], 'AI 학습'],
      ['둘 다 물으면 둘을 모두', ['subcontract', 'ai-training-role'], '재위탁, AI 학습'],
    ])('처리방침 도우미의 단계 이름은 실제로 묻는 것만 적는다: %s', async (_name, ids, title) => {
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [DRAFT]: () => json(200, draft()),
        [QUESTIONS]: () =>
          json(200, {
            ...view(),
            questions: [
              ...view().questions,
              ...ids.map((id) => question({ id, fields: rowFields() })),
            ],
          }),
      });
      mountApp(backend.client, HELPER);
      await heading('개인정보 처리방침 초안 작성 도우미');
      toLastStep();
      expect(screen.getByRole('heading', { level: 3, name: /^3\/3단계/ }).textContent).toBe(
        `3/3단계: ${title}`,
      );
    });

    describe('재수탁자 질문의 수탁자 칸', () => {
      const when = { question: null, field: 'choice', values: ['rows'], negate: false };
      const open = async (
        trustees: PolicyAnswer | null,
        chosen: string,
        system: PolicyKnownValues['trustees'] = [],
        others: PolicyQuestion[] = [],
      ) => {
        const [choice, rows] = rowFields();
        const links: PolicyField = {
          ...(rows as PolicyField),
          id: 'links',
          required: false,
          showWhen: when,
          columns: [
            {
              id: 'trustee',
              kind: 'trustee',
              options: [],
              required: true,
              max: 200,
              showWhen: null,
              alsoWhen: null,
              auto: null,
            },
          ],
        };
        const answer = (fields: PolicyAnswer['fields']): PolicyAnswer => ({
          fields,
          reason: null,
        });
        const backend = createBackend({
          [ME]: () => json(200, me()),
          [QUESTIONS]: () =>
            json(200, {
              ...view(),
              questions: [
                ...others,
                question({ id: 'trustees', fields: rowFields(), answer: trustees }),
                question({
                  id: 'subcontract',
                  fields: [choice as PolicyField, links],
                  answer: answer({ choice: 'rows', links: [{ trustee: chosen }] }),
                }),
              ],
              known: { ...known, trustees: system },
            }),
        });
        mountApp(backend.client, HELPER);
        await heading('개인정보 처리방침 초안 작성 도우미');
        return backend;
      };
      const written = (name: string): PolicyAnswer => ({
        fields: { choice: 'rows', rows: [{ name, task: '서버 운영' }] },
        reason: null,
      });
      const nextStep = () => {
        fireEvent.click(screen.getByRole('button', { name: '다음 단계' }));
      };
      const trusteeSelect = () => {
        editRow(0);
        return rowDialog().getByRole('combobox', { name: /^수탁자 이름/u });
      };
      const none: PolicyAnswer = { fields: { choice: 'none' }, reason: null };

      it('수탁자 질문에 적은 업체와 시스템이 아는 업체 가운데 고른다', async () => {
        await open(written('가나클라우드'), '', [
          { name: '주식회사 인공지능', question: null, unless: null },
        ]);

        nextStep();
        fireEvent.click(trusteeSelect());

        expect(screen.getAllByRole('option').map((option) => option.textContent)).toEqual([
          expect.stringContaining('선택하지 않음'),
          '가나클라우드',
          '주식회사 인공지능',
        ]);
      });

      it('본인확인 업체는 답에 적은 법인 이름으로 고르게 한다', async () => {
        await open(
          written('가나클라우드'),
          '',
          [{ name: '테스트용 본인확인', question: 'identity-trustee', unless: 'not-trustee' }],
          [
            question({
              id: 'identity-trustee',
              fields: choiceFields([
                { id: 'trustee', needsText: true },
                { id: 'not-trustee', needsText: false },
              ]),
              answer: answerOf({ choice: 'trustee', text: '주식회사 가나인증' }),
            }),
          ],
        );

        nextStep();
        fireEvent.click(trusteeSelect());

        expect(screen.getAllByRole('option').map((option) => option.textContent)).toEqual([
          expect.stringContaining('선택하지 않음'),
          '가나클라우드',
          '주식회사 가나인증',
        ]);
      });

      it('답을 고르면 나타나는 업체 이름 칸은 필수라고 보인다', async () => {
        const backend = createBackend({
          [ME]: () => json(200, me()),
          [DRAFT]: () => json(200, draft()),
          [QUESTIONS]: () =>
            json(200, {
              ...view(),
              questions: [
                question({
                  id: 'identity-trustee',
                  fields: choiceFields([
                    { id: 'trustee', needsText: true },
                    { id: 'not-trustee', needsText: false },
                  ]),
                }),
              ],
              known: {
                ...known,
                trustees: [
                  {
                    name: '테스트용 본인확인',
                    question: 'identity-trustee',
                    unless: 'not-trustee',
                  },
                ],
              },
            }),
        });
        mountApp(backend.client, HELPER);
        await heading('개인정보 처리방침 초안 작성 도우미');
        const box = document.querySelector<HTMLElement>(
          '[data-kasl-policy-question="identity-trustee"]',
        )!;
        fireEvent.click(within(box).getAllByRole('radio')[0]!);
        const name = within(box).getByRole('textbox');
        expect(
          name.getAttribute('aria-required') ?? String((name as HTMLInputElement).required),
        ).toBe('true');
      });

      it('고른 업체의 이름이 수탁자 질문에서 바뀌면 지우지 않고 표와 그 칸에서 다시 고르라고 알린다', async () => {
        await open(written('가나클라우드'), '가나클라우드');
        nextStep();
        expect(tableRow(0).textContent).toContain('입력 완료');

        fireEvent.click(screen.getByRole('button', { name: '이전 단계' }));
        editRow(0);
        fillRow([[/^수탁자 이름/u, '가나다클라우드']]);
        applyRow();

        nextStep();
        expect(tableRow(0).textContent).toMatch(/수정할 항목 있음.*수탁자 목록에 없는 업체입니다/u);
        const select = trusteeSelect();
        expect(select.textContent).toContain('가나클라우드(수탁자 목록에 없음)');
        expect(select.getAttribute('aria-invalid')).toBe('true');
        expect(rowDialog().getByText(/^수탁자 목록에 없는 업체입니다/u)).toBeDefined();
      });

      it('파는 사이트는 결제대행 업체를 적을지 묻고, 적은 업체를 재수탁자 질문에서 고르게 하며, 수탁자 질문에 택배 업체도 적으라고 알린다', async () => {
        const [choice, rows] = rowFields();
        const backend = createBackend({
          [ME]: () => json(200, me()),
          [QUESTIONS]: () =>
            json(200, {
              ...view(),
              questions: [
                question({
                  id: 'payment-agent-trustee',
                  lawGap: true,
                  fields: [
                    field('choice', 'choice', { options: ['trustee', 'not-trustee', 'not-used'] }),
                    field('text', 'text', {
                      max: 200,
                      showWhen: {
                        question: null,
                        field: 'choice',
                        values: ['trustee'],
                        negate: false,
                      },
                    }),
                    field('provides', 'choice', {
                      options: ['yes', 'no'],
                      showWhen: {
                        question: null,
                        field: 'choice',
                        values: ['not-trustee'],
                        negate: false,
                      },
                    }),
                    field('recipient', 'text', {
                      max: 200,
                      showWhen: {
                        question: null,
                        field: 'provides',
                        values: ['yes'],
                        negate: false,
                      },
                    }),
                  ],
                }),
                question({ id: 'trustees', fields: rowFields(), answer: none }),
                question({
                  id: 'subcontract',
                  fields: [
                    choice as PolicyField,
                    {
                      ...(rows as PolicyField),
                      showWhen: when,
                      columns: [
                        {
                          id: 'trustee',
                          kind: 'trustee',
                          options: [],
                          required: true,
                          max: 200,
                          showWhen: null,
                          alsoWhen: null,
                          auto: null,
                        },
                      ],
                    },
                  ],
                  answer: {
                    fields: { choice: 'rows', rows: [{ trustee: '' }] },
                    reason: null,
                  },
                }),
              ],
              known: { ...known, trustees: [] },
            }),
        });
        mountApp(backend.client, HELPER);
        await heading('개인정보 처리방침 초안 작성 도우미');
        expect(screen.getByText(/상품의 배송을 맡긴 택배 업체도 입력해 주세요/u)).toBeDefined();
        expect(
          screen.getByRole('radio', { name: '결제대행 업체를 사용하지 않습니다' }),
        ).toBeDefined();

        // 수탁자로 적지 않으면 이 사이트가 업체에 구매자의 정보를 넘기는지(제3자 제공)와 받는 업체를 묻는다
        fireEvent.click(screen.getByRole('radio', { name: '기재하지 않습니다' }));
        const provides = screen.getByRole('radiogroup', {
          name: /구매자의 이름, 연락처 등을 결제대행 업체에 넘기나요/,
        });
        expect(within(provides).getByText(/개인정보의 제3자 제공입니다/)).toBeDefined();
        const recipient = /^구매자의 정보를 제공받는 결제대행 업체의 법인 이름/;
        fireEvent.click(within(provides).getByRole('radio', { name: /^넘기지 않습니다/ }));
        expect(screen.queryByRole('textbox', { name: recipient })).toBeNull();
        fireEvent.click(within(provides).getByRole('radio', { name: /^넘깁니다/ }));
        expect(screen.getByRole('textbox', { name: recipient })).toBeDefined();

        fireEvent.click(screen.getByRole('radio', { name: '기재합니다' }));
        fireEvent.change(screen.getByRole('textbox', { name: /^결제대행 업체의 법인 이름/u }), {
          target: { value: '주식회사 가나페이먼츠' },
        });
        nextStep();
        fireEvent.click(trusteeSelect());

        expect(screen.getAllByRole('option').map((option) => option.textContent)).toContain(
          '주식회사 가나페이먼츠',
        );
      });

      it('수탁자가 없다고 답하면 재수탁자 질문을 보이지도 세지도 않고, 시스템이 아는 수탁자가 있으면 묻는다', async () => {
        await open(none, '');
        // 재수탁자뿐인 단계는 단계째 없다
        expect(screen.queryByRole('button', { name: '다음 단계' })).toBeNull();
        expect(document.querySelector('[data-kasl-policy-question="subcontract"]')).toBeNull();
        cleanup();

        await open(none, '', [{ name: '주식회사 인공지능', question: null, unless: null }]);
        nextStep();
        expect(document.querySelector('[data-kasl-policy-question="subcontract"]')).not.toBeNull();
      });
    });

    it('아동용 안내의 파생 질문은 처리방침의 답으로 미리 채우고, 수탁자 이름 없이도 적을 수 있다', async () => {
      const derived = answerOf({
        choice: 'rows',
        rows: [{ name: '바다메일', task: '안내 메일 보내기' }],
      });
      const child: PolicyQuestionsView = {
        ...view(),
        kind: 'CHILD_PRIVACY',
        questions: [
          question({
            id: 'child-trustees',
            kinds: ['CHILD_PRIVACY'],
            fields: rowFields(false),
            derivedFrom: 'trustees',
            derivedAnswer: derived,
          }),
        ],
      };
      const backend = createBackend({
        [ME]: () => json(200, me()),
        'GET /api/admin/policy-documents?page=1&size=20&kind=CHILD_PRIVACY': () =>
          json(200, page([summary({ kind: 'CHILD_PRIVACY' })])),
        'GET /api/admin/policy-questions?kind=CHILD_PRIVACY': () => json(200, child),
        [ANSWERS]: () => json(200, child),
      });

      mountApp(backend.client, '/policy-documents/questions?kind=CHILD_PRIVACY');
      await heading('아동용 개인정보 안내 초안 작성 도우미');
      expect(screen.getByText(/^개인정보 처리방침의 답변으로 미리 채웠습니다/)).toBeDefined();
      expect(tableRow(0).textContent).toContain('바다메일');
      editRow(0);
      const name = rowDialog().getByRole('textbox', { name: '수탁자 이름' });
      expect((name as HTMLInputElement).required).toBe(false);
      fillRow([
        [/^수탁자 이름/u, ''],
        [/^위탁 업무/u, '알림 메일을 보내요'],
      ]);
      applyRow();
      expect(tableRow(0).textContent).toContain('입력 완료');
      fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));

      await actionDone('답변을 저장했습니다');
      expect(backend.bodyOf(ANSWERS)).toEqual({
        kind: 'CHILD_PRIVACY',
        version: 4,
        answers: {
          'child-trustees': {
            fields: { choice: 'rows', rows: [{ name: '', task: '알림 메일을 보내요' }] },
            reason: null,
          },
        },
      });
    });

    it('내부 관리계획 도우미는 단서 안내와 생략 기록을 질문 위에 보인다(같은 기록)', async () => {
      const plan: PolicyQuestionsView = {
        ...view(),
        kind: 'INTERNAL_PLAN',
        questions: [
          planChoice('plan-2', 'basis', ['small-business', 'executive']),
          planChoice('plan-11', 'server', ['cloud', 'own-room']),
        ],
      };
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [PLAN]: () => json(200, page([summary({ kind: 'INTERNAL_PLAN' })])),
        'GET /api/admin/policy-questions?kind=INTERNAL_PLAN': () => json(200, plan),
        'GET /api/admin/policy-documents/internal-plan/omission': () =>
          json(200, {
            omission: {
              entity: 'ORGANIZATION',
              recordedAt: '2026-12-21T01:00:00Z',
              recordedByName: '김관리',
            },
          }),
      });

      mountApp(backend.client, '/internal-plan-documents/questions');
      await heading('내부 관리계획 초안 작성 도우미');
      const panel = within(
        await screen.findByRole('region', { name: '내부 관리계획을 생략할 수 있는 곳' }),
      );
      expect(panel.getByRole('heading', { level: 2 })).toBeDefined();
      expect(panel.getByText(/내부 관리계획을 세우기를 권장합니다/)).toBeDefined();
      expect(panel.getByText('2026. 12. 21. 김관리 님이 기록했습니다(구분: 단체).')).toBeDefined();
      expect(panel.getByRole('button', { name: '생략 기록 취소' })).toBeDefined();
    });

    it('처리방침 도우미에는 내부 관리계획의 단서 안내가 없다', async () => {
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [PRIVACY]: () => json(200, page([summary()])),
        'GET /api/admin/policy-questions?kind=PRIVACY_POLICY': () => json(200, view()),
      });

      mountApp(backend.client, '/policy-documents/questions?kind=PRIVACY_POLICY');
      await heading('개인정보 처리방침 초안 작성 도우미');
      expect(
        screen.queryByRole('region', { name: '내부 관리계획을 생략할 수 있는 곳' }),
      ).toBeNull();
      expect(backend.count('GET /api/admin/policy-documents/internal-plan/omission')).toBe(0);
    });

    it('처리방침 도우미는 단계로 나눠 질문이 있는 단계만 한 단계씩 보이고, 저장 오류가 다른 단계에 있으면 그 단계의 칸으로 간다', async () => {
      const privacy: PolicyQuestionsView = {
        ...view(answerOf({ choice: 'law', text: '법령' }, '사유')),
      };
      privacy.questions.push(
        question({
          id: 'overseas-other',
          fields: rowFields(),
          answer: answerOf({ choice: 'rows', rows: [{ name: '기능', task: '정보' }] }),
          state: 'answered',
        }),
      );
      const trusteesOf = privacy.questions[1];
      if (trusteesOf !== undefined) {
        trusteesOf.answer = answerOf({ choice: 'rows', rows: [{ name: '업체', task: '업무' }] });
      }
      const brackets = '대괄호([ ])로 표시한 자리가 남아 있습니다.';
      let errors = ['answers.invite-basis.text'];
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [PRIVACY]: () => json(200, page([summary()])),
        [QUESTIONS]: () => json(200, privacy),
        [ANSWERS]: () =>
          problem(400, 'validation', {
            errors: errors.map((name) => ({ field: name, message: brackets })),
          }),
      });

      mountApp(backend.client, '/policy-documents/questions?kind=PRIVACY_POLICY');
      await heading('개인정보 처리방침 초안 작성 도우미');
      const stepHeading = (name: string) => screen.getByRole('heading', { level: 3, name });
      const next = () => {
        fireEvent.click(screen.getByRole('button', { name: '다음 단계' }));
      };
      stepHeading('1/3단계: 처리 근거: 회원');
      expect(screen.queryByRole('button', { name: '이전 단계' })).toBeNull();
      const law = () => screen.getByRole('textbox', { name: /^근거 법령과 조문/ });
      fireEvent.change(law(), { target: { value: '[법령]' } });
      expect(document.querySelector('[data-kasl-policy-question="trustees"]')).toBeNull();

      // 초점은 단계 제목으로 간다
      next();
      expect(document.activeElement).toBe(stepHeading('2/3단계: 처리 위탁'));
      expect(document.querySelector('[data-kasl-policy-question="invite-basis"]')).toBeNull();
      next();
      stepHeading('3/3단계: 해외로 보내는 개인정보: 접속 중계, 이메일, 그 밖');
      expect(screen.queryByRole('button', { name: '다음 단계' })).toBeNull();

      // 다른 단계에 오류가 있으면 그 단계를 열고 칸으로 간다. 다른 단계에서 적은 답도 함께 보낸다
      fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));
      await waitFor(() => {
        expect(document.activeElement).toBe(law());
      });
      stepHeading('1/3단계: 처리 근거: 회원');
      expect(law().getAttribute('aria-invalid')).toBe('true');
      expect(backend.bodyOf(ANSWERS)).toMatchObject({
        answers: { 'invite-basis': { fields: { text: '[법령]' } } },
      });

      // 오류가 여러 단계에 있으면 화면 차례로 첫 칸에 가고(표의 행이면 그 행의 [수정]), 남은 단계를 알린다
      errors = ['answers.overseas-other.rows[0].name', 'answers.trustees.rows[0].name'];
      fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));
      await waitFor(() => {
        expect(document.activeElement).toBe(
          screen.getByRole('button', { name: '1번째 수탁자(업체) 수정' }),
        );
      });
      expect(screen.getByText('3단계에 오류가 있는 입력란이 있습니다.')).toBeDefined();
      fireEvent.click(screen.getByRole('button', { name: '이전 단계' }));
      expect(screen.getByText('2, 3단계에 오류가 있는 입력란이 있습니다.')).toBeDefined();
    });

    it('처리방침 도우미는 수탁자가 없다고 답해 재위탁 단계를 제외하면 단계 수가 줄어든 이유를 알린다', async () => {
      const privacy: PolicyQuestionsView = { ...view() };
      privacy.questions.push(question({ id: 'subcontract', fields: rowFields() }));
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [PRIVACY]: () => json(200, page([summary()])),
        [QUESTIONS]: () => json(200, privacy),
      });
      mountApp(backend.client, '/policy-documents/questions?kind=PRIVACY_POLICY');
      await heading('개인정보 처리방침 초안 작성 도우미');
      fireEvent.click(screen.getByRole('button', { name: '다음 단계' }));
      expect(screen.getByRole('heading', { level: 3, name: '2/3단계: 처리 위탁' })).toBeDefined();
      expect(screen.queryByText(/물을 것이 없는 단계는 제외했습니다/)).toBeNull();

      fireEvent.click(
        within(
          document.querySelector<HTMLElement>(
            '[data-kasl-policy-question="trustees"]',
          ) as HTMLElement,
        ).getByRole('radio', { name: /없/ }),
      );
      expect(screen.getByRole('heading', { level: 3, name: '2/2단계: 처리 위탁' })).toBeDefined();
      expect(
        screen.getByText('앞에서 선택한 답변에 따라 물을 것이 없는 단계는 제외했습니다: 재위탁.'),
      ).toBeDefined();
    });

    describe('질문과 미리보기', () => {
      const PLAN_QUESTIONS = 'GET /api/admin/policy-questions?kind=INTERNAL_PLAN';
      const PREVIEW = 'POST /api/admin/policy-questions/preview';
      const previewOf = (paragraphs: string[], missing: string[]): PolicyPreviewView => ({
        questions: [
          {
            id: 'invite-basis',
            fixed: ['앞에 늘 있는 문장입니다.'],
            paragraphs,
            missing,
          },
        ],
        html: null,
      });
      const mountPrivacy = async (
        preview = previewOf([], ['choice']),
        questions: PolicyQuestion[] = view().questions,
      ) => {
        const response = () => json(200, { ...view(), questions });
        const backend = createBackend({
          [ME]: () => json(200, me()),
          [PRIVACY]: () => json(200, page([summary()])),
          [QUESTIONS]: response,
          [PREVIEW]: () => json(200, preview),
          [ANSWERS]: response,
        });
        mountApp(backend.client, '/policy-documents/questions?kind=PRIVACY_POLICY');
        await heading('개인정보 처리방침 초안 작성 도우미');
        return backend;
      };
      const boxOf = (id: string) => {
        const element = document.querySelector(`[data-kasl-policy-question="${id}"]`);
        if (!(element instanceof HTMLElement)) throw new Error(`${id} 질문이 없습니다`);
        return within(element);
      };
      const basisBox = () => boxOf('invite-basis');
      const REGION = { name: `미리 보기: ${ko['kasl.policy.questions.q.invite-basis.short']}` };

      afterEach(() => {
        vi.useRealTimers();
      });

      it('답이 다른 문장으로 바뀌는 질문에만 미리보기를 둔다. 목록 질문과 답을 그대로 넣는 질문에는 없고, 답한 질문의 수는 그대로 센다', async () => {
        const preview = previewOf(['근거 문장입니다.'], []);
        const [first] = preview.questions;
        const identity = question({
          id: 'identity-trustee',
          lawGap: true,
          fields: [field('choice', 'choice', { options: ['trustee', 'not-trustee'] })],
        });
        await mountPrivacy(
          {
            ...preview,
            questions: [
              first!,
              { ...first!, id: 'trustees', paragraphs: ['위탁하지 않습니다.'] },
              { ...first!, id: 'identity-trustee', paragraphs: ['주식회사 가나인증'] },
            ],
          },
          [...view().questions, identity],
        );
        expect(await screen.findByRole('region', REGION)).toBeDefined();
        const progress = document.querySelector('[data-kasl-policy-progress]')!.textContent;
        expect(progress).toContain('3개를 답함');

        fireEvent.click(screen.getByRole('button', { name: '다음 단계' }));
        expect(boxOf('identity-trustee').getAllByRole('radio')).toHaveLength(2);
        expect(screen.queryByText('주식회사 가나인증')).toBeNull();
        expect(boxOf('trustees').getByRole('radio', { name: /수탁자 없음/ })).toBeDefined();
        expect(document.querySelector('[data-kasl-policy-preview]')).toBeNull();
        expect(screen.queryByText('위탁하지 않습니다.')).toBeNull();
      });

      it('제3자 제공을 선택하면 근거를 묻고, 그 밖의 근거를 직접 적으며, 선택을 바꾸면 보내는 답에서도 빠진다', async () => {
        const role = question({
          id: 'ai-training-role',
          lawGap: true,
          fields: [
            field('choice', 'choice', { options: ['entrustment', 'third-party'] }),
            field('basis', 'choice', {
              options: ['consent', 'other'],
              showWhen: when('choice', 'third-party'),
            }),
          ],
        });
        const backend = await mountPrivacy(previewOf([], []), [role]);
        const box = boxOf('ai-training-role');
        expect(box.queryByRole('radiogroup', { name: /제3자 제공의 법적 근거/ })).toBeNull();

        const roles = box.getAllByRole('radio');
        fireEvent.click(roles[1]!);
        const basis = within(box.getByRole('radiogroup', { name: /제3자 제공의 법적 근거/ }));
        fireEvent.click(basis.getByRole('radio', { name: /^그 밖의 근거/ }));
        fireEvent.change(box.getByRole('textbox', { name: /^제3자 제공의 법적 근거: 직접 입력/ }), {
          target: { value: '개인정보 보호법 제17조 제1항 제2호' },
        });
        fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));
        await waitFor(() => {
          expect(backend.count(ANSWERS)).toBe(1);
        });
        const saved = () =>
          (backend.bodyOf(ANSWERS) as { answers: Record<string, PolicyAnswer> }).answers[
            'ai-training-role'
          ]?.fields;
        expect(saved()).toEqual({
          choice: 'third-party',
          basis: 'other',
          'basis-other': '개인정보 보호법 제17조 제1항 제2호',
        });

        fireEvent.click(box.getAllByRole('radio')[0]!);
        fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));
        await waitFor(() => {
          expect(backend.count(ANSWERS)).toBe(2);
        });
        expect(saved()).toEqual({ choice: 'entrustment' });
      });

      it('미리보기는 제목이 있는 구역이고 알리지 않으며(aria-live 없음, 초점을 가져가지 않음), 빈 칸의 이름을 누르면 그 칸으로 간다', async () => {
        const backend = await mountPrivacy(
          previewOf(['근거는 [작성 필요: 근거]입니다.'], ['choice', 'reason']),
        );
        await waitFor(() => {
          expect(backend.count(PREVIEW)).toBe(1);
        });
        const region = await screen.findByRole('region', REGION);
        expect(region.querySelector('[aria-live]')).toBeNull();
        expect(region.getAttribute('aria-live')).toBeNull();
        expect(within(region).getByText('앞에 늘 있는 문장입니다.')).toBeDefined();
        expect(within(region).getByText('근거는 [작성 필요: 근거]입니다.')).toBeDefined();
        // 사유 칸은 답을 고른 뒤에 나타나므로, 고르기 전에는 아직 정하지 않은 칸으로 세지 않는다
        expect(within(region).getByText('아직 정하지 않은 항목 1개:')).toBeDefined();
        expect(within(region).queryByRole('button', { name: '이렇게 정한 사유' })).toBeNull();
        expect(document.activeElement).toBe(document.body);

        fireEvent.click(within(region).getAllByRole('button')[0]!);
        expect(document.activeElement).toBe(basisBox().getAllByRole('radio')[0]);

        // 답을 고르면 사유도 센다. 내부 이름(reason)이 아니라 화면의 이름으로 보인다
        fireEvent.click(basisBox().getAllByRole('radio')[0]!);
        expect(await within(region).findByText('아직 정하지 않은 항목 2개:')).toBeDefined();
        expect(within(region).getByRole('button', { name: '이렇게 정한 사유' })).toBeDefined();
      });

      it('미리보기는 라디오를 고르면 바로, 글은 입력을 멈추고 0.5초 뒤에 부른다', async () => {
        const backend = await mountPrivacy();
        await waitFor(() => {
          expect(backend.count(PREVIEW)).toBe(1);
        });
        vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
        const box = basisBox();

        fireEvent.click(box.getAllByRole('radio')[1]!);
        await act(async () => {
          await vi.advanceTimersByTimeAsync(0);
        });
        expect(backend.count(PREVIEW)).toBe(2);
        expect(backend.bodyOf(PREVIEW)).toMatchObject({
          kind: 'PRIVACY_POLICY',
          full: false,
          answers: { 'invite-basis': { fields: { choice: 'law' } } },
        });

        const law = box.getByRole('textbox', { name: /^근거 법령과 조문/ });
        fireEvent.change(law, { target: { value: '국세' } });
        await act(async () => {
          await vi.advanceTimersByTimeAsync(300);
        });
        fireEvent.change(law, { target: { value: '국세기본법' } });
        await act(async () => {
          await vi.advanceTimersByTimeAsync(499);
        });
        expect(backend.count(PREVIEW)).toBe(2);
        await act(async () => {
          await vi.advanceTimersByTimeAsync(1);
        });
        expect(backend.count(PREVIEW)).toBe(3);
        expect(backend.bodyOf(PREVIEW)).toMatchObject({
          answers: { 'invite-basis': { fields: { choice: 'law', text: '국세기본법' } } },
        });
      });

      /** 내부 관리계획의 도우미(질문은 주어진 것만) */
      const mountQuestions = async (
        questions: PolicyQuestion[],
        patch: Partial<PolicyKnownValues> = {},
      ) => {
        const response = (): PolicyQuestionsView => ({
          ...view(),
          kind: 'INTERNAL_PLAN',
          questions,
          known: { ...known, officer: '윤정호 사무국장', plan: planValues, ...patch },
        });
        const backend = createBackend({
          [ME]: () => json(200, me()),
          [PLAN]: () => json(200, page([summary({ kind: 'INTERNAL_PLAN' })])),
          [PLAN_QUESTIONS]: () => json(200, response()),
          [PREVIEW]: () => json(200, { questions: [], html: null }),
          [ANSWERS]: () => json(200, response()),
        });
        mountApp(backend.client, '/internal-plan-documents/questions');
        await heading('내부 관리계획 초안 작성 도우미');
        return backend;
      };
      const planValues: NonNullable<PolicyKnownValues['plan']> = {
        adminAccounts: 3,
        sessionIdleTimeout: 'PT15M',
        domesticOnly: true,
        allowOnly: false,
        workHours: '월~금 09:00~18:00',
        trainingInterval: 'HALF_YEARLY',
        trainingStart: 'WITHIN_7_DAYS',
        trainingMethods: ['ONLINE', 'HANDOUT'],
        incidentReport: false,
        incidentReportReason: '영리를 목적으로 하지 않음',
      };
      const agencyQuestion = (choice: string | null = null) =>
        planChoice('plan-agency', 'choice', ['agency', 'none'], {
          answer: choice === null ? null : answerOf({ choice }),
          state: choice === null ? 'unanswered' : 'answered',
        });
      const planQuestions = () => [
        planChoice('plan-solo', 'choice', ['solo', 'team']),
        agencyQuestion(),
        planChoice('plan-2', 'basis', [
          'small-business',
          'representative',
          'executive',
          'department-head',
        ]),
        planChoice('plan-7', 'backup', ['server', 'storage', 'plain']),
        planChoice('plan-11', 'server', ['cloud', 'own-room']),
      ];

      it('내부 관리계획 도우미는 운영 주체에 관한 다섯 질문을 단계 없이 한 화면에서 묻고, 고른 것만 저장한다', async () => {
        const backend = await mountQuestions(planQuestions());
        expect(screen.queryByRole('button', { name: '다음 단계' })).toBeNull();
        expect(
          screen
            .getAllByRole('radiogroup')
            .map((group) =>
              group
                .closest('[data-kasl-policy-question]')
                ?.getAttribute('data-kasl-policy-question'),
            ),
        ).toEqual(['plan-solo', 'plan-agency', 'plan-2', 'plan-7', 'plan-11']);
        for (const name of [
          /^홈페이지를 혼자 운영하나요\?/,
          /^홈페이지의 서버 운영이나 유지보수를 외부 업체에 맡겼나요\?/,
          /^개인정보 보호책임자를 누가 담당하고 있나요\?/,
          /^백업 파일을 암호화하나요\?/,
          /^홈페이지 서버 기계가 어디에 있나요\?/,
        ]) {
          expect(screen.getByRole('radiogroup', { name })).toBeDefined();
        }
        expect(
          document.querySelectorAll('main form textarea, main form [type="text"]'),
        ).toHaveLength(0);

        fireEvent.click(screen.getByRole('radio', { name: '여러 사람이 운영합니다' }));
        fireEvent.click(screen.getByRole('radio', { name: '맡기지 않았습니다 (직접 운영합니다)' }));
        fireEvent.click(screen.getByRole('radio', { name: '임원' }));
        fireEvent.click(screen.getByRole('radio', { name: '보내기 전에 암호화합니다' }));
        fireEvent.click(screen.getByRole('radio', { name: '클라우드나 데이터센터 업체의 시설' }));
        fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));
        await actionDone('답변을 저장했습니다');
        expect(backend.bodyOf(ANSWERS)).toEqual({
          kind: 'INTERNAL_PLAN',
          version: 4,
          answers: {
            'plan-solo': { fields: { choice: 'team' }, reason: null },
            'plan-agency': { fields: { choice: 'none' }, reason: null },
            'plan-2': { fields: { basis: 'executive' }, reason: null },
            'plan-7': { fields: { backup: 'server' }, reason: null },
            'plan-11': { fields: { server: 'cloud' }, reason: null },
          },
        });
      });

      it('혼자 운영하는지 물을 때 지금 쓰는 관리자 계정의 수를 보이고, 혼자라는 답과 맞지 않으면 알리되 저장은 막지 않는다', async () => {
        const backend = await mountQuestions(planQuestions());
        const box = boxOf('plan-solo');
        expect(box.getByText('지금 사용하는 관리자 계정: 3개.')).toBeDefined();
        const warning = /^관리자 계정이 3개입니다/;
        expect(box.queryByText(warning)).toBeNull();
        fireEvent.click(box.getByRole('radio', { name: '혼자 운영합니다' }));
        expect(box.getByText(warning).closest('[role="status"]')).not.toBeNull();
        fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));
        await actionDone('답변을 저장했습니다');
        expect(backend.count(ANSWERS)).toBe(1);
        fireEvent.click(box.getByRole('radio', { name: '여러 사람이 운영합니다' }));
        expect(box.queryByText(warning)).toBeNull();
      });

      it('계획을 시행하면 하기로 하는 일을 읽기 목록으로 보이고, 수탁자와 출입통제의 일은 답에 해당할 때만 넣는다', async () => {
        await mountQuestions([
          ...planQuestions(),
          question({
            id: 'trustees',
            kinds: ['PRIVACY_POLICY', 'INTERNAL_PLAN'],
            fields: rowFields(),
          }),
        ]);
        const region = screen.getByRole('region', {
          name: '이 계획을 시행하면 하기로 하는 일',
        });
        const items = () =>
          within(region)
            .getAllByRole('listitem')
            .map((item) => item.textContent);
        const trustees = ko['kasl.policy.questions.duties.trustees'];
        const ownRoom = ko['kasl.policy.questions.duties.ownRoom'];
        const solo = ko['kasl.policy.questions.duties.solo'];
        expect(items()).toHaveLength(8);
        expect(items()[0]).toBe(ko['kasl.policy.questions.duties.training']);
        expect(within(region).queryByRole('checkbox')).toBeNull();

        fireEvent.click(screen.getByRole('radio', { name: '맡겼습니다' }));
        fireEvent.click(screen.getByRole('radio', { name: '우리 건물 안(전산실 등)' }));
        expect(items()).toHaveLength(10);
        expect(items()).toEqual(expect.arrayContaining([trustees, ownRoom]));
        fireEvent.click(screen.getByRole('radio', { name: /^맡기지 않았습니다/ }));
        expect(items()).not.toContain(trustees);
        // 처리방침과 함께 쓰는 질문에 수탁자를 적어도 넣는다
        fireEvent.click(screen.getByRole('radio', { name: '수탁자가 있습니다' }));
        fireEvent.click(screen.getByRole('button', { name: '수탁자 추가' }));
        fillRow([[/^수탁자 이름/u, '가나클라우드']]);
        applyRow();
        expect(items()).toContain(trustees);

        expect(within(region).queryByText(solo)).toBeNull();
        fireEvent.click(screen.getByRole('radio', { name: '혼자 운영합니다' }));
        expect(within(region).getByText(solo)).toBeDefined();
      });

      it('시스템이 아는 값은 질문이 아니라 이미 정한 항목에 묶음으로 보이고, 묶음마다 변경하는 곳을 한 번 적는다', async () => {
        await mountQuestions(planQuestions());
        const box = document.querySelector<HTMLElement>('[data-kasl-policy-known]')!;
        const groups = [...box.querySelectorAll('section')].map((section) => ({
          title: section.querySelector('h3')?.textContent,
          rows: [...section.querySelectorAll('dl > div')].map((row) => [
            row.querySelector('dt')?.textContent,
            row.querySelector('dd p')?.firstChild?.textContent ??
              row.querySelector('dd')?.textContent,
          ]),
          links: [...section.querySelectorAll('a')].map((link) => link.textContent),
        }));
        expect(groups).toEqual([
          {
            title: '운영 주체와 책임자',
            rows: [
              ['개인정보처리자의 이름', '데모재단'],
              ['개인정보 보호책임자', '윤정호 사무국장'],
              ['열람 청구 접수 부서', ko['kasl.policy.questions.known.accessOfficer']],
            ],
            links: ['개인정보 처리방침에 기재하는 정보에서 변경'],
          },
          {
            title: '관리자 계정과 접속',
            rows: [
              ['사용 중인 관리자 계정', '3개'],
              ['업무 처리가 없으면 자동으로 로그아웃되는 시간', '15분'],
              ['관리자 접속은 국내 IP만', '사용함'],
              ['관리자 화면의 전용 허용 IP 목록', '사용하지 않음'],
              ['근무 시간', '월~금 09:00~18:00'],
            ],
            links: ['IP 접근 제어에서 변경', '근무 시간 기준에서 변경'],
          },
          {
            title: '개인정보취급자 교육 일정',
            rows: [
              ['정기 교육 주기', '6개월마다'],
              ['새 관리자의 첫 교육 시기', '계정을 만든 날부터 7일 안'],
              ['교육 방법', '개인정보배움터 온라인 강의(기본), 교육 자료 회람'],
            ],
            links: ['개인정보취급자 교육에서 변경'],
          },
          {
            title: '보관 기간',
            rows: [
              ['백업 보관 날수', '백업하지 않음'],
              ['방문자 접속 로그의 보관 날수', '90일'],
              ['정보주체 요구·유출 통지·제공 기록의 보관 기간', '3년'],
            ],
            links: [],
          },
          {
            title: '운영 주체의 법적 성격',
            rows: [
              ['침해사고(해킹 등) 신고 대상인지', '신고 대상이 아닙니다'],
              ['신고 대상이 아닌 사유', '영리를 목적으로 하지 않음'],
            ],
            links: ['운영 주체의 법적 성격 보기'],
          },
        ]);
      });

      describe('수탁자가 없다는 답과 운영을 맡겼다는 답이 어긋날 때', () => {
        const TITLE = '수탁자와 운영 위탁의 답변이 서로 어긋납니다';
        const trusteesQuestion = (choice: string | null) =>
          question({
            id: 'trustees',
            kinds: ['PRIVACY_POLICY', 'INTERNAL_PLAN'],
            fields: rowFields(),
            answer: choice === null ? null : answerOf({ choice }),
            state: choice === null ? 'unanswered' : 'answered',
          });
        const focusedName = () =>
          (document.activeElement as HTMLInputElement | null)
            ?.closest('[data-kasl-policy-question]')
            ?.getAttribute('data-kasl-policy-question');

        it('내부 관리계획의 도우미는 고르는 칸 아래에 알리고, 수탁자 질문으로 보낸다', async () => {
          await mountQuestions([agencyQuestion(), trusteesQuestion('none')]);
          expect(screen.queryByText(TITLE)).toBeNull();
          fireEvent.click(screen.getByRole('radio', { name: '맡겼습니다' }));
          const notice = screen.getByText(TITLE);
          expect(notice.closest('[role="status"]')).not.toBeNull();
          fireEvent.click(screen.getByRole('button', { name: '수탁자 질문으로 가기' }));
          expect(focusedName()).toBe('trustees');
          expect(screen.getByText(TITLE)).toBeDefined();
          // 수탁자를 적기로 하면 경고가 사라진다
          fireEvent.click(screen.getByRole('radio', { name: '수탁자가 있습니다' }));
          expect(screen.queryByText(TITLE)).toBeNull();
        });

        it('아동용 안내의 도우미는 자기 수탁자 질문의 답을 비교하고, 그 문서의 말로 알린다', async () => {
          const backend = createBackend({
            [ME]: () => json(200, me()),
            'GET /api/admin/policy-documents?page=1&size=20&kind=CHILD_PRIVACY': () =>
              json(200, page([summary({ kind: 'CHILD_PRIVACY' })])),
            'GET /api/admin/policy-questions?kind=CHILD_PRIVACY': () =>
              json(200, {
                ...view(),
                kind: 'CHILD_PRIVACY',
                questions: [
                  {
                    ...trusteesQuestion(null),
                    id: 'child-trustees',
                    kinds: ['CHILD_PRIVACY'],
                    derivedFrom: 'trustees',
                    derivedAnswer: answerOf({ choice: 'none' }),
                  },
                ],
                planAgency: 'agency',
              }),
            [PREVIEW]: () => json(200, { questions: [], html: null }),
          });
          mountApp(backend.client, '/policy-documents/questions?kind=CHILD_PRIVACY');
          expect(await screen.findByText(TITLE)).toBeDefined();
          expect(screen.getByText(/아동용 안내에는 운영 업체에 맡긴 일이 누락되고/)).toBeDefined();
          fireEvent.click(screen.getByRole('button', { name: '"일을 맡긴 곳" 질문으로 가기' }));
          expect(focusedName()).toBe('child-trustees');
        });

        it('처리방침의 도우미는 저장한 운영 위탁의 답과 비교하고, 내부 관리계획의 그 질문으로 가는 링크를 둔다', async () => {
          const privacy = (): PolicyQuestionsView => ({
            ...view(),
            questions: [trusteesQuestion('none')],
            planAgency: 'agency',
          });
          const backend = createBackend({
            [ME]: () => json(200, me()),
            'GET /api/admin/policy-documents?page=1&size=20&kind=PRIVACY_POLICY': () =>
              json(200, page([summary()])),
            [QUESTIONS]: () => json(200, privacy()),
            [PLAN]: () => json(200, page([summary({ kind: 'INTERNAL_PLAN' })])),
            [PLAN_QUESTIONS]: () =>
              json(200, {
                ...view(),
                kind: 'INTERNAL_PLAN',
                questions: [
                  planChoice('plan-2', 'basis', ['small-business', 'executive']),
                  agencyQuestion('agency'),
                  trusteesQuestion('none'),
                ],
                planAgency: 'agency',
              }),
            [PREVIEW]: () => json(200, { questions: [], html: null }),
          });
          mountApp(backend.client, '/policy-documents/questions?kind=PRIVACY_POLICY');
          await heading('개인정보 처리방침 초안 작성 도우미');
          expect(screen.getByText(TITLE)).toBeDefined();
          const link = screen.getByRole('link', { name: '운영 위탁 질문으로 가기' });
          expect(link.getAttribute('href')).toContain(
            '/internal-plan-documents/questions?question=plan-agency',
          );
          fireEvent.click(link);
          await heading('내부 관리계획 초안 작성 도우미');
          await waitFor(() => {
            expect(focusedName()).toBe('plan-agency');
          });
        });

        it('다른 문서의 도우미로 가면 저장하지 않은 답을 잃으므로 먼저 묻고, 저장한 뒤에는 묻지 않는다', async () => {
          const saves: string[] = [];
          const privacy = (choice: string): PolicyQuestionsView => ({
            ...view(),
            questions: [trusteesQuestion(choice)],
            planAgency: 'agency',
          });
          let stored = 'none';
          const backend = createBackend({
            [ME]: () => json(200, me()),
            'GET /api/admin/policy-documents?page=1&size=20&kind=PRIVACY_POLICY': () =>
              json(200, page([summary()])),
            [QUESTIONS]: () => json(200, privacy(stored)),
            [PLAN]: () => json(200, page([summary({ kind: 'INTERNAL_PLAN' })])),
            [PLAN_QUESTIONS]: () =>
              json(200, {
                ...view(),
                kind: 'INTERNAL_PLAN',
                questions: [
                  planChoice('plan-2', 'basis', ['small-business', 'executive']),
                  agencyQuestion('agency'),
                  trusteesQuestion('none'),
                ],
                planAgency: 'agency',
              }),
            [PREVIEW]: () => json(200, { questions: [], html: null }),
            'PUT /api/admin/policy-questions': () => {
              saves.push('saved');
              stored = 'none';
              return json(200, privacy(stored));
            },
          });
          mountApp(backend.client, '/policy-documents/questions?kind=PRIVACY_POLICY');
          await heading('개인정보 처리방침 초안 작성 도우미');
          const choose = (name: string) => {
            fireEvent.click(screen.getByRole('radio', { name }));
          };
          const checked = (name: string) =>
            screen.getByRole<HTMLInputElement>('radio', { name }).checked;
          const toAgency = () => screen.getByRole('link', { name: '운영 위탁 질문으로 가기' });

          // 답을 바꾸면 묻고, [계속 편집]이면 바꾼 답이 그대로다
          choose('수탁자가 있습니다');
          choose('수탁자 없음 (위탁하지 않습니다)');
          await leavingIsAsked(toAgency());
          expect(checked('수탁자 없음 (위탁하지 않습니다)')).toBe(true);

          // 저장한 직후에는 묻지 않는다
          fireEvent.click(screen.getByRole('button', { name: '임시 저장' }));
          await waitFor(() => {
            expect(saves).toHaveLength(1);
          });
          await screen.findByText(/저장했습니다/);
          fireEvent.click(toAgency());
          await heading('내부 관리계획 초안 작성 도우미');
          expect(screen.queryByRole('alertdialog')).toBeNull();
          await waitFor(() => {
            expect(focusedName()).toBe('plan-agency');
          });

          // 뒤로 가면 처리방침의 질문과 저장한 답이 보인다(앞 화면의 답이 섞이지 않는다)
          act(() => {
            window.history.back();
          });
          await heading('개인정보 처리방침 초안 작성 도우미');
          expect(checked('수탁자 없음 (위탁하지 않습니다)')).toBe(true);
          expect(screen.queryByRole('radio', { name: '맡겼습니다' })).toBeNull();
        });
      });
    });

    it.each([
      [
        '직위만 비었으면 직위가 빠졌다고 보인다',
        { officer: '윤정호', officerTitleMissing: true },
        '윤정호 (직위를 입력하지 않았습니다.)',
        '따로 두지 않음 (개인정보 보호책임자의 연락처로 안내합니다)',
      ],
      [
        '열람 청구 부서를 비우면 빠진 것이 아니라 보호책임자가 함께 받는 것이다',
        { officer: '총무팀' },
        '총무팀',
        '따로 두지 않음 (개인정보 보호책임자의 연락처로 안내합니다)',
      ],
      [
        '열람 청구 부서의 연락처만 비었으면 연락처가 빠졌다고 보인다',
        { officer: '윤정호 사무국장', accessRequest: '사무국', accessContactMissing: true },
        '윤정호 사무국장',
        '사무국 (연락처를 입력하지 않았습니다.)',
      ],
    ])('정해진 값: %s', async (_name, patch, officer, access) => {
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [DRAFT]: () => json(200, draft()),
        [QUESTIONS]: () => json(200, { ...view(), known: { ...known, ...patch } }),
      });

      mountApp(backend.client, '/policy-documents/questions?kind=PRIVACY_POLICY&draft=9');
      await heading('개인정보 처리방침 초안 작성 도우미');
      await screen.findByText('개인정보 보호책임자', { selector: 'dt' });
      const value = (term: string) =>
        (screen.getByText(term, { selector: 'dt' }).nextElementSibling as HTMLElement).textContent;
      expect(value('개인정보 보호책임자')).toBe(officer);
      expect(value('열람 청구 접수 부서')).toBe(access);
    });

    describe('이미 정한 항목의 빠진 값', () => {
      const full = { officer: '윤정호 사무국장' };
      const region = async (
        patch: Partial<PolicyKnownValues>,
        settings: string[] | null,
        kind: PolicyKind = 'PRIVACY_POLICY',
        nextStep = false,
      ) => {
        const backend = createBackend({
          [ME]: () => json(200, me()),
          [DRAFT]: () => json(200, draft({ kind })),
          [`GET /api/admin/policy-questions?kind=${kind}`]: () =>
            json(200, {
              ...view(),
              kind,
              known: { ...known, ...full, ...patch },
            }),
          [`GET /api/admin/policy-questions/missing?kind=${kind}`]: () =>
            settings === null ? problem(500, 'internal') : json(200, { questions: [], settings }),
        });
        mountApp(
          backend.client,
          kind === 'INTERNAL_PLAN'
            ? '/internal-plan-documents/questions?draft=9'
            : `/policy-documents/questions?kind=${kind}&draft=9`,
        );
        await screen.findByRole('heading', { name: '이미 정한 항목' });
        if (nextStep) fireEvent.click(screen.getByRole('button', { name: '다음 단계' }));
        const box = document.querySelector<HTMLElement>('[data-kasl-policy-known-missing]')!;
        const notice = box.querySelector<HTMLElement>('[data-kasl-notice]');
        return { box, notice };
      };

      it('접수 부서를 비운 것은 빠진 값이 아니라 모두 입력했다고 한다', async () => {
        const { box, notice } = await region({}, []);
        expect(notice).toBeNull();
        expect(box.textContent).toContain('모두 입력했습니다.');
      });

      it('비어도 되는 값(직위, 접수 부서의 연락처)만 비었으면 경고하지 않고 선택이라고 알린다', async () => {
        const { box, notice } = await region(
          { officerTitleMissing: true, accessRequest: '민원실', accessContactMissing: true },
          [],
        );
        expect(notice).toBeNull();
        expect(box.textContent).toContain(
          '초안에 꼭 필요한 값은 모두 입력했습니다. 입력하지 않은 선택 항목: 개인정보 보호책임자의 직위, 열람 청구 접수 부서의 연락처.',
        );
      });

      it('내부 관리계획도 직위는 선택이다: 비어도 경고하지 않는다', async () => {
        const { box, notice } = await region(
          { officer: '윤정호', officerTitleMissing: true },
          [],
          'INTERNAL_PLAN',
        );
        expect(notice).toBeNull();
        expect(box.textContent).toContain('입력하지 않은 선택 항목: 개인정보 보호책임자의 직위.');
      });

      it('첫 단계 다음에는 빈 설정을 경고 상자에 담고 그 안에 설정으로 가는 링크를 둔다', async () => {
        const { box, notice } = await region({ officer: null }, ['OFFICER'], undefined, true);
        const links = within(notice!).getAllByRole('link');
        expect(links.map((link) => [link.textContent, link.getAttribute('href')])).toEqual([
          ['사이트 설정에서 입력', '/manage-7f3a/site-settings?tab=privacy#kasl-policy-contacts'],
        ]);
        // 같은 곳으로 가는 링크를 상자 밖에 또 두지 않는다
        expect(within(box).getAllByRole('link')).toHaveLength(1);
      });

      it('첫 단계에는 위의 경고 상자가 하나씩 알리므로 되풀이하지 않는다', async () => {
        const { box, notice } = await region({ officer: null }, ['OFFICER']);
        expect(notice).toBeNull();
        expect(box.textContent).toContain('꼭 필요한 값이 비어 있습니다.');
        expect(
          document.querySelector('[data-kasl-policy-missing-settings] [data-kasl-notice]')
            ?.textContent,
        ).toMatch(/^주의: 먼저 입력할 설정이 있습니다\./);
      });

      it('초안에 "[작성 필요]"로 남는 시스템 설정의 값도 경고 상자에 담는다', async () => {
        const { box, notice } = await region({ backupDays: null }, [], 'CHILD_PRIVACY');
        expect(notice?.textContent).toContain('1개 있습니다: 백업 보관 날수. 초안에 "[작성 필요]"');
        expect(within(notice!).queryByRole('link')).toBeNull();
        // 그 값이 있는 묶음을 펼쳐 두고, 변경은 사이트 개발자에게 요청하라고 알린다
        expect(within(box).getByRole('heading', { name: '보관 기간' })).toBeDefined();
        expect(box.textContent).toContain('변경하려면 사이트 개발자에게 요청합니다.');
        expect(within(box).queryByRole('link')).toBeNull();
      });

      it('빠진 항목을 받지 못하면 보이는 값으로 경고한다', async () => {
        const { notice } = await region({ officer: null }, null);
        expect(notice?.textContent).toContain('입력하지 않은 값이 1개 있습니다');
      });
    });

    it('직전 버전의 처리자 이름이 본문에 남아 있으면 [이름만 바꾸기 도우미]가 차이를 보이고 편집기에 넣는다', async () => {
      const old = '<h2>처리 목적</h2><p>데모재단은 문의에 답합니다.</p>';
      const backend = createBackend({
        [ME]: () => json(200, me()),
        [DRAFT]: () =>
          json(
            200,
            draft({
              placeholders: 0,
              bodyHtml: old,
              renderedHtml: rendered(old),
              currentProcessorName: '예시재단',
              renameFrom: '데모재단',
            }),
          ),
        [RENAME]: () =>
          json(200, {
            from: '데모재단',
            to: '예시재단',
            count: 1,
            bodyHtml: '<h2>처리 목적</h2><p>예시재단은 문의에 답합니다.</p>',
            renderedHtml: '<h2>처리 목적</h2><p>예시재단은 문의에 답합니다.</p>',
          }),
      });

      mountApp(backend.client, '/policy-documents/9');
      await heading('개인정보 처리방침 버전 3');
      expect(screen.getByText(/직전 버전의 개인정보처리자 이름 "데모재단"/)).toBeDefined();
      fireEvent.click(screen.getByRole('button', { name: '이름만 변경 도우미' }));

      const dialog = within(
        await screen.findByRole('alertdialog', { name: '개인정보처리자 이름 변경' }),
      );
      expect(dialog.getByRole('table').textContent).toContain('예시재단은 문의에 답합니다.');
      // 비교표는 대화상자의 설명이 아니라 본문이다: 창을 열 때 화면 낭독기가 표 전체를 한 줄로 읽지 않는다
      expectOutsideDescription(dialog.getByRole('table'));
      fireEvent.click(dialog.getByRole('button', { name: '편집기에 반영' }));

      await actionDone('편집기의 본문에서 이름을 변경했습니다. 확인한 뒤 저장해 주세요.');
      expect(backend.count(RENAME)).toBe(1);
    });
  });

  it('시행 중인 버전은 본문과 승인 기록을 보이고 고치는 칸이 없다. 설정이 달라졌으면 무엇이 달라졌는지 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      'GET /api/admin/policy-documents/2': () =>
        json(
          200,
          detail({
            approval: { name: '김대표', title: '대표', approvedOn: '2026-07-30', reference: null },
            enforcement: {
              items: [
                { id: 'privacy-purpose', result: 'SAME' },
                { id: 'privacy-third-party', result: 'NOT_APPLICABLE' },
                { id: 'privacy-rights', result: 'ASK' },
              ],
              processorName: { name: '데모재단', inBody: true },
              answers: [
                { type: 'ITEM', answer: 'ELSEWHERE', item: 'privacy-rights', details: ['권리'] },
                { type: 'FACTS', answer: 'CONFIRMED', item: null, details: ['문의 보관 기간'] },
              ],
            },
            outdated: true,
            facts: [CHANGED_FACT, { ...CHANGED_FACT, key: 'retention.audit-log', changed: false }],
          }),
        ),
    });

    mountApp(backend.client, '/policy-documents/2');
    await heading('개인정보 처리방침 버전 2');

    expect(screen.getByText('시행 중')).toBeDefined();
    expect(screen.getByText(/^김대표 \(대표\), 승인일 2026\. 7\. 30\./)).toBeDefined();
    expect(screen.getByRole('heading', { level: 2, name: '처리 목적' })).toBeDefined();
    expect(screen.queryByRole('button', { name: '저장' })).toBeNull();
    expect(screen.queryByRole('button', { name: '시행' })).toBeNull();
    expect(screen.getByText(/사이트 설정이 1곳 달라졌습니다/)).toBeDefined();
    const facts = within(screen.getByRole('table', { name: '달라진 사이트 설정' }));
    expect(facts.getAllByRole('row')).toHaveLength(2);
    expect(facts.getByRole('rowheader', { name: '"문의" 폼의 보관 기간' })).toBeDefined();
    // 시행할 때 시스템이 확인한 것과 관리자가 확인한 것이 남는다
    const record = within(screen.getByRole('region', { name: '시행할 때 확인한 것' }));
    expect(record.getByText('시스템이 확인한 것 3개').tagName).toBe('SUMMARY');
    expect(
      [...document.querySelectorAll('[data-kasl-policy-item-results] tbody tr')].map(
        (row) => row.textContent,
      ),
    ).toEqual([
      '개인정보의 처리 목적 (개인정보 보호법 제30조 제1항 제1호)있음: 지금 설정과 답변으로 만든 내용 그대로',
      '개인정보의 제3자 제공에 관한 사항 (개인정보 보호법 제30조 제1항 제3호)해당 없음: 제공받는 자 목록이 비어 있습니다',
      expect.stringMatching(/아래에서 확인$/),
    ]);
    expect(record.getAllByRole('listitem').map((row) => row.textContent)).toEqual([
      '본문을 읽었고, 이 사이트가 실제로 개인정보를 처리하는 내용과 같습니다',
      expect.stringMatching(/: 이 항목을 본문의 다른 곳에 기재했습니다$/),
      '달라진 사이트 설정: 달라진 사이트 설정 1건을 본문에 반영했습니다 (문의 보관 기간)',
    ]);
    expect(screen.getByRole('link', { name: '버전 1과 비교' }).getAttribute('href')).toBe(
      '/manage-7f3a/policy-documents/2/comparison',
    );
  });

  it.each([
    {
      name: '초안이 있으면 그 초안에 반영하라고 한다',
      pending: { status: 'DRAFT', effectiveFrom: null, changedFacts: 1 },
      title: '갱신이 필요합니다',
      text: '본문을 만든 뒤 사이트 설정이 1곳 달라졌습니다. 작성 중인 초안(버전 3)에 달라진 내용을 반영해 시행해 주세요.',
    },
    {
      name: '반영한 버전을 예약했으면 할 일이 아니라 사실로 알린다',
      pending: { status: 'SCHEDULED', effectiveFrom: '2026-12-31T15:00:00Z', changedFacts: 0 },
      title: '달라진 설정을 반영한 버전이 시행 예정입니다',
      text: '이 버전의 본문을 만든 뒤 사이트 설정이 1곳 달라졌습니다. 2027. 1. 1.부터 버전 3을 시행할 예정이며, 달라진 설정은 그 버전에 반영되어 있습니다.',
    },
    {
      name: '예약한 버전도 다르면 예약을 취소하고 고치라고 한다',
      pending: { status: 'SCHEDULED', effectiveFrom: '2026-12-31T15:00:00Z', changedFacts: 2 },
      title: '갱신이 필요합니다',
      text: '이 버전의 본문을 만든 뒤 사이트 설정이 1곳 달라졌습니다. 2027. 1. 1.부터 시행할 버전 3도 지금의 설정과 2곳 다릅니다. 그 버전의 화면에서 시행 예약을 취소하고, 초안에 달라진 내용을 반영해 다시 시행 예약해 주세요.',
    },
  ] as const)('시행 중인 버전의 설정이 달라졌을 때 $name', async ({ pending, title, text }) => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      'GET /api/admin/policy-documents/2': () =>
        json(
          200,
          detail({
            outdated: true,
            facts: [CHANGED_FACT],
            pending: { id: 3, version: 3, ...pending },
          }),
        ),
    });

    mountApp(backend.client, '/policy-documents/2');
    await heading('개인정보 처리방침 버전 2');

    expect(screen.getByText(title)).toBeDefined();
    expect(screen.getByText(text)).toBeDefined();
    expect(screen.getByRole('link', { name: '버전 3 보기' }).getAttribute('href')).toBe(
      '/manage-7f3a/policy-documents/3',
    );
    // 초안이나 시행 예정인 버전이 있으면 새 버전을 만들 수 없다
    expect(screen.queryByRole('link', { name: '새 버전을 만들려면 목록으로' })).toBeNull();
  });

  it('법 문구 개정 버전이 오르면 갱신 필요에 다시 만드는 방법을 안내하고 그 행을 이름으로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      'GET /api/admin/policy-documents/2': () =>
        json(
          200,
          detail({
            outdated: true,
            facts: [
              {
                key: 'wording.privacy-policy',
                label: '초안의 법 문구 개정 버전',
                value: '1',
                valueLabel: '1',
                currentValue: '2',
                currentValueLabel: '2',
                changed: true,
              },
            ],
          }),
        ),
    });

    mountApp(backend.client, '/policy-documents/2');
    await heading('개인정보 처리방침 버전 2');

    expect(
      screen.getByText(/^법령·고시 개정에 맞춰 초안의 법 문구가 변경되었습니다/),
    ).toBeDefined();
    const facts = within(screen.getByRole('table', { name: '달라진 사이트 설정' }));
    expect(facts.getByRole('rowheader', { name: '초안의 법 문구 개정 버전' })).toBeDefined();
  });

  it('이용약관에서는 중대한 변경의 배지를 "회원에게 불리한 변경"으로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      'GET /api/admin/policy-documents/3': () =>
        json(
          200,
          detail({ id: 3, version: 3, kind: 'TERMS', status: 'SCHEDULED', majorChange: true }),
        ),
    });

    mountApp(backend.client, '/terms-documents/3', {
      routes: [{ path: '/members', page: () => null, title: '회원', menu: MEMBER_ADMIN_MENU }],
    });
    await heading('이용약관 버전 3');

    expect(screen.getByText('회원에게 불리한 변경')).toBeDefined();
    expect(screen.queryByText('중대한 변경')).toBeNull();
  });

  it('이용약관: 회원 없이 신고 화면만 등록한 앱에도 메뉴가 있고, 약관이 적용되는 사람에 맞춰 무엇이 열리는지 알린다', async () => {
    const reports = {
      routes: [{ path: '/reports', page: () => null, title: '신고', menu: REPORTS_ADMIN_MENU }],
    };
    const kindsOf = (termsAudience: PolicyKindsView['termsAudience']) =>
      createBackend({
        [ME]: () => json(200, me()),
        'GET /api/admin/policy-documents?page=1&size=20&kind=TERMS': () => json(200, page([])),
        'GET /api/admin/policy-documents/kinds': () =>
          json(200, {
            kinds: ['PRIVACY_POLICY', 'INTERNAL_PLAN', 'TERMS'],
            childPrivacyCheck: null,
            termsAudience,
            guestCommentsBlocked: false,
            privacyGaps: [],
          }),
      });

    mountApp(kindsOf('GUESTS').client, '/terms-documents', reports);
    await heading('이용약관');
    const nav = await screen.findByRole('navigation', { name: '관리자 메뉴' });
    expect(within(nav).getByRole('link', { name: '이용약관' }).getAttribute('aria-current')).toBe(
      'page',
    );
    expect(screen.getByText(/이용약관을 시행해야 비회원 댓글을 받습니다\.$/)).toBeDefined();
    expect(screen.getByText(/작성자\)에게 불리한 변경은 30일 전부터/)).toBeDefined();
    expect(screen.queryByText(/회원 가입/)).toBeNull();

    mountApp(kindsOf('BOTH').client, '/terms-documents', reports);
    await screen.findByText(/이용약관을 시행해야 회원 가입과 비회원 댓글을 받습니다\.$/);
    expect(screen.getByText(/회원이나 비회원에게 불리한 변경은 30일 전부터/)).toBeDefined();
  });

  it.each([
    [true, 'BOTH', /비회원이 작성한 댓글의 조항을 추가한 버전을 시행하면 받습니다/],
    [true, 'GUESTS', /받지 않습니다\. 이용약관을 시행하면 받습니다/],
    [false, 'BOTH', null],
  ])(
    '이용약관: 비회원 댓글이 약관 때문에 막혀 있으면(%s, 대상 %s) 목록에서 푸는 방법과 함께 알린다',
    async (guestCommentsBlocked, termsAudience, solution) => {
      const backend = createBackend({
        [ME]: () => json(200, me()),
        'GET /api/admin/policy-documents?page=1&size=20&kind=TERMS': () =>
          json(200, page([summary({ kind: 'TERMS' })])),
        'GET /api/admin/policy-documents/kinds': () =>
          json(200, {
            kinds: ['PRIVACY_POLICY', 'INTERNAL_PLAN', 'TERMS'],
            childPrivacyCheck: null,
            termsAudience,
            guestCommentsBlocked,
            privacyGaps: [],
          }),
      });

      mountApp(backend.client, '/terms-documents', {
        routes: [{ path: '/members', page: () => null, title: '회원', menu: MEMBER_ADMIN_MENU }],
      });
      await heading('이용약관');

      const blocked = screen.queryByText(/지금은 비회원 댓글을 받지 않습니다/);
      expect(blocked !== null).toBe(guestCommentsBlocked);
      if (solution !== null) expect(blocked?.textContent).toMatch(solution);
    },
  );

  it.each([
    [['GUEST_COMMENTS'], 1],
    [['GUEST_COMMENTS', 'VISITOR_AI'], 2],
    [[], 0],
  ])(
    '처리방침이 다루지 않아 받지 않는 기능(%j)을 문서 목록에서 푸는 방법과 함께 알린다',
    async (privacyGaps, count) => {
      const backend = createBackend({
        [ME]: () => json(200, me()),
        'GET /api/admin/policy-documents?page=1&size=20&kind=PRIVACY_POLICY': () =>
          json(200, page([summary()])),
        'GET /api/admin/policy-documents?page=1&size=20&kind=INTERNAL_PLAN': () =>
          json(200, page([])),
        'GET /api/admin/policy-documents/kinds': () =>
          json(200, {
            kinds: ['PRIVACY_POLICY', 'INTERNAL_PLAN'],
            childPrivacyCheck: null,
            termsAudience: null,
            guestCommentsBlocked: false,
            privacyGaps,
          }),
      });

      mountApp(backend.client, '/policy-documents');
      await heading('개인정보 처리방침');

      expect(screen.queryAllByText(/다루지 않아 지금은 .* 받지 않습니다/)).toHaveLength(count);
      expect(screen.queryAllByText(/새 버전을 만들어 시행하면 받습니다/)).toHaveLength(
        count === 0 ? 0 : 1,
      );
    },
  );

  it('시행 예정인 버전은 예약을 취소할 수 있다(확인을 거친다)', async () => {
    const CANCEL = 'POST /api/admin/policy-documents/3/cancel-schedule';
    const scheduled = detail({
      id: 3,
      version: 3,
      status: 'SCHEDULED',
      effectiveFrom: '2026-12-31T15:00:00Z',
      majorChange: true,
    });
    const backend = createBackend({
      [ME]: () => json(200, me()),
      'GET /api/admin/policy-documents/3': () => json(200, scheduled),
      [CANCEL]: () => json(200, { ...scheduled, status: 'ARCHIVED' }),
    });

    mountApp(backend.client, '/policy-documents/3');
    await heading('개인정보 처리방침 버전 3');

    expect(screen.getByText('중대한 변경')).toBeDefined();
    // 2026-12-31T15:00Z = 2027년 1월 1일 0시 KST
    expect(screen.getByText(/2027\. 1\. 1\./)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '시행 예약 취소' }));
    const dialog = within(screen.getByRole('alertdialog', { name: '시행 예약 취소' }));
    expect(dialog.getByText(/공개 화면의 예고도 사라집니다/)).toBeDefined();
    expect(dialog.getAllByRole('button').map((button) => button.textContent)).toEqual([
      '닫기',
      '시행 예약 취소',
    ]);
    fireEvent.click(dialog.getByRole('button', { name: '시행 예약 취소' }));

    expect(
      (await notice()).getByText(/^시행 예약을 취소했습니다\. 초안으로 돌아갔습니다\./),
    ).toBeDefined();
    expect(backend.count(CANCEL)).toBe(1);
  });

  it('없는 버전이면 없는 주소 화면을 보인다', async () => {
    const backend = createBackend({ [ME]: () => json(200, me()) });

    mountApp(backend.client, '/policy-documents/99');

    await heading('페이지를 찾을 수 없습니다');
  });

  it('비교표: 달라진 줄만 보이고, 체크하면 같은 줄도 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      'GET /api/admin/policy-documents/2/comparison': () =>
        json(200, {
          kind: 'PRIVACY_POLICY',
          previous: {
            id: 1,
            version: 1,
            status: 'ARCHIVED',
            effectiveFrom: '2025-01-01T15:00:00Z',
            renderedHtml:
              '<h2>처리 목적</h2><p>문의 응대</p><h2>보유 기간</h2><p>6개월</p><p>빠질 문단</p>',
          },
          target: {
            id: 2,
            version: 2,
            status: 'CURRENT',
            effectiveFrom: '2026-08-01T15:00:00Z',
            renderedHtml:
              '<h2>처리 목적</h2><p>문의 응대</p><h2>보유 기간</h2><p>1년</p><h2>제3자 제공</h2>',
          },
        }),
    });

    mountApp(backend.client, '/policy-documents/2/comparison');
    await heading('개인정보 처리방침 버전 2와 버전 1의 비교');

    expect(screen.getByText(/^달라진 곳이 3곳 있습니다\./)).toBeDefined();
    const table = within(screen.getByRole('table', { name: /^버전 1.*과 버전 2.*의 비교/ }));
    const rows = () =>
      table
        .getAllByRole('row')
        .slice(1)
        .map((row) =>
          within(row)
            .getAllByRole('cell')
            // 좁은 화면에서만 보이는 이름표를 뺀 칸의 글
            .map((cell) => (cell.querySelector('[lang], div') ?? cell).textContent),
        );
    expect(rows()).toEqual([
      ['바뀜', '6개월', '1년'],
      ['삭제됨', '빠질 문단', '없음'],
      ['추가됨', '없음', '제3자 제공'],
    ]);
    fireEvent.click(screen.getByLabelText('달라지지 않은 부분도 보기'));
    expect(rows()).toHaveLength(6);
    expect(rows()[0]).toEqual(['같음', '처리 목적', '처리 목적']);
  });
});

describe('시스템 점검 예정 안내', () => {
  const STATE = 'GET /api/admin/maintenance-schedule';
  const SAVE = 'PUT /api/admin/maintenance-schedule';
  const REMOVE = 'DELETE /api/admin/maintenance-schedule';
  const NOTICE = 'GET /api/public/maintenance-notice';
  const HOUR = 3_600_000;
  const schedule = (overrides: Partial<MaintenanceSchedule> = {}): MaintenanceSchedule => ({
    startsAt: '2026-01-05T17:00:00Z',
    endsAt: '2026-01-05T19:00:00Z',
    reasons: { ko: '서버 운영체제 업데이트' },
    ended: false,
    updatedByName: '김관리',
    updatedAt: '2026-01-01T01:00:00Z',
    version: 0,
    ...overrides,
  });

  it('최고관리자가 한국 시간으로 적은 시작·끝과 내용을 버전과 함께 보내고, 저장하면 다시 불러온다', async () => {
    let current: MaintenanceSchedule | null = null;
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, { schedule: current, leadTimeMinutes: 4320 }),
      [SAVE]: () => {
        current = schedule();
        return json(200, current);
      },
    });

    mountApp(backend.client, '/maintenance-notice');
    await heading('시스템 점검 예정 안내');
    expect(screen.getByText('등록한 시스템 점검 일정이 없습니다.')).toBeDefined();
    expect(screen.getByText(/72시간/)).toBeDefined();
    // 저장 단추 바로 위에 늘 보이는 안내: 알림 영역이 아니고 저장 단추의 설명이다
    const saveNotice = screen
      .getByText('저장해도 사이트가 점검 모드로 변경되지 않습니다.')
      .closest('div');
    expect(saveNotice?.textContent).toContain(
      '운영 담당자가 서버에서 점검 모드를 활성화해야 합니다.',
    );
    expect(saveNotice?.getAttribute('role')).toBeNull();
    expect(saveNotice?.getAttribute('aria-live')).toBeNull();
    expect(screen.getByRole('button', { name: '저장' }).getAttribute('aria-describedby')).toBe(
      saveNotice?.id,
    );
    fireEvent.change(screen.getByLabelText(/^시작 날짜/), { target: { value: '2026-01-06' } });
    fireEvent.change(screen.getByLabelText(/^시작 시각/), { target: { value: '02:00' } });
    fireEvent.change(screen.getByLabelText(/^끝 예정 날짜/), { target: { value: '2026-01-06' } });
    fireEvent.change(screen.getByLabelText(/^끝 예정 시각/), { target: { value: '04:00' } });
    fireEvent.change(screen.getByRole('textbox', { name: /^내용/ }), {
      target: { value: ' 서버 운영체제 업데이트 ' },
    });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(
      await actionDone('시스템 점검 일정을 저장했습니다. 운영 담당자에게 점검 일정을 알려 주세요.'),
    ).toBeDefined();
    expect(backend.bodyOf(SAVE)).toEqual({
      startsAt: '2026-01-05T17:00:00.000Z',
      endsAt: '2026-01-05T19:00:00.000Z',
      reasons: { ko: '서버 운영체제 업데이트' },
      version: null,
    });
    expect(await screen.findByRole('heading', { name: '일정 수정' })).toBeDefined();
    // 끝나지 않았고 시작 72시간 전을 지났다(이 테스트의 시각은 2026-01-05보다 뒤다)
    expect(screen.getByText('안내 중')).toBeDefined();
  });

  it('언어가 둘이면 언어마다 내용을 받고, 서버가 돌려준 언어별 오류를 그 칸에 보인다', async () => {
    let current = schedule();
    let reply = () =>
      problem(400, 'validation', {
        errors: [{ field: 'reasons.en', message: '내용은 한 줄로 입력해 주세요.' }],
      });
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, { schedule: current, leadTimeMinutes: 4320 }),
      [SAVE]: () => reply(),
    });

    mountApp(backend.client, '/maintenance-notice', { locales: ['ko', 'en'] });
    await heading('시스템 점검 예정 안내');
    const korean = screen.getByRole<HTMLInputElement>('textbox', { name: '내용(한국어)' });
    const english = screen.getByRole<HTMLInputElement>('textbox', { name: '내용(영어)' });
    expect(korean.value).toBe('서버 운영체제 업데이트');
    expect(english.value).toBe('');
    expect(screen.getAllByText(/비우면 그 언어 화면에는 일시만 표시됩니다\./)).toHaveLength(2);
    fireEvent.change(english, { target: { value: 'Server update' } });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    await waitFor(() => {
      expect(document.activeElement).toBe(english);
    });
    expect(screen.getAllByText('내용은 한 줄로 입력해 주세요.').length).toBeGreaterThan(0);
    expect(backend.bodyOf(SAVE)).toMatchObject({
      reasons: { ko: '서버 운영체제 업데이트', en: 'Server update' },
    });

    reply = () => {
      current = schedule({ version: 1, reasons: { en: 'Server update' } });
      return json(200, current);
    };
    fireEvent.change(korean, { target: { value: ' ' } });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await actionDone('시스템 점검 일정을 저장했습니다. 운영 담당자에게 점검 일정을 알려 주세요.');
    // 비운 언어는 보내지 않는다
    expect(backend.bodyOf(SAVE)).toMatchObject({ reasons: { en: 'Server update' } });
    expect(screen.getByText('Server update').getAttribute('lang')).toBe('en');
  });

  it('끝 예정이 시작보다 앞이면 보내지 않고 끝 예정 날짜 칸으로 간다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, { schedule: null, leadTimeMinutes: 4320 }),
    });

    mountApp(backend.client, '/maintenance-notice');
    await heading('시스템 점검 예정 안내');
    fireEvent.change(screen.getByLabelText(/^시작 날짜/), { target: { value: '2026-01-06' } });
    fireEvent.change(screen.getByLabelText(/^시작 시각/), { target: { value: '04:00' } });
    fireEvent.change(screen.getByLabelText(/^끝 예정 날짜/), { target: { value: '2026-01-06' } });
    fireEvent.change(screen.getByLabelText(/^끝 예정 시각/), { target: { value: '02:00' } });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(
      (await screen.findAllByText('끝 예정 시각은 시작 시각보다 뒤여야 합니다.')).length,
    ).toBeGreaterThan(0);
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByLabelText(/^끝 예정 날짜/));
    });
    expect(backend.count(SAVE)).toBe(0);
  });

  it('다른 관리자가 먼저 고쳤으면(409) 알리고, 손대지 않은 폼은 지금 일정으로 다시 채운다', async () => {
    let current = schedule({ version: 0 });
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, { schedule: current, leadTimeMinutes: 4320 }),
      [SAVE]: () => {
        current = schedule({ version: 1, reasons: { ko: '다른 관리자가 고친 내용' } });
        return problem(409, 'conflict', { detail: '다른 관리자가 먼저 바꿨습니다.' });
      },
    });

    mountApp(backend.client, '/maintenance-notice');
    await heading('시스템 점검 예정 안내');
    expect(
      await screen.findByDisplayValue<HTMLInputElement>('서버 운영체제 업데이트'),
    ).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(
      await screen.findByText(
        /^저장하지 못했습니다: 다른 관리자가 먼저 바꿨습니다\. 최신 내용을 다시 불러왔습니다\./,
        { selector: '[data-kasl-action-status="failed"] *' },
      ),
    ).toBeDefined();
    expect(backend.bodyOf(SAVE)).toMatchObject({ version: 0 });
    expect(await screen.findByDisplayValue('다른 관리자가 고친 내용')).toBeDefined();
  });

  it('쓰던 내용은 다시 받기와 409에서 그대로 남고, [최신 내용 다시 불러오기]를 누를 때만 지금 일정으로 바뀐다', async () => {
    let current = schedule({ version: 0 });
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, { schedule: current, leadTimeMinutes: 4320 }),
      [SAVE]: () => problem(409, 'conflict', { detail: '다른 관리자가 먼저 바꿨습니다.' }),
    });
    mountApp(backend.client, '/maintenance-notice');
    await heading('시스템 점검 예정 안내');
    const reason = () => screen.getByRole<HTMLInputElement>('textbox', { name: /^내용/ });
    fireEvent.change(reason(), { target: { value: '쓰던 내용' } });

    // 창으로 돌아와 다시 받은 사이에 다른 관리자가 바꿨다
    current = schedule({ version: 1, reasons: { ko: '다른 관리자가 고친 내용' } });
    act(() => {
      focusManager.setFocused(false);
      focusManager.setFocused(true);
    });
    onTestFinished(() => {
      focusManager.setFocused(undefined);
    });
    const reload = await screen.findByRole('button', { name: '최신 내용 다시 불러오기' });
    expect(reason().value).toBe('쓰던 내용');

    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    expect(
      await screen.findByText(/^저장하지 못했습니다: 다른 관리자가 먼저 바꿨습니다\./, {
        selector: '[data-kasl-action-status="failed"] *',
      }),
    ).toBeDefined();
    expect(backend.bodyOf(SAVE)).toMatchObject({ version: 0, reasons: { ko: '쓰던 내용' } });
    expect(reason().value).toBe('쓰던 내용');

    fireEvent.click(reload);
    await waitFor(() => {
      expect(reason().value).toBe('다른 관리자가 고친 내용');
    });
  });

  it('지우기는 확인을 거친다', async () => {
    let current: MaintenanceSchedule | null = schedule();
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, { schedule: current, leadTimeMinutes: 4320 }),
      [REMOVE]: () => {
        current = null;
        return empty(204);
      },
    });

    mountApp(backend.client, '/maintenance-notice');
    await heading('시스템 점검 예정 안내');
    fireEvent.click(await screen.findByRole('button', { name: '일정 삭제' }));
    const dialog = await screen.findByRole('alertdialog');
    expect(backend.count(REMOVE)).toBe(0);
    fireEvent.click(within(dialog).getByRole('button', { name: '일정 삭제' }));

    expect((await notice()).getByText('시스템 점검 일정을 삭제했습니다.')).toBeDefined();
    expect(await screen.findByText('등록한 시스템 점검 일정이 없습니다.')).toBeDefined();
    expect(backend.count(REMOVE)).toBe(1);
  });

  it('안내 기간이면 관리자 화면의 머리글 아래에 이름 붙은 영역으로 보이고, 알림 영역으로 읽지 않는다', async () => {
    const startsAt = new Date(Date.now() + 2 * HOUR).toISOString();
    const endsAt = new Date(Date.now() + 4 * HOUR).toISOString();
    const backend = createBackend({
      [ME]: () => json(200, redirectAdmin(['VIEW'])),
      [NOTICE]: () => json(200, { notice: { startsAt, endsAt, reason: '정기 점검' } }),
    });

    mountApp(backend.client, '/');
    const region = await screen.findByRole('region', { name: '시스템 점검 안내' });
    expect(region.textContent).toContain('시스템 점검 예정:');
    expect(region.textContent).toContain('정기 점검');
    expect(region.getAttribute('aria-live')).toBeNull();
    expect(region.closest('[aria-live]')).toBeNull();
  });

  it('최고관리자가 아니면 메뉴에 없고, 주소로 들어와도 접근 권한 없음이다', async () => {
    const backend = createBackend({ [ME]: () => json(200, redirectAdmin(['VIEW'])) });

    mountApp(backend.client, '/maintenance-notice');

    await heading('접근 권한이 없습니다');
    expect(backend.count(STATE)).toBe(0);
  });
});

describe('사업자 정보', () => {
  const STATE = 'GET /api/admin/business-info';
  const SAVE = 'PUT /api/admin/business-info';
  const empty: BusinessInfoView = {
    tradeName: '데모재단',
    representative: '',
    address: '',
    complaintAddress: '',
    phone: '',
    email: '',
    registrationNumber: '',
    mailOrderReport: null,
    mailOrderNumber: '',
    mailOrderAgency: '',
    hostingProvider: '견본호스팅',
    purchaseSafety: null,
    purchaseSafetyProvider: '',
    purchaseSafetyRegistration: '',
    purchaseSafetyUrl: '',
    sellsGoods: true,
    changeReportDays: 15,
    state: 'MISSING',
    version: 'v1',
  };
  const seller = () => me({ superAdminFeatures: [{ key: 'business-info', label: '사업자 정보' }] });
  const field = (name: RegExp) => screen.getByRole<HTMLInputElement>('textbox', { name });

  it('칸마다 어디에서 확인하는지를 칸의 설명으로 알리고, 상호는 묻지 않고 변경하는 화면을 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, seller()),
      [STATE]: () => json(200, empty),
    });

    mountApp(backend.client, '/business-info');
    await heading('사업자 정보');

    expect(screen.getByText('데모재단')).toBeDefined();
    expect(screen.queryByRole('textbox', { name: /^상호/ })).toBeNull();
    expect(screen.getByRole('link', { name: '개인정보처리자 이름 변경' })).toBeDefined();
    expect(field(/^호스팅서비스 제공자의 상호/).value).toBe('견본호스팅');
    for (const input of screen.getAllByRole('textbox')) {
      const described = (input.getAttribute('aria-describedby') ?? '')
        .split(' ')
        .map((id) => document.getElementById(id)?.textContent ?? '')
        .join('');
      expect(described).toMatch(/확인합니다|번호입니다|입력합니다|업체의 상호입니다/);
    }
    expect(document.body.textContent).not.toContain('KASL');
  });

  it('입력한 내용이 있으면 저장하지 않고 떠나기 전에 묻고, 저장한 뒤에는 묻지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, seller()),
      [STATE]: () => json(200, empty),
      'PUT /api/admin/business-info': () => json(200, { ...empty, version: 1 }),
    });
    mountApp(backend.client, '/business-info');
    await heading('사업자 정보');
    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(field(/^호스팅서비스 제공자의 상호/), { target: { value: '새호스팅' } });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(asksBeforeUnload()).toBe(false);
    });
  });

  it('신고와 구매안전서비스는 선택에 딸린 칸만 보이고, 배송하는 물건을 팔지 않으면 구매안전서비스를 묻지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, seller()),
      [STATE]: () => json(200, empty),
    });
    mountApp(backend.client, '/business-info');
    await heading('사업자 정보');
    expect(screen.queryByRole('textbox', { name: /^통신판매업 신고번호/ })).toBeNull();

    fireEvent.click(screen.getByRole('radio', { name: /^신고했습니다/ }));
    expect(field(/^통신판매업 신고번호/)).toBeDefined();
    expect(field(/^신고를 받은 기관/)).toBeDefined();
    expect(screen.getByText(/변경된 날부터 15일 안에/)).toBeDefined();
    fireEvent.click(screen.getByRole('radio', { name: /^소비자피해보상보험/ }));
    expect(field(/^구매안전서비스 제공 사업자/)).toBeDefined();
    expect(screen.queryByRole('textbox', { name: /^제공 사업자의 전자금융업/ })).toBeNull();
    fireEvent.click(screen.getByRole('radio', { name: /^결제대금예치/ }));
    expect(field(/^제공 사업자의 전자금융업/)).toBeDefined();

    unmountAll();
    cleanup();
    const digital = createBackend({
      [ME]: () => json(200, seller()),
      [STATE]: () => json(200, { ...empty, sellsGoods: false }),
    });
    mountApp(digital.client, '/business-info');
    await heading('사업자 정보');
    expect(screen.queryByRole('radio', { name: /^결제대금예치/ })).toBeNull();
  });

  it('서버가 빠진 칸을 알리면 화면의 첫 칸으로 초점을 옮기고 칸마다 글로 알린다', async () => {
    const message = '꼭 표시해야 하는 정보입니다.';
    const backend = createBackend({
      [ME]: () => json(200, seller()),
      [STATE]: () => json(200, empty),
      [SAVE]: () =>
        problem(400, 'validation', {
          errors: [
            { field: 'phone', message },
            { field: 'representative', message },
          ],
        }),
    });
    mountApp(backend.client, '/business-info');
    await heading('사업자 정보');

    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    await waitFor(() => {
      expect(document.activeElement).toBe(field(/^대표자 성명/));
    });
    expect(field(/^대표자 성명/).getAttribute('aria-invalid')).toBe('true');
    expect(field(/^전화번호/).getAttribute('aria-invalid')).toBe('true');
    expect(field(/^영업소 주소/).getAttribute('aria-invalid')).not.toBe('true');
    expect(backend.bodyOf(SAVE)).toMatchObject({
      hostingProvider: '견본호스팅',
      mailOrderReport: null,
      version: 'v1',
    });
  });
});

describe('운영 주체의 법적 성격', () => {
  const STATE = 'GET /api/admin/legal-profile';
  const view = (overrides: Partial<LegalProfileView> = {}): LegalProfileView => ({
    organizationType: 'NONPROFIT',
    childProtectionFacilities: ['SCHOOL'],
    sensitiveMembership: 'YES',
    telecomBusiness: 'NO',
    damageGuarantee: 'REQUIRED',
    ciso: 'REPORT',
    preventiveMeasureOperator: 'NO',
    notices: {
      provider: false,
      providerAnswersConflict: null,
      childProtectionReporter: true,
      sensitive: true,
      communicationsSecrecyBasis: false,
      damageGuaranteeDuty: true,
      cisoDuty: true,
      preventiveMeasureDuty: false,
      illegalFilmingReview: false,
    },
    sales: null,
    ...overrides,
  });
  /** 맨 위의 "질문과 현재 답변" 표 */
  const answerTable = () => screen.getByRole('table', { name: '질문과 현재 답변' });

  it('질문마다 지금 답, 왜 묻는지, 바뀌는 것을 보이고 개발 이야기와 고칠 칸은 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, view()),
    });

    mountApp(backend.client, '/legal-profile');
    await heading('운영 주체의 법적 성격');

    // 맨 위에 일곱 질문의 현재 답을 한 표로 보이고, 질문마다의 설명은 접어 둔다
    expect(within(answerTable()).getAllByRole('row')).toHaveLength(8);
    const explains = document.querySelectorAll<HTMLDetailsElement>('[data-kasl-legal-explain]');
    expect(explains).toHaveLength(7);
    expect([...explains].every((details) => !details.open)).toBe(true);
    expect(screen.getAllByRole('heading', { name: '왜 묻나요?' })).toHaveLength(7);
    expect(screen.getAllByRole('heading', { name: '이 답변으로 변경되는 것' })).toHaveLength(7);
    expect(screen.queryByRole('heading', { name: '개발에 미치는 것' })).toBeNull();
    expect(screen.queryByText(/IdentityVerifier|kasl\.legal/)).toBeNull();
    expect(screen.getByRole('table', { name: '판단 예시' })).toBeDefined();
    expect(
      screen.getByText(/운영 주체의 성격이 변경되었으면 사이트 개발자에게 알려 주세요/),
    ).toBeDefined();
    expect(screen.queryByRole('radio')).toBeNull();
    expect(screen.queryByRole('checkbox')).toBeNull();
    expect(screen.queryByRole('button', { name: /저장/ })).toBeNull();
  });

  it('물건이나 유료 서비스를 팔지 않는 사이트에는 판매에 관한 글이 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, view()),
    });

    mountApp(backend.client, '/legal-profile');
    await heading('운영 주체의 법적 성격');

    expect(screen.queryByRole('region', { name: '물건이나 유료 서비스의 판매' })).toBeNull();
    expect(document.body.textContent).not.toMatch(/판매하는 것|주문할 수 있는 사람/);
  });

  it('파는 사이트에는 개발자가 선언한 판매 내용을 보이고, 비영리 단체이면 전자상거래법이 적용된다고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () =>
        json(
          200,
          view({
            sales: {
              kinds: ['GOODS', 'SERVICE'],
              guestBuyers: true,
              recurring: 'PRORATED_REFUND',
              nonprofit: true,
            },
          }),
        ),
    });

    mountApp(backend.client, '/legal-profile');
    await heading('운영 주체의 법적 성격');

    const sales = within(screen.getByRole('region', { name: '물건이나 유료 서비스의 판매' }));
    expect(sales.getByText('배송하는 물건, 용역·이용권')).toBeDefined();
    expect(sales.getByText('가입하지 않은 사람도 주문할 수 있습니다')).toBeDefined();
    expect(sales.getByText(/이용이 바로 끝나고 이용하지 않은 만큼 환급합니다/)).toBeDefined();
    expect(sales.getByText(/비영리 단체도 판매를 업으로 하면/)).toBeDefined();
    expect(sales.queryByRole('textbox')).toBeNull();
  });

  it('정기 결제를 해지하는 두 방법이 있는 사이트에는 두 방법을 모두 적는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () =>
        json(
          200,
          view({
            sales: {
              kinds: ['SERVICE'],
              guestBuyers: false,
              recurring: 'PERIOD_END_OR_REFUND',
              nonprofit: false,
            },
          }),
        ),
    });

    mountApp(backend.client, '/legal-profile');
    await heading('운영 주체의 법적 성격');

    const sales = within(screen.getByRole('region', { name: '물건이나 유료 서비스의 판매' }));
    expect(
      sales.getByText(
        /결제한 기간이 끝날 때까지 이용하고 환급받지 않거나, 구매자가 원하면 이용이 바로 끝나고/,
      ),
    ).toBeDefined();
  });

  it('질문 4~6은 어떤 답인지 고르는 기준을 보이고, 질문 4는 법령에 분명한 기준이 없는 경우를 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, view()),
    });

    mountApp(backend.client, '/legal-profile');
    await heading('운영 주체의 법적 성격');

    const telecom = within(screen.getByRole('region', { name: '4. 부가통신사업자인가요?' }));
    expect(telecom.getByText(/자본금이 1억원 이하면 신고한 것으로 봅니다/)).toBeDefined();
    expect(telecom.getByText(/사업으로 하지 않으면 "아니요"입니다/)).toBeDefined();
    // 신고해야 하는 경우에는 어디에 어떻게 신고하는지를 링크와 함께 보인다
    const site = '과학기술정보통신부 전자민원센터(emsit.go.kr) (새 창)';
    expect(telecom.getByRole('link', { name: site }).getAttribute('href')).toBe(
      'https://www.emsit.go.kr',
    );
    const applied = within(screen.getByRole('region', { name: '현재 답변으로 적용되는 것' }));
    expect(applied.getAllByRole('link', { name: site })).toHaveLength(1);
    expect(applied.getByText(/정보보호 최고책임자 지정 신고/)).toBeDefined();
    expect(telecom.getByText(/법령에 분명한 기준이 없습니다/)).toBeDefined();
    expect(screen.getByText(/면제가 아니고 두 요건을 모두 갖추면 "대상"/)).toBeDefined();
    expect(
      screen.getByText(/자본금이 1억원 이하이거나 소기업이면 "지정만\(신고 면제\)"입니다/),
    ).toBeDefined();
    // 답은 늘 있다: "모름"과 확인을 부탁하는 안내가 없다
    expect(document.body.textContent).not.toContain('모름');
  });

  it('질문 4가 아니요이면 접속 기록을 93일 고정이 아니라 정한 날수와 보안 사고 대응 사유로 기재한다고 안내한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, view()),
    });

    mountApp(backend.client, '/legal-profile');
    await heading('운영 주체의 법적 성격');

    const telecom = within(screen.getByRole('region', { name: '4. 부가통신사업자인가요?' }));
    expect(
      telecom.getByText(/"예"이면 통신비밀보호법의 3개월 보관 의무에 따라 93일로 고정/),
    ).toBeDefined();
    expect(telecom.getByText(/사이트를 만들 때 정한 날수\(권장 93일\)/)).toBeDefined();
    expect(telecom.queryByText(/수사기관/)).toBeNull();
    const applied = within(screen.getByRole('region', { name: '현재 답변으로 적용되는 것' }));
    expect(
      applied.getByText(/보안 사고의 원인 확인과 부정 이용 대응에 필요한 기간 동안 보관한다고/),
    ).toBeDefined();
    expect(applied.queryByText(/3개월\(93일\)/)).toBeNull();
  });

  it('질문 7은 사전조치의무사업자의 판단 기준과 시작 검사로 지키는 의무, 이 사이트에 없는 의무를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () =>
        json(
          200,
          view({
            telecomBusiness: 'YES',
            preventiveMeasureOperator: 'YES',
            notices: { ...view().notices, preventiveMeasureDuty: true },
          }),
        ),
    });

    mountApp(backend.client, '/legal-profile');
    await heading('운영 주체의 법적 성격');

    const preventive = within(screen.getByRole('region', { name: '7. 사전조치의무사업자인가요?' }));
    expect(preventive.getByText('예')).toBeDefined();
    expect(preventive.getByText(/하루 평균 이용자가 10만 명 이상/)).toBeDefined();
    // 특수한 유형의 온라인서비스는 규모를 보지 않는다(시행령 제30조의6 ① 1호)
    expect(preventive.getByText(/매출과 이용자 수에 관계없이 "예"입니다/)).toBeDefined();
    // 신고가 아니라 등록 대상이므로 질문 4도 "예"여야 질문 7을 건너뛰지 않는다
    const telecom = within(screen.getByRole('region', { name: '4. 부가통신사업자인가요?' }));
    expect(telecom.getByText(/신고가 아니라 등록을 해야 합니다/)).toBeDefined();
    expect(
      preventive.getByText(
        /처리 결과를 3년 동안 보관합니다\(「불법촬영물등 유통방지를 위한 기술적·관리적 조치 기준」 제5조 ④\)/,
      ),
    ).toBeDefined();
    expect(preventive.getByText(/사전 안내를 비활성화할 수 없습니다/)).toBeDefined();
    expect(preventive.getByText(/이 사이트에 없습니다/)).toBeDefined();
    const applied = within(screen.getByRole('region', { name: '현재 답변으로 적용되는 것' }));
    expect(
      applied.getByText(/사전조치의무사업자라 불법촬영물등 신고의 기록을 적어도 3년 동안 보관하고/),
    ).toBeDefined();
  });

  it('질문 5·6은 판단 기준과 면제를 보이고, 대상이면 의무를 안내한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, view()),
    });

    mountApp(backend.client, '/legal-profile');
    await heading('운영 주체의 법적 성격');

    const damage = within(
      screen.getByRole('region', {
        name: '5. 손해배상책임 보장(보험·공제 가입이나 준비금 적립)의 대상인가요?',
      }),
    );
    expect(damage.getByText(/매출액이 10억원 이상/)).toBeDefined();
    expect(damage.getByText(/「비영리민간단체 지원법」 제4조에 따라 등록한 단체/)).toBeDefined();
    const amounts = within(damage.getByRole('table', { name: /최저가입금액/ }));
    expect(amounts.getByRole('rowheader', { name: '100만 명 이상' })).toBeDefined();
    expect(amounts.getByText('10억원')).toBeDefined();
    const ciso = within(
      screen.getByRole('region', { name: '6. 정보보호 최고책임자를 지정·신고해야 하나요?' }),
    );
    expect(
      ciso.getByText(/개인정보 처리방침을 공개해야 하는 중기업은 신고 면제가 아닙니다/),
    ).toBeDefined();
    expect(ciso.getByText(/6개월 안에 지정신고서를 제출합니다/)).toBeDefined();
    expect(ciso.getByText('정보보호 현황과 주요 사항의 이사회 보고')).toBeDefined();
    expect(ciso.getByText(/정보보호위원회를 설치·운영해야 합니다/)).toBeDefined();
    expect(ciso.getByText(/과태료 조항은 없습니다/)).toBeDefined();
    const applied = within(screen.getByRole('region', { name: '현재 답변으로 적용되는 것' }));
    expect(applied.getByText(/보험·공제에 가입하거나 준비금을 적립해야 합니다/)).toBeDefined();
    expect(
      applied.getByText(/정보보호 최고책임자를 지정하고, 신고 의무가 생긴 날부터/),
    ).toBeDefined();
  });

  it('대상이라고 답한 의무를 했는지 의무마다 따로 기록하고, 아직이면 어디에서 신고하는지와 대상이 아닐 때 할 일을 안내한다', async () => {
    const DUTIES = 'GET /api/admin/legal-profile/scale-duties';
    const SAVE = 'POST /api/admin/legal-profile/scale-duties';
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, view()),
      [DUTIES]: () =>
        json(200, [
          {
            duty: 'DAMAGE_GUARANTEE',
            last: {
              id: 1,
              recordedAt: '2025-11-20T01:00:00Z',
              duty: 'DAMAGE_GUARANTEE',
              status: 'DONE',
              checkedOn: '2025-11-20',
              recordedByName: '김관리',
              recordedByRole: '최고관리자',
            },
          },
          { duty: 'CISO', last: null },
        ]),
      [SAVE]: () => json(201, { id: 2 }),
    });

    mountApp(backend.client, '/legal-profile');
    await heading('운영 주체의 법적 성격');
    const records = within(await screen.findByRole('region', { name: '의무를 이행한 기록' }));
    expect(records.getByText(/마지막 기록: .*"조치했음" \(김관리\)/)).toBeDefined();
    expect(records.getByText('보관 중인 기록이 없습니다.')).toBeDefined();
    for (const radio of records.getAllByRole('radio')) {
      expect(radio).toHaveProperty('checked', false);
    }

    const ciso = within(records.getByRole('radiogroup', { name: /정보보호 최고책임자/ }));
    const save = records.getByRole('button', { name: '정보보호 최고책임자 기록 저장' });
    fireEvent.click(save);
    expect(document.activeElement).toBe(ciso.getAllByRole('radio')[0]);
    expect(backend.count(SAVE)).toBe(0);
    expect(records.queryByText('대상이 아니라고 판단했다면')).toBeNull();

    fireEvent.click(ciso.getByRole('radio', { name: /^아직 하지 않음/ }));
    // 어디에서 신고하는지 그 자리에서 안내한다
    expect(
      records
        .getByRole('link', { name: '과학기술정보통신부 전자민원센터(emsit.go.kr) (새 창)' })
        .getAttribute('href'),
    ).toBe('https://www.emsit.go.kr');
    expect(records.getByText('대상이 아니라고 판단했다면')).toBeDefined();
    expect(records.getByText(/질문 6의 답변을 "지정만\(신고 면제\)"이나/)).toBeDefined();
    fireEvent.click(save);
    await waitFor(() => {
      expect(backend.bodyOf(SAVE)).toEqual({ duty: 'CISO', status: 'NOT_YET' });
    });
  });

  it('대상인 의무가 없으면 기록 구역이 없고, 규모가 커지면 더 생기는 의무는 접어 둔다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, view()),
      'GET /api/admin/legal-profile/scale-duties': () => json(200, []),
    });

    mountApp(backend.client, '/legal-profile');
    await heading('운영 주체의 법적 성격');
    const summary = await screen.findByText('규모가 커지면 더 생기는 의무');
    const guide = summary.closest('details') as HTMLDetailsElement;
    expect(guide.open).toBe(false);
    await waitFor(() => {
      expect(backend.count('GET /api/admin/legal-profile/scale-duties')).toBe(1);
    });
    expect(screen.queryByText('의무를 이행한 기록')).toBeNull();
    guide.open = true;
    for (const title of [
      '개인정보를 이용하거나 제공한 내역을 정보주체에게 알릴 의무',
      '개인정보 보호책임자의 지정 절차와 신고',
      '개인정보 전송 요구',
      '청소년 보호 책임자 지정',
      '정보보호 관리체계(ISMS) 인증',
      '개인정보를 다루는 컴퓨터의 인터넷망 차단',
      '약관을 변경할 때 이용자에게 직접 알려야 하는 업종',
    ]) {
      expect(within(guide).getByRole('heading', { name: title })).toBeDefined();
    }
    expect(
      within(guide)
        .getByRole('link', { name: '개인정보 이용·제공 내역 통지 화면으로' })
        .getAttribute('href'),
    ).toMatch(/\/privacy\/usage-notices$/);
  });

  it('질문 6은 처리방침 공개 의무의 원문과 소기업·중기업 판단 방법을, 질문 5는 면제의 범위를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, view()),
    });

    mountApp(backend.client, '/legal-profile');
    await heading('운영 주체의 법적 성격');

    const damage = within(
      screen.getByRole('region', {
        name: '5. 손해배상책임 보장(보험·공제 가입이나 준비금 적립)의 대상인가요?',
      }),
    );
    expect(damage.getByText(/면제는 위 네 가지뿐입니다/)).toBeDefined();
    expect(damage.getByText(/소기업·중기업이나 업종과 관계없이/)).toBeDefined();

    const ciso = within(
      screen.getByRole('region', { name: '6. 정보보호 최고책임자를 지정·신고해야 하나요?' }),
    );
    // 처리방침: 망법 시행령 다목 3)과 보호법 제30조 ①·②, 제2조 5호를 원문으로
    const policy = within(ciso.getByRole('region', { name: '중기업과 개인정보 처리방침(원문)' }));
    expect(policy.getByText(/개인정보 처리방침을 공개해야 하는 개인정보처리자$/)).toBeDefined();
    expect(
      policy.getByText(/^② 개인정보처리자가 개인정보 처리방침을 수립하거나 변경하는/),
    ).toBeDefined();
    expect(policy.getByText(/"개인정보처리자"란 업무를 목적으로/)).toBeDefined();
    expect(
      policy.getByText(
        /중기업은 정보통신망법 시행령 제36조의7 ① 1호 다목 3\)에 해당해 신고 면제가 아닙니다/,
      ),
    ).toBeDefined();

    // 소기업·중기업 판단: 접혀 있고, 펼치면 기준·표·빈틈이 보인다
    const summary = ciso.getByText(
      '소기업·중기업인지 판단하는 방법(중소기업기본법 제2조, 같은 법 시행령)',
    );
    const details = summary.closest('details');
    expect(details?.open).toBe(false);
    fireEvent.click(summary);
    await waitFor(() => {
      expect(details?.open).toBe(true);
    });
    const guide = within(details as HTMLElement);
    expect(guide.getByText(/자산총액이 5천억원 미만이어야 합니다/)).toBeDefined();
    const table = within(guide.getByRole('table', { name: /주된 업종별 평균매출액등 기준/ }));
    const information = table.getByRole('row', { name: /정보통신업 \(J\)/ });
    expect(within(information).getByText('1,000억원')).toBeDefined();
    expect(within(information).getByText('50억원')).toBeDefined();
    expect(table.getByRole('rowheader', { name: /\(S\(S94 제외\)\)$/ })).toBeDefined();
    expect(table.getAllByRole('row')).toHaveLength(45);
    expect(guide.getByText(/법령에 정함이 없습니다/)).toBeDefined();
    expect(
      guide.getByText(/"지정·신고"와 "지정만" 가운데 선택해 사이트 개발자에게 알리고/),
    ).toBeDefined();
  });

  it('질문 6이 지정만이면 신고하지 않을 때 대표자가 맡는다고만 안내한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () =>
        json(
          200,
          view({
            damageGuarantee: 'EXEMPT',
            ciso: 'DESIGNATE',
            notices: { ...view().notices, damageGuaranteeDuty: false, cisoDuty: false },
          }),
        ),
    });

    mountApp(backend.client, '/legal-profile');
    await heading('운영 주체의 법적 성격');

    expect(within(answerTable()).getByText('면제 대상')).toBeDefined();
    expect(within(answerTable()).getByText('지정만(신고 면제)')).toBeDefined();
    const applied = within(screen.getByRole('region', { name: '현재 답변으로 적용되는 것' }));
    expect(applied.getByText(/대상이 아니라고 답했습니다/)).toBeDefined();
    expect(
      applied.getByText(/사업주나 대표자를 정보보호 최고책임자로 지정한 것으로 봅니다/),
    ).toBeDefined();
    expect(applied.queryByText(/6개월 안에/)).toBeNull();
  });

  it('질문 1의 왜 묻나요에 공공기관의 범위를 원문으로 보이고 사이트가 판정하지 않는다고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, view()),
    });

    mountApp(backend.client, '/legal-profile');
    await heading('운영 주체의 법적 성격');

    const type = within(screen.getByRole('region', { name: '1. 운영 주체의 종류' }));
    expect(
      type.getByText(/이 사이트가 판정하지 않으니 원문을 보고 직접 판단해 주세요/),
    ).toBeDefined();
    expect(type.getByText(/「공공기록물 관리에 관한 법률 시행령」 제3조/)).toBeDefined();
    expect(type.getByText(/^5\. 「유아교육법」/)).toBeDefined();
    // 법령 원문은 접어 두고, 원문을 보고 판단하라는 안내는 늘 보인다
    const original = type
      .getByText(/「공공기록물 관리에 관한 법률 시행령」 제3조/)
      .closest('details');
    expect(original).not.toBeNull();
    expect(original?.open).toBe(false);
    expect(within(original as HTMLElement).getByText('법령 원문 보기')).toBeDefined();
    expect(
      type
        .getByText(/이 사이트가 판정하지 않으니 원문을 보고 직접 판단해 주세요/)
        .closest('[data-kasl-legal-original]'),
    ).toBeNull();
  });

  it('답한 질문에는 그 답과 바뀌는 것을 항목으로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () =>
        json(
          200,
          view({
            organizationType: 'COMMERCIAL',
            childProtectionFacilities: [],
            sensitiveMembership: 'NO',
            telecomBusiness: 'NO',
            damageGuarantee: 'BELOW',
            ciso: 'NOT_PROVIDER',
            preventiveMeasureOperator: 'NO',
            notices: {
              ...view().notices,
              provider: true,
              providerAnswersConflict: null,
              childProtectionReporter: false,
              damageGuaranteeDuty: false,
              cisoDuty: false,
            },
          }),
        ),
    });

    mountApp(backend.client, '/legal-profile');
    await heading('운영 주체의 법적 성격');

    const type = within(screen.getByRole('region', { name: '1. 운영 주체의 종류' }));
    expect(type.getByText('영리')).toBeDefined();
    expect(type.getByText(/^침해사고 신고와 임시조치: 영리면/)).toBeDefined();
    expect(
      type.getByText(
        /^공공기관·학교: 지원 대상이 아니어서 이 답변으로는 사이트가 시작하지 않습니다/,
      ),
    ).toBeDefined();
    expect(within(answerTable()).getByText('해당 없음')).toBeDefined();
  });
});

describe('웹 접근성 인증마크', () => {
  const STATE = 'GET /api/admin/accessibility-mark';
  const SAVE = 'PUT /api/admin/accessibility-mark';
  const REMOVE = 'DELETE /api/admin/accessibility-mark';
  const LIMITS = {
    alertDaysBefore: 60,
    maxCertifierLength: 100,
    maxScopeLength: 300,
  };
  const mark = (overrides: Partial<AccessibilityMark> = {}): AccessibilityMark => ({
    certifier: '한국정보접근성인증평가원',
    certifiedOn: '2026-03-02',
    expiresOn: '2027-03-01',
    scope: 'https://www.example.or.kr',
    image: {
      fileId: 'f_mark',
      altState: 'DESCRIBED',
      alt: '웹 접근성 품질인증 마크 (인증기관 한국정보접근성인증평가원, 유효기간 2027-03-01까지)',
      longDescription: '',
      focalPoint: null,
    },
    altText: '웹 접근성 품질인증 마크 (인증기관 한국정보접근성인증평가원, 유효기간 2027-03-01까지)',
    status: 'EXPIRING',
    daysLeft: 30,
    updatedByName: '김관리',
    updatedAt: '2026-03-02T01:00:00Z',
    version: 0,
    ...overrides,
  });

  it('기본 만료일은 1년 뒤 같은 날의 전날이고, 그날이 없으면(2월 29일) 그달의 마지막 날이다', () => {
    expect(defaultExpiresOn('2026-03-02')).toBe('2027-03-01');
    expect(defaultExpiresOn('2026-01-01')).toBe('2026-12-31');
    expect(defaultExpiresOn('2024-02-29')).toBe('2025-02-28');
    expect(defaultExpiresOn('2023-03-01')).toBe('2024-02-29');
    expect(defaultExpiresOn('')).toBe('');
    expect(defaultExpiresOn('2026-02-30')).toBe('');
  });

  it('처음에는 인증기관을 비워 두고 예만 보이며, 인증일을 적으면 만료일을 채운다. 마크 파일이 없으면 보내지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, { mark: null, ...LIMITS }),
      'GET /api/admin/image-slots': () =>
        json(200, {
          available: true,
          limits: {
            maxBytes: 25_000_000,
            jpegPixels: 60_000_000,
            progressiveJpegPixels: 20_000_000,
            pngPixels: 40_000_000,
          },
          slots: [
            {
              name: 'logo',
              displayWidth: 240,
              storeWidth: 480,
              storeHeight: null,
              maxHeight: null,
              rule: 'FREE',
              aspect: null,
            },
          ],
        }),
    });

    mountApp(backend.client, '/accessibility-mark');
    await heading('웹 접근성 인증마크');
    expect(screen.getByText('인증을 받은 사이트만 마크를 붙일 수 있습니다')).toBeDefined();
    // 마크 파일도 다른 칸처럼 필수를 글로 적는다
    expect(await screen.findByRole('group', { name: '인증마크 파일(필수)' })).toBeDefined();
    expect(
      screen.getByText(/마크 이미지 아래쪽에는 인증기관과 유효기간이 적혀 있습니다/),
    ).toBeDefined();
    const certifier = screen.getByRole<HTMLInputElement>('textbox', { name: /^인증기관/ });
    expect(certifier.value).toBe('');
    // 칸 안의 흐린 안내 글은 쓰지 않고, 예시는 칸에 연결된 보이는 설명 글에 있다 (접근성 디자인 규칙 21)
    expect(certifier.hasAttribute('placeholder')).toBe(false);
    const describedBy = certifier.getAttribute('aria-describedby') ?? '';
    expect(
      describedBy
        .split(' ')
        .map((id) => document.getElementById(id)?.textContent ?? '')
        .join(' '),
    ).toMatch(/마크에 적힌 이름 그대로 입력합니다\(예: 한국정보접근성인증평가원\)/);
    fireEvent.change(screen.getByLabelText(/^인증일/, { selector: 'input, textarea' }), {
      target: { value: '2026-03-02' },
    });
    expect(
      screen.getByLabelText<HTMLInputElement>(/^만료일/, { selector: 'input, textarea' }).value,
    ).toBe('2027-03-01');
    fireEvent.change(screen.getByRole('textbox', { name: /^인증 범위/ }), {
      target: { value: 'https://www.example.or.kr' },
    });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(
      (await screen.findAllByText('인증기관이 발급한 마크 파일을 업로드해 주세요.')).length,
    ).toBeGreaterThan(0);
    expect(backend.count(SAVE)).toBe(0);
  });

  it('등록된 인증의 상태와 대체 텍스트를 보이고, 고쳐 저장하면 버전과 파일을 함께 보낸다', async () => {
    let current = mark();
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, { mark: current, ...LIMITS }),
      [SAVE]: () => {
        current = mark({ version: 1, scope: 'https://www.example.or.kr (국문)' });
        return json(200, current);
      },
    });

    mountApp(backend.client, '/accessibility-mark');
    await heading('웹 접근성 인증마크');
    expect(await screen.findByText('만료 임박')).toBeDefined();
    expect(screen.getByText(mark().altText)).toBeDefined();
    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(screen.getByRole('textbox', { name: /^인증 범위/ }), {
      target: { value: ' https://www.example.or.kr (국문) ' },
    });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(await actionDone('저장했습니다.')).toBeDefined();
    expect(asksBeforeUnload()).toBe(false);
    expect(backend.bodyOf(SAVE)).toEqual({
      certifier: '한국정보접근성인증평가원',
      certifiedOn: '2026-03-02',
      expiresOn: '2027-03-01',
      scope: 'https://www.example.or.kr (국문)',
      imageFileId: 'f_mark',
      version: 0,
    });
  });

  it('만료일이 인증일보다 앞이거나 1년을 넘으면 보내지 않고 만료일 칸으로 간다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, { mark: mark(), ...LIMITS }),
    });

    mountApp(backend.client, '/accessibility-mark');
    await heading('웹 접근성 인증마크');
    const expiresOn = await screen.findByLabelText<HTMLInputElement>(/^만료일/, {
      selector: 'input, textarea',
    });
    fireEvent.change(expiresOn, { target: { value: '2026-03-01' } });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    expect(
      (await screen.findAllByText('만료일은 인증일보다 뒤여야 합니다.')).length,
    ).toBeGreaterThan(0);
    await waitFor(() => {
      expect(document.activeElement).toBe(expiresOn);
    });

    expect(asksBeforeUnload()).toBe(true);
    // 1년 뒤 같은 날까지는 받는다(인증서의 날을 따른다), 그 뒤는 막는다
    fireEvent.change(expiresOn, { target: { value: '2027-03-03' } });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    expect((await screen.findAllByText(/^인증의 유효기간은 1년입니다/)).length).toBeGreaterThan(0);
    expect(backend.count(SAVE)).toBe(0);
  });

  it('다른 관리자가 먼저 고쳤으면(409) 알리고 지금 정보로 폼을 다시 채운다', async () => {
    let current = mark();
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, { mark: current, ...LIMITS }),
      [SAVE]: () => {
        current = mark({ version: 1, scope: '다른 관리자가 고친 범위' });
        return problem(409, 'conflict', { detail: '다른 관리자가 먼저 바꿨습니다.' });
      },
    });

    mountApp(backend.client, '/accessibility-mark');
    await heading('웹 접근성 인증마크');
    expect(await screen.findByDisplayValue('https://www.example.or.kr')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(await screen.findByDisplayValue('다른 관리자가 고친 범위')).toBeDefined();
    expect(backend.bodyOf(SAVE)).toMatchObject({ version: 0 });
  });

  it('지우기는 확인을 거친다', async () => {
    let current: AccessibilityMark | null = mark();
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: true })),
      [STATE]: () => json(200, { mark: current, ...LIMITS }),
      [REMOVE]: () => {
        current = null;
        return empty(204);
      },
    });

    mountApp(backend.client, '/accessibility-mark');
    await heading('웹 접근성 인증마크');
    fireEvent.click(await screen.findByRole('button', { name: '인증 정보 삭제' }));
    const dialog = await screen.findByRole('alertdialog');
    expect(backend.count(REMOVE)).toBe(0);
    fireEvent.click(within(dialog).getByRole('button', { name: '인증 정보 삭제' }));

    expect((await notice()).getByText('인증 정보를 삭제했습니다.')).toBeDefined();
    expect(backend.count(REMOVE)).toBe(1);
  });

  it('최고관리자가 아니면 메뉴에 없고, 주소로 들어와도 접근 권한 없음이다', async () => {
    const backend = createBackend({ [ME]: () => json(200, redirectAdmin(['VIEW'])) });

    mountApp(backend.client, '/accessibility-mark');

    await heading('접근 권한이 없습니다');
    expect(backend.count(STATE)).toBe(0);
  });
});

describe('처리자 이름을 바꾼 사유를 묻는 조건', () => {
  const view = (inEffect: boolean, stored: string | null) => ({
    processorName: stored ?? '주식회사 데모상사',
    configuredProcessorName: '주식회사 데모상사',
    processorNameInEffect: inEffect,
  });

  it('시행하거나 예약한 문서가 없으면 설정 파일의 이름을 처음 고쳐도 묻지 않는다', () => {
    expect(nameChangeAsked(view(false, null), '예시상사')).toBe(false);
    expect(nameChangeAsked(view(false, '데모상사'), '예시상사')).toBe(false);
  });

  it('시행·예약한 문서가 있으면 지금 이름이 바뀔 때 처음 적는 값이어도 묻는다', () => {
    expect(nameChangeAsked(view(true, null), '예시상사')).toBe(true);
    expect(nameChangeAsked(view(true, '데모상사'), '예시상사')).toBe(true);
  });

  it('비우면 설정 파일의 이름을 쓰므로 그 이름과 같으면 묻지 않는다', () => {
    expect(nameChangeAsked(view(true, null), '')).toBe(false);
    expect(nameChangeAsked(view(true, null), ' 주식회사 데모상사 ')).toBe(false);
    expect(nameChangeAsked(view(true, '데모상사'), '')).toBe(true);
  });

  it('지금 이름이 없으면(처음 정할 때) 묻지 않는다', () => {
    expect(
      nameChangeAsked(
        { processorName: null, configuredProcessorName: null, processorNameInEffect: true },
        '예시상사',
      ),
    ).toBe(false);
  });
});
