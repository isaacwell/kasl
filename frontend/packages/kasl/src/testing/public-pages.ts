/** 백엔드의 `PublicPageProvider` 하나가 맡는 공개 주소. 사이트의 `src/generated/site-api.ts`에 적힌다(`publicPages`) */
export interface PublicPages {
  /** 언어 접두어를 뺀 주소 패턴 */
  patterns: readonly string[];
  /** 프론트의 라우트에 꼭 있어야 하는지(`PublicPageProvider.routeRequired`) */
  routeRequired: boolean;
}

/** 프론트의 라우트 하나 */
export interface PublicRouteLine {
  /** 언어 접두어를 뺀 주소 패턴 */
  pattern: string;
  render: string;
}

/**
 * 프론트의 라우트와 백엔드가 맡는 공개 주소를 비교한다. 앱이 시작할 때 백엔드가 하는 검사(`web.internal.RouteTable`의 `routed`,
 * `mismatches`)와 같은 규칙이다: 어긋난 채 배포하면 앱이 시작하지 않는다.
 *
 * - `render: 'server'` 라우트마다 같은 글자의 패턴을 맡는 제공자가 있어야 한다.
 * - 제공자의 패턴은 모두 라우트에 있어야 한다. 꼭 있지 않아도 되는 제공자(코어·선택 모듈의 것)는 라우트가 하나도 없을 때만 넘어간다.
 *
 * @returns 어긋난 점. 없으면 빈 목록
 */
export function publicPageMismatches(
  routes: readonly PublicRouteLine[],
  pages: readonly PublicPages[],
): string[] {
  const routed = new Set(routes.map((route) => route.pattern));
  const used = pages.filter(
    (page) => page.routeRequired || page.patterns.some((pattern) => routed.has(pattern)),
  );
  const provided = new Set(used.flatMap((page) => page.patterns));
  const withoutProvider = new Set(
    routes
      .filter((route) => route.render === 'server' && !provided.has(route.pattern))
      .map((route) => route.pattern),
  );
  return [
    ...[...withoutProvider].map(
      (pattern) =>
        `render: 'server' 라우트 ${pattern}: 같은 주소를 맡는 백엔드의 PublicPageProvider가 없습니다`,
    ),
    ...[...provided]
      .filter((pattern) => !routed.has(pattern))
      .map((pattern) => `백엔드 PublicPageProvider의 주소 ${pattern}: 프론트의 라우트에 없습니다`),
  ];
}
