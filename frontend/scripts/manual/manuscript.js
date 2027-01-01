// 운영자 설명서 원고(`docs/manual/operator/`)를 읽고 검사하고 HTML로 바꾼다. 브라우저 없이 돈다.
//
// 원고 규칙은 `docs/manual/README.md`가 정한다. 여기서 하는 일:
// - 장 파일(`NN-이름.md`)의 머리말(title, modules)을 읽고, 넣지 않은 모듈의 장을 뺀다.
// - `<!-- if 조건 -->` … `<!-- endif -->`로 감싼 부분을 사이트 값에 따라 남기거나 뺀다.
// - `{{site_name}}` 같은 변수를 채운다.
// - 장끼리의 링크를 검사한다.
// - 이미지를 쓰지 않는지 본다. 운영자 설명서는 화면 캡처 대신 터미널 출력(코드 블록)만 쓴다.
// 모르는 변수·조건, 닫히지 않은 조건, 이미지는 오류다.
import { readFileSync, readdirSync } from 'node:fs';
import path from 'node:path';
import yaml from 'js-yaml';
import MarkdownIt from 'markdown-it';
import cjkFriendly from 'markdown-it-cjk-friendly';

/** 권과 그 이름(표지·제목에 쓴다) */
export const VOLUMES = {
  operator: '운영자 설명서',
};

/** 조건에 쓰는 이름과 값 */
export const CONDITIONS = {
  module: ['board', 'moderation', 'member', 'comment', 'ai', 'commerce'],
  signup: ['open', 'approval', 'invite', 'closed'],
  under14: ['block', 'guardian-consent'],
};

/** 원고가 쓰는 변수. 다른 변수를 새로 만들지 않는다 (README) */
export const VARIABLES = ['site_name', 'site_domain', 'admin_path'];

const SITE_KEYS = [...VARIABLES, 'modules', 'signup', 'under14'];
const CHAPTER_FILE = /^(\d{2})-([a-z0-9][a-z0-9-]*)\.md$/;
const DIRECTIVE = /^\s*<!--\s*(if\s+(\S.*?)|endif)\s*-->\s*$/;
const VARIABLE = /\{\{\s*([^{}]*?)\s*\}\}/g;

/** 찾은 문제(오류와 경고). 위치는 원고 폴더 기준의 파일 경로와 줄 번호다 */
export class Problems {
  constructor() {
    /** @type {string[]} */
    this.errors = [];
    /** @type {string[]} */
    this.warnings = [];
  }

  error(where, message) {
    this.errors.push(`${where}: ${message}`);
  }

  warn(where, message) {
    this.warnings.push(`${where}: ${message}`);
  }
}

/**
 * 사이트 값 파일(YAML)을 읽는다. 파일을 주지 않으면 데모 사이트 기준 값(`docs/manual/demo-site.yaml`)을 쓴다.
 *
 * @returns {{site_name: string, site_domain: string, admin_path: string, modules: string[], signup: string, under14: string}}
 */
export function loadSite(file) {
  const where = file;
  let data;
  try {
    data = yaml.load(readFileSync(file, 'utf8'));
  } catch (error) {
    throw new Error(`${where}: 사이트 값 파일을 읽지 못했습니다: ${String(error)}`, {
      cause: error,
    });
  }
  if (data === null || typeof data !== 'object' || Array.isArray(data)) {
    throw new Error(`${where}: 사이트 값 파일은 "이름: 값" 목록이어야 합니다`);
  }
  const problems = [];
  for (const key of Object.keys(data)) {
    if (!SITE_KEYS.includes(key))
      problems.push(`모르는 값 ${key} (쓸 수 있는 것: ${SITE_KEYS.join(', ')})`);
  }
  for (const key of [...VARIABLES, 'signup', 'under14']) {
    if (typeof data[key] !== 'string' || data[key].trim() === '')
      problems.push(`${key}가 없습니다`);
  }
  if (!Array.isArray(data.modules)) problems.push('modules는 목록이어야 합니다(코어만이면 [])');
  else {
    for (const name of data.modules) {
      if (!CONDITIONS.module.includes(name)) problems.push(`모르는 모듈 ${String(name)}`);
    }
  }
  if (typeof data.signup === 'string' && !CONDITIONS.signup.includes(data.signup)) {
    problems.push(
      `signup은 ${CONDITIONS.signup.join(', ')} 가운데 하나여야 합니다: ${data.signup}`,
    );
  }
  if (typeof data.under14 === 'string' && !CONDITIONS.under14.includes(data.under14)) {
    problems.push(
      `under14는 ${CONDITIONS.under14.join(', ')} 가운데 하나여야 합니다: ${data.under14}`,
    );
  }
  if (typeof data.admin_path === 'string' && !/^\/[A-Za-z0-9._~-]+$/.test(data.admin_path)) {
    problems.push(`admin_path는 /로 시작하는 경로 한 단계여야 합니다: ${data.admin_path}`);
  }
  if (problems.length > 0) throw new Error(`${where}: ${problems.join('; ')}`);
  return data;
}

/** 머리말을 떼어 읽는다. 본문이 시작하는 줄 번호(1부터)를 함께 돌려준다 */
function frontMatter(text, where, problems) {
  const lines = text.split('\n');
  if (lines[0]?.trim() !== '---') {
    problems.error(`${where}:1`, '파일 맨 앞에 머리말(---로 감싼 title, modules)이 없습니다');
    return { meta: {}, body: text, bodyLine: 1 };
  }
  const end = lines.findIndex((line, index) => index > 0 && line.trim() === '---');
  if (end < 0) {
    problems.error(`${where}:1`, '머리말이 ---로 닫히지 않았습니다');
    return { meta: {}, body: '', bodyLine: 1 };
  }
  let meta = {};
  try {
    meta = yaml.load(lines.slice(1, end).join('\n')) ?? {};
  } catch (error) {
    problems.error(`${where}:2`, `머리말을 읽지 못했습니다: ${String(error)}`);
  }
  if (typeof meta !== 'object' || Array.isArray(meta)) {
    problems.error(`${where}:2`, '머리말은 "이름: 값" 목록이어야 합니다');
    meta = {};
  }
  return { meta, body: lines.slice(end + 1).join('\n'), bodyLine: end + 2 };
}

/** 펜스 코드 블록(``` 또는 ~~~)의 여닫음을 따라간다 */
function fenceTracker() {
  let open = null;
  return (line) => {
    const match = /^\s{0,3}(`{3,}|~{3,})/.exec(line);
    if (match === null) return open !== null;
    const marker = match[1];
    if (open === null) {
      open = marker;
      return true;
    }
    if (marker[0] === open[0] && marker.length >= open.length && line.trim() === marker) {
      open = null;
    }
    return true;
  };
}

/** 조건 하나(`module:member`, `!signup:invite`, `signup:open,approval`)를 읽는다 */
function parseCondition(text) {
  const match = /^(!?)([a-z0-9]+):([a-z0-9,-]+)$/.exec(text.trim());
  if (match === null) return { error: `조건의 형식이 잘못됐습니다: ${text}` };
  const [, negate, key, list] = match;
  const allowed = CONDITIONS[key];
  if (allowed === undefined) {
    return { error: `모르는 조건 ${key} (쓸 수 있는 것: ${Object.keys(CONDITIONS).join(', ')})` };
  }
  const values = list.split(',');
  for (const value of values) {
    if (!allowed.includes(value)) {
      return { error: `${key}의 값은 ${allowed.join(', ')} 가운데 하나여야 합니다: ${value}` };
    }
  }
  return { negate: negate === '!', key, values };
}

function holds(condition, site) {
  const actual = condition.key === 'module' ? site.modules : [site[condition.key]];
  const hit = condition.values.some((value) => actual.includes(value));
  return condition.negate ? !hit : hit;
}

/**
 * 조건 표시를 처리하고 주석을 지운다. `site`가 null이면 모든 조건 분기를 남긴다(검사용).
 * 코드 블록 안은 건드리지 않는다.
 */
export function applyConditions(body, site, where, bodyLine, problems) {
  const lines = body.split('\n');
  const out = [];
  /** @type {{line: number, keep: boolean}[]} */
  const stack = [];
  const inFence = fenceTracker();
  let inComment = false;
  lines.forEach((line, index) => {
    const at = `${where}:${String(bodyLine + index)}`;
    const keep = stack.every((item) => item.keep);
    // 빠지는 줄은 빈 줄로 남긴다: 줄 번호가 원고와 같아야 오류의 위치가 맞다
    if (inFence(line)) {
      out.push(keep ? line : '');
      return;
    }
    const directive = DIRECTIVE.exec(line);
    if (directive !== null && !inComment) {
      if (directive[1] === 'endif') {
        if (stack.length === 0)
          problems.error(at, '여는 <!-- if … --> 없이 <!-- endif -->가 나왔습니다');
        else stack.pop();
      } else {
        const condition = parseCondition(directive[2]);
        if ('error' in condition) {
          problems.error(at, condition.error);
          stack.push({ line: bodyLine + index, keep: true });
        } else {
          stack.push({ line: bodyLine + index, keep: site === null || holds(condition, site) });
        }
      }
      // 표시 줄은 빈 줄로 남겨 문단이 서로 붙지 않게 한다
      out.push('');
      return;
    }
    if (/<!--\s*(if\b|endif\b)/.test(line)) {
      problems.error(at, '조건 표시(<!-- if … -->, <!-- endif -->)는 줄에 혼자 두세요');
    }
    // 그 밖의 HTML 주석은 지운다(여러 줄에 걸친 것 포함)
    let text = '';
    let rest = line;
    while (rest.length > 0) {
      if (inComment) {
        const close = rest.indexOf('-->');
        if (close < 0) {
          rest = '';
        } else {
          inComment = false;
          rest = rest.slice(close + 3);
        }
      } else {
        const open = rest.indexOf('<!--');
        if (open < 0) {
          text += rest;
          rest = '';
        } else {
          text += rest.slice(0, open);
          inComment = true;
          rest = rest.slice(open + 4);
        }
      }
    }
    out.push(keep ? text : '');
  });
  for (const item of stack) {
    problems.error(
      `${where}:${String(item.line)}`,
      '<!-- if … -->가 <!-- endif -->로 닫히지 않았습니다',
    );
  }
  if (inComment) problems.error(where, '<!-- 로 연 주석이 닫히지 않았습니다');
  return out.join('\n');
}

/** 변수를 채운다. `site`가 null이면 이름만 검사한다 */
export function applyVariables(text, site, where, bodyLine, problems) {
  return text
    .split('\n')
    .map((line, index) =>
      line.replace(VARIABLE, (whole, name) => {
        if (!VARIABLES.includes(name)) {
          problems.error(
            `${where}:${String(bodyLine + index)}`,
            `모르는 변수 {{${name}}} (쓸 수 있는 것: ${VARIABLES.map((v) => `{{${v}}}`).join(', ')})`,
          );
          return whole;
        }
        return site === null ? whole : site[name];
      }),
    )
    .join('\n');
}

/** 권 폴더의 장 파일 목록(순서대로) */
function chapterFiles(root, volume, problems) {
  const dir = path.join(root, volume);
  const files = [];
  const orders = new Map();
  for (const name of readdirSync(dir).sort()) {
    if (!name.endsWith('.md')) continue;
    const match = CHAPTER_FILE.exec(name);
    if (match === null) {
      problems.error(
        `${volume}/${name}`,
        '장 파일의 이름은 NN-이름.md 형식이어야 합니다(NN은 두 자리, 이름은 영문 소문자·숫자·-)',
      );
      continue;
    }
    const order = match[1];
    if (orders.has(order)) {
      problems.error(
        `${volume}/${name}`,
        `순서 번호 ${order}가 ${String(orders.get(order))}와 겹칩니다`,
      );
    }
    orders.set(order, name);
    files.push({ file: path.join(dir, name), name: match[2], base: name });
  }
  return files;
}

function escapeHtml(text) {
  return text
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;');
}

/** 블록 인용의 첫 낱말이 굵은 "주의"·"참고"면 상자 종류를 돌려준다 */
function calloutKind(tokens, index) {
  const inline = tokens[index + 2];
  if (tokens[index + 1]?.type !== 'paragraph_open' || inline?.type !== 'inline') return null;
  const children = (inline.children ?? []).filter(
    (child) => !(child.type === 'text' && child.content === ''),
  );
  const [open, text, close] = children;
  if (open?.type !== 'strong_open' || close?.type !== 'strong_close') return null;
  if (text?.content === '주의') return 'warning';
  if (text?.content === '참고') return 'note';
  return null;
}

/**
 * 원고 폴더의 권 하나를 읽는다.
 *
 * @param {object} options
 * @param {string} options.root 원고 폴더(`docs/manual`)
 * @param {string} options.volume 권(operator)
 * @param {object | null} options.site 사이트 값. null이면 검사만 한다(모든 장, 모든 조건 분기)
 * @param {Problems} options.problems
 */
export function readVolume({ root, volume, site, problems }) {
  const files = chapterFiles(root, volume, problems);
  const known = new Map(files.map((item) => [item.base, item]));
  const chapters = [];

  for (const item of files) {
    const where = `${volume}/${item.base}`;
    const source = readFileSync(item.file, 'utf8');
    const { meta, body, bodyLine } = frontMatter(source, where, problems);
    for (const key of Object.keys(meta)) {
      if (!['title', 'modules'].includes(key))
        problems.error(`${where}:2`, `머리말의 모르는 칸 ${key}`);
    }
    if (typeof meta.title !== 'string' || meta.title.trim() === '') {
      problems.error(`${where}:2`, '머리말에 title이 없습니다');
    }
    const modules = meta.modules ?? [];
    if (!Array.isArray(modules)) {
      problems.error(`${where}:2`, 'modules는 목록이어야 합니다(예: [member])');
    } else {
      for (const name of modules) {
        if (!CONDITIONS.module.includes(name)) {
          problems.error(`${where}:2`, `머리말의 모르는 모듈 ${String(name)}`);
        }
      }
    }
    const included =
      site === null ||
      (Array.isArray(modules) && modules.every((name) => site.modules.includes(name)));
    const conditioned = applyConditions(body, site, where, bodyLine, problems);
    const text = applyVariables(conditioned, site, where, bodyLine, problems);
    chapters.push({
      ...item,
      where,
      title: String(meta.title ?? item.name),
      modules,
      included,
      text,
      bodyLine,
    });
  }

  // 이미지·링크·제목은 Markdown으로 읽은 뒤에 본다
  // 한글 바로 앞뒤의 굵게(**[저장]**을)도 굵게로 읽는다. CommonMark 그대로는 문장 부호와 한글 사이의 **를 닫지 않는다
  const md = new MarkdownIt({ html: false, linkify: false, typographer: false }).use(cjkFriendly);
  const includedChapters = chapters.filter((chapter) => chapter.included);
  let number = 0;
  for (const chapter of chapters) {
    if (chapter.included) {
      number += 1;
      chapter.number = number;
    }
    chapter.id = `ch-${chapter.name}`;
  }
  for (const chapter of chapters) {
    const { where } = chapter;
    const tokens = md.parse(chapter.text, {});
    const headings = [];
    let sectionCount = 0;
    let previousLevel = 1;
    for (let index = 0; index < tokens.length; index += 1) {
      const token = tokens[index];
      const line = token.map ? chapter.bodyLine + token.map[0] : chapter.bodyLine;
      const at = `${where}:${String(line)}`;
      if (token.type === 'heading_open') {
        const level = Number(token.tag.slice(1));
        const title = tokens[index + 1]?.content ?? '';
        if (level === 1) {
          // 장 제목은 머리말의 title이 맡는다. 맨 앞의 "# 제목"이 title과 같으면 지운다
          const first = tokens.findIndex((item) => item.type !== 'html_block') === index;
          if (first && title.trim() === chapter.title.trim()) {
            tokens.splice(index, 3);
            index -= 1;
            continue;
          }
          problems.error(
            at,
            '장 제목(# …)은 머리말의 title로만 쓰세요. 본문의 제목은 ##부터 쓰세요',
          );
        } else if (level > previousLevel + 1) {
          problems.warn(
            at,
            `제목 단계를 건너뛰었습니다(h${String(previousLevel)} 다음 h${String(level)})`,
          );
        }
        previousLevel = level;
        sectionCount += 1;
        const id = `${chapter.id}-${String(sectionCount)}`;
        token.attrSet('id', id);
        headings.push({ level, title, id });
      } else if (token.type === 'blockquote_open') {
        const kind = calloutKind(tokens, index);
        if (kind !== null) token.attrSet('class', `callout callout-${kind}`);
      } else if (token.type === 'inline') {
        for (const child of token.children ?? []) {
          if (child.type === 'image') {
            problems.error(
              at,
              `이미지를 쓰지 마세요. 화면 캡처 대신 터미널 출력을 코드 블록으로 쓰세요: ${child.attrGet('src') ?? ''}`,
            );
          } else if (child.type === 'link_open') {
            checkLink(child, at);
          }
        }
      } else if (token.type === 'html_block' || token.type === 'html_inline') {
        problems.error(at, 'HTML을 쓰지 마세요(조건 표시와 주석만 쓸 수 있습니다)');
      }
    }
    chapter.tokens = tokens;
    chapter.headings = headings;
  }

  function checkLink(child, at) {
    const href = child.attrGet('href') ?? '';
    if (/^(https?:|mailto:)/.test(href)) return;
    const target = known.get(href.split('#')[0]);
    if (target === undefined) {
      problems.error(
        at,
        `링크는 같은 권의 장 파일(NN-이름.md)이나 http(s) 주소만 쓸 수 있습니다: ${href}`,
      );
      return;
    }
    child.attrSet('href', `#ch-${target.name}`);
    child.meta = { chapter: target.base };
  }

  // 빠진 장을 가리키는 링크는 PDF에서 갈 곳이 없다
  if (site !== null) {
    const includedNames = new Set(includedChapters.map((chapter) => chapter.base));
    for (const chapter of includedChapters) {
      for (const token of chapter.tokens) {
        for (const child of token.children ?? []) {
          if (child.type === 'link_open' && child.meta?.chapter !== undefined) {
            if (!includedNames.has(child.meta.chapter)) {
              problems.error(
                chapter.where,
                `이 사이트 값으로는 빠지는 장(${String(child.meta.chapter)})을 가리키는 링크가 있습니다. 조건으로 감싸세요`,
              );
            }
          }
        }
      }
    }
  }

  return { volume, chapters, md };
}

/** 장 하나를 HTML로 바꾼다(readVolume가 고친 토큰으로) */
export function renderChapter(md, chapter) {
  return md.renderer.render(chapter.tokens, md.options, {});
}

export { escapeHtml };
