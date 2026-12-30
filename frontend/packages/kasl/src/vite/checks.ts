import { createHash } from 'node:crypto';
import { gzipSync } from 'node:zlib';

/** 진입 HTML에서 플러그인이 인라인 스크립트를 넣는 자리 */
export const INLINE_MARK = '<!--kasl:inline-->';
/** 서버가 `<head>` 메타(제목, og, canonical, JSON-LD)를 넣는 자리 */
export const HEAD_MARK = '<!--kasl:head-->';
/** 서버가 초기 데이터를 넣는 자리 */
export const DATA_MARK = '<!--kasl:data-->';
/** 서버 본문 또는 프리렌더 HTML이 들어가는 자리. 이 글자 그대로 있어야 한다 */
export const ROOT_MARK = '<div id="root"><!--kasl:body--></div>';

const HTML_LANG = /<html\s+lang="[^"]*"/;

/** 번들 파일 하나: 무엇을 가져오고 어떤 모듈이 들어 있는지 */
export interface ChunkInfo {
  imports: readonly string[];
  dynamicImports: readonly string[];
  /** 프로젝트 루트 기준 모듈 경로 */
  modules: readonly string[];
}

/** JSON(초기 데이터, JSON-LD)이 아닌, 실행되는 인라인 스크립트의 내용을 찾는다. */
export function findInlineScripts(html: string): string[] {
  return [...html.matchAll(/<script(?![^>]*\bsrc=)([^>]*)>([\s\S]*?)<\/script>/g)]
    .filter((match) => !/type="application\/(?:ld\+)?json"/.test(match[1] ?? ''))
    .map((match) => match[2] ?? '');
}

/** CSP `script-src`에 넣는 형식(`sha256-…`)의 해시 */
export function cspHash(script: string): string {
  return `sha256-${createHash('sha256').update(script, 'utf8').digest('base64')}`;
}

/**
 * 진입 HTML의 인라인 스크립트 해시를 계산한다.
 * 플러그인이 넣은 글자가 아니라 **실제로 나갈 HTML**에서 계산한다. 다른 플러그인이 고쳤어도 해시가 맞는다.
 *
 * @throws 인라인 스크립트가 정확히 하나가 아니거나 `<style>` 블록이 있으면 던진다(CSP 위반)
 */
export function inlineScriptHash(html: string, file: string): string {
  const scripts = findInlineScripts(html);
  const [script] = scripts;
  if (scripts.length !== 1 || script === undefined) {
    throw new Error(
      `${file}: 인라인 스크립트가 ${scripts.length}개입니다. CSP는 하나만 허용합니다 (${INLINE_MARK} 자리의 것).`,
    );
  }
  if (/<style[\s>]/.test(html))
    throw new Error(`${file}: <style> 블록이 있습니다 (CSP가 막습니다)`);
  return cspHash(script);
}

/**
 * 공개 진입 HTML에 서버가 채울 자리가 모두 있는지 본다.
 *
 * @returns 문제 목록. 없으면 빈 배열
 */
export function checkPublicTemplate(html: string, file: string): string[] {
  const problems: string[] = [];
  for (const mark of [HEAD_MARK, ROOT_MARK, DATA_MARK]) {
    if (!html.includes(mark)) problems.push(`${file}: ${mark} 자리가 없습니다`);
  }
  if (!HTML_LANG.test(html)) problems.push(`${file}: <html lang="…">이 없습니다`);
  if (!/<meta\s+name="color-scheme"/.test(html)) {
    problems.push(`${file}: <meta name="color-scheme">이 없습니다`);
  }
  return problems;
}

/** 태그의 속성 값(소문자). 값 없는 속성은 빈 글, 없는 속성은 undefined */
function attributeOf(tag: string, name: string): string | undefined {
  const match = new RegExp(`\\s${name}(?:="([^"]*)")?(?=[\\s/>])`, 'i').exec(tag);
  return match === null ? undefined : (match[1] ?? '').toLowerCase();
}

/**
 * 프리렌더 결과의 폼을 스크립트가 준비되기 전에 브라우저가 직접 보내지 못하는지 본다. `method`가 없는 폼은 GET이라
 * 비밀번호와 개인정보가 주소(방문 기록, 서버 로그)에 실린다. `method="get"`을 직접 적은 폼(검색)은 비밀번호 칸이 없으면 받는다.
 */
function checkPrerenderedForms(html: string, pattern: string): string[] {
  const problems: string[] = [];
  for (const [whole, open = '', body = ''] of html.matchAll(
    /(<form\b[^>]*>)([\s\S]*?)<\/form>/gi,
  )) {
    const method = attributeOf(open, 'method');
    if (method === 'get' && !/<input\b[^>]*\stype="password"/i.test(body)) continue;
    if (method !== 'post') {
      problems.push(
        `${pattern}: 미리 만든 HTML의 <form>에 method="post"가 없습니다. 스크립트가 준비되기 전에 보내면 입력한 값이 주소에 실립니다. <form method="post">로 적으세요(@isaacwell/kasl/ui의 Form은 기본값입니다). 주소에 남아도 되는 검색 폼만 method="get"을 적습니다`,
      );
    }
    const id = attributeOf(open, 'id');
    const outside = html.replace(whole, '').match(/<(?:button|input)\b[^>]*>/gi) ?? [];
    const submits = [
      ...(body.match(/<(?:button|input)\b[^>]*>/gi) ?? []),
      ...outside.filter((tag) => id !== undefined && attributeOf(tag, 'form') === id),
    ].filter((tag) => {
      const type = attributeOf(tag, 'type');
      return /^<button/i.test(tag)
        ? type === undefined || type === 'submit'
        : type === 'submit' || type === 'image';
    });
    if (submits.length === 0 || submits.some((tag) => attributeOf(tag, 'disabled') === undefined)) {
      problems.push(
        `${pattern}: 미리 만든 HTML의 폼을 스크립트가 준비되기 전에 보낼 수 있습니다. 보내기 버튼을 두고 disabled={!useHydrated()}(@isaacwell/kasl/site)를 적으세요(@isaacwell/kasl/ui의 <Button type="submit">은 스스로 합니다). 입력 칸은 disabled로 두지 않습니다: 비밀번호 관리자가 채우지 못합니다`,
      );
    }
  }
  return problems;
}

/**
 * 프리렌더 결과에 CSP가 막는 것과 준비되기 전에 보낼 수 있는 폼이 없는지 본다.
 *
 * @returns 문제 목록. 없으면 빈 배열
 */
export function checkPrerendered(html: string, pattern: string): string[] {
  const problems: string[] = [];
  if (/<script[\s>]/.test(html))
    problems.push(`${pattern}: 프리렌더 결과에 <script>가 있습니다 (CSP)`);
  if (/<style[\s>]/.test(html)) {
    problems.push(
      `${pattern}: 프리렌더 결과에 <style> 블록이 있습니다 (CSP). <style>을 끼워 넣는 애니메이션 기능을 쓰지 마세요.`,
    );
  }
  if (html.trim() === '') problems.push(`${pattern}: 프리렌더 결과가 비어 있습니다`);
  problems.push(...checkPrerenderedForms(html, pattern));
  return problems;
}

/**
 * 프리렌더한 본문을 진입 HTML에 넣어 고정 페이지 파일을 만든다.
 * `#root`에 표시를 남겨 브라우저가 이어서 동작(`hydrateRoot`)하게 하고, `<html lang>`을 그 언어로 바꾼다.
 */
export function fillPrerenderTemplate(template: string, body: string, locale: string): string {
  return template
    .replace(HTML_LANG, `<html lang="${locale}"`)
    .replace(ROOT_MARK, () => `<div id="root" data-kasl-render="prerender">${body}</div>`);
}

/** HTML이 직접 불러오는 스크립트 파일(모듈 미리 받기 포함). `base`를 뗀 번들 파일 이름으로 돌려준다. */
export function htmlEntryFiles(html: string, base: string): string[] {
  const files: string[] = [];
  for (const match of html.matchAll(/(?:src|href)="([^"]+\.m?js)"/g)) {
    const url = match[1] ?? '';
    files.push(url.startsWith(base) ? url.slice(base.length) : url.replace(/^\.?\//, ''));
  }
  return files;
}

/** 진입 파일에서 정적·동적 가져오기를 따라가 닿는 모든 번들 파일. `dynamic`이 거짓이면 정적 가져오기만 따라간다(처음에 받는 것) */
export function reachableChunks(
  entries: readonly string[],
  chunks: Readonly<Record<string, ChunkInfo>>,
  dynamic = true,
): Set<string> {
  const seen = new Set<string>();
  const walk = (file: string) => {
    const chunk = chunks[file];
    if (seen.has(file) || chunk === undefined) return;
    seen.add(file);
    [...chunk.imports, ...(dynamic ? chunk.dynamicImports : [])].forEach(walk);
  };
  entries.forEach(walk);
  return seen;
}

/** 관리자 코드의 자리: `src/admin/**`, `src/features/<기능>/admin/**`, 코어의 `admin/**` */
const ADMIN_MODULE = /(?:^|\/)admin\//;

/**
 * 공개 화면이 닿는 묶음에 관리자 모듈이 들어 있는지 본다.
 * 나중에 불러오는 묶음(동적 import)도 방문자가 받을 수 있으므로 함께 본다.
 *
 * @returns 문제 목록. 없으면 빈 배열
 */
export function findAdminLeaks(
  publicEntries: readonly string[],
  chunks: Readonly<Record<string, ChunkInfo>>,
): string[] {
  const problems: string[] = [];
  for (const file of reachableChunks(publicEntries, chunks)) {
    const leaked = (chunks[file]?.modules ?? []).filter((id) => ADMIN_MODULE.test(id));
    if (leaked.length > 0) {
      problems.push(`공개 번들 ${file}에 관리자 모듈이 들어 있습니다: ${leaked.join(', ')}`);
    }
  }
  return problems;
}

/** 본문 편집기의 자리: 코어의 `editor/**`. 타입만 있는 파일은 묶음에 들어가지 않는다 */
const EDITOR_MODULE =
  /@isaacwell\/kasl\/(?:dist|src)\/editor\/|packages\/kasl\/(?:dist|src)\/editor\//;

/**
 * 공개 화면이 처음에 받는 묶음(정적으로 이어진 것)에 본문 편집기와 그 문구가 들어 있는지 본다. 편집기는 회원이 글을 쓰는 화면에서
 * 나중에 받는다: 첫 묶음에 들어가면 글을 읽기만 하는 방문자도 모두 받는다. 동적 import로 닿는 묶음은 괜찮다.
 *
 * @param editorKeys 편집기만 쓰는 문구의 키
 */
export function findEditorLeaks(
  publicEntries: readonly string[],
  chunks: Readonly<Record<string, ChunkInfo>>,
  readCode: (file: string) => string,
  editorKeys: ReadonlySet<string>,
): string[] {
  const problems: string[] = [];
  const guide =
    '편집기는 회원의 본문 칸(MemberBodyField)이 화면에 놓일 때 받습니다. 편집기 코드를 정적으로 가져오는 곳을 고치세요';
  for (const file of reachableChunks(publicEntries, chunks, false)) {
    const modules = (chunks[file]?.modules ?? []).filter((id) => EDITOR_MODULE.test(id));
    if (modules.length > 0) {
      problems.push(
        `공개 첫 묶음 ${file}에 본문 편집기가 들어 있습니다(${guide}): ${modules.slice(0, 5).join(', ')}`,
      );
      continue;
    }
    const keys = new Set<string>();
    for (const match of readCode(file).matchAll(MESSAGE_KEY_LITERAL)) {
      const key = match[1] ?? '';
      if (editorKeys.has(key)) keys.add(key);
    }
    if (keys.size > 0) {
      problems.push(
        `공개 첫 묶음 ${file}에 본문 편집기의 문구 ${keys.size}개가 들어 있습니다(${guide}): ${[...keys].slice(0, 5).join(', ')}`,
      );
    }
  }
  return problems;
}

/** KASL이 제공하는 영어 사전 파일: 코어와 선택 모듈의 `messages/en*`, `messages/*-en` */
const KASL_ENGLISH_MESSAGES =
  /(?:@isaacwell|packages)\/kasl\/(?:dist|src)\/(?:.+\/)?messages\/(?:[\w-]+-)?en(?:\.[\w-]+)?\.[jt]s$/;

/**
 * 영어를 켜지 않은 사이트의 빌드에서 KASL의 영어 사전을 빈 사전으로 바꾼다. 영어를 켠 사이트의 사전과 다른 파일은 그대로 둔다(null).
 * 사전에 키가 없으면 `createI18n`이 한국어로 보여 주므로 코드의 다른 곳은 바꾸지 않는다.
 *
 * @param locales 사이트가 켠 언어
 * @returns 바꾼 코드. 바꾸지 않으면 null
 * @throws 사전 파일에서 내보내는 이름을 찾지 못하면 던진다. 조용히 넘어가면 사전이 다시 묶음에 들어간다
 */
export function emptyEnglishMessages(
  code: string,
  id: string,
  locales: readonly string[],
): { code: string; map: null } | null {
  const file = (id.split('?')[0] ?? id).replaceAll('\\', '/');
  if (!KASL_ENGLISH_MESSAGES.test(file)) return null;
  if (locales.some((locale) => locale.toLowerCase().split('-')[0] === 'en')) return null;
  const names = [...code.matchAll(/^export const (\w+)/gm)].map((match) => match[1] ?? '');
  if (names.length === 0) {
    throw new Error(`[kasl] ${file}: 영어 사전이 내보내는 이름을 찾지 못했습니다`);
  }
  return { code: names.map((name) => `export const ${name} = {};\n`).join(''), map: null };
}

/** 공개 화면이 처음 받는 스크립트의 크기 */
export interface FirstLoadSize {
  /** 파일마다 gzip 크기(KB). 큰 것부터 */
  files: readonly { file: string; gzipKb: number }[];
  gzipKb: number;
  rawKb: number;
}

const kb = (bytes: number) => Math.round(bytes / 102.4) / 10;

/** 진입 HTML이 정적으로 닿는 스크립트의 크기. 나중에 받는 묶음(동적 import)은 세지 않는다 */
export function firstLoadSize(
  publicEntries: readonly string[],
  chunks: Readonly<Record<string, ChunkInfo>>,
  readCode: (file: string) => string,
): FirstLoadSize {
  let raw = 0;
  let gzip = 0;
  const files = [...reachableChunks(publicEntries, chunks, false)].map((file) => {
    const code = Buffer.from(readCode(file), 'utf8');
    const size = gzipSync(code).length;
    raw += code.length;
    gzip += size;
    return { file, gzipKb: kb(size) };
  });
  files.sort((a, b) => b.gzipKb - a.gzipKb);
  return { files, gzipKb: kb(gzip), rawKb: kb(raw) };
}

/**
 * 처음 받는 스크립트가 사이트가 정한 상한을 넘는지 본다.
 *
 * @param limit 상한(gzip KB). 없으면 보지 않는다
 * @returns 문제 목록. 없으면 빈 배열
 */
export function checkFirstLoad(size: FirstLoadSize, limit: number | undefined): string[] {
  if (limit === undefined || size.gzipKb <= limit) return [];
  const largest = size.files.slice(0, 5).map(({ file, gzipKb }) => `${file} ${gzipKb}KB`);
  return [
    `공개 화면이 처음 받는 스크립트가 압축해서 ${size.gzipKb}KB로 상한 ${limit}KB(kasl()의 firstLoadLimit)를 넘습니다. 처음 화면에 필요 없는 화면과 사전은 그 화면을 열 때 받게 나누세요(@isaacwell/kasl/site의 lazyPage). 필요한 것이면 상한을 올리세요: ${largest.join(', ')}`,
  ];
}

const MESSAGE_KEY_LITERAL = /["'`](kasl\.[\w.-]+)["'`]/g;

/**
 * 공개 화면이 닿는 묶음에 관리자 화면만 쓰는 문구의 키가 들어 있는지 본다.
 * 관리자 사전은 관리자 화면을 열 때만 받아야 한다. 모듈 경로로 보는 `findAdminLeaks`와 달리 묶음의 **글자**를 본다:
 * 관리자 사전의 문구를 공개 사전에 복사했거나 공개 모듈이 관리자 키를 직접 적은 경우도 잡는다.
 *
 * @param readCode 번들 파일 이름을 받아 내용을 돌려준다
 * @param adminKeys 관리자 화면만 쓰는 문구의 키
 * @param allowed 공개 화면에 있어도 되는 키(문구 키를 설명하는 글이 있는 사이트)
 * @returns 문제 목록. 없으면 빈 배열
 */
export function findAdminMessageLeaks(
  publicEntries: readonly string[],
  chunks: Readonly<Record<string, ChunkInfo>>,
  readCode: (file: string) => string,
  adminKeys: ReadonlySet<string>,
  allowed: ReadonlySet<string> = new Set(),
): string[] {
  const problems: string[] = [];
  for (const file of reachableChunks(publicEntries, chunks)) {
    const found = new Set<string>();
    for (const match of readCode(file).matchAll(MESSAGE_KEY_LITERAL)) {
      const key = match[1] ?? '';
      if (adminKeys.has(key) && !allowed.has(key)) found.add(key);
    }
    if (found.size > 0) {
      const sample = [...found].slice(0, 5).join(', ');
      problems.push(
        `공개 번들 ${file}에 관리자 문구 ${found.size}개가 들어 있습니다(관리자 사전은 관리자 화면에서만 받습니다. 문구 키를 설명하는 글이면 kasl()의 adminMessages.allow에 키와 사유를 적습니다): ${sample}`,
      );
    }
  }
  return problems;
}

/**
 * 사이트의 모든 페이지는 푸터에서 사이트맵(`/site-map`, WCAG 2.4.5)으로 잇는다. 기본 배치와 감싼 배치(--wrap)는 늘 그렇고,
 * 통째로 복사한 배치(--copy)나 `defineSite({ layout })`로 바꾼 배치가 그 링크를 빠뜨리면 빌드가 막는다(안내서에만 있는 규칙이 되지 않게)
 */
export function checkSiteMapLink(body: string, pattern: string): string[] {
  const footer = pageFooter(body);
  // 속성 이름이 정확히 href이고, 주소는 언어 접두어(`/en`) 하나까지만 허용한다
  const hrefs = [...footer.matchAll(/\shref="([^"]*)"/g)].map((match) => match[1] ?? '');
  if (hrefs.some((href) => /^(\/[a-z-]+)?\/site-map$/.test(href))) return [];
  return [
    `${pattern}: 푸터에 사이트맵 링크(SITE_MAP_PATH, /site-map)가 없습니다. 사이트가 배치를 바꿨다면(src/ui/SiteLayout.tsx나 defineSite({ layout })) 처리방침 링크 앞에 더하세요 (WCAG 2.4.5)`,
  ];
}

/**
 * 물건이나 유료 서비스를 파는 사이트(`config.sells`)의 모든 페이지는 푸터에 사업자 정보(`<BusinessInfo />`)와 이용약관 링크를 둔다
 * (전자상거래법 제10조 ①). 기본 배치와 감싼 배치는 사업자 정보를 늘 그리고, 통째로 복사하거나 바꾼 배치가 빠뜨리면 빌드가 막는다.
 * 이용약관 화면은 신고·임시조치 모듈이 푸터 링크와 함께 더한다. 그 모듈이 없으면 사이트가 라우트와 링크를 둔다
 */
export function checkBusinessInfo(body: string, pattern: string): string[] {
  const footer = pageFooter(body);
  const problems: string[] = [];
  if (!/\sdata-kasl-business-info(?:[\s=>])/.test(footer)) {
    problems.push(
      `${pattern}: 푸터에 사업자 정보가 없습니다. 물건이나 유료 서비스를 파는 사이트(kasl.legal.sales.kinds)는 모든 화면 아래쪽에 판매자의 정보를 표시해야 합니다. 배치를 바꿨다면(src/ui/SiteLayout.tsx나 defineSite({ layout })) 푸터의 연락처 다음에 @isaacwell/kasl/site의 <BusinessInfo />를 두세요 (전자상거래법 제10조 ①, 제13조 ①)`,
    );
  }
  const hrefs = [...footer.matchAll(/\shref="([^"]*)"/g)].map((match) => match[1] ?? '');
  if (!hrefs.some((href) => /^(\/[a-z-]+)?\/terms$/.test(href))) {
    problems.push(
      `${pattern}: 푸터에 이용약관 링크(TERMS_PATH, /terms)가 없습니다. 물건이나 유료 서비스를 파는 사이트는 이용약관을 초기 화면에서 볼 수 있게 해야 합니다. 신고·임시조치 모듈이 없는 사이트는 createTermsRoutes()의 라우트와 defineSite({ footer: { links } })의 링크를 더하세요 (전자상거래법 제10조 ① 제5호)`,
    );
  }
  return problems;
}

/** 배치의 푸터: 페이지의 마지막 <footer>다(본문 안의 <footer>는 글의 바닥글일 수 있다). 없으면 빈 글 */
function pageFooter(body: string): string {
  const start = body.lastIndexOf('<footer');
  const end = body.indexOf('</footer>', start);
  return start < 0 || end < 0 ? '' : body.slice(start, end);
}
