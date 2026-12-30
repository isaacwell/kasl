// @vitest-environment jsdom
import { act, render, screen, waitFor } from '@testing-library/react';
import { Outlet } from 'react-router';
import { type MockInstance, afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderPath } from '../src/prerender/index.tsx';
import { type LazyPage, lazyPage, preloadOf } from '../src/site/lazy-page.tsx';
import { PRERENDER_ATTRIBUTE, createPublicApp } from '../src/site/public-app.tsx';
import { defaultSiteConfig } from '../src/config/site-config.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { track, unmountAll } from './mounted.ts';

/*
 * 화면을 열 때 코드를 받는 `lazyPage`: 첫 렌더가 미리 만든 HTML과 같은지, 받는 동안과 받지 못했을 때 무엇이 보이는지.
 */

function Page() {
  return <PageHeading>나중에 받은 화면</PageHeading>;
}
const Loading = () => <p>불러오는 중</p>;

/** 테스트가 끝내는 때를 정하는 받기 */
function deferred() {
  let resolve: (page: typeof Page) => void = () => undefined;
  let reject: (error: Error) => void = () => undefined;
  const promise = new Promise<typeof Page>((yes, no) => {
    resolve = yes;
    reject = no;
  });
  return { promise, resolve, reject };
}

function addRoot(html: string): HTMLElement {
  const root = document.createElement('div');
  root.id = 'root';
  root.innerHTML = html;
  root.setAttribute(PRERENDER_ATTRIBUTE, 'prerender');
  document.body.append(root);
  return root;
}

const appOf = (page: LazyPage) =>
  createPublicApp({
    config: defaultSiteConfig,
    siteName: 'KASL',
    routes: [{ path: '/', page, render: 'prerender', title: 'Lazy', description: 'd' }],
    layout: () => (
      <main>
        <Outlet />
      </main>
    ),
    notFound: () => null,
  });

let consoleError: MockInstance<typeof console.error>;

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
  consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined);
});

afterEach(() => {
  unmountAll();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
});

describe('lazyPage', () => {
  it('미리 받은 화면은 첫 렌더에 바로 그린다. 여러 번 불러도 한 번만 받는다', async () => {
    const load = vi.fn(() => Promise.resolve(() => <h1>화면</h1>));
    const Lazy = lazyPage(load, Loading);
    await Promise.all([Lazy.preload(), Lazy.preload()]);

    render(<Lazy />);

    expect(screen.getByRole('heading', { name: '화면' })).toBeDefined();
    expect(load).toHaveBeenCalledOnce();
  });

  it('받는 동안 표시를 보이고, 받으면 화면으로 바꾼다', async () => {
    const Lazy = lazyPage(() => Promise.resolve(() => <h1>화면</h1>), Loading);

    render(<Lazy />);

    expect(screen.getByText('불러오는 중')).toBeDefined();
    expect(await screen.findByRole('heading', { name: '화면' })).toBeDefined();
    expect(screen.queryByText('불러오는 중')).toBeNull();
  });

  it('화면의 일부는 받지 못하면 그 자리만 안내로 바꾸고, 다음에는 다시 받는다', async () => {
    const load = vi
      .fn<() => Promise<() => React.ReactNode>>()
      .mockRejectedValueOnce(new Error('네트워크'))
      .mockResolvedValue(() => <p>댓글</p>);
    const Lazy = lazyPage(load, Loading, () => <p role="alert">받지 못했습니다</p>);

    const first = render(<Lazy />);
    expect((await screen.findByRole('alert')).textContent).toBe('받지 못했습니다');
    first.unmount();

    render(<Lazy />);
    expect(await screen.findByText('댓글')).toBeDefined();
  });

  it('나중에 받는 화면이 아니면 미리 받을 것이 없다', () => {
    expect(preloadOf(Page)).toBeUndefined();
    expect(preloadOf(lazyPage(() => Promise.resolve(Page)))).toBeTypeOf('function');
  });
});

describe('공개 앱의 첫 화면이 나중에 받는 화면일 때', () => {
  it('미리 만든 HTML에는 불러오는 표시가 아니라 그 화면이 있다', async () => {
    const html = await renderPath(appOf(lazyPage(() => Promise.resolve(Page), Loading)), '/');

    expect(html).toContain('나중에 받은 화면');
    expect(html).not.toContain('불러오는 중');
  });

  it('코드를 받는 동안 첫 HTML을 그대로 두고, 받은 뒤 그 요소에 이어서 동작한다', async () => {
    const html = await renderPath(appOf(lazyPage(() => Promise.resolve(Page), Loading)), '/');
    const root = addRoot(html);
    const heading = root.querySelector('h1');
    expect(heading).not.toBeNull();
    const code = deferred();

    act(() => {
      track(appOf(lazyPage(() => code.promise, Loading)).mount());
    });
    expect(root.innerHTML).toBe(html);

    await act(async () => {
      code.resolve(Page);
      await code.promise;
    });
    await waitFor(() => {
      expect(document.title).toBe('Lazy - KASL');
    });
    expect(root.querySelector('h1')).toBe(heading);
    // 서버용 렌더러와 브라우저 렌더러를 한 프로세스에서 쓴다는 React의 경고는 이 테스트에서만 난다
    expect(consoleError.mock.calls.flat()).not.toContain('[kasl] hydration 오류');
  });

  it('코드를 받지 못하면 빈 화면이 아니라 [새로 고침]이 있는 안내를 보인다', async () => {
    const root = addRoot('<main><h1>미리 만든 화면</h1></main>');

    act(() => {
      track(appOf(lazyPage(() => Promise.reject(new Error('404')), Loading)).mount());
    });

    expect(await screen.findByRole('button', { name: '새로 고침' })).toBeDefined();
    expect(root.textContent).not.toContain('미리 만든 화면');
  });

  it('받는 동안 앱을 내리면 나중에 그리지 않는다', async () => {
    const root = addRoot('<h1>미리 만든 화면</h1>');
    const code = deferred();
    const unmount = appOf(lazyPage(() => code.promise, Loading)).mount();
    unmount();

    await act(async () => {
      code.resolve(Page);
      await code.promise;
    });

    expect(root.innerHTML).toBe('<h1>미리 만든 화면</h1>');
  });
});
