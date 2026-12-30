/**
 * `@isaacwell/kasl/prerender`: 고정 페이지를 빌드 단계의 Node에서 HTML로 만든다.
 * Vite 플러그인(`@isaacwell/kasl/vite`)이 쓰는 진입점이다. 사이트 코드가 직접 부를 일은 없다.
 */
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { prerender } from 'react-dom/static';
import { StaticRouterProvider, createStaticHandler, createStaticRouter } from 'react-router';
import type { PublicApp } from '../site/public-app.tsx';
import { type ManifestRoute, buildRouteManifest, routePreload } from '../routing/routes.ts';

/** 앱의 라우트 목록을 만든다. 선언에 문제가 있으면 던진다. */
export function routeManifest(app: PublicApp): ManifestRoute[] {
  return buildRouteManifest(app.routeDefs, app.config);
}

/**
 * 주소 하나의 `#root` 안쪽 HTML을 만든다.
 *
 * - 정적 라우터는 `hydrate={false}`로 쓴다. 기본값은 인라인 `<script>`를 넣어 CSP에 걸린다.
 * - Suspense 안에서 난 오류는 `prerender`가 던지지 않고 대체 화면을 내보내므로 `onError`로 모아서 던진다.
 *
 * @throws 그리는 중에 오류가 하나라도 나면 던진다(빌드 실패)
 */
export async function renderPath(app: PublicApp, pathname: string): Promise<string> {
  const handler = createStaticHandler(app.routes);
  const context = await handler.query(new Request(`http://kasl.invalid${pathname}`));
  if (context instanceof Response) {
    throw new Error(
      `${pathname}: 라우터가 리디렉션을 반환했습니다. 고정 페이지에서는 리디렉션할 수 없습니다`,
    );
  }
  if (context.errors !== null) {
    throw new Error(`${pathname}: 라우터 오류 ${JSON.stringify(context.errors)}`);
  }
  const router = createStaticRouter(handler.dataRoutes, context);
  // 나중에 받는 화면도 미리 만든 HTML에는 그 화면이 들어간다. 받지 못하면 빌드 실패다
  await routePreload(context.matches)?.();

  const errors: unknown[] = [];
  let html = '';
  try {
    const { prelude } = await prerender(
      <QueryClientProvider client={new QueryClient()}>
        <StaticRouterProvider router={router} context={context} hydrate={false} />
      </QueryClientProvider>,
      {
        onError(error) {
          errors.push(error);
        },
      },
    );
    html = await new Response(prelude).text();
  } catch (error) {
    // Suspense 밖에서 난 오류는 prerender가 던진다. 어느 주소인지 알 수 있게 같은 목록에 모은다
    if (!errors.includes(error)) errors.push(error);
  }
  if (errors.length > 0) {
    const details = errors
      .map(
        (error) => `  ${error instanceof Error ? (error.stack ?? error.message) : String(error)}`,
      )
      .join('\n');
    throw new Error(`${pathname}: 프리렌더링 중 오류 ${errors.length}건\n${details}`);
  }
  return html;
}
