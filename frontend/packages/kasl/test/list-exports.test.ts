import { existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import os from 'node:os';
import path from 'node:path';

import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { listText, packageLines, writeList } from '../scripts/list-exports.js';

/** 사이트용 API 목록(`scripts/list-exports.js`): 견본 패키지의 진입점을 읽는다. */
let dir: string;

beforeEach(() => {
  dir = mkdtempSync(path.join(os.tmpdir(), 'kasl-list-exports-'));
});

afterEach(() => {
  rmSync(dir, { recursive: true, force: true });
});

function write(file: string, text: string) {
  mkdirSync(path.dirname(path.join(dir, file)), { recursive: true });
  writeFileSync(path.join(dir, file), text);
}

function createPackage(site: string) {
  write(
    'package.json',
    JSON.stringify({
      name: '@k/a',
      exports: {
        './site': { types: './dist/site/index.d.ts', default: './dist/site/index.js' },
        './styles/*.css': './styles/*.css',
        './assets/*': './assets/*',
        './swizzle.json': './swizzle.json',
      },
      bin: { 'k-check': './dist/cli.js' },
    }),
  );
  write(
    'tsconfig.json',
    JSON.stringify({
      compilerOptions: {
        module: 'esnext',
        moduleResolution: 'bundler',
        allowImportingTsExtensions: true,
        noEmit: true,
        types: [],
      },
    }),
  );
  write('swizzle.json', JSON.stringify([{ id: 'layout', target: 'src/Layout.tsx' }]));
  write('styles/body.css', '');
  write('styles/notes.txt', '');
  write('assets/icons/a.svg', '');
  write('src/site/index.ts', site);
  write(
    'src/site/parts.ts',
    `export function Body() {}
export class Box {}
export class Shape {}
export interface BodyProps { a: string }
/** @deprecated Body를 쓴다 */
export const Old = 1;
export const inner = 1;
`,
  );
}

const SITE = `export { Body, Box, Old } from './parts.ts';
export type { BodyProps, Shape } from './parts.ts';
export const own = 1;
`;

describe('packageLines', () => {
  it('진입점마다 값과 타입의 이름을 나눠 적고, 파일·명령·swizzle 항목을 적는다', () => {
    createPackage(SITE);

    expect(packageLines(dir, { names: true }).sort()).toEqual([
      '@k/a ./assets/icons/a.svg file',
      '@k/a ./site entry',
      '@k/a ./site type BodyProps',
      '@k/a ./site type Box',
      // 클래스지만 타입으로만 내보냈다
      '@k/a ./site type Shape',
      '@k/a ./site value Body',
      '@k/a ./site value Box',
      '@k/a ./site value Old @Deprecated',
      '@k/a ./site value own',
      '@k/a ./styles/body.css file',
      '@k/a ./swizzle.json file',
      '@k/a bin k-check',
      '@k/a swizzle layout src/Layout.tsx',
    ]);
  });

  it('export 하나를 지우면 그 줄만 사라진다', () => {
    createPackage(SITE);
    const before = packageLines(dir, { names: true });
    createPackage(SITE.replace('Body, Box', 'Box'));
    const after = packageLines(dir, { names: true });

    expect(before.filter((line) => !after.includes(line))).toEqual(['@k/a ./site value Body']);
  });

  it('풀지 못한 이름은 조용히 빠뜨리지 않고 멈춘다', () => {
    createPackage("export { Missing } from './none.ts';\n");

    expect(() => packageLines(dir, { names: true })).toThrow('Missing');
  });

  it('names를 끄면 진입점까지만 적는다', () => {
    createPackage(SITE);

    expect(packageLines(dir, { names: false })).not.toContain('@k/a ./site value Body');
    expect(packageLines(dir, { names: false })).toContain('@k/a ./site entry');
  });
});

describe('writeList', () => {
  const lines = () => ['b', 'a', 'b'];

  it('목록이 하나도 없으면 만들지 않고, 다른 목록이 있으면 빠진 프론트 목록을 만든다', () => {
    expect(writeList({ dir, lines })).toBe('skipped');
    expect(existsSync(path.join(dir, 'frontend.txt'))).toBe(false);

    write('java.txt', '');
    expect(writeList({ dir, lines })).toBe('written');
    expect(readFileSync(path.join(dir, 'frontend.txt'), 'utf8')).toBe(listText(['a', 'b']));
    expect(writeList({ dir, lines })).toBe('same');
  });

  it('파일을 지정하면 목록이 없어도 만든다', () => {
    const out = path.join(dir, 'made/frontend.txt');

    expect(writeList({ out, dir, lines })).toBe('written');
    expect(existsSync(out)).toBe(true);
  });
});
