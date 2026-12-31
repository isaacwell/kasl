// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../src/api/client.ts';
import { ApiError } from '../src/api/errors.ts';
import { defaultSiteConfig } from '../src/config/site-config.ts';
import {
  type AuthorMeasure,
  AuthorMeasureNotice,
  MEMBER_REPORT_OBJECTIONS_URL,
  REPORT_OBJECTIONS_URL,
  createReportObjectionRoutes,
} from '../src/moderation/index.ts';
import { moderation } from '../src/moderation/site.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import { LeaveDialogProvider } from '../src/site/LeaveDialog.tsx';
import { clearLinkToken } from '../src/site/link-token.ts';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';

/*
 * 조치에 대한 게시자의 의견 제출: 이메일의 링크로 여는 화면과, 로그인한 회원의 조치 안내에 두는 버튼.
 */

const PATH = '/report-objection';

afterEach(() => {
  cleanup();
  clearLinkToken();
  window.sessionStorage.clear();
  window.history.replaceState(null, '', '/');
});

function clientWith(post: (url: string, body: unknown) => Promise<unknown>): ApiClient {
  const never = () => Promise.reject(new Error('부르지 않는 요청'));
  return {
    request: never,
    get: never,
    post: post as ApiClient['post'],
    put: never,
    patch: never,
    delete: never,
    download: never,
    use: () => () => undefined,
  };
}

function openPage(hash: string, client: ApiClient) {
  window.history.replaceState(null, '', `${PATH}${hash}`);
  const routes = createReportObjectionRoutes({
    path: PATH,
    loading: () => <p>loading</p>,
    client,
  });
  const router = createMemoryRouter(
    createPublicRoutes(routes, {
      config: defaultSiteConfig,
      siteName: '견본',
      layout: Outlet,
      notFound: () => <PageHeading>not found</PageHeading>,
    }),
    { initialEntries: [PATH] },
  );
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
}

const write = (text: string) => {
  fireEvent.change(screen.getByLabelText(/^의견/), { target: { value: text } });
};
const send = () => {
  fireEvent.click(screen.getByRole('button', { name: '의견 제출' }));
};

describe('이메일의 링크로 여는 의견 제출 화면', () => {
  it('링크의 값을 주소에서 지우고 의견과 함께 보낸 뒤 결과로 초점을 옮긴다', async () => {
    const post = vi.fn(() => Promise.resolve(undefined));
    openPage('#abc', clientWith(post));
    await screen.findByLabelText(/^의견/);
    expect(window.location.hash).toBe('');
    expect(screen.queryByText(/회원으로 로그인해야/)).toBeNull();

    send();
    expect(await screen.findByText('사이트 운영자에게 보낼 의견을 입력해 주세요.')).toBeDefined();
    expect(post).not.toHaveBeenCalled();
    write(' 제 사진입니다. ');
    send();

    const done = await screen.findByText(/^의견을 제출했습니다/);
    expect(post).toHaveBeenCalledWith(REPORT_OBJECTIONS_URL, {
      token: 'abc',
      body: '제 사진입니다.',
    });
    expect(document.activeElement).toBe(done);
    expect(screen.queryByLabelText(/^의견/)).toBeNull();
  });

  it('회원에게 보낸 링크이면 그 회원으로 로그인해야 한다고 먼저 알린다', async () => {
    openPage(
      '#m.abc',
      clientWith(() => Promise.resolve(undefined)),
    );

    expect(await screen.findByText(/이메일을 받은 회원으로 로그인해야/)).toBeDefined();
  });

  it('사용할 수 없는 링크이면 서버의 안내를 표시하고 작성한 의견을 그대로 둔다', async () => {
    const why = '이 링크로는 의견을 제출할 수 없습니다.';
    openPage(
      '#used',
      clientWith(() =>
        Promise.reject(
          new ApiError('validation', 400, {
            code: 'validation',
            errors: [{ field: 'token', message: why }],
          }),
        ),
      ),
    );
    await screen.findByLabelText(/^의견/);
    write('제 사진입니다.');
    send();

    expect((await screen.findByText(why)).closest('[role="alert"]')).not.toBeNull();
    expect(screen.getByLabelText<HTMLTextAreaElement>(/^의견/).value).toBe('제 사진입니다.');
  });

  it('링크 없이 열면 이메일의 링크로 열라고 안내하고 입력란을 두지 않는다', async () => {
    openPage(
      '',
      clientWith(() => Promise.resolve(undefined)),
    );

    expect(await screen.findByText(/이메일의 링크로 열어야/)).toBeDefined();
    expect(screen.queryByRole('textbox')).toBeNull();
  });

  it('사이트 묶음은 주소를 정했을 때만 화면을 더한다', () => {
    const paths = (module: ReturnType<typeof moderation>) =>
      module.routes.map((route) => route.path);
    expect(paths(moderation())).not.toContain(PATH);
    expect(paths(moderation({ objectionPath: PATH }))).toContain(PATH);
  });
});

describe('게시자의 조치 안내에서 의견 제출하기', () => {
  const MEASURE: AuthorMeasure = { state: 'BLOCK', factOnly: false, objection: 'AVAILABLE' };

  function renderNotice(
    measure: AuthorMeasure,
    client: ApiClient,
    target?: { type: string; id: number },
  ) {
    const onObjectionSubmitted = vi.fn();
    const router = createMemoryRouter([
      {
        path: '/',
        element: (
          <LeaveDialogProvider>
            <AuthorMeasureNotice
              measure={measure}
              client={client}
              onObjectionSubmitted={onObjectionSubmitted}
              {...(target === undefined ? {} : { target })}
            />
          </LeaveDialogProvider>
        ),
      },
    ]);
    render(<RouterProvider router={router} />);
    return onObjectionSubmitted;
  }

  it('대화상자에서 제출하면 글의 종류와 번호로 보내고, 닫으면 버튼 대신 제출했다는 글로 초점이 간다', async () => {
    const post = vi.fn(() => Promise.resolve(undefined));
    const submitted = renderNotice(MEASURE, clientWith(post), { type: 'member-post', id: 7 });
    fireEvent.click(screen.getByRole('button', { name: '조치에 대한 의견 제출' }));
    const dialog = within(screen.getByRole('dialog', { name: '조치에 대한 의견 제출' }));
    write('제 사진입니다.');
    fireEvent.click(dialog.getByRole('button', { name: '의견 제출' }));
    await dialog.findByText(/^의견을 제출했습니다/);
    fireEvent.click(dialog.getByRole('button', { name: '닫기' }));

    expect(post).toHaveBeenCalledWith(MEMBER_REPORT_OBJECTIONS_URL, {
      targetType: 'member-post',
      targetId: 7,
      body: '제 사진입니다.',
    });
    expect(submitted).toHaveBeenCalledTimes(1);
    expect(screen.queryByRole('button', { name: '조치에 대한 의견 제출' })).toBeNull();
    await waitFor(() => {
      expect(document.activeElement).toBe(
        screen.getByText(/^이 조치에 대한 의견을 제출하셨습니다/),
      );
    });
  });

  it('제출하지 않은 의견이 있으면 닫기 전에 확인한다', () => {
    renderNotice(
      MEASURE,
      clientWith(() => Promise.resolve(undefined)),
      { type: 'member-post', id: 7 },
    );
    fireEvent.click(screen.getByRole('button', { name: '조치에 대한 의견 제출' }));
    write('제 사진입니다.');
    fireEvent.click(screen.getByRole('button', { name: '취소' }));

    expect(screen.getByRole('alertdialog').textContent).toContain(
      '의견을 아직 제출하지 않았습니다',
    );
  });

  it('글을 알려 주지 않았거나 이미 제출했으면 버튼이 없다', () => {
    const client = clientWith(() => Promise.resolve(undefined));
    renderNotice(MEASURE, client);
    expect(screen.queryByRole('button')).toBeNull();
    cleanup();
    renderNotice({ ...MEASURE, objection: 'ANSWERED' }, client, { type: 'member-post', id: 7 });
    expect(screen.queryByRole('button')).toBeNull();
    expect(screen.getByText(/검토하고 결과를 이메일로 알려 드렸습니다/)).toBeDefined();
  });
});
