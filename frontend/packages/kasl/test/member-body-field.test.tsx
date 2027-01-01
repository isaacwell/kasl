// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, cleanup, render, screen, waitFor, within } from '@testing-library/react';
import { createRef } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../src/api/client.ts';
import { ApiError } from '../src/api/errors.ts';
import {
  MemberBodyField,
  type MemberBodyFieldHandle,
  type MemberBodyFieldProps,
} from '../src/member/MemberBodyField.tsx';
import { createMemberApi } from '../src/member/api.ts';
import { MEMBER_DRAFT_PREFIX } from '../src/member/drafts.ts';
import { draftKey } from '../src/editor/draft.ts';
import { setMemberHint } from '../src/site/member-hint.ts';

/*
 * 회원의 본문 칸: 관리자와 같은 편집기를 쓰되 회원에게 다른 것(이미지·동영상 버튼, 접근성 문제는 안내, 작성분의 주인)을 본다.
 * 실제 입력·키보드·좁은 화면·axe는 데모 사이트의 E2E(`e2e/public/member-posts.spec.ts`)가 본다.
 */

const SETTINGS = {
  imagesEnabled: true,
  maxImageBytes: 5_000_000,
  maxImages: 20,
  maxVideos: 10,
  videoProviders: [{ id: 'youtube', label: 'YouTube', urlPatterns: [] }],
};

beforeEach(() => {
  setMemberHint(true);
});
afterEach(() => {
  cleanup();
  window.sessionStorage.clear();
  window.localStorage.clear();
});

type Routes = Record<string, () => unknown>;

function clientOf(routes: Routes): ApiClient {
  const all: Routes = {
    'GET /api/member/me': () => ({
      id: 7,
      terms: { agreementRequired: false },
    }),
    'GET /api/member/editor': () => SETTINGS,
    'POST /api/member/auth/logout': () => undefined,
    ...routes,
  };
  const call = (key: string) =>
    new Promise((resolve) => {
      const route = all[key];
      if (route === undefined) throw new ApiError('not-found', 404, {});
      resolve(route());
    });
  return {
    get: (url: string) => call(`GET ${url}`),
    post: (url: string) => call(`POST ${url}`),
  } as unknown as ApiClient;
}

async function renderField(props: Partial<MemberBodyFieldProps> = {}, routes: Routes = {}) {
  const handleRef = createRef<MemberBodyFieldHandle>();
  const queryClient = new QueryClient();
  const tree = (more: Partial<MemberBodyFieldProps> = {}) => (
    <QueryClientProvider client={queryClient}>
      <MemberBodyField
        label="내용"
        required
        client={client}
        handleRef={handleRef}
        {...props}
        {...more}
      />
    </QueryClientProvider>
  );
  const client = clientOf(routes);
  const view = render(tree());
  const editor = await screen.findByRole('textbox', { name: '내용' }, { timeout: 20_000 });
  return {
    editor,
    handle: () => handleRef.current!,
    rerender: (more: Partial<MemberBodyFieldProps>) => {
      view.rerender(tree(more));
    },
    unmount: view.unmount,
    queryClient,
  };
}

const TABLE_WITHOUT_TITLE =
  '<h4>차례를 건너뛴 제목</h4><table><tbody><tr><td><p>가</p></td></tr></tbody></table>';

describe('회원의 본문 칸', () => {
  it('관리자와 같은 도구가 있고, 회원 업로드를 끈 사이트에는 이미지 버튼이, 동영상 출처가 없는 사이트에는 동영상 버튼이 없다', async () => {
    await renderField();
    const toolbar = screen.getByRole('toolbar');
    const names = () =>
      within(screen.getByRole('toolbar'))
        .getAllByRole('button')
        .map((button) => button.getAttribute('aria-label') ?? button.textContent);
    expect(within(toolbar).getAllByRole('button').length).toBeGreaterThan(15);
    const full = names();
    expect(full.some((name) => name.includes('이미지'))).toBe(true);
    expect(full.some((name) => name.includes('동영상'))).toBe(true);
    cleanup();

    await renderField(
      {},
      {
        'GET /api/member/editor': () => ({ ...SETTINGS, imagesEnabled: false, videoProviders: [] }),
      },
    );
    expect(names().some((name) => name.includes('이미지'))).toBe(false);
    expect(names().some((name) => name.includes('동영상'))).toBe(false);
  });

  it('제목 없는 표와 건너뛴 제목은 안내만 하고 저장할 수 있다', async () => {
    const { handle } = await renderField({
      initialValue: { html: TABLE_WITHOUT_TITLE, images: [] },
    });
    await waitFor(() => {
      expect(document.querySelectorAll('[data-kasl-issues] li').length).toBeGreaterThan(0);
    });
    const issues = document.querySelector('[data-kasl-issues]')!;
    expect(issues.textContent).toContain('안내');
    expect(issues.textContent).not.toContain('오류');
    let request: ReturnType<MemberBodyFieldHandle['read']> = null;
    act(() => {
      request = handle().read();
    });
    expect(request).toMatchObject({ images: [] });
  });

  it('이미지의 대체 텍스트나 장식용 선택이 없으면 저장하지 않고 칸 아래에 이유를 보인다', async () => {
    const { handle } = await renderField({
      initialValue: { html: '<figure><img data-kasl-file="f1" alt=""></figure>', images: [] },
    });
    let request: unknown = 'none';
    act(() => {
      request = handle().read();
    });
    expect(request).toBeNull();
    // 같은 글이 낭독 영역에도 들어가므로 입력란 아래의 오류만 본다
    expect(screen.getByText(/수정해야 저장할 수 있는 항목이 1개/, { selector: 'p' })).toBeTruthy();
  });

  it('빈 본문은 필수 안내를 보이고, 서버가 본문을 거부하면 그 이유를 보인다', async () => {
    const { handle } = await renderField();
    act(() => {
      expect(handle().read()).toBeNull();
    });
    // 같은 글이 낭독 영역에도 잠시 들어가므로 칸 옆의 오류만 본다
    expect(
      screen.getByText('내용 입력란이 비어 있습니다. 내용을 입력해 주세요.', { selector: 'p' }),
    ).toBeTruthy();
    act(() => {
      expect(handle().check()).toBe(false);
    });
    cleanup();

    const second = await renderField({ initialValue: { html: '<p>글</p>', images: [] } });
    second.rerender({
      saveError: new ApiError('validation', 400, {
        errors: [{ field: 'body.html', message: '본문이 너무 깁니다.' }],
      }),
    });
    expect(screen.getByText(/본문이 너무 깁니다\./)).toBeTruthy();
  });

  it('편집기를 불러오기 전에 저장하면 이유를 보이고, 설정을 받지 못하면 다시 불러올 수 있다', async () => {
    let fail = true;
    const handleRef = createRef<MemberBodyFieldHandle>();
    render(
      <QueryClientProvider client={new QueryClient()}>
        <MemberBodyField
          label="내용"
          handleRef={handleRef}
          client={clientOf({
            'GET /api/member/editor': () => {
              if (fail) throw new ApiError('server', 500, {});
              return SETTINGS;
            },
          })}
        />
      </QueryClientProvider>,
    );
    act(() => {
      expect(handleRef.current!.read()).toBeNull();
    });
    // 칸 아래에 보이고 낭독기에도 읽힌다
    const notReady = { selector: 'p' };
    expect(screen.getByText(/편집기를 아직 불러오지 못했습니다/, notReady)).toBeTruthy();
    const reload = await screen.findByRole('button', { name: '편집기 다시 불러오기' });
    fail = false;
    act(() => {
      reload.click();
    });
    expect(await screen.findByRole('textbox', { name: '내용' }, { timeout: 20_000 })).toBeTruthy();
    expect(screen.queryByText(/편집기를 아직 불러오지 못했습니다/, notReady)).toBeNull();
  });

  it('세션이 끝나 화면을 떠나면 작성분이 남아 복구를 묻고, 그냥 떠나거나 로그아웃하면 지운다', async () => {
    const key = draftKey(
      window.location.host,
      '7',
      `${window.location.pathname}${window.location.search}`,
      MEMBER_DRAFT_PREFIX,
    );
    const draft = JSON.stringify({ html: '<p>쓰던 글</p>', images: [], version: null, savedAt: 1 });
    window.sessionStorage.setItem(key, draft);
    const first = await renderField();
    expect(screen.getByText('저장하지 않은 작성 내용이 있습니다')).toBeTruthy();
    act(() => {
      screen.getByRole('button', { name: '복구' }).click();
    });
    await waitFor(() => {
      expect(screen.getByRole('textbox', { name: '내용' }).textContent).toContain('쓰던 글');
    });

    // 세션이 끝나 로그인 화면으로 간다
    setMemberHint(false);
    first.unmount();
    await new Promise((resolve) => setTimeout(resolve, 10));
    expect(window.sessionStorage.getItem(key)).not.toBeNull();

    // 쓰던 것을 두고 다른 화면으로 간다
    setMemberHint(true);
    const second = await renderField();
    act(() => {
      screen.getByRole('button', { name: '복구' }).click();
    });
    second.unmount();
    await waitFor(() => {
      expect(window.sessionStorage.getItem(key)).toBeNull();
    });

    window.sessionStorage.setItem(key, draft);
    await createMemberApi(clientOf({})).logout();
    expect(window.sessionStorage.getItem(key)).toBeNull();
  });

  it('제목을 함께 보관하고 복구하면 돌려준다. 제목만 썼어도 보관한다', async () => {
    const key = draftKey(
      window.location.host,
      '7',
      `${window.location.pathname}${window.location.search}`,
      MEMBER_DRAFT_PREFIX,
    );
    const first = await renderField({ draftTitle: '' });
    first.rerender({ draftTitle: '쓰던 제목' });
    await waitFor(
      () => {
        expect(JSON.parse(window.sessionStorage.getItem(key) ?? '{}')).toMatchObject({
          title: '쓰던 제목',
        });
      },
      { timeout: 3000 },
    );
    setMemberHint(false);
    first.unmount();
    await new Promise((resolve) => setTimeout(resolve, 10));

    setMemberHint(true);
    const onRestoreTitle = vi.fn();
    await renderField({ draftTitle: '', onRestoreTitle });
    expect(
      screen.getByText(/자동으로 보관한 제목과 "내용" 입력란의 글입니다/, {
        selector: '[data-kasl-notice-message]',
      }),
    ).toBeTruthy();
    act(() => {
      screen.getByRole('button', { name: '복구' }).click();
    });
    expect(onRestoreTitle).toHaveBeenCalledWith('쓰던 제목');
  });

  it('저장 요청에 글을 쓰기 시작한 회원의 id를 싣고, 그 뒤에 로그인한 회원이 바뀌어도 그대로다', async () => {
    let id = 7;
    const view = await renderField(
      { initialValue: { html: '<p>글</p>', images: [] } },
      { 'GET /api/member/me': () => ({ id, terms: { agreementRequired: false } }) },
    );
    expect(view.handle().read()).toMatchObject({ html: '<p>글</p>', writerId: 7 });
    id = 8;
    await act(() => view.queryClient.refetchQueries());
    expect(view.handle().read()).toMatchObject({ html: '<p>글</p>', writerId: 7 });
  });

  it('로그인하면 다른 회원의 작성분만 지운다: 비밀번호, 소셜 로그인, 화면을 연 뒤 처음 받은 내 정보', async () => {
    const keyOf = (id: string) =>
      draftKey('example.org:8443', id, '/posts/new', MEMBER_DRAFT_PREFIX);
    const kept = () => ['7', '8', '77'].filter((id) => window.sessionStorage.getItem(keyOf(id)));
    const fill = () => {
      for (const id of ['7', '8', '77']) window.sessionStorage.setItem(keyOf(id), '{}');
    };
    const me = () => ({ id: 7, terms: { agreementRequired: false } });
    const memberApi = createMemberApi(
      clientOf({
        'POST /api/member/auth/login': me,
        'POST /api/member/auth/social/naver/callback': me,
      }),
    );

    fill();
    await memberApi.login('a@example.org', 'password');
    expect(kept()).toEqual(['7']);
    fill();
    await memberApi.socialLogin('naver', 'code', 'state');
    expect(kept()).toEqual(['7']);
    fill();
    await renderField();
    expect(kept()).toEqual(['7']);
  });
});
