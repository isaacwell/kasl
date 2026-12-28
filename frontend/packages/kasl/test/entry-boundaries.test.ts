import { execFileSync } from 'node:child_process';
import { existsSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';
import ts from 'typescript';
import { describe, expect, it } from 'vitest';

/**
 * `@isaacwell/kasl/ui`·`@isaacwell/kasl/headless`는 백엔드 없이 쓸 수 있다.
 * 두 진입점에서 출발해 import를 끝까지 따라가, 서버·사이트 쪽 폴더나 라우터·서버 상태 라이브러리에 닿지 않는지 본다.
 * 타입만 가져오는 import도 센다(진입점의 타입 선언이 그 패키지를 요구하게 된다).
 */
const PACKAGE_DIR = path.resolve(import.meta.dirname, '..');
const SRC = path.join(PACKAGE_DIR, 'src');

const ENTRIES = ['ui/index.ts', 'headless/index.ts'];
/** 닿아도 되는 `src/` 아래 폴더: 부품, 동작, 문구 사전, 테마·대비 계산 */
const ALLOWED_DIRS = ['ui', 'headless', 'i18n', 'theme'];
/** 닿아도 되는 패키지 */
const ALLOWED_PACKAGES = /^(?:react|react-dom)(?:\/|$)/;
/** 테마 폴더 중 빌드 도구(postcss)를 쓰는 것. 진입점에서 닿으면 안 된다 */
const FORBIDDEN_FILES = ['theme/tokens.ts'];

interface Graph {
  files: Set<string>;
  /** 가져온 패키지 → 가져온 파일 */
  packages: Map<string, string[]>;
}

function walk(entries: readonly string[]): Graph {
  const files = new Set<string>();
  const packages = new Map<string, string[]>();
  const queue = entries.map((entry) => path.join(SRC, entry));
  while (queue.length > 0) {
    const file = queue.pop()!;
    if (files.has(file)) continue;
    files.add(file);
    const { importedFiles } = ts.preProcessFile(readFileSync(file, 'utf8'), true, true);
    for (const { fileName: specifier } of importedFiles) {
      if (specifier.startsWith('.')) {
        queue.push(path.resolve(path.dirname(file), specifier));
      } else {
        const list = packages.get(specifier) ?? [];
        list.push(path.relative(SRC, file).split(path.sep).join('/'));
        packages.set(specifier, list);
      }
    }
  }
  return { files, packages };
}

describe('진입점 경계: ui·headless는 서버·라우터 없이 쓴다', () => {
  const graph = walk(ENTRIES);
  const reached = [...graph.files].map((file) =>
    path.relative(SRC, file).split(path.sep).join('/'),
  );

  it('따라간 파일이 모두 있다(경로를 잘못 읽지 않았다)', () => {
    expect(reached.filter((file) => !existsSync(path.join(SRC, file)))).toEqual([]);
    expect(reached).toContain('ui/Button.tsx');
    expect(reached).toContain('headless/Combobox.tsx');
  });

  it('부품·동작·문구·테마 폴더 밖의 소스에 닿지 않는다(api, site, routing, config, admin, 선택 모듈 등)', () => {
    const outside = reached.filter(
      (file) => !ALLOWED_DIRS.includes(file.split('/')[0] ?? '') || FORBIDDEN_FILES.includes(file),
    );
    expect(outside).toEqual([]);
  });

  it('react·react-dom 밖의 패키지(react-router, @tanstack/react-query 등)를 가져오지 않는다', () => {
    const foreign = [...graph.packages]
      .filter(([specifier]) => !ALLOWED_PACKAGES.test(specifier))
      .map(([specifier, from]) => `${specifier} ← ${from.join(', ')}`);
    expect(foreign).toEqual([]);
  });

  it('경계 검사가 실제로 잡는다: site 진입점은 라우터와 서버 상태 라이브러리에 닿는다', () => {
    const site = walk(['site/index.ts']);
    expect([...site.packages.keys()]).toEqual(
      expect.arrayContaining(['react-router', '@tanstack/react-query']),
    );
  });
});

describe('빌드 결과(dist)의 ui·headless는 react-router·@tanstack/react-query 없이 불러진다', () => {
  /** 두 패키지를 찾으면 실패시키는 Node 모듈 훅 */
  const HOOK = [
    'export async function resolve(specifier, context, next) {',
    '  if (/^(?:react-router|@tanstack\\/react-query)(?:\\/|$)/.test(specifier)) {',
    "    throw new Error('막은 패키지를 가져옴: ' + specifier + ' ← ' + context.parentURL);",
    '  }',
    '  return next(specifier, context);',
    '}',
  ].join('\n');

  it.each(['ui', 'headless'])('dist/%s/index.js', (entry) => {
    const file = path.join(PACKAGE_DIR, 'dist', entry, 'index.js');
    if (!existsSync(file)) throw new Error(`${file}이 없습니다: 먼저 npm run build:dist`);
    const script = [
      "import { register } from 'node:module';",
      `register('data:text/javascript,' + encodeURIComponent(${JSON.stringify(HOOK)}));`,
      `const mod = await import(${JSON.stringify(pathToFileURL(file).href)});`,
      'console.log(Object.keys(mod).length);',
    ].join('\n');
    const output = execFileSync(process.execPath, ['--input-type=module', '-e', script], {
      cwd: PACKAGE_DIR,
      encoding: 'utf8',
    });
    expect(Number(output.trim())).toBeGreaterThan(10);
  });

  it('훅이 실제로 막는다: dist/site/index.js는 불러지지 않는다', () => {
    const file = path.join(PACKAGE_DIR, 'dist', 'site', 'index.js');
    const script = [
      "import { register } from 'node:module';",
      `register('data:text/javascript,' + encodeURIComponent(${JSON.stringify(HOOK)}));`,
      `await import(${JSON.stringify(pathToFileURL(file).href)});`,
    ].join('\n');
    expect(() =>
      execFileSync(process.execPath, ['--input-type=module', '-e', script], {
        cwd: PACKAGE_DIR,
        encoding: 'utf8',
        stdio: 'pipe',
      }),
    ).toThrow(/막은 패키지를 가져옴/);
  });
});
