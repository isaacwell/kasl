// @vitest-environment jsdom
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import exampleOrderedAdmin from '../src/features/example-ordered/admin/index.ts';
import type { components } from '../src/generated/site-api.ts';
import {
  createBackend,
  empty,
  heading,
  json,
  me,
  mountAdmin,
  notice,
  problem,
  registerFeatures,
  resetPage,
  siteMenu,
} from './fixtures.tsx';

// 이 파일이 띄우는 기능과 로그인한 관리자가 보는 메뉴
registerFeatures([exampleOrderedAdmin], [siteMenu('example-ordered', '사업 분야')]);

type ExampleOrderedItem = components['schemas']['ExampleOrderedAdminItem'];

const LIST = 'GET /api/admin/example-ordered-items';
const ORDER = 'PUT /api/admin/example-ordered-items/order';
const DETAIL = 'GET /api/admin/example-ordered-items/2';
const UPDATE = 'PUT /api/admin/example-ordered-items/2';
const CREATE = 'POST /api/admin/example-ordered-items';
const SLOTS = 'GET /api/admin/image-slots';

const item = (id: number, name: string, overrides: Partial<ExampleOrderedItem> = {}) => ({
  id,
  name,
  description: `${name} 설명`,
  image: null,
  sortOrder: id - 1,
  version: 0,
  ...overrides,
});
const ITEMS = [item(1, '기업 교육'), item(2, '경영 자문'), item(3, '행사 대행')];

/** 이미지 슬롯 정의(`GET /api/admin/image-slots`). 이미지 자리 칸이 권장 크기와 한도를 여기서 읽는다 */
const slots = () =>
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
        name: 'gallery',
        displayWidth: 1024,
        storeWidth: 1920,
        storeHeight: null,
        maxHeight: null,
        rule: 'FREE',
        aspect: null,
        aspectMin: null,
        aspectMax: null,
        format: 'jpeg',
        variants: [480, 960, 1440, 1920],
        recommendedWidth: 1920,
      },
    ],
  });

const names = () =>
  within(screen.getByRole('list', { name: '사업 순서' }))
    .getAllByRole('listitem')
    .map((row) => within(row).getByRole('strong').textContent);

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
});
afterEach(resetPage);

describe('사업 분야', () => {
  it('항목을 순서대로 보이고 항목마다 이름이 붙은 편집 링크와 휴지통 버튼이 있다', async () => {
    createBackend({ [LIST]: () => json(200, ITEMS) });
    await mountAdmin('/example-ordered-items');
    await heading('사업 분야');

    await screen.findByRole('list', { name: '사업 순서' });
    expect(names()).toEqual(['기업 교육', '경영 자문', '행사 대행']);
    expect(screen.getByRole('link', { name: '경영 자문 편집' }).getAttribute('href')).toBe(
      '/manage-7f3a/example-ordered-items/2',
    );
    expect(screen.getByRole('button', { name: '경영 자문 휴지통으로' })).toBeDefined();
    expect(screen.getByRole('link', { name: '새 항목' })).toBeDefined();
  });

  it('옮기면 바로 화면의 순서를 바꾸고 항목 전부의 id를 새 순서로 저장한다', async () => {
    let order = [1, 2, 3];
    const backend = createBackend({
      [LIST]: () =>
        json(
          200,
          order.map((id) => ITEMS.find((found) => found.id === id)),
        ),
      [ORDER]: (body) => {
        order = (body as { ids: number[] }).ids;
        return json(200, []);
      },
    });
    await mountAdmin('/example-ordered-items');
    await screen.findByRole('list', { name: '사업 순서' });

    fireEvent.click(screen.getByRole('button', { name: '행사 대행 위로' }));

    expect(names()).toEqual(['기업 교육', '행사 대행', '경영 자문']);
    await waitFor(() => {
      expect(backend.bodyOf(ORDER)).toEqual({ ids: [1, 3, 2] });
    });
    await waitFor(() => {
      expect(backend.count(LIST)).toBe(2);
    });
    expect(names()).toEqual(['기업 교육', '행사 대행', '경영 자문']);
  });

  it('그사이 목록이 달라져 서버가 순서를 거부하면(400) 서버의 목록으로 되돌리고 알린다', async () => {
    createBackend({
      [LIST]: () => json(200, ITEMS),
      [ORDER]: () =>
        problem(400, 'validation', { errors: [{ field: 'ids', message: '목록이 다릅니다.' }] }),
    });
    await mountAdmin('/example-ordered-items');
    await screen.findByRole('list', { name: '사업 순서' });

    fireEvent.click(screen.getByRole('button', { name: '행사 대행 위로' }));

    const dialog = await screen.findByRole('alertdialog', {
      name: '순서를 저장하지 못해 원래 순서로 되돌렸습니다.',
    });
    expect(within(dialog).getByText(/^목록이 다릅니다\./)).toBeDefined();
    await waitFor(() => {
      expect(names()).toEqual(['기업 교육', '경영 자문', '행사 대행']);
    });
  });

  it('항목이 없으면 빈 상태와 [새 항목]을 보인다', async () => {
    createBackend({ [LIST]: () => json(200, []) });
    await mountAdmin('/example-ordered-items');
    await heading('사업 분야');

    expect(await screen.findByText('아직 항목이 없습니다.')).toBeDefined();
    expect(screen.getAllByRole('link', { name: '새 항목' })).toHaveLength(2);
  });

  it('수정 권한이 없으면 옮기는 버튼 없이 목록만 보인다', async () => {
    createBackend({
      'GET /api/admin/auth/me': () =>
        json(
          200,
          me({
            superAdmin: false,
            menus: [siteMenu('example-ordered', '사업 분야', ['VIEW'])],
          }),
        ),
      [LIST]: () => json(200, ITEMS),
    });
    await mountAdmin('/example-ordered-items');
    await screen.findByRole('list', { name: '사업 순서' });

    expect(names()).toEqual(['기업 교육', '경영 자문', '행사 대행']);
    expect(screen.queryByRole('button', { name: '행사 대행 위로' })).toBeNull();
    expect(screen.queryByRole('button', { name: '경영 자문 휴지통으로' })).toBeNull();
    expect(screen.queryByRole('link', { name: '새 항목' })).toBeNull();
  });

  it('휴지통으로 옮기면 확인을 거쳐 지우고 목록을 다시 불러와 알린다', async () => {
    let items = ITEMS;
    const backend = createBackend({
      [LIST]: () => json(200, items),
      'DELETE /api/admin/example-ordered-items/2': () => {
        items = ITEMS.filter((found) => found.id !== 2);
        return empty();
      },
    });
    await mountAdmin('/example-ordered-items');
    await screen.findByRole('list', { name: '사업 순서' });

    fireEvent.click(screen.getByRole('button', { name: '경영 자문 휴지통으로' }));
    fireEvent.click(
      within(await screen.findByRole('alertdialog')).getByRole('button', { name: /휴지통으로/ }),
    );

    expect(await notice('"경영 자문" 항목을 휴지통으로 옮겼습니다.')).toBeDefined();
    expect(backend.count('DELETE /api/admin/example-ordered-items/2')).toBe(1);
    expect(names()).toEqual(['기업 교육', '행사 대행']);
  });
});

describe('사업 편집', () => {
  it('이름이 비면 보내지 않고 칸 옆에 알린다', async () => {
    const backend = createBackend({ [SLOTS]: slots });
    await mountAdmin('/example-ordered-items/new');
    await heading('새 항목');

    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(await screen.findByText('이름을 입력해 주세요.')).toBeDefined();
    expect(backend.count(CREATE)).toBe(0);
  });

  it('새 항목은 이름·설명과 이미지 없음을 보내고 목록으로 돌아가 알린다', async () => {
    const backend = createBackend({
      [SLOTS]: slots,
      [CREATE]: () => json(201, item(4, '인쇄물 제작')),
      [LIST]: () => json(200, [...ITEMS, item(4, '인쇄물 제작')]),
    });
    await mountAdmin('/example-ordered-items/new');
    await heading('새 항목');

    fireEvent.change(screen.getByRole('textbox', { name: /이름/ }), {
      target: { value: '인쇄물 제작' },
    });
    fireEvent.change(screen.getByRole('textbox', { name: '설명' }), {
      target: { value: '소식지를 만듭니다.' },
    });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    await heading('사업 분야');
    expect(backend.bodyOf(CREATE)).toEqual({
      name: '인쇄물 제작',
      description: '소식지를 만듭니다.',
      image: null,
    });
    expect(await notice('"인쇄물 제작" 항목을 저장했습니다.')).toBeDefined();
  });

  it('편집은 읽은 버전과 붙어 있던 이미지의 설명을 함께 보낸다', async () => {
    const image = {
      fileId: 'f_103',
      altState: 'DESCRIBED' as const,
      alt: '강의실에 모인 사람들',
      longDescription: '',
      focalPoint: null,
    };
    const backend = createBackend({
      [SLOTS]: slots,
      [DETAIL]: () => json(200, item(2, '경영 자문', { image, version: 5 })),
      'GET /api/admin/files/f_103/preview-url?width=480': () =>
        json(200, {
          url: '/media/f_103?sig=1',
          expiresAt: '2026-11-27T01:00:00Z',
          name: '회의.jpg',
          width: 1440,
          height: 960,
        }),
      [UPDATE]: () => json(200, item(2, '경영 자문 (주말)', { image, version: 6 })),
      [LIST]: () => json(200, ITEMS),
    });
    await mountAdmin('/example-ordered-items/2');
    await heading('사업 편집');
    // 저장하면 바로 공개라 설명을 요청해 둔 이미지를 저장할 수 없다: 선택지에도 없다
    expect(await screen.findByRole('radio', { name: '장식용 이미지' })).toBeDefined();
    expect(screen.queryByRole('radio', { name: '설명 요청' })).toBeNull();

    fireEvent.change(screen.getByRole('textbox', { name: /이름/ }), {
      target: { value: '경영 자문 (주말)' },
    });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    await heading('사업 분야');
    expect(backend.bodyOf(UPDATE)).toEqual({
      name: '경영 자문 (주말)',
      description: '경영 자문 설명',
      // 요청에는 설명만 보낸다(응답의 기준점은 이 화면이 다루지 않는다)
      image: {
        fileId: image.fileId,
        altState: image.altState,
        alt: image.alt,
        longDescription: image.longDescription,
      },
      version: 5,
    });
  });

  it('다른 관리자가 먼저 고쳤으면(409) 입력을 그대로 두고, 누를 때만 최신 내용을 다시 불러온다', async () => {
    let name = '경영 자문';
    const backend = createBackend({
      [SLOTS]: slots,
      [DETAIL]: () => json(200, item(2, name)),
      [UPDATE]: () => problem(409, 'conflict'),
    });
    await mountAdmin('/example-ordered-items/2');
    await heading('사업 편집');
    const field = () => screen.getByRole<HTMLInputElement>('textbox', { name: /이름/ });

    fireEvent.change(field(), { target: { value: '내가 고친 이름' } });
    name = '다른 관리자가 고친 이름';
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    const reload = await screen.findByRole('button', { name: '최신 내용 다시 불러오기' });
    expect(field().value).toBe('내가 고친 이름');
    fireEvent.click(reload);

    await waitFor(() => {
      expect(field().value).toBe('다른 관리자가 고친 이름');
    });
    expect(backend.count(DETAIL)).toBe(2);
  });
});
