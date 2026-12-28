/*
 * 공개 화면에서 본문 편집기의 스타일을 늦게 불러오는 자리. 편집기의 규칙과 클래스를 공개 첫 스타일(`site.css`)에 넣으면 글을 쓰지 않는
 * 방문자도 받는다. 그래서 `kasl()` 플러그인이 따로 만든 스타일(`editor.css`)을, 편집기를 놓을 때 이 자리로 불러온다.
 */
let load: () => Promise<unknown> = () => Promise.resolve();

/** 편집기 스타일을 불러오는 함수를 정한다. 플러그인이 만든 공개 진입 파일이 부르고, 사이트 코드는 부르지 않는다 */
export function setEditorStyles(loader: () => Promise<unknown>): void {
  load = loader;
}

/** 편집기 스타일을 불러온다. 정해 둔 것이 없으면(관리자 화면처럼 이미 스타일에 있는 곳) 아무것도 하지 않는다 */
export function loadEditorStyles(): Promise<unknown> {
  return load();
}
