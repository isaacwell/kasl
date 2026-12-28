// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { RouterProvider, createMemoryRouter, useNavigate, useSearchParams } from 'react-router';
import { afterEach, describe, expect, it } from 'vitest';
import { useSearchDraft } from '../src/site/index.ts';

afterEach(() => {
  cleanup();
});

describe('useSearchDraft', () => {
  function Search() {
    const [params] = useSearchParams();
    const navigate = useNavigate();
    const [typed, setTyped] = useSearchDraft(params.get('q') ?? '');
    return (
      <form
        onSubmit={(event) => {
          event.preventDefault();
          void navigate(`?q=${typed}`);
        }}
      >
        <input
          aria-label="검색어"
          value={typed}
          onChange={(event) => {
            setTyped(event.target.value);
          }}
        />
        <button type="submit">검색</button>
      </form>
    );
  }
  const box = () => screen.getByRole<HTMLInputElement>('textbox', { name: '검색어' });

  it('두 번 검색한 뒤 뒤로 가면 칸도 앞 검색어로 돌아가고, 다시 앞으로 가면 나중 검색어다', async () => {
    const router = createMemoryRouter([{ path: '/', element: <Search /> }]);
    render(<RouterProvider router={router} />);
    for (const q of ['가', '나']) {
      fireEvent.change(box(), { target: { value: q } });
      expect(box().value).toBe(q);
      await act(async () => {
        fireEvent.click(screen.getByRole('button', { name: '검색' }));
        await Promise.resolve();
      });
      expect(router.state.location.search).toBe(`?q=${q}`);
    }
    await act(() => router.navigate(-1));
    expect(box().value).toBe('가');
    await act(() => router.navigate(1));
    expect(box().value).toBe('나');
  });
});
