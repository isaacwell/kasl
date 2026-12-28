import type { RenderedHtml } from '../src/api/rendered-html.ts';

/** 견본의 HTML을 서버가 정화해 낸 출력본으로 친다. 스타일 가이드의 가짜 서버와 테스트의 견본 응답만 쓴다 */
export function rendered(html: string): RenderedHtml {
  // eslint-disable-next-line kasl/no-rendered-html-cast -- 저장소에 적어 둔 견본이고 방문자에게 배포하지 않는다
  return html as RenderedHtml;
}
