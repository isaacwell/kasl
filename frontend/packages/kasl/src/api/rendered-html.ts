declare const renderedHtml: unique symbol;

/**
 * 서버가 정화해 다시 지은 본문 출력본 (Java의 `RenderedHtml`). `BodyHtml`과 `Prose`는 이 타입만 받는다.
 *
 * 실제 값은 문자열이고 API 응답에서만 온다. 다른 문자열(편집기의 저장본, 사용자가 입력한 글, 다른 곳에서 받은 HTML)은 이 타입이
 * 아니라서 화면에 HTML로 넣으면 타입 오류다. `as RenderedHtml`로 단언하지 않는다(`kasl/no-rendered-html-cast`가 막는다).
 * HTML로 보일 것이면 서버가 `HtmlBodies.render`로 정화해 응답에 넣는다.
 */
export type RenderedHtml = string & { readonly [renderedHtml]: true };
