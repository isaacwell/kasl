// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { RouterProvider, createBrowserRouter } from 'react-router';
import { afterEach, expect, it } from 'vitest';
import { useNavigateWithNotice, useNavigationNotice } from '../src/site/navigation-notice.tsx';

afterEach(() => {
  cleanup();
  window.history.replaceState(null, '', '/');
});

function Write() {
  const navigate = useNavigateWithNotice();
  return <button onClick={() => void navigate('/post', '글을 등록했습니다.')}>등록</button>;
}

function Post() {
  return <p data-testid="notice">{useNavigationNotice()}</p>;
}

function open() {
  const router = createBrowserRouter([
    { path: '/', element: <Write /> },
    { path: '/post', element: <Post /> },
  ]);
  render(<RouterProvider router={router} />);
  return router;
}

const notice = () => screen.queryByTestId('notice')?.textContent;

it('옮겨 온 화면의 결과 안내는 그 화면에 있는 동안만 보이고, 새로 고치면 다시 보이지 않는다', async () => {
  const router = open();
  fireEvent.click(await screen.findByRole('button', { name: '등록' }));
  await waitFor(() => {
    expect(notice()).toBe('글을 등록했습니다.');
  });
  // 기록에서는 안내만 지우고 라우터의 값(key, idx)은 남긴다
  await waitFor(() => {
    expect(window.history.state).toMatchObject({ usr: null });
  });
  expect(window.history.state).toHaveProperty('key');
  expect(window.history.state).toHaveProperty('idx', 1);
  expect(notice()).toBe('글을 등록했습니다.');
  cleanup();
  router.dispose();

  // 새로 고침: 라우터가 브라우저의 기록을 다시 읽는다
  const again = open();
  expect((await screen.findByTestId('notice')).textContent).toBe('');
  again.dispose();
});
