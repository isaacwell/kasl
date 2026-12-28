import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { afterEach, describe, expect, it } from 'vitest';
import {
  type LicenseVerdict,
  judgeLicenseExpression,
  judgeLicenseName,
} from '../src/vite/license-policy.ts';
import {
  collectPackages,
  licenseProblems,
  renderLicenses,
  sameDir,
  shiftSourceMap,
} from '../src/vite/licenses.ts';

// 백엔드의 LicensePolicyTest(사이트 Gradle 플러그인)와 같은 사례다. 한쪽을 고치면 다른 쪽도 고친다
const expressions: [string, LicenseVerdict][] = [
  ['MIT', 'allowed'],
  ['Apache-2.0', 'allowed'],
  ['(MIT OR Apache-2.0)', 'allowed'],
  ['EPL-2.0 OR GPL-2.0 WITH Classpath-exception-2.0', 'allowed'],
  ['GPL-2.0-only WITH Classpath-exception-2.0', 'allowed'],
  ['MPL-2.0', 'allowed'],
  ['OFL-1.1', 'allowed'],
  ['CC-BY-4.0', 'allowed'],
  ['MIT AND Zlib', 'allowed'],
  ['LGPL-3.0-only OR MIT', 'allowed'],
  ['GPL-3.0-or-later', 'denied'],
  ['AGPL-3.0-only', 'denied'],
  ['LGPL-2.1-or-later', 'denied'],
  ['SSPL-1.0', 'denied'],
  ['BUSL-1.1', 'denied'],
  ['CC-BY-NC-4.0', 'denied'],
  ['MIT AND GPL-3.0-only', 'denied'],
  ['WTFPL', 'unknown'],
  ['SEE LICENSE IN LICENSE.md', 'unknown'],
];

const names: [string, LicenseVerdict][] = [
  ['The Apache Software License, Version 2.0', 'allowed'],
  ['Eclipse Public License v2.0', 'allowed'],
  ['Eclipse Distribution License - v 1.0', 'allowed'],
  ['GNU General Public License, version 2 with the GNU Classpath Exception', 'allowed'],
  ['CDDL + GPLv2 with classpath exception', 'allowed'],
  ['Mozilla Public License Version 2.0', 'allowed'],
  ['The MIT License', 'allowed'],
  ['New BSD License', 'allowed'],
  ['Bouncy Castle Licence', 'allowed'],
  ['Public Domain', 'allowed'],
  ['GNU General Public License v3.0', 'denied'],
  ['GNU Affero General Public License', 'denied'],
  ['GNU Lesser General Public License', 'denied'],
  ['Server Side Public License', 'denied'],
  ['Creative Commons Attribution-NonCommercial 4.0', 'denied'],
  ['Proprietary', 'unknown'],
];

describe('허용 라이선스 목록', () => {
  it.each(expressions)('SPDX 식 %s → %s', (text, verdict) => {
    expect(judgeLicenseExpression(text).verdict).toBe(verdict);
  });

  it.each(names)('이름 %s → %s', (name, verdict) => {
    expect(judgeLicenseName(name).verdict).toBe(verdict);
  });
});

describe('묶음의 npm 패키지 모으기', () => {
  let dir = '';
  afterEach(() => {
    if (dir !== '') rmSync(dir, { recursive: true, force: true });
    dir = '';
  });

  function pkg(where: string, json: object, files: Record<string, string> = {}): string {
    const folder = path.join(dir, where);
    mkdirSync(folder, { recursive: true });
    writeFileSync(path.join(folder, 'package.json'), JSON.stringify(json));
    for (const [name, text] of Object.entries(files)) {
      mkdirSync(path.dirname(path.join(folder, name)), { recursive: true });
      writeFileSync(path.join(folder, name), text);
    }
    return folder;
  }

  it('파일마다 이름과 버전이 있는 가장 가까운 package.json을 찾고, 사이트 자신과 같은 버전의 사본은 한 번만 넣는다', () => {
    // Given
    dir = mkdtempSync(path.join(tmpdir(), 'kasl-licenses-'));
    const site = pkg('site', { name: 'site', version: '1.0.0' }, { 'src/main.ts': '' });
    pkg(
      'site/node_modules/@scope/a',
      { name: '@scope/a', version: '1.2.3', license: 'MIT' },
      { 'dist/esm/package.json': '{"type":"module"}', 'dist/esm/index.js': '', LICENSE: 'A 원문' },
    );
    pkg(
      'site/node_modules/old',
      { name: 'old', version: '0.1.0', licenses: [{ type: 'GPL' }] },
      { 'index.js': '' },
    );
    pkg(
      'site/node_modules/x/node_modules/@scope/a',
      { name: '@scope/a', version: '1.2.3', license: 'MIT' },
      { 'index.js': '' },
    );

    // When
    const found = collectPackages(
      [
        path.join(site, 'src/main.ts'),
        path.join(site, 'node_modules/@scope/a/dist/esm/index.js?commonjs-proxy'),
        path.join(site, 'node_modules/old/index.js'),
        path.join(site, 'node_modules/x/node_modules/@scope/a/index.js'),
        '\0virtual:thing',
      ],
      site,
    );

    // Then
    expect(found.map((item) => `${item.name}@${item.version}`)).toEqual([
      '@scope/a@1.2.3',
      'old@0.1.0',
    ]);
    expect(licenseProblems(found)).toEqual(['old@0.1.0 — GPL (거부)']);
    expect(licenseProblems(found, { allow: { old: '판매자와 따로 계약함' } })).toEqual([]);
    expect(renderLicenses(found)).toContain('A 원문');
  });

  it('같은 원문은 한 번만 싣고 쓰는 패키지를 모은다', () => {
    const text = renderLicenses([
      {
        name: 'a',
        version: '1.0.0',
        license: 'MIT',
        judgement: { verdict: 'allowed', label: 'MIT' },
        homepage: null,
        texts: [{ file: 'LICENSE', text: '같은 원문' }],
      },
      {
        name: 'b',
        version: '2.0.0',
        license: 'MIT',
        judgement: { verdict: 'allowed', label: 'MIT' },
        homepage: null,
        texts: [{ file: 'LICENSE', text: '같은 원문' }],
      },
    ]);

    expect(text.split('같은 원문')).toHaveLength(2);
    expect(text).toContain('---- a@1.0.0 (LICENSE), b@2.0.0 (LICENSE) ----');
  });

  it('소스맵의 줄을 하나 내린다(번들 머리에 안내 한 줄을 더했으므로)', () => {
    expect(JSON.parse(shiftSourceMap('{"version":3,"mappings":"AAAA;AACA"}'))).toEqual({
      version: 3,
      mappings: ';AAAA;AACA',
    });
  });
});

describe('sameDir', () => {
  it('Windows는 Vite의 모듈 id 모양(슬래시)과 드라이브 글자의 대소문자를 가리지 않는다', () => {
    expect(sameDir('C:/work/site', 'c:\\work\\site', 'win32')).toBe(true);
    expect(sameDir('C:/work/site/', 'C:\\work\\site', 'win32')).toBe(true);
    expect(sameDir('C:/work/site/node_modules/a', 'C:\\work\\site', 'win32')).toBe(false);
  });

  it('리눅스·macOS는 글자 그대로 비교한다', () => {
    expect(sameDir('/work/site/', '/work/site', 'linux')).toBe(true);
    expect(sameDir('/work/Site', '/work/site', 'linux')).toBe(false);
  });
});
