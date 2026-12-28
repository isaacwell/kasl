// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { StrictMode, useState } from 'react';
import { Link, Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, describe, expect, it } from 'vitest';
import {
  NoticeArea,
  NoticeProvider,
  useClearCarriedNotices,
  useNotify,
} from '../src/admin/Notice.tsx';

afterEach(cleanup);

function Layout() {
  return (
    <NoticeProvider>
      <NoticeArea focusFallbackId="main" />
      <Outlet />
    </NoticeProvider>
  );
}

/** 요청 상세처럼 같은 화면 안에서 결과를 알리고, 다른 요청으로 옮겨 갈 수 있는 화면 */
function Detail() {
  const notify = useNotify();
  const clearCarried = useClearCarriedNotices();
  const [, setCount] = useState(0);
  return (
    <>
      <button
        onClick={() => {
          notify('글을 나눴습니다.');
        }}
      >
        나누기
      </button>
      <button
        onClick={() => {
          notify('목록으로 돌아왔습니다.', { keepOnNavigate: true });
        }}
      >
        저장하고 이동
      </button>
      <button onClick={clearCarried}>기록</button>
      <button
        onClick={() => {
          setCount((count) => count + 1);
        }}
      >
        다시 그리기
      </button>
      <Link to="/requests/1">요청 1</Link>
      <Link to="/requests/2">요청 2</Link>
      <Link to="/requests/3">요청 3</Link>
    </>
  );
}

function open(strict: boolean) {
  const router = createMemoryRouter(
    [{ element: <Layout />, children: [{ path: '/requests/:id', element: <Detail /> }] }],
    { initialEntries: ['/requests/1'] },
  );
  const app = <RouterProvider router={router} />;
  render(strict ? <StrictMode>{app}</StrictMode> : app);
  return router;
}

const press = (name: string) => {
  fireEvent.click(screen.getByRole('button', { name }));
};

async function goTo(router: ReturnType<typeof open>, id: number) {
  fireEvent.click(screen.getByRole('link', { name: `요청 ${String(id)}` }));
  await waitFor(() => {
    expect(router.state.location.pathname).toBe(`/requests/${String(id)}`);
  });
  // 옮겨 간 뒤에 남은 갱신까지 모두 그린다
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 20));
  });
}

// 읽어 주는 영역(`announce`)에도 같은 글이 있으므로 알림 영역 안에서만 본다
const shown = (text: string) =>
  document.querySelector('[data-kasl-notice-area]')?.textContent.includes(text) ?? false;

describe.each([false, true])('알림 영역(StrictMode %s)', (strict) => {
  it('이 화면의 결과는 다른 화면으로 옮기면 사라진다', async () => {
    const router = open(strict);
    press('나누기');
    expect(shown('글을 나눴습니다.')).toBe(true);
    await goTo(router, 2);
    expect(shown('글을 나눴습니다.')).toBe(false);
  });

  it.each([1, 2, 3])(
    '결과를 알린 뒤 같은 화면에서 다음 일을 %i번 마쳐도, 옮겨 간 화면에 앞의 결과가 되살아나지 않는다',
    async (times) => {
      const router = open(strict);
      press('나누기');
      for (let each = 0; each < times; each += 1) press('기록');
      await goTo(router, 2);
      expect(shown('글을 나눴습니다.')).toBe(false);
      press('다시 그리기');
      expect(shown('글을 나눴습니다.')).toBe(false);
    },
  );

  it('남기기로 한 결과는 다음 화면에 한 번만 보인다', async () => {
    const router = open(strict);
    press('저장하고 이동');
    press('기록');
    await goTo(router, 2);
    expect(shown('목록으로 돌아왔습니다.')).toBe(true);
    await goTo(router, 3);
    expect(shown('목록으로 돌아왔습니다.')).toBe(false);
  });

  it('앞 화면에서 남겨 온 결과는 이 화면에서 다음 일을 마치면 지운다', async () => {
    const router = open(strict);
    press('저장하고 이동');
    await goTo(router, 2);
    press('기록');
    expect(shown('목록으로 돌아왔습니다.')).toBe(false);
  });
});
