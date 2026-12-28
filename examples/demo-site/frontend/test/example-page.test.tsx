// @vitest-environment jsdom
import type * as Admin from '@isaacwell/kasl/admin';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import examplePageAdmin from '../src/features/example-page/admin/index.ts';
import type * as BuildSettings from '../src/generated/build-settings.ts';
import type { components } from '../src/generated/site-api.ts';
import {
  actionStatus,
  createBackend,
  heading,
  json,
  me,
  mountAdmin,
  problem,
  registerFeatures,
  resetPage,
  siteMenu,
} from './fixtures.tsx';

// 본문 에디터는 E2E가 본다. 여기서는 폼과 주고받는 약속만 가진 가짜 본문 칸을 쓴다
vi.mock('@isaacwell/kasl/admin', async (original) => ({
  ...(await original<typeof Admin>()),
  BodyField: (await import('./fixtures.tsx')).FakeBodyField,
}));

// 사이트가 켠 언어와 관계없이 두 언어로 본다(언어를 고르는 칸·탭의 동작). 한국어만 켠 사이트에서도 같은 단언이 통과한다
vi.mock('../src/generated/build-settings.ts', async (original) => {
  const { siteConfig } = await original<typeof BuildSettings>();
  return {
    siteConfig: { ...siteConfig, i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] } },
  };
});

// 이 파일이 띄우는 기능과 로그인한 관리자가 보는 메뉴
registerFeatures([examplePageAdmin], [siteMenu('example-page', '인사말', ['VIEW', 'UPDATE'])]);

type ExamplePage = components['schemas']['ExamplePageAdminView'];

const KO = 'GET /api/admin/example-page?locale=ko';
const EN = 'GET /api/admin/example-page?locale=en';
const SAVE = 'PUT /api/admin/example-page';

const ko = (overrides: Partial<ExamplePage> = {}): ExamplePage => ({
  locale: 'ko',
  title: '기관 소개',
  body: { html: '<p>소개</p>', images: [] },
  updatedAt: '2026-11-20T01:00:00Z',
  version: 2,
  ...overrides,
});
/** 아직 저장한 적이 없는 언어판 */
const unsavedEn: ExamplePage = {
  locale: 'en',
  title: '',
  body: { html: '', images: [] },
  updatedAt: null,
  version: null,
};

const titleField = () => screen.getByRole<HTMLInputElement>('textbox', { name: /제목/ });
const tab = (name: string) => screen.getByRole('tab', { name });

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
});
afterEach(resetPage);

describe('인사말', () => {
  it('기본 언어판을 불러와 채우고, 저장하면 바로 공개된다고 알린다', async () => {
    createBackend({ [KO]: () => json(200, ko()) });
    await mountAdmin('/example-page');
    await heading('인사말');

    await waitFor(() => {
      expect(titleField().value).toBe('기관 소개');
    });
    expect(tab('한국어').getAttribute('aria-selected')).toBe('true');
    expect(screen.getByText(/저장하면 바로 방문자에게 공개됩니다/)).toBeDefined();
    expect(screen.getByText(/마지막 저장 일시/)).toBeDefined();
  });

  it('탭으로 언어판을 바꾸면 그 언어판을 불러오고, 저장한 적이 없으면 그렇게 알린다', async () => {
    const backend = createBackend({
      [KO]: () => json(200, ko()),
      [EN]: () => json(200, unsavedEn),
    });
    await mountAdmin('/example-page');
    await waitFor(() => {
      expect(titleField().value).toBe('기관 소개');
    });

    fireEvent.click(tab('영어'));

    expect(await screen.findByText('영어 페이지는 아직 저장한 적이 없습니다.')).toBeDefined();
    // 메뉴에 있는 페이지라 방문자에게는 없는 페이지가 아니라 준비 중 안내가 보인다
    expect(screen.getByText(/'준비 중인 페이지입니다'가 보입니다/)).toBeDefined();
    expect(tab('영어').getAttribute('aria-selected')).toBe('true');
    expect(titleField().value).toBe('');
    expect(window.location.search).toBe('?locale=en');
    expect(backend.count(EN)).toBe(1);
  });

  it('처음 저장하는 언어판은 버전 없이 보내고, 그다음 저장은 서버가 준 버전으로 보낸다', async () => {
    const saved = { ...unsavedEn, title: 'About us', updatedAt: '2026-11-27T01:00:00Z' };
    const backend = createBackend({
      [EN]: () => json(200, unsavedEn),
      [SAVE]: () => json(200, { ...saved, version: 0 }),
    });
    await mountAdmin('/example-page?locale=en');
    await screen.findByText('영어 페이지는 아직 저장한 적이 없습니다.');

    fireEvent.change(titleField(), { target: { value: 'About us' } });
    fireEvent.change(screen.getByRole('textbox', { name: '본문' }), {
      target: { value: '<p>Hello</p>' },
    });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(await actionStatus(/에 영어 페이지를 저장했습니다/)).not.toBeNull();
    expect(backend.bodyOf(SAVE)).toEqual({
      title: 'About us',
      body: { html: '<p>Hello</p>', images: [] },
      locale: 'en',
      version: null,
    });
    expect(screen.queryByText('영어 페이지는 아직 저장한 적이 없습니다.')).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(backend.count(SAVE)).toBe(2);
    });
    expect(backend.bodyOf(SAVE)).toMatchObject({ locale: 'en', version: 0 });
  });

  it('저장하지 않은 변경이 있으면 언어판을 바꾸기 전에 묻는다', async () => {
    const backend = createBackend({
      [KO]: () => json(200, ko()),
      [EN]: () => json(200, unsavedEn),
    });
    await mountAdmin('/example-page');
    await waitFor(() => {
      expect(titleField().value).toBe('기관 소개');
    });
    fireEvent.change(titleField(), { target: { value: '기관 소개 (수정)' } });

    fireEvent.click(tab('영어'));
    const dialog = within(
      await screen.findByRole('alertdialog', { name: '저장하지 않은 변경이 있습니다' }),
    );
    fireEvent.click(dialog.getByRole('button', { name: '계속 편집' }));

    expect(tab('한국어').getAttribute('aria-selected')).toBe('true');
    expect(titleField().value).toBe('기관 소개 (수정)');
    expect(backend.count(EN)).toBe(0);

    fireEvent.click(tab('영어'));
    fireEvent.click(
      within(await screen.findByRole('alertdialog')).getByRole('button', {
        name: '저장하지 않고 이동',
      }),
    );

    expect(await screen.findByText('영어 페이지는 아직 저장한 적이 없습니다.')).toBeDefined();
    expect(tab('영어').getAttribute('aria-selected')).toBe('true');
  });

  it('다른 관리자가 먼저 저장했으면(409) 입력을 그대로 두고, 누를 때만 최신 내용을 다시 불러온다', async () => {
    let current = ko();
    const backend = createBackend({
      [KO]: () => json(200, current),
      [SAVE]: () => problem(409, 'conflict'),
    });
    await mountAdmin('/example-page');
    await waitFor(() => {
      expect(titleField().value).toBe('기관 소개');
    });

    fireEvent.change(titleField(), { target: { value: '내가 고친 제목' } });
    current = ko({ title: '다른 관리자가 고친 제목', version: 3 });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    const reload = await screen.findByRole('button', { name: '최신 내용 다시 불러오기' });
    expect(titleField().value).toBe('내가 고친 제목');
    expect(backend.bodyOf(SAVE)).toMatchObject({ version: 2 });
    fireEvent.click(reload);

    await waitFor(() => {
      expect(titleField().value).toBe('다른 관리자가 고친 제목');
    });
    expect(backend.count(KO)).toBe(2);
  });

  it('수정 권한이 없으면 저장 버튼을 쓸 수 없고 이유를 글로 적는다', async () => {
    const backend = createBackend({
      'GET /api/admin/auth/me': () =>
        json(200, me({ superAdmin: false, menus: [siteMenu('example-page', '인사말', ['VIEW'])] })),
      [KO]: () => json(200, ko()),
    });
    await mountAdmin('/example-page');
    await waitFor(() => {
      expect(titleField().value).toBe('기관 소개');
    });

    const save = screen.getByRole('button', { name: '저장' });
    expect(save.getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(save);
    expect(backend.count(SAVE)).toBe(0);
  });
});
