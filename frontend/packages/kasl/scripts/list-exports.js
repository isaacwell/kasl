// 프론트 패키지의 사이트용 API 목록(`scripts/public-api/frontend.txt`)을 만든다: `package.json`의 `exports`가 여는 진입점과
// 그 진입점이 내보내는 이름, `bin`의 명령, `swizzle.json`의 항목.
//
//   node packages/kasl/scripts/list-exports.js               `npm run check`가 부른다. 목록이 이미 있을 때만 다시 쓴다
//   node packages/kasl/scripts/list-exports.js --out <파일>  그 파일에 쓴다(`./kasl-repo update public-api`, `release freeze`)
//
// 줄의 모양:
//   @isaacwell/kasl ./site entry                  진입점
//   @isaacwell/kasl ./site value BodyHtml         값(함수, 상수, 컴포넌트, 클래스)
//   @isaacwell/kasl ./site type BodyHtmlProps     타입. JSDoc에 `@deprecated`가 있으면 줄 끝에 ` @Deprecated`
//   @isaacwell/kasl ./styles/body.css file        파일
//   @isaacwell/kasl bin kasl-contrast             명령
//   @isaacwell/kasl swizzle layout frontend/src/ui/SiteLayout.tsx
//
// 이름만 적는다: 인자와 props의 모양이 바뀐 것은 찾지 못한다. `kasl-config`는 진입점까지만 적는다(내보내는 값이 도구의 설정이다).
import { existsSync, mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

import ts from 'typescript';

const packageDir = path.resolve(import.meta.dirname, '..');
const listDir = path.resolve(packageDir, '../../../scripts/public-api');

/** @param {string} file */
const readJson = (file) => JSON.parse(readFileSync(file, 'utf8'));

/**
 * 진입점의 `types`(`./dist/site/index.d.ts`)를 만드는 소스 파일.
 *
 * @param {string} dir
 * @param {string} types
 */
function sourceOf(dir, types) {
  const base = path.join(dir, types.replace(/^\.\/dist\//, 'src/').replace(/\.d\.ts$/, ''));
  const source = [`${base}.ts`, `${base}.tsx`].find((file) => existsSync(file));
  if (source === undefined) throw new Error(`진입점의 소스를 찾지 못했습니다: ${types}`);
  return source;
}

/**
 * 진입점들이 내보내는 이름(다시 내보낸 것 포함). 값이면서 타입인 이름(클래스 등)은 두 줄이다.
 *
 * @param {string} dir
 * @param {Map<string, string>} sources 진입점 → 소스 파일
 * @returns {string[]} `<진입점> value|type <이름>`
 */
function exportedNames(dir, sources) {
  const configFile = path.join(dir, 'tsconfig.json');
  const { config, error } = ts.readConfigFile(configFile, ts.sys.readFile);
  if (error) throw new Error(ts.flattenDiagnosticMessageText(error.messageText, '\n'));
  const { options } = ts.parseJsonConfigFileContent(config, ts.sys, dir);
  const program = ts.createProgram([...sources.values()], { ...options, noEmit: true });
  const checker = program.getTypeChecker();
  /** @type {string[]} */
  const lines = [];
  for (const [entry, source] of sources) {
    const file = program.getSourceFile(source);
    const module = file && checker.getSymbolAtLocation(file);
    if (!module) throw new Error(`진입점이 모듈이 아닙니다: ${source}`);
    for (const symbol of checker.getExportsOfModule(module)) {
      const target =
        symbol.flags & ts.SymbolFlags.Alias ? checker.getAliasedSymbol(symbol) : symbol;
      // 풀지 못한 이름에는 선언이 없다. 값으로 잘못 적거나 조용히 빠뜨리지 않는다
      if (!target.declarations?.length) {
        throw new Error(`${entry}의 ${symbol.name}이 무엇인지 알 수 없습니다`);
      }
      const typeOnly = isTypeOnly(symbol, checker);
      const deprecated = target.getJsDocTags(checker).some((tag) => tag.name === 'deprecated')
        ? ' @Deprecated'
        : '';
      if (target.flags & ts.SymbolFlags.Value && !typeOnly) {
        lines.push(`${entry} value ${symbol.name}${deprecated}`);
      }
      if (target.flags & ts.SymbolFlags.Type) {
        lines.push(`${entry} type ${symbol.name}${deprecated}`);
      }
    }
  }
  return lines;
}

/**
 * `export type { X }`처럼 타입으로만 내보냈는가. 다시 내보내는 사슬의 어느 한 곳이라도 그러면 값으로 쓸 수 없다.
 *
 * @param {ts.Symbol} symbol
 * @param {ts.TypeChecker} checker
 */
function isTypeOnly(symbol, checker) {
  /** @type {ts.Symbol | undefined} */
  let current = symbol;
  while (current && current.flags & ts.SymbolFlags.Alias) {
    if (current.declarations?.some((node) => ts.isTypeOnlyImportOrExportDeclaration(node))) {
      return true;
    }
    current = checker.getImmediateAliasedSymbol(current);
  }
  return false;
}

/**
 * 패키지 하나의 줄.
 *
 * @param {string} dir 패키지 폴더
 * @param {{ names: boolean }} options names: 진입점이 내보내는 이름까지 적는가
 */
export function packageLines(dir, { names }) {
  const { name, exports: entries = {}, bin = {} } = readJson(path.join(dir, 'package.json'));
  /** @type {string[]} */
  const lines = [];
  /** @type {Map<string, string>} */
  const sources = new Map();
  for (const [entry, target] of Object.entries(entries)) {
    if (entry.includes('*')) {
      const [before, after] = path.posix.basename(entry).split('*');
      const folder = path.posix.dirname(entry);
      for (const file of readdirSync(path.join(dir, path.posix.dirname(target)), {
        recursive: true,
        withFileTypes: true,
      })) {
        const relative = path
          .relative(
            path.join(dir, path.posix.dirname(target)),
            path.join(file.parentPath, file.name),
          )
          .replaceAll('\\', '/');
        if (file.isFile() && relative.startsWith(before) && relative.endsWith(after)) {
          lines.push(`${folder}/${relative} file`);
        }
      }
    } else if (entry.endsWith('.json')) {
      lines.push(`${entry} file`);
    } else {
      lines.push(`${entry} entry`);
      if (names) sources.set(entry, sourceOf(dir, target.types));
    }
  }
  if (sources.size > 0) lines.push(...exportedNames(dir, sources));
  lines.push(...Object.keys(bin).map((command) => `bin ${command}`));
  const swizzle = path.join(dir, 'swizzle.json');
  if (existsSync(swizzle)) {
    for (const { id, target } of readJson(swizzle)) lines.push(`swizzle ${id} ${target}`);
  }
  return lines.map((line) => `${name} ${line}`);
}

/**
 * 목록 파일의 글. 순서는 문자 코드 순이다(OS와 언어 설정에 따라 달라지지 않게).
 *
 * @param {string[]} lines
 */
export function listText(lines) {
  return `# 프론트 패키지의 진입점과 export. 프론트 빌드가 만드는 생성 파일입니다. 직접 고치지 마세요\n${[...new Set(lines)].sort().join('\n')}\n`;
}

/**
 * 목록을 쓴다. `out`을 주지 않으면 목록이 이미 있을 때만 다시 쓴다: 처음 만드는 것은 `./kasl-repo update public-api`다.
 *
 * @param {{ out?: string, dir?: string, lines?: () => string[] }} [options]
 *   dir: 커밋하는 목록의 폴더. lines: 테스트가 바꿔 끼운다
 * @returns {'skipped' | 'same' | 'written'}
 */
export function writeList({
  out,
  dir = listDir,
  lines = () => [
    ...packageLines(packageDir, { names: true }),
    ...packageLines(path.resolve(packageDir, '../kasl-config'), { names: false }),
  ],
} = {}) {
  const started = ['java.txt', 'frontend.txt', 'settings.txt'].some((name) =>
    existsSync(path.join(dir, name)),
  );
  if (out === undefined && !started) return 'skipped';
  const file = out ?? path.join(dir, 'frontend.txt');
  const text = listText(lines());
  if (existsSync(file) && readFileSync(file, 'utf8') === text) return 'same';
  mkdirSync(path.dirname(file), { recursive: true });
  writeFileSync(file, text);
  return 'written';
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const args = process.argv.slice(2);
  if (args.length !== 0 && (args.length !== 2 || args[0] !== '--out')) {
    console.error('사용법: node packages/kasl/scripts/list-exports.js [--out <파일>]');
    process.exit(2);
  }
  const result = writeList(args.length === 2 ? { out: path.resolve(args[1]) } : {});
  if (result === 'skipped') {
    console.log(
      '사이트용 API 목록이 아직 없어 만들지 않았습니다(처음에는 ./kasl-repo update public-api)',
    );
  } else if (result === 'written' && args.length === 0) {
    console.log('사이트용 API 목록(프론트)을 다시 썼습니다. 바뀌었으면 함께 커밋하세요');
  }
}
