// 운영자 설명서 PDF 만들기. 저장소의 ./kasl-repo build manual operator(검사는 ./kasl-repo check manual operator)가 부른다. 사용법은 아래 USAGE를 본다.
//
// 원고(Markdown) → HTML(표지, 차례, 장) → Chromium(Playwright)의 PDF. Chromium은 설명서용 브라우저 컨테이너(한글 글꼴을 더한 Playwright
// 이미지)에 있다. 저장소의 ./kasl-repo build manual operator가 컨테이너를 띄우고 주소를 PW_TEST_CONNECT_WS_ENDPOINT로 알려 준다.
// 컨테이너는 이 PC의 파일을 보지 못하므로 문서를 가짜 주소(MANUAL_ORIGIN)로 열고, 그 요청에 이 스크립트(Playwright의 route)가 답한다. 태그가 달린 PDF(구조 트리)와 책갈피를 켜고,
// 만든 뒤 PDF를 다시 읽어 문서 언어(ko), 제목, 책갈피가 들어갔는지 확인한다.
// 차례의 쪽 번호는 한 번 만든 PDF의 책갈피에서 읽어 채우고 다시 만든다(쪽 나눔이 같아질 때까지, 많아야 세 번).
// page.evaluate 안의 함수는 브라우저에서 돈다
/* global document */
import { execFileSync } from 'node:child_process';
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { chromium } from '@playwright/test';
import { inspectPdf } from './pdf-check.js';
import {
  Problems,
  VOLUMES,
  escapeHtml,
  loadSite,
  readVolume,
  renderChapter,
} from './manuscript.js';

const repo = path.resolve(import.meta.dirname, '../../..');
const MODULE_NAMES = {
  board: '게시판',
  moderation: '신고',
  member: '회원',
  comment: '댓글',
  ai: 'AI',
};
const USAGE = `사용법: ./kasl-repo build manual operator [--site <사이트 값 파일>] [--out <폴더>]
       ./kasl-repo check manual operator
  공통: --root <원고 폴더> (기본 docs/manual)`;

function usage(message) {
  if (message !== undefined) console.error(`오류: ${message}`);
  console.error(USAGE);
  process.exit(2);
}

function parseArgs(argv) {
  const options = {
    volume: undefined,
    check: false,
    root: path.join(repo, 'docs/manual'),
    site: undefined,
    out: path.join(repo, 'build/manual'),
  };
  const value = (index) => {
    const next = argv[index + 1];
    if (next === undefined || next.startsWith('--')) usage(`${argv[index]}에 값을 주세요`);
    return next;
  };
  for (let index = 0; index < argv.length; index += 1) {
    const arg = argv[index];
    if (arg === '--check') options.check = true;
    else if (arg === '--root') options.root = path.resolve(value(index++));
    else if (arg === '--site') options.site = path.resolve(value(index++));
    else if (arg === '--out') options.out = path.resolve(value(index++));
    else if (arg === '-h' || arg === '--help') {
      console.log(USAGE);
      process.exit(0);
    } else if (arg in VOLUMES) options.volume = arg;
    else usage(`모르는 인자: ${arg}`);
  }
  if (options.volume === undefined)
    usage(`설명서의 권을 지정하세요: ${Object.keys(VOLUMES).join(', ')}`);
  return options;
}

/** 고른 권(원고 폴더가 없으면 멈춘다) */
function volumesOf(options) {
  if (!existsSync(path.join(options.root, options.volume))) {
    console.error(`오류: 원고 폴더가 없습니다: ${path.join(options.root, options.volume)}`);
    process.exit(1);
  }
  return [options.volume];
}

function report(problems) {
  for (const line of problems.warnings) console.log(`경고: ${line}`);
  for (const line of problems.errors) console.error(`오류: ${line}`);
}

/** 원고 검사: 모든 장, 모든 조건 분기. 이어서 사이트 값을 넣어 한 번 더 걸러 본다(변수와 링크) */
function check(options, volumes, site) {
  const problems = new Problems();
  for (const volume of volumes) {
    readVolume({ root: options.root, volume, site: null, problems });
    const filtered = new Problems();
    readVolume({ root: options.root, volume, site, problems: filtered });
    // 사이트 값으로 거른 원고에서만 나오는 오류(빠진 장을 가리키는 링크 등)를 더한다
    for (const line of filtered.errors) {
      if (!problems.errors.includes(line)) problems.errors.push(line);
    }
  }
  return { problems };
}

function kaslVersion() {
  const properties = readFileSync(path.join(repo, 'gradle.properties'), 'utf8');
  const version = /^version=(.+)$/m.exec(properties)?.[1]?.trim() ?? '알 수 없음';
  try {
    const commit = execFileSync('git', ['-C', repo, 'rev-parse', '--short', 'HEAD'], {
      encoding: 'utf8',
      stdio: ['ignore', 'pipe', 'ignore'],
    }).trim();
    const dirty = execFileSync('git', ['-C', repo, 'status', '--porcelain', '--', 'docs/manual'], {
      encoding: 'utf8',
      stdio: ['ignore', 'pipe', 'ignore'],
    }).trim();
    return `${version} (${commit}${dirty === '' ? '' : ', 커밋하지 않은 원고 포함'})`;
  } catch {
    return version;
  }
}

function cssString(text) {
  return `"${text.replaceAll('\\', '\\\\').replaceAll('"', '\\"')}"`;
}

/** 컨테이너의 브라우저가 문서를 여는 가짜 주소. 요청은 page.route가 답한다(밖으로 나가지 않는다) */
const MANUAL_ORIGIN = 'http://kasl-manual.invalid';

/** 권 하나의 HTML */
function volumeHtml(read, site) {
  const volumeTitle = VOLUMES[read.volume];
  const title = `${site.site_name} ${volumeTitle}`;
  const chapters = read.chapters.filter((chapter) => chapter.included);
  const date = new Intl.DateTimeFormat('ko-KR', {
    dateStyle: 'long',
    timeZone: 'Asia/Seoul',
  }).format(new Date());
  const modules =
    site.modules.length === 0
      ? '없음(코어만)'
      : site.modules.map((name) => MODULE_NAMES[name] ?? name).join(', ');
  const css = readFileSync(path.join(import.meta.dirname, 'print.css'), 'utf8');
  const running = `@page { @top-left { content: ${cssString(title)}; color: #5b636b; font-family: 'Noto Sans CJK KR', 'Noto Sans KR', sans-serif; font-size: 8pt; } }
@page :first { @top-left { content: none; } }`;

  const tocItems = chapters
    .map((chapter) => {
      const sections = chapter.headings
        .filter((heading) => heading.level === 2)
        .map(
          (heading) =>
            `<li><a href="#${heading.id}"><span>${read.md.renderInline(heading.title)}</span><span class="toc-fill" aria-hidden="true"></span><span class="toc-page" data-for="${heading.id}">000</span></a></li>`,
        )
        .join('\n');
      return `<li class="toc-chapter"><a href="#${chapter.id}"><span>${String(chapter.number)}. ${escapeHtml(chapter.title)}</span><span class="toc-fill" aria-hidden="true"></span><span class="toc-page" data-for="${chapter.id}">000</span></a>${sections === '' ? '' : `<ol>${sections}</ol>`}</li>`;
    })
    .join('\n');

  const body = chapters
    .map(
      (chapter) =>
        `<section class="chapter" aria-labelledby="${chapter.id}"><h1 id="${chapter.id}">${String(chapter.number)}. ${escapeHtml(chapter.title)}</h1>\n${renderChapter(read.md, chapter)}</section>`,
    )
    .join('\n');

  return `<!doctype html>
<html lang="ko">
<head>
<meta charset="utf-8">
<title>${escapeHtml(title)}</title>
<style>${css}\n${running}</style>
</head>
<body>
<section class="cover" aria-label="표지">
<p class="cover-site">${escapeHtml(site.site_name)}</p>
<p class="cover-title">${escapeHtml(volumeTitle)}</p>
<dl class="cover-meta">
<dt>만든 날짜</dt><dd>${escapeHtml(date)}</dd>
<dt>사이트 주소</dt><dd>https://${escapeHtml(site.site_domain)}</dd>
<dt>사용 모듈</dt><dd>${escapeHtml(modules)}</dd>
<dt>KASL 버전</dt><dd>${escapeHtml(kaslVersion())}</dd>
</dl>
</section>
<nav class="toc" aria-labelledby="toc-title">
<h1 id="toc-title">차례</h1>
<ol>
${tocItems}
</ol>
</nav>
<main>
${body}
</main>
</body>
</html>
`;
}

const normalize = (text) => text.replace(/\s+/g, ' ').trim();

/** PDF의 책갈피를 화면의 제목(문서 순서)과 맞춰 제목 id별 쪽 번호를 낸다 */
function pagesOf(outline, headings) {
  const pages = new Map();
  let cursor = 0;
  for (const heading of headings) {
    const want = normalize(heading.text);
    let found = -1;
    for (let index = cursor; index < outline.length; index += 1) {
      if (normalize(outline[index].title) === want) {
        found = index;
        break;
      }
    }
    if (found < 0) continue;
    pages.set(heading.id, outline[found].page);
    cursor = found + 1;
  }
  return pages;
}

async function buildPdf(page, read, site, options) {
  const htmlFile = path.join(options.out, `${read.volume}.html`);
  const pdfFile = path.join(options.out, `${read.volume}.pdf`);
  const html = volumeHtml(read, site);
  // 확인용 HTML(이 PC의 브라우저로 열어 본다)
  writeFileSync(htmlFile, html);
  // 문서만 답한다. 그 밖의 주소는 막고 적는다(밖에서 아무것도 받지 않는다)
  await page.route(/^(https?|wss?):/, async (route) => {
    const url = route.request().url();
    if (url === `${MANUAL_ORIGIN}/${read.volume}.html`) {
      await route.fulfill({ contentType: 'text/html; charset=utf-8', body: html });
      return;
    }
    options.external.push(url);
    await route.abort();
  });
  await page.goto(`${MANUAL_ORIGIN}/${read.volume}.html`);
  await page.evaluate(() => document.fonts.ready);
  const headings = await page.evaluate(() =>
    [...document.querySelectorAll('h1, h2, h3, h4, h5, h6')].map((heading) => ({
      id: heading.id,
      text: heading.textContent ?? '',
    })),
  );
  const tocIds = await page.evaluate(() =>
    [...document.querySelectorAll('.toc-page')].map((item) => item.getAttribute('data-for') ?? ''),
  );

  let previous = '';
  let info;
  for (let round = 1; round <= 3; round += 1) {
    const buffer = await page.pdf({
      path: pdfFile,
      preferCSSPageSize: true,
      printBackground: true,
      tagged: true,
      outline: true,
    });
    info = inspectPdf(buffer);
    const pages = pagesOf(info.outline, headings);
    const missing = tocIds.filter((id) => !pages.has(id));
    if (missing.length > 0) {
      throw new Error(`책갈피에서 차례 항목의 쪽을 찾지 못했습니다: ${missing.join(', ')}`);
    }
    const current = JSON.stringify(tocIds.map((id) => pages.get(id)));
    if (current === previous) break;
    if (round === 3) throw new Error('차례의 쪽 번호가 세 번 만들어도 맞지 않습니다');
    previous = current;
    await page.evaluate(
      (entries) => {
        for (const [id, number] of entries) {
          const target = document.querySelector(`.toc-page[data-for="${id}"]`);
          if (target !== null) target.textContent = String(number);
        }
      },
      [...pages.entries()],
    );
  }
  return { pdfFile, info };
}

/** 만든 PDF가 접근성 조건을 갖췄는지 본다 */
function verify(info, read, site) {
  const problems = [];
  const expectedTitle = `${site.site_name} ${VOLUMES[read.volume]}`;
  if (!info.tagged) problems.push('태그(구조 트리)가 없습니다');
  if (info.lang !== 'ko') problems.push(`문서 언어가 ko가 아닙니다: ${String(info.lang)}`);
  if (info.title !== expectedTitle) problems.push(`제목이 다릅니다: ${String(info.title)}`);
  if (info.outline.length === 0) problems.push('책갈피가 없습니다');
  if (info.alts.length > 0) problems.push(`원고에 없는 그림이 있습니다: ${info.alts.join(' / ')}`);
  return problems;
}

async function main() {
  const options = parseArgs(process.argv.slice(2));
  const volumes = volumesOf(options);
  const siteFile = options.site ?? path.join(repo, 'docs/manual/demo-site.yaml');
  if (!existsSync(siteFile)) {
    console.error(`오류: 사이트 값 파일이 없습니다: ${siteFile}`);
    process.exit(1);
  }
  let site;
  try {
    site = loadSite(siteFile);
  } catch (error) {
    console.error(`오류: ${error instanceof Error ? error.message : String(error)}`);
    process.exit(1);
  }
  const checked = check(options, volumes, site);
  report(checked.problems);
  if (checked.problems.errors.length > 0) {
    console.error(`원고 검사 실패: 오류 ${String(checked.problems.errors.length)}건`);
    process.exit(1);
  }
  if (options.check) {
    console.log(
      `원고 검사 통과: ${volumes.join(', ')} (경고 ${String(checked.problems.warnings.length)}건)`,
    );
    return;
  }

  mkdirSync(options.out, { recursive: true });
  const endpoint = process.env['PW_TEST_CONNECT_WS_ENDPOINT'];
  if (endpoint === undefined || endpoint === '') {
    console.error(
      '오류: 브라우저 컨테이너의 주소(PW_TEST_CONNECT_WS_ENDPOINT)가 없습니다. 저장소의 ./kasl-repo build manual operator로 실행하세요',
    );
    process.exit(1);
  }
  const browser = await chromium.connect(endpoint);
  let failed = false;
  try {
    for (const volume of volumes) {
      const problems = new Problems();
      const read = readVolume({ root: options.root, volume, site, problems });
      report(problems);
      if (problems.errors.length > 0) {
        failed = true;
        continue;
      }
      const context = await browser.newContext({ colorScheme: 'light', locale: 'ko-KR' });
      const page = await context.newPage();
      // 밖에서 아무것도 받지 않는다(글꼴은 컨테이너의 것, 문서는 이 명령이 답한다)
      const external = [];
      const { pdfFile, info } = await buildPdf(page, read, site, { ...options, external });
      await context.close();
      const issues = verify(info, read, site);
      if (external.length > 0) issues.push(`외부 주소를 요청하려 했습니다: ${external.join(', ')}`);
      if (issues.length > 0) {
        for (const issue of issues) console.error(`오류: ${volume}.pdf: ${issue}`);
        failed = true;
        continue;
      }
      const chapters = read.chapters.filter((chapter) => chapter.included).length;
      console.log(
        `${path.relative(process.cwd(), pdfFile)}: ${String(info.pages)}쪽, 장 ${String(chapters)}개, 책갈피 ${String(info.outline.length)}개, 태그 있음, 언어 ${String(info.lang)}`,
      );
    }
  } finally {
    await browser.close();
  }
  if (failed) process.exit(1);
}

await main();
