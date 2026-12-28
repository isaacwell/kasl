import { existsSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { SITE_SLOTS } from '../src/vite/site.ts';

/*
 * swizzle 목록(`swizzle.json`): `./kasl site customize <id> --wrap|--copy`가 읽는다.
 * 원본과 감싸기 견본이 패키지에 있고(빌드 뒤), 꺼낸 파일이 사이트에서 공개 진입점만 가져오는지 본다.
 */

const packageDir = path.resolve(import.meta.dirname, '..');

interface SwizzleEntry {
  id: string;
  source: string;
  target: string;
  modes: string[];
  wrapTemplate?: string;
}

const entries = JSON.parse(
  readFileSync(path.join(packageDir, 'swizzle.json'), 'utf8'),
) as SwizzleEntry[];
const packageJson = JSON.parse(readFileSync(path.join(packageDir, 'package.json'), 'utf8')) as {
  exports: Record<string, unknown>;
  files: string[];
};

describe('swizzle.json', () => {
  it('항목마다 원본(과 감싸기 견본)이 패키지에 있고, 패키지에 실리는 폴더에 있다', () => {
    expect(entries.length).toBeGreaterThan(0);
    for (const entry of entries) {
      for (const file of [entry.source, entry.wrapTemplate].filter((item) => item !== undefined)) {
        expect(existsSync(path.join(packageDir, file)), `${entry.id}: ${file}`).toBe(true);
        expect(packageJson.files, file).toContain(file.split('/')[0]);
      }
      expect(entry.modes.length, entry.id).toBeGreaterThan(0);
      expect(entry.modes.includes('wrap'), entry.id).toBe(entry.wrapTemplate !== undefined);
    }
  });

  it('id와 사이트 쪽 경로가 Vite 플러그인의 덮어쓰기 자리와 같다', () => {
    for (const entry of entries) {
      const slot = SITE_SLOTS.find((candidate) => candidate.id === entry.id);
      expect(slot, entry.id).toBeDefined();
      expect(entry.target).toBe(`frontend/${slot?.file ?? ''}`);
    }
  });

  it('꺼낸 배치와 감싸기 견본은 코어의 공개 진입점만 가져온다', () => {
    const layout = entries.find((entry) => entry.id === 'layout');
    for (const file of [layout?.source, layout?.wrapTemplate]) {
      const text = readFileSync(path.join(packageDir, file ?? ''), 'utf8');
      const specifiers = [...text.matchAll(/from '([^']+)'/g)].map((match) => match[1] ?? '');
      for (const specifier of specifiers) {
        expect(specifier.startsWith('.'), `${file}: ${specifier}`).toBe(false);
        if (specifier.startsWith('@isaacwell/kasl/')) {
          expect(Object.keys(packageJson.exports), specifier).toContain(
            `./${specifier.slice('@isaacwell/kasl/'.length)}`,
          );
        }
      }
      expect(text, file).toContain('export function SiteLayout(');
    }
  });
});
