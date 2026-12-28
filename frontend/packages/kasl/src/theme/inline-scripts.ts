/** 인라인 스크립트가 `<html>`에 붙이는 클래스. 붙어 있는 동안 서버 본문을 화면에서만 숨긴다. */
export const WAIT_CLASS = 'kasl-wait';

/** React가 뜨지 않아도 서버 본문을 다시 보여 주는 제한 시간(ms) */
export const WAIT_TIMEOUT = 3000;

/** 사용자가 고른 테마를 브라우저에 저장하는 키. 공개 화면과 관리자 화면의 선택은 따로다. */
export const THEME_STORAGE_KEY = { public: 'kasl-theme', admin: 'kasl-admin-theme' } as const;

/** 관리자가 "선명하게"(대비 높이기)를 골랐는지 저장하는 키. 값은 `more`뿐이고 고르지 않으면 없다 */
export const ADMIN_CONTRAST_STORAGE_KEY = 'kasl-admin-contrast';

/** 방문자가 공개 화면에서 "선명하게"를 골랐는지 저장하는 키. 관리자 화면의 선택과 따로다 */
export const PUBLIC_CONTRAST_STORAGE_KEY = 'kasl-contrast';

/**
 * "선명하게"를 고르면 `<html>`에 붙는 속성. 토큰이 기기의 "대비 증가"와 같은 값을 쓴다
 * (`admin-tokens.css`, `public-tokens.css`의 `more-contrast` 변형)
 */
export const CONTRAST_ATTRIBUTE = 'data-contrast';

/**
 * 저장된 테마 선택을 `data-theme`으로 적용하는 조각.
 * Windows 대비 테마(`forced-colors`)가 켜져 있으면 적용하지 않는다(그 설정이 이긴다).
 * 선택이 없으면 아무것도 하지 않고 CSS가 기기 설정을 따른다.
 */
function themeSnippet(storageKey: string): string {
  return [
    'try{',
    'if(!w.matchMedia("(forced-colors: active)").matches){',
    `var t=w.localStorage.getItem(${JSON.stringify(storageKey)});`,
    'if(t==="dark"||t==="light")r.setAttribute("data-theme",t)',
    '}',
    '}catch(e){}',
  ].join('');
}

/**
 * 깜빡임 방지 조각.
 * JavaScript가 도는 환경에서만 서버 본문을 숨기고, 제한 시간이 지나면 무조건 다시 보인다.
 * 스크립트 파일을 받지 못하면(네트워크 오류, 차단) 기다리지 않고 바로 보인다.
 */
function waitSnippet(): string {
  return [
    `r.classList.add(${JSON.stringify(WAIT_CLASS)});`,
    `function s(){r.classList.remove(${JSON.stringify(WAIT_CLASS)})}`,
    `w.setTimeout(s,${WAIT_TIMEOUT});`,
    'w.addEventListener("error",function(e){if(e.target&&e.target.tagName==="SCRIPT")s()},true)',
  ].join('');
}

function wrap(body: string): string {
  return `(function(d,w){var r=d.documentElement;${body}})(document,window)`;
}

/**
 * 저장된 "선명하게" 선택을 `data-contrast`로 적용하는 조각 (관리자 화면, 공개 화면).
 * Windows 대비 테마가 켜져 있으면 적용하지 않는다(그 설정이 이긴다).
 */
function contrastSnippet(storageKey: string): string {
  return [
    'try{',
    'if(!w.matchMedia("(forced-colors: active)").matches',
    `&&w.localStorage.getItem(${JSON.stringify(storageKey)})==="more")`,
    `r.setAttribute(${JSON.stringify(CONTRAST_ATTRIBUTE)},"more")`,
    '}catch(e){}',
  ].join('');
}

/**
 * 공개 화면 `<head>`의 하나뿐인 인라인 스크립트를 만든다.
 * CSP가 허용하는 인라인 스크립트는 하나라서 테마·"선명하게" 적용과 깜빡임 방지를 합친다.
 * 빌드가 이 글자 그대로 HTML에 넣고 sha256을 계산하므로, 내용이 바뀌면 해시도 바뀐다.
 * "선명하게"는 공개 다크 모드와 관계없이 모든 사이트에 있다.
 *
 * @param theme 공개 다크 모드를 켰는지. 껐으면 테마 조각을 넣지 않는다
 */
export function publicHeadScript(options: { theme: boolean }): string {
  return wrap(
    (options.theme ? themeSnippet(THEME_STORAGE_KEY.public) : '') +
      contrastSnippet(PUBLIC_CONTRAST_STORAGE_KEY) +
      waitSnippet(),
  );
}

/**
 * 관리자 화면 `<head>`의 인라인 스크립트를 만든다. 테마와 "선명하게" 선택만 적용한다.
 * 관리자 화면에는 서버 본문이 없어 숨길 것이 없다. 공개 화면과 내용이 달라 해시도 다르다.
 */
export function adminHeadScript(): string {
  return wrap(themeSnippet(THEME_STORAGE_KEY.admin) + contrastSnippet(ADMIN_CONTRAST_STORAGE_KEY));
}
