// OpenAPI 명세를 TypeScript 타입의 글자로 바꾼다. 사이트의 `kasl-gen-api`와 코어의 `scripts/gen-api.js`가 함께 쓴다.
import openapiTS, { NULL, astToString, tsUnion } from 'openapi-typescript';
import ts from 'typescript';

// 머리 주석에는 명령을 적지 않는다: 명령 이름이 바뀌어도 생성 파일이 모두 다시 바뀌지 않게
const HEADER = '// 만든 파일이다. 손으로 고치지 않는다.\n\n';

/** 명세에서 본문 출력본(Java의 `RenderedHtml`)을 가리는 문자열 형식. 백엔드의 `OpenApiExportConfiguration`이 적는다 */
const RENDERED_HTML_FORMAT = 'kasl-rendered-html';

/** 명세에서 백엔드의 `PublicPageProvider`가 맡는 주소를 적은 확장 항목. 백엔드의 `OpenApiExportConfiguration`이 적는다 */
const PUBLIC_PAGES_EXTENSION = 'x-kasl-public-pages';

/**
 * 백엔드의 `PublicPageProvider`가 맡는 공개 주소를 값으로 내보내는 글자. 사이트의 기본 테스트(`kaslSuites`)가 프론트의 라우트와 비교한다.
 *
 * @param {object} spec 명세
 */
export function publicPagesSource(spec) {
  const pages = /** @type {Record<string, unknown>} */ (spec)[PUBLIC_PAGES_EXTENSION];
  if (!Array.isArray(pages)) {
    throw new Error(
      `명세에 ${PUBLIC_PAGES_EXTENSION}가 없습니다. 백엔드의 KASL과 프론트의 @isaacwell/kasl-config가 같은 버전인지 확인하세요`,
    );
  }
  const lines = pages.map(
    ({ patterns, routeRequired }) =>
      `  { patterns: ${JSON.stringify(patterns)}, routeRequired: ${String(routeRequired)} },\n`,
  );
  return (
    '\n/** 백엔드의 `PublicPageProvider`가 맡는 공개 주소. 기본 테스트(`kaslSuites`)가 프론트의 라우트와 비교한다 */\n' +
    `export const publicPages = [\n${lines.join('')}] as const;\n`
  );
}

/**
 * 본문 출력본은 `string`이 아니라 `RenderedHtml`로 적는다: 정화하지 않은 문자열을 `BodyHtml`에 넣으면 타입 오류가 난다.
 *
 * @param {Parameters<typeof openapiTS>[0]} spec 명세(객체나 파일 주소)
 * @param {string} renderedHtmlModule 타입 `RenderedHtml`을 가져올 곳. 명세에 출력본이 없으면 가져오지 않는다
 */
export async function apiTypes(spec, renderedHtmlModule) {
  let used = false;
  const ast = await openapiTS(spec, {
    transform(schema) {
      if (schema.format !== RENDERED_HTML_FORMAT) return undefined;
      used = true;
      const type = ts.factory.createTypeReferenceNode('RenderedHtml');
      const types = /** @type {{ type?: string | string[] }} */ (schema).type;
      return Array.isArray(types) && types.includes('null') ? tsUnion([NULL, type]) : type;
    },
  });
  const imports = used ? `import type { RenderedHtml } from '${renderedHtmlModule}';\n\n` : '';
  return HEADER + imports + astToString(ast);
}
