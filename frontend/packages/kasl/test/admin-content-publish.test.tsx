// @vitest-environment jsdom
import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  type PublishState,
  type PublishStatusRequest,
  PublishPanel,
  useAuth,
  useCan,
} from '../src/admin/index.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { ME, createBackend, heading, json, me, mountApp, problem } from './admin-fixtures.tsx';
import { formLeaveQuestion } from './close-guard.ts';
import { unmountAll } from './mounted.ts';
import { expectVisibleText } from './visible-helpers.ts';

const STATUS = 'POST /api/admin/notices/7/status';
const DETAIL = 'GET /api/admin/notices/7';
/** 2026-11-27 12:00 KST */
const NOW = Date.parse('2026-11-27T03:00:00Z');

function detail(overrides: Partial<PublishState> = {}): PublishState {
  return {
    status: 'DRAFT',
    publishedAt: null,
    scheduledAt: null,
    missingDescriptions: 0,
    version: 3,
    ...overrides,
  };
}

/** 화면마다 바꾸는 값 */
const stage = {
  initial: detail(),
  goToImages: vi.fn<() => boolean | undefined>(),
};

/** 편집 화면을 흉내 낸 것: 상세를 쥐고, 상태 변경 응답으로 바꾸고, 다시 불러오기를 한다 */
function EditPage() {
  const { client } = useAuth();
  const canUpdate = useCan('notice:UPDATE');
  const [value, setValue] = useState(stage.initial);
  const [dirty, setDirty] = useState(false);
  return (
    <>
      <PageHeading>공지 편집</PageHeading>
      <button
        type="button"
        onClick={() => {
          setDirty(true);
        }}
      >
        제목 고치기
      </button>
      <PublishPanel
        value={value}
        canUpdate={canUpdate}
        dirty={dirty}
        now={() => NOW}
        publicHref="/notices/7"
        onGoToImages={stage.goToImages}
        onChange={async (request: PublishStatusRequest) => {
          setValue(await client.post<PublishState>('/api/admin/notices/7/status', request));
        }}
        onReload={() => {
          void client.get<PublishState>('/api/admin/notices/7').then(setValue);
        }}
      />
    </>
  );
}

function mount(routes: Parameters<typeof createBackend>[0], initial = detail(), who = me()) {
  stage.initial = initial;
  const backend = createBackend({ [ME]: () => json(200, who), ...routes });
  mountApp(backend.client, '/notices/7', {
    routes: [{ path: '/notices/:id', page: EditPage, title: '공지 편집', menu: 'notice' }],
  });
  return backend;
}

const panel = async () => {
  await heading('공지 편집');
  return within(screen.getByRole('region', { name: '공개 상태' }));
};
const notice = async () => within(await screen.findByRole('region', { name: '알림' }));
type Scope = Awaited<ReturnType<typeof panel>>;
const names = (scope: Scope) => scope.getAllByRole('button').map((button) => button.textContent);

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
  stage.goToImages = vi.fn<() => boolean | undefined>();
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

describe('상태 표시와 전이', () => {
  it('임시 글을 공개하면 버전과 함께 보내고, 바뀐 상태와 게시 시각을 보이며 초점을 상태 줄로 옮긴다', async () => {
    const backend = mount({
      [STATUS]: () =>
        json(200, detail({ status: 'PUBLISHED', publishedAt: '2026-11-27T03:00:00Z', version: 4 })),
    });
    const region = await panel();

    expect(region.getByText('임시 저장')).toBeDefined();
    expect(region.getByText('아직 방문자에게 표시되지 않습니다.')).toBeDefined();
    expect(names(region)).toEqual(['공개', '예약 공개']);
    // 공개하기 전에는 공개 화면 링크가 없다
    expect(region.queryByRole('link', { name: /^공개 화면에서 보기/ })).toBeNull();
    fireEvent.click(region.getByRole('button', { name: '공개' }));

    const done = await notice();
    expect(done.getByText('공개했습니다. 방문자에게 표시됩니다.')).toBeDefined();
    // 알림과 게시 설정에 공개 화면 링크(새 창)가 생긴다
    for (const where of [done, region]) {
      const link = where.getByRole('link', { name: /^공개 화면에서 보기/ });
      expect(link.getAttribute('href')).toBe('/notices/7');
      expect(link.getAttribute('target')).toBe('_blank');
    }
    expect(backend.bodyOf(STATUS)).toEqual({ status: 'PUBLISHED', version: 3 });
    expect(region.getByText(/^게시 시각 2026\. 11\. 27\..*\d$/)).toBeDefined();
    expect(names(region)).toEqual(['숨김으로 변경', '임시 저장 상태로 되돌리기']);
    // 누른 버튼이 사라져도 위치를 잃지 않는다
    expect(document.activeElement?.textContent).toContain('게시 시각');
  });

  it('공개 글을 숨기거나 임시로 되돌린다', async () => {
    const backend = mount(
      {
        [STATUS]: (body) =>
          json(
            200,
            detail({
              status: (body as PublishStatusRequest).status,
              publishedAt: '2026-11-20T00:00:00Z',
              version: 6,
            }),
          ),
      },
      detail({ status: 'PUBLISHED', publishedAt: '2026-11-20T00:00:00Z', version: 5 }),
    );
    const region = await panel();

    fireEvent.click(region.getByRole('button', { name: '숨김으로 변경' }));

    expect(
      (await notice()).getByText('숨김으로 변경했습니다. 방문자에게 표시되지 않습니다.'),
    ).toBeDefined();
    expect(backend.bodyOf(STATUS)).toEqual({ status: 'HIDDEN', version: 5 });
    expect(names(region)).toEqual(['다시 공개', '예약 공개', '임시 저장 상태로 되돌리기']);

    fireEvent.click(region.getByRole('button', { name: '임시 저장 상태로 되돌리기' }));

    await waitFor(() => {
      expect(backend.bodyOf(STATUS)).toEqual({ status: 'DRAFT', version: 6 });
    });
    expect(await region.findByText('임시 저장')).toBeDefined();
  });
});

describe('예약 공개', () => {
  const open = async () => {
    const region = await panel();
    fireEvent.click(region.getByRole('button', { name: '예약 공개' }));
    const form = within(region.getByRole('group', { name: '예약 공개 시각' }));
    return { region, form };
  };
  const fill = (form: Scope, date: string, time: string) => {
    fireEvent.change(form.getByLabelText(/날짜/), { target: { value: date } });
    fireEvent.change(form.getByLabelText(/시각/), { target: { value: time } });
  };

  it('예약 시각을 입력하고 접으면 묻고, 입력하지 않았으면 바로 접힌다', async () => {
    mount({});
    const { region } = await open();
    const toggle = region.getByRole('button', { name: '예약 공개' });
    const shown = () => region.queryByRole('group', { name: '예약 공개 시각' });
    fireEvent.click(toggle);
    expect(shown()).toBeNull();
    expect(screen.queryByRole('alertdialog')).toBeNull();

    fireEvent.click(toggle);
    fireEvent.change(within(shown() as HTMLElement).getByLabelText(/날짜/), {
      target: { value: '2026-11-28' },
    });
    fireEvent.click(toggle);
    fireEvent.click(within(await formLeaveQuestion()).getByRole('button', { name: '계속 입력' }));
    expect(within(shown() as HTMLElement).getByLabelText<HTMLInputElement>(/날짜/).value).toBe(
      '2026-11-28',
    );
    fireEvent.click(toggle);
    fireEvent.click(
      within(await formLeaveQuestion()).getByRole('button', { name: '저장하지 않고 닫기' }),
    );
    await waitFor(() => {
      expect(shown()).toBeNull();
    });
  });

  it('입력한 날짜와 시각을 한국 시간으로 읽어 보낸다', async () => {
    const backend = mount({
      [STATUS]: () =>
        json(200, detail({ status: 'SCHEDULED', scheduledAt: '2026-11-27T15:30:00Z', version: 4 })),
    });
    const { region, form } = await open();

    expect(region.getByRole('button', { name: '예약 공개' }).getAttribute('aria-expanded')).toBe(
      'true',
    );
    expect(form.getByText(/그 시각에 자동으로 공개됩니다/)).toBeDefined();
    // 11월 28일 00:30 KST
    fill(form, '2026-11-28', '00:30');
    fireEvent.click(form.getByRole('button', { name: '예약하기' }));

    expect(
      (await notice()).getByText(/2026\. 11\. 28\..*에 공개하도록 예약했습니다\./),
    ).toBeDefined();
    expect(backend.bodyOf(STATUS)).toEqual({
      status: 'SCHEDULED',
      publishAt: '2026-11-27T15:30:00.000Z',
      version: 3,
    });
    expect(region.getByText('예약')).toBeDefined();
    expect(region.getByText(/^예약 시각 2026\. 11\. 28\./)).toBeDefined();
    expect(names(region)).toEqual(['지금 공개', '예약 시각 변경', '예약 취소']);
    expect(region.queryByRole('group', { name: '예약 공개 시각' })).toBeNull();
  });

  it('지난 시각은 보내지 않고 칸 옆에 오류로 알리며 그 칸으로 초점을 옮긴다', async () => {
    const backend = mount({});
    const { form } = await open();

    // 지금은 12:00 KST. 같은 날 11:59는 지났다
    fill(form, '2026-11-27', '11:59');
    fireEvent.click(form.getByRole('button', { name: '예약하기' }));

    const time = form.getByLabelText(/시각/);
    expect(time.getAttribute('aria-invalid')).toBe('true');
    expect(form.getByText(/이미 지난 시각입니다/).id).toBe(time.getAttribute('aria-describedby'));
    expect(document.activeElement).toBe(time);
    expect(backend.count(STATUS)).toBe(0);

    // 지금과 같은 시각도 받지 않는다(서버는 "지금보다 뒤"만 받는다)
    fill(form, '2026-11-27', '12:00');
    fireEvent.click(form.getByRole('button', { name: '예약하기' }));

    expect(form.getByText(/이미 지난 시각입니다/)).toBeDefined();
    expect(backend.count(STATUS)).toBe(0);
  });

  it('날짜나 시각이 비었으면 칸마다 알리고, Enter로도 예약한다(바깥 폼을 제출하지 않는다)', async () => {
    const backend = mount({
      [STATUS]: () =>
        json(200, detail({ status: 'SCHEDULED', scheduledAt: '2026-12-01T00:00:00Z', version: 4 })),
    });
    const { form } = await open();

    fireEvent.click(form.getByRole('button', { name: '예약하기' }));

    expect(form.getByText('공개할 날짜를 입력해 주세요.')).toBeDefined();
    expect(form.getByText('공개할 시각을 입력해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(form.getByLabelText(/날짜/));

    fill(form, '2026-12-01', '09:00');
    const enter = fireEvent.keyDown(form.getByLabelText(/시각/), { key: 'Enter' });

    expect(enter).toBe(false);
    await waitFor(() => {
      expect(backend.bodyOf(STATUS)).toEqual({
        status: 'SCHEDULED',
        publishAt: '2026-12-01T00:00:00.000Z',
        version: 3,
      });
    });
  });

  it('서버가 시각을 거부하면(400) 그 글을 시각 칸 옆에 보인다', async () => {
    mount({
      [STATUS]: () =>
        problem(400, 'validation', {
          errors: [{ field: 'publishAt', message: '예약 시각은 현재 시각보다 뒤여야 합니다.' }],
        }),
    });
    const { form } = await open();

    fill(form, '2026-11-27', '12:01');
    fireEvent.click(form.getByRole('button', { name: '예약하기' }));

    expect(await form.findByText('예약 시각은 현재 시각보다 뒤여야 합니다.')).toBeDefined();
    expect(document.activeElement).toBe(form.getByLabelText(/시각/));
  });

  it('걸린 예약은 그 시각(KST)에서 고치기 시작하고, 예약을 취소하면 임시가 된다', async () => {
    const backend = mount(
      { [STATUS]: () => json(200, detail({ version: 5 })) },
      detail({ status: 'SCHEDULED', scheduledAt: '2026-12-31T15:00:00Z', version: 4 }),
    );
    const region = await panel();

    fireEvent.click(region.getByRole('button', { name: '예약 시각 변경' }));
    const form = within(region.getByRole('group', { name: '예약 공개 시각' }));

    expect(form.getByLabelText<HTMLInputElement>(/날짜/).value).toBe('2027-01-01');
    expect(form.getByLabelText<HTMLInputElement>(/시각/).value).toBe('00:00');

    fireEvent.click(region.getByRole('button', { name: '예약 취소' }));

    expect((await notice()).getByText('예약을 취소했습니다. 임시 저장 상태입니다.')).toBeDefined();
    expect(backend.bodyOf(STATUS)).toEqual({ status: 'DRAFT', version: 4 });
    expect(names(region)).toEqual(['공개', '예약 공개']);
  });
});

describe('설명이 필요한 이미지', () => {
  it('수와 [그 이미지로 이동]을 미리 보인다', async () => {
    mount({}, detail({ missingDescriptions: 2 }));
    const region = await panel();

    expect(
      region.getByText('설명이 필요한 이미지 2개가 있습니다. 설명을 채워야 공개할 수 있습니다.'),
    ).toBeDefined();
    fireEvent.click(region.getByRole('button', { name: '해당 이미지로 이동' }));

    expect(stage.goToImages).toHaveBeenCalledTimes(1);
  });

  it('본문에 그런 이미지가 없으면(대표 이미지 등) 다른 이미지 항목을 보라고 알림 영역에 보인다', async () => {
    stage.goToImages = vi.fn<() => boolean | undefined>(() => false);
    mount({}, detail({ missingDescriptions: 1 }));
    const region = await panel();

    fireEvent.click(region.getByRole('button', { name: '해당 이미지로 이동' }));

    await waitFor(() => {
      expectVisibleText(
        '본문에는 설명이 필요한 이미지가 없습니다. 대표 이미지 같은 다른 이미지 항목을 확인해 주세요.',
      );
    });
  });

  it('서버가 공개를 거부하면(409 description-required) 수와 이동 버튼으로 안내하고 상태는 그대로다', async () => {
    const backend = mount(
      { [STATUS]: () => problem(409, 'description-required') },
      detail({ missingDescriptions: 2 }),
    );
    const region = await panel();

    fireEvent.click(region.getByRole('button', { name: '공개' }));

    expect(
      await region.findByText(/설명이 필요한 이미지 2개가 있어 공개하지 못했습니다\./),
    ).toBeDefined();
    expect(region.queryByText(/설명을 채워야 공개할 수 있습니다/)).toBeNull();
    expect(region.getByText('임시 저장')).toBeDefined();
    expect(backend.count(STATUS)).toBe(1);
    fireEvent.click(region.getByRole('button', { name: '해당 이미지로 이동' }));
    expect(stage.goToImages).toHaveBeenCalledTimes(1);
    // 다른 관리자가 먼저 고친 경우의 안내와 섞이지 않는다
    expect(region.queryByText('다른 관리자가 먼저 수정했습니다.')).toBeNull();
  });

  it('서버가 실어 준 수(imageCount)가 화면이 아는 수보다 먼저다', async () => {
    mount(
      { [STATUS]: () => problem(409, 'description-required', { imageCount: 3 }) },
      detail({ missingDescriptions: 2 }),
    );
    const region = await panel();

    fireEvent.click(region.getByRole('button', { name: '공개' }));

    expect(
      await region.findByText(/설명이 필요한 이미지 3개가 있어 공개하지 못했습니다\./),
    ).toBeDefined();
  });

  it('화면이 수를 모를 때는 서버의 글을 보인다', async () => {
    mount({
      [STATUS]: () =>
        problem(409, 'description-required', {
          detail: '설명이 필요한 이미지가 1개 있어 공개할 수 없습니다.',
        }),
    });
    const region = await panel();

    fireEvent.click(region.getByRole('button', { name: '공개' }));

    expect(
      await region.findByText('설명이 필요한 이미지가 1개 있어 공개할 수 없습니다.'),
    ).toBeDefined();
  });
});

describe('다른 관리자가 먼저 수정했을 때', () => {
  it('저절로 다시 불러오지 않고, [최신 내용 다시 불러오기]를 누를 때만 불러온다', async () => {
    const backend = mount({
      [STATUS]: () => problem(409, 'conflict'),
      [DETAIL]: () => json(200, detail({ status: 'HIDDEN', version: 9 })),
    });
    const region = await panel();

    fireEvent.click(region.getByRole('button', { name: '공개' }));

    // 제목은 서버가 말한 이유, 본문은 화면이 할 일이다
    expect(await region.findByText('detail of conflict')).toBeDefined();
    expect(region.getByText(/입력한 내용은 사라지니/)).toBeDefined();
    expect(backend.count(DETAIL)).toBe(0);
    expect(region.getByText('임시 저장')).toBeDefined();
    // 지금 내용으로는 다시 보내지 않는다
    expect(region.getByRole('button', { name: '공개' }).getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(region.getByRole('button', { name: '공개' }));
    expect(backend.count(STATUS)).toBe(1);

    fireEvent.click(region.getByRole('button', { name: '최신 내용 다시 불러오기' }));

    expect(await region.findByText('숨김')).toBeDefined();
    expect(backend.count(DETAIL)).toBe(1);
    expect(region.queryByText('detail of conflict')).toBeNull();
    expect(region.getByRole('button', { name: '다시 공개' }).hasAttribute('aria-disabled')).toBe(
      false,
    );
  });
});

describe('바꿀 수 없는 상태', () => {
  it('저장하지 않은 변경이 있으면 먼저 저장하라고 안내하고 보내지 않는다', async () => {
    const backend = mount({});
    const region = await panel();

    fireEvent.click(screen.getByRole('button', { name: '제목 고치기' }));

    expect(
      region.getByText('저장하지 않은 변경이 있습니다. 먼저 저장한 뒤 공개 상태를 변경해 주세요.'),
    ).toBeDefined();
    const publish = region.getByRole('button', { name: '공개' });
    expect(publish.getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(publish);
    fireEvent.click(region.getByRole('button', { name: '예약 공개' }));

    expect(backend.count(STATUS)).toBe(0);
    expect(region.queryByRole('group', { name: '예약 공개 시각' })).toBeNull();
  });

  it('수정 권한이 없으면 버튼을 쓸 수 없고 이유를 글로 적는다', async () => {
    const backend = mount(
      {},
      detail(),
      me({
        superAdmin: false,
        superAdminFeatures: [],
        permissions: ['notice:VIEW'],
        menus: [
          {
            key: 'notice',
            label: '공지 관리',
            group: 'CONTENT',
            zone: 'SITE',
            order: 10,
            personalData: false,
            actions: ['VIEW'],
          },
        ],
      }),
    );
    const region = await panel();

    expect(region.getByText('공개 상태를 변경할 권한이 없습니다.')).toBeDefined();
    for (const button of region.getAllByRole('button')) {
      expect(button.getAttribute('aria-disabled')).toBe('true');
    }
    fireEvent.click(region.getByRole('button', { name: '공개' }));

    expect(backend.count(STATUS)).toBe(0);
  });
});
