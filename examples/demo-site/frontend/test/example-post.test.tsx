// @vitest-environment jsdom
import type * as Admin from '@isaacwell/kasl/admin';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import examplePostAdmin from '../src/features/example-post/admin/index.ts';
import type * as BuildSettings from '../src/generated/build-settings.ts';
import type { components } from '../src/generated/site-api.ts';
import {
  actionStatus,
  createBackend,
  empty,
  heading,
  json,
  me,
  mountAdmin,
  notice,
  paged,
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
registerFeatures([examplePostAdmin], [siteMenu('example-post', '행사 안내')]);

type ExamplePost = components['schemas']['ExamplePostAdminDetail'];
type ExamplePostListItem = components['schemas']['ExamplePostAdminItem'];

const LIST = 'GET /api/admin/example-posts?page=1&size=20';
const DETAIL = 'GET /api/admin/example-posts/7';
const CREATE = 'POST /api/admin/example-posts';
const UPDATE = 'PUT /api/admin/example-posts/7';
const LOCALES = 'GET /api/admin/content-locales';

const item = (overrides: Partial<ExamplePostListItem> = {}): ExamplePostListItem => ({
  id: 7,
  title: '겨울 행사 안내',
  startsOn: '2026-12-24',
  endsOn: '2026-12-25',
  venue: '대강당',
  locale: 'ko',
  status: 'DRAFT',
  publishedAt: null,
  scheduledAt: null,
  updatedAt: '2026-11-26T01:00:00Z',
  version: 3,
  aiAssist: null,
  ...overrides,
});
const detail = (overrides: Partial<ExamplePost> = {}): ExamplePost => ({
  ...item(),
  body: { html: '<p>처음 본문</p>', images: [] },
  attachments: [{ fileId: 'f_1', name: '신청서.pdf', sizeBytes: 1024 }],
  missingDescriptions: 0,
  tags: [],
  ...overrides,
});

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
});
afterEach(resetPage);

describe('행사 안내 목록', () => {
  it('제목·행사 날짜·장소·공개 상태·언어·수정 일시를 표로 보이고, 권한이 있으면 [새 글]이 있다', async () => {
    createBackend({
      [LIST]: () =>
        json(
          200,
          paged([
            item(),
            item({
              id: 8,
              title: 'Year-end open house',
              endsOn: null,
              locale: 'en',
              status: 'PUBLISHED',
            }),
          ]),
        ),
      [LOCALES]: () => json(200, { locales: ['ko', 'en'], disabled: [] }),
    });
    await mountAdmin('/example-posts');
    await heading('행사 안내');

    await screen.findByRole('columnheader', { name: '언어' });
    const table = within(await screen.findByRole('table', { name: /행사 안내 목록/ }));
    const first = within(table.getByRole('row', { name: /겨울 행사 안내/ }));
    expect(first.getByRole('link', { name: '겨울 행사 안내' }).getAttribute('href')).toBe(
      '/manage-7f3a/example-posts/7',
    );
    expect(first.getByText('2026. 12. 24.')).toBeDefined();
    expect(first.getByText('2026. 12. 25.')).toBeDefined();
    expect(first.getByText('대강당')).toBeDefined();
    expect(first.getByText('임시 저장')).toBeDefined();
    expect(first.getByText('한국어')).toBeDefined();
    const second = within(table.getByRole('row', { name: /Year-end open house/ }));
    // 종료일이 없으면 하루만 적는다
    expect(second.getByText('2026. 12. 24.')).toBeDefined();
    expect(second.queryByText('2026. 12. 25.')).toBeNull();
    expect(second.getByText('공개')).toBeDefined();
    expect(second.getByText('영어')).toBeDefined();
    expect(screen.getByRole('link', { name: '새 글' })).toBeDefined();
  });

  it('사이트 언어가 하나뿐이면 언어 열과 언어 필터가 없다', async () => {
    const backend = createBackend({
      [LIST]: () => json(200, paged([item()])),
      [LOCALES]: () => json(200, { locales: ['ko'], disabled: [] }),
    });
    await mountAdmin('/example-posts');
    await screen.findByRole('table');
    await waitFor(() => {
      expect(backend.count(LOCALES)).toBe(1);
    });

    expect(screen.queryByRole('columnheader', { name: '언어' })).toBeNull();
    expect(screen.queryByRole('combobox', { name: '언어' })).toBeNull();
  });

  it('언어를 골라 [적용]하면 그 언어의 글만 다시 부른다', async () => {
    const ENGLISH = 'GET /api/admin/example-posts?page=1&size=20&locale=en';
    const backend = createBackend({
      [LIST]: () => json(200, paged([item()])),
      [ENGLISH]: () =>
        json(200, paged([item({ id: 8, title: 'Year-end open house', locale: 'en' })])),
      [LOCALES]: () => json(200, { locales: ['ko', 'en'], disabled: [] }),
    });
    await mountAdmin('/example-posts');

    const filter = within(await screen.findByRole('search', { name: '행사 안내 검색 조건' }));
    fireEvent.click(filter.getByRole('combobox', { name: '언어' }));
    const english = within(screen.getByRole('listbox', { name: '언어' })).getByRole('option', {
      name: '영어',
    });
    fireEvent.click(english);
    fireEvent.click(filter.getByRole('button', { name: '적용' }));

    expect(await screen.findByRole('rowheader', { name: 'Year-end open house' })).toBeDefined();
    expect(backend.count(ENGLISH)).toBe(1);
  });

  it('검색하면 검색어를 붙여 다시 부르고, 없으면 검색어를 넣어 알린다', async () => {
    const backend = createBackend({
      [LIST]: () => json(200, paged([item()])),
      'GET /api/admin/example-posts?page=1&size=20&q=%EB%B4%84': () => json(200, paged([])),
    });
    await mountAdmin('/example-posts');
    await screen.findByRole('table');

    fireEvent.change(screen.getByRole('searchbox', { name: '제목 검색' }), {
      target: { value: ' 봄 ' },
    });
    expect(screen.queryByRole('button', { name: '검색' })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '적용' }));

    expect(await screen.findByText(/"봄"에 맞는 글이 없습니다/)).toBeDefined();
    expect(backend.count('GET /api/admin/example-posts?page=1&size=20&q=%EB%B4%84')).toBe(1);
  });

  it('만들 권한이 없으면 [새 글]을, 지울 권한이 없으면 [휴지통으로]를 보이지 않는다', async () => {
    createBackend({
      'GET /api/admin/auth/me': () =>
        json(
          200,
          me({ superAdmin: false, menus: [siteMenu('example-post', '행사 안내', ['VIEW'])] }),
        ),
      [LIST]: () => json(200, paged([item()])),
    });
    await mountAdmin('/example-posts');
    await screen.findByRole('table');

    expect(screen.queryByRole('link', { name: '새 글' })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '겨울 행사 안내 관리' }));
    expect(screen.getByRole('menuitem', { name: '편집' })).toBeDefined();
    expect(screen.queryByRole('menuitem', { name: '휴지통으로' })).toBeNull();
  });

  it('휴지통으로 옮기면 확인을 거쳐 지우고 목록을 다시 불러와 알린다', async () => {
    let trashed = false;
    const backend = createBackend({
      [LIST]: () => json(200, paged(trashed ? [] : [item()])),
      'DELETE /api/admin/example-posts/7': () => {
        trashed = true;
        return empty();
      },
    });
    await mountAdmin('/example-posts');
    await screen.findByRole('table');

    fireEvent.click(screen.getByRole('button', { name: '겨울 행사 안내 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '휴지통으로' }));
    const dialog = within(await screen.findByRole('alertdialog'));
    expect(dialog.getByText(/겨울 행사 안내/)).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: /휴지통으로/ }));

    expect(await notice('"겨울 행사 안내"를 휴지통으로 옮겼습니다.')).toBeDefined();
    expect(backend.count('DELETE /api/admin/example-posts/7')).toBe(1);
    expect(await screen.findByText(/아직 글이 없습니다/)).toBeDefined();
  });
});

describe('행사 안내 만들기', () => {
  it('제목·행사 시작일·장소가 비면 보내지 않고 칸마다 옆에 알린 뒤 첫 칸으로 초점을 옮긴다', async () => {
    const backend = createBackend({});
    await mountAdmin('/example-posts/new');
    await heading('새 글');

    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(await screen.findByText('제목을 입력해 주세요.')).toBeDefined();
    expect(screen.getByText('행사 시작일을 입력해 주세요.')).toBeDefined();
    expect(screen.getByText('행사 장소를 입력해 주세요.')).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('textbox', { name: /제목/ }));
    });
    expect(backend.count(CREATE)).toBe(0);
  });

  it('종료일이 시작일보다 앞서면 보내지 않고 종료일 칸에 알린다', async () => {
    const backend = createBackend({});
    await mountAdmin('/example-posts/new');
    await heading('새 글');

    fireEvent.change(screen.getByRole('textbox', { name: /제목/ }), {
      target: { value: '봄 행사' },
    });
    fireEvent.change(screen.getByLabelText(/^행사 시작일/), { target: { value: '2026-04-08' } });
    fireEvent.change(screen.getByRole('textbox', { name: /^행사 장소/ }), {
      target: { value: ' 대강당 ' },
    });
    fireEvent.change(screen.getByLabelText(/^행사 종료일/), { target: { value: '2026-04-07' } });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(
      await screen.findByText(/종료일은 시작일과 같거나 시작일보다 뒤여야 합니다/),
    ).toBeDefined();
    expect(screen.getByLabelText(/^행사 종료일/).getAttribute('aria-invalid')).toBe('true');
    expect(backend.count(CREATE)).toBe(0);
  });

  it('제목·행사 날짜·장소·본문·언어를 보내고, 만든 글의 편집 화면으로 간다(새 글은 임시 상태다)', async () => {
    const backend = createBackend({
      [CREATE]: () => json(201, detail({ title: '봄 행사', attachments: [] })),
      [DETAIL]: () => json(200, detail({ title: '봄 행사', attachments: [] })),
    });
    await mountAdmin('/example-posts/new');
    await heading('새 글');

    fireEvent.change(screen.getByRole('textbox', { name: /제목/ }), {
      target: { value: ' 봄 행사 ' },
    });
    fireEvent.change(screen.getByLabelText(/^행사 시작일/), { target: { value: '2026-04-08' } });
    fireEvent.change(screen.getByRole('textbox', { name: /^행사 장소/ }), {
      target: { value: ' 대강당 ' },
    });
    // 언어는 선택 칸(고르기만 하는 콤보 상자): 눌러 열고 선택지를 누른다
    fireEvent.click(screen.getByRole('combobox', { name: '언어' }));
    const english = screen
      .getByRole('listbox', { name: '언어' })
      .querySelector<HTMLElement>('[role="option"][data-value="en"]');
    if (english === null) throw new Error('언어 선택지에 en이 없습니다');
    fireEvent.click(english);
    fireEvent.change(screen.getByRole('textbox', { name: '본문' }), {
      target: { value: '<p>안내</p>' },
    });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    await heading('행사 안내 편집');
    expect(backend.bodyOf(CREATE)).toEqual({
      title: '봄 행사',
      startsOn: '2026-04-08',
      endsOn: null,
      venue: '대강당',
      body: { html: '<p>안내</p>', images: [] },
      attachmentFileIds: [],
      tags: [],
      locale: 'en',
    });
    expect(window.location.pathname).toBe('/manage-7f3a/example-posts/7');
    expect(await notice(/글을 만들었습니다/)).toBeDefined();
    // 공개 상태는 '게시 설정' 단(h2) 안의 h3다
    expect(screen.getByRole('heading', { level: 2, name: '게시 설정' })).toBeDefined();
    expect(screen.getByRole('heading', { level: 3, name: '공개 상태' })).toBeDefined();
  });

  it('서버가 돌려준 칸 오류를 그 칸 옆에 보인다', async () => {
    createBackend({
      [CREATE]: () =>
        problem(400, 'validation', {
          errors: [{ field: 'title', message: '200자까지 입력할 수 있습니다.' }],
        }),
    });
    await mountAdmin('/example-posts/new');
    await heading('새 글');

    fireEvent.change(screen.getByRole('textbox', { name: /제목/ }), {
      target: { value: '긴 제목' },
    });
    fireEvent.change(screen.getByLabelText(/^행사 시작일/), { target: { value: '2026-04-08' } });
    fireEvent.change(screen.getByRole('textbox', { name: /^행사 장소/ }), {
      target: { value: ' 대강당 ' },
    });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(await screen.findByText('200자까지 입력할 수 있습니다.')).toBeDefined();
    expect(screen.getByRole('textbox', { name: /제목/ }).getAttribute('aria-invalid')).toBe('true');
  });
});

describe('행사 안내 편집', () => {
  it('읽은 버전과 함께 저장하고, 다음 저장은 서버가 돌려준 새 버전으로 보낸다', async () => {
    const backend = createBackend({
      [DETAIL]: () => json(200, detail()),
      [UPDATE]: () => json(200, detail({ title: '겨울 행사 (수정)', version: 4 })),
    });
    await mountAdmin('/example-posts/7');
    await heading('행사 안내 편집');

    fireEvent.change(screen.getByRole('textbox', { name: /제목/ }), {
      target: { value: '겨울 행사 (수정)' },
    });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(await actionStatus(/에 저장했습니다\.$/)).not.toBeNull();
    expect(backend.bodyOf(UPDATE)).toEqual({
      title: '겨울 행사 (수정)',
      startsOn: '2026-12-24',
      endsOn: '2026-12-25',
      venue: '대강당',
      body: { html: '<p>처음 본문</p>', images: [] },
      attachmentFileIds: ['f_1'],
      tags: [],
      version: 3,
    });

    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(backend.count(UPDATE)).toBe(2);
    });
    expect(backend.bodyOf(UPDATE)).toMatchObject({ version: 4 });
  });

  it('저장하지 않은 변경이 있으면 공개 상태를 바꾸지 못하고, 저장하면 풀린다', async () => {
    createBackend({
      [DETAIL]: () => json(200, detail()),
      [UPDATE]: () => json(200, detail({ version: 4 })),
    });
    await mountAdmin('/example-posts/7');
    await heading('행사 안내 편집');
    const publish = () => screen.getByRole('button', { name: '공개' });
    expect(publish().getAttribute('aria-disabled')).toBeNull();

    fireEvent.change(screen.getByRole('textbox', { name: '본문' }), {
      target: { value: '<p>고친 본문</p>' },
    });
    expect(publish().getAttribute('aria-disabled')).toBe('true');

    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await actionStatus(/에 저장했습니다\.$/);
    expect(publish().getAttribute('aria-disabled')).toBeNull();
  });

  it('공개하면 읽은 버전으로 상태 변경을 보내고 화면의 상태가 바뀐다', async () => {
    const STATUS = 'POST /api/admin/example-posts/7/status';
    const backend = createBackend({
      [DETAIL]: () => json(200, detail()),
      [STATUS]: () =>
        json(200, detail({ status: 'PUBLISHED', publishedAt: '2026-11-27T01:00:00Z', version: 4 })),
    });
    await mountAdmin('/example-posts/7');
    await heading('행사 안내 편집');

    fireEvent.click(screen.getByRole('button', { name: '공개' }));

    expect(await screen.findByRole('button', { name: '숨김으로 변경' })).toBeDefined();
    expect(backend.bodyOf(STATUS)).toEqual({ status: 'PUBLISHED', version: 3 });
  });

  it('다른 관리자가 먼저 고쳤으면(409) 입력을 그대로 두고, 누를 때만 최신 내용을 다시 불러온다', async () => {
    let version = 3;
    const backend = createBackend({
      [DETAIL]: () =>
        json(200, detail(version === 3 ? {} : { title: '다른 관리자가 고친 제목', version })),
      [UPDATE]: () => problem(409, 'conflict'),
    });
    await mountAdmin('/example-posts/7');
    await heading('행사 안내 편집');
    const title = () => screen.getByRole<HTMLInputElement>('textbox', { name: /제목/ });

    fireEvent.change(title(), { target: { value: '내가 고친 제목' } });
    version = 4;
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    const reload = await screen.findByRole('button', { name: '최신 내용 다시 불러오기' });
    expect(title().value).toBe('내가 고친 제목');
    expect(backend.count(DETAIL)).toBe(1);

    fireEvent.click(reload);

    await waitFor(() => {
      expect(title().value).toBe('다른 관리자가 고친 제목');
    });
    expect(backend.count(DETAIL)).toBe(2);
    expect(screen.queryByRole('button', { name: '최신 내용 다시 불러오기' })).toBeNull();
  });

  it('휴지통으로 옮기면 목록으로 돌아가 알린다', async () => {
    createBackend({
      [DETAIL]: () => json(200, detail()),
      'DELETE /api/admin/example-posts/7': () => empty(),
      [LIST]: () => json(200, paged([])),
    });
    await mountAdmin('/example-posts/7');
    await heading('행사 안내 편집');

    fireEvent.click(screen.getByRole('button', { name: '휴지통으로' }));
    fireEvent.click(
      within(await screen.findByRole('alertdialog')).getByRole('button', { name: /휴지통으로/ }),
    );

    await heading('행사 안내');
    expect(await notice('"겨울 행사 안내"를 휴지통으로 옮겼습니다.')).toBeDefined();
  });
});

describe('행사 안내 미리 보기', () => {
  it('미리 보기임을 알리는 띠와 글의 제목·본문을 그리고, 문서 제목은 글의 제목이다', async () => {
    createBackend({
      [DETAIL]: () => json(200, detail()),
      'GET /api/admin/example-posts/7/preview': () =>
        json(200, {
          id: 7,
          title: '겨울 행사 안내',
          startsOn: '2026-12-24',
          endsOn: '2026-12-25',
          venue: '대강당',
          locale: 'ko',
          publishedAt: null,
          renderedHtml: '<h2>일정</h2><p>12월 1일</p>',
          attachments: [],
          views: 12,
          aiAssist: null,
        }),
    });
    await mountAdmin('/preview/example-post/7');

    await heading('겨울 행사 안내');
    expect(screen.getByRole('region', { name: '미리 보기' })).toBeDefined();
    expect(screen.getByRole('heading', { level: 2, name: '일정' })).toBeDefined();
    // 행사 날짜와 장소는 이름과 함께 있다
    expect(screen.getAllByRole('term').map((term) => term.textContent)).toEqual([
      '행사 날짜',
      '장소',
    ]);
    expect(screen.getAllByRole('definition').map((value) => value.textContent)).toEqual([
      '2026. 12. 24. ~ 2026. 12. 25.',
      '대강당',
    ]);
    // 조회수는 미리 보기에서도 지금 값을 보인다(세지는 않는다)
    expect(screen.getByText('조회 12')).toBeDefined();
    expect(screen.getByRole('link', { name: '편집 화면으로 돌아가기' }).getAttribute('href')).toBe(
      '/manage-7f3a/example-posts/7',
    );
    await waitFor(() => {
      expect(document.title).toBe('미리 보기: 겨울 행사 안내 - 관리자');
    });
  });
});
