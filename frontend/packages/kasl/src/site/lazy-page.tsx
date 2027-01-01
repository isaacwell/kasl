import { type ComponentType, createElement, useEffect, useState } from 'react';

/** 나중에 받는 화면. 라우트의 `page`에 그대로 넣는다 */
export type LazyPage<Props extends object = object> = ComponentType<Props> & {
  /**
   * 화면의 코드를 미리 받는다. 여러 번 불러도 한 번만 받고, 받지 못하면 다음 부름이 다시 받는다.
   * 첫 화면은 이것이 끝난 뒤에 그린다: 미리 만든 HTML과 브라우저의 첫 렌더가 같은 화면이 된다
   */
  preload: () => Promise<void>;
};

/**
 * 화면의 코드를 그 화면을 열 때 받게 한다: `page: lazyPage(async () => (await import('./NoticePage.tsx')).NoticePage, Loading)`.
 * 모든 방문자가 처음에 받는 파일이 작아진다. 라우트의 주소·제목·설명은 처음부터 있어야 하므로 이 함수 밖에 둔다.
 *
 * - 처음 연 주소의 화면이면 코드를 받은 뒤에 앱을 시작한다. 그동안 서버의 첫 HTML이 그대로 보인다.
 * - 화면 안에서 옮겨 오면 받는 동안 `loading`을 그린다. 데이터를 기다릴 때와 같은 부품(`<Loading />`)을 넘기면 화면 낭독기에도 같은
 *   방식으로 알린다. 제목(`<PageHeading>`)은 화면이 그려진 뒤에 초점을 받는다.
 * - 받지 못하면(연결 끊김, 배포로 옛 파일이 없어짐) 오류를 던져 라우트의 오류 화면이 [새로 고침]을 보인다. 화면의 일부만 나중에 받는
 *   부품은 `Failed`를 넘긴다: 그 자리만 바뀌고 이미 보이는 내용은 남는다.
 *
 * React의 `lazy`를 쓰지 않는 까닭: 이미 받은 화면도 한 번 멈췄다가 그려 첫 렌더가 첫 HTML과 달라진다.
 *
 * @param load 화면 부품을 받아 돌려주는 함수. 안에서 `import()`를 부른다
 * @param Fallback 받는 동안 그릴 것. 화면과 같은 props를 받는다. 없으면 비워 둔다
 * @param Failed 받지 못했을 때 그릴 것. 없으면 오류를 던진다
 */
export function lazyPage<Props extends object = object>(
  load: () => Promise<ComponentType<Props>>,
  Fallback?: ComponentType<Props>,
  Failed?: ComponentType<Props>,
): LazyPage<Props> {
  let loaded: ComponentType<Props> | null = null;
  let loading: Promise<void> | null = null;
  const preload = (): Promise<void> => {
    loading ??= load().then(
      (component) => {
        loaded = component;
      },
      (error: unknown) => {
        loading = null;
        throw error;
      },
    );
    return loading;
  };

  function LazyPageView(props: Props) {
    const [Page, setPage] = useState<ComponentType<Props> | null>(() => loaded);
    const [failure, setFailure] = useState<{ error: unknown } | null>(null);
    useEffect(() => {
      if (Page !== null) return undefined;
      let active = true;
      preload().then(
        () => {
          if (active) setPage(() => loaded);
        },
        (error: unknown) => {
          if (!active) return;
          if (Failed !== undefined) console.error('[kasl] 화면의 일부를 받지 못했습니다', error);
          setFailure({ error });
        },
      );
      return () => {
        active = false;
      };
    }, [Page]);
    if (failure !== null) {
      if (Failed === undefined) throw failure.error;
      return createElement(Failed, props);
    }
    if (Page !== null) return createElement(Page, props);
    return Fallback === undefined ? null : createElement(Fallback, props);
  }
  return Object.assign(LazyPageView, { preload });
}

/** 라우트의 화면이 나중에 받는 것이면 그 받기, 아니면 undefined */
export function preloadOf(page: unknown): LazyPage['preload'] | undefined {
  return typeof page === 'function' && 'preload' in page && typeof page.preload === 'function'
    ? (page.preload as LazyPage['preload'])
    : undefined;
}
