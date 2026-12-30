import { existsSync, readFileSync, readdirSync, rmSync } from 'node:fs';
import path from 'node:path';
import { build } from 'vite';
import { afterAll, afterEach, describe, expect, it } from 'vitest';
import { cspHash, findInlineScripts } from '../src/vite/checks.ts';
import { type NoticeData, licenseKind } from '../src/vite/licenses.ts';
import { koAiAdmin } from '../src/ai/admin/messages/ko.ts';
import { koAi } from '../src/ai/messages/ko.ts';
import { koBoardAdmin } from '../src/board/admin/messages/ko.ts';
import { koBoard } from '../src/board/messages/ko.ts';
import { koMemberAdmin } from '../src/member/admin/messages/ko.ts';
import { koMember } from '../src/member/messages/ko.ts';
import { en } from '../src/i18n/messages/en.ts';
// 플러그인은 빌드된 패키지(dist)로 돈다. 견본 사이트가 패키지 이름으로 가져오기 때문이다.
import type { KaslManifest } from '../src/vite/index.ts';

const site = path.resolve(import.meta.dirname, 'fixtures/site');
const dist = path.join(site, 'dist');
const read = (file: string) => readFileSync(path.join(dist, file), 'utf8');

/** 견본 사이트를 빌드한다. `breakMode`는 일부러 규칙을 어기게 하는 스위치다. */
async function buildSite(breakMode?: string): Promise<void> {
  rmSync(dist, { recursive: true, force: true });
  if (breakMode === undefined) delete process.env['VITE_KASL_BREAK'];
  else process.env['VITE_KASL_BREAK'] = breakMode;
  await build({ root: site, configFile: path.join(site, 'vite.config.ts'), logLevel: 'silent' });
}

async function buildError(breakMode: string): Promise<string> {
  try {
    await buildSite(breakMode);
  } catch (error) {
    return error instanceof Error ? error.message : String(error);
  }
  throw new Error(`"${breakMode}"에서 빌드가 실패하지 않았습니다`);
}

afterEach(() => {
  delete process.env['VITE_KASL_BREAK'];
});

afterAll(() => {
  rmSync(dist, { recursive: true, force: true });
});

describe('kasl 플러그인: 정상 빌드', () => {
  it('라우트 목록, 인라인 스크립트 해시, 프리렌더 파일을 낸다', async () => {
    // When
    await buildSite();

    // Then: 라우트 목록 (언어 2개 × 라우트 4개)
    const manifest = JSON.parse(read('kasl-manifest.json')) as KaslManifest;
    expect(manifest.version).toBe(1);
    expect(manifest.site).toEqual({
      defaultLocale: 'ko',
      locales: ['ko', 'en'],
      themeDark: 'system-with-toggle',
      // 서버가 실행 설정과 대조하는 이미지 슬롯. 비율 규칙이 없는 슬롯은 null이다
      imageSlots: {
        content: { displayWidth: 760, variants: [480, 960, 1440], aspect: null },
        logo: { displayWidth: 400, variants: [480], aspect: null },
      },
    });
    expect(manifest.routes.map((route) => `${route.render} ${route.pattern}`)).toEqual([
      'prerender /',
      'prerender /about',
      'server /notices',
      'server /notices/:id',
      'prerender /en',
      'prerender /en/about',
      'server /en/notices',
      'server /en/notices/:id',
    ]);
    expect(manifest.routes.find((route) => route.pattern === '/en/about')).toMatchObject({
      title: 'About us',
      description: 'About the KASL sample site',
      file: 'en/about.html',
    });

    // Then: 해시는 실제로 나간 HTML의 인라인 스크립트와 맞고, 공개용과 관리자용이 다르다
    const publicScripts = findInlineScripts(read('client/index.html'));
    const adminScripts = findInlineScripts(read('client/admin.html'));
    expect(publicScripts).toHaveLength(1);
    expect(adminScripts).toHaveLength(1);
    expect(manifest.inlineScriptHashes).toEqual({
      public: cspHash(publicScripts[0]!),
      admin: cspHash(adminScripts[0]!),
    });
    expect(manifest.inlineScriptHashes.public).not.toBe(manifest.inlineScriptHashes.admin);
    expect(publicScripts[0]).toContain('kasl-wait');
    expect(adminScripts[0]).not.toContain('kasl-wait');

    // Then: 진입 HTML에는 서버가 채울 자리가 남아 있다
    const template = read('client/index.html');
    expect(template).toContain('<!--kasl:head-->');
    expect(template).toContain('<div id="root"><!--kasl:body--></div>');
    expect(template).toContain('<!--kasl:data-->');
    expect(template).not.toContain('<!--kasl:inline-->');
  });

  it('고정 페이지를 언어마다 HTML로 만든다 (<script>·<style> 없이)', async () => {
    await buildSite();

    const korean = read('prerendered/ko/about.html');
    const english = read('prerendered/en/about.html');
    expect(korean).toContain('<html lang="ko">');
    expect(korean).toMatch(
      /<div id="root" data-kasl-render="prerender">.*<h1[^>]*>회사 소개<\/h1>/s,
    );
    expect(english).toContain('<html lang="en">');
    expect(english).toMatch(/<h1[^>]*>About us<\/h1>/);
    expect(english).toContain('href="/en/notices"');
    expect(existsSync(path.join(dist, 'prerendered/ko/index.html'))).toBe(true);
    expect(existsSync(path.join(dist, 'prerendered/en/index.html'))).toBe(true);

    // #root 안쪽에는 스크립트와 <style>이 없고, 바깥의 인라인 스크립트는 여전히 하나다
    const body = /<div id="root"[^>]*>(.*)<\/div>\s*<!--kasl:data-->/s.exec(english)?.[1] ?? '';
    expect(body).not.toBe('');
    expect(body).not.toMatch(/<script|<style/);
    expect(findInlineScripts(english)).toHaveLength(1);

    // 데이터 페이지는 미리 만들지 않는다
    expect(existsSync(path.join(dist, 'prerendered/ko/notices.html'))).toBe(false);
    // 프리렌더용 번들은 배포물에 남기지 않는다
    expect(existsSync(path.join(dist, '.prerender-build'))).toBe(false);
  });

  it('관리자 코드는 관리자 번들에만 있다', async () => {
    await buildSite();

    const scriptOf = (html: string) =>
      /<script type="module"[^>]* src="\/([^"]+)"/.exec(html)?.[1] ?? '';
    const publicEntry = read(`client/${scriptOf(read('client/index.html'))}`);
    const adminEntry = read(`client/${scriptOf(read('client/admin.html'))}`);

    expect(adminEntry).toContain('kasl-admin-base');
    expect(publicEntry).not.toContain('kasl-admin-base');
  });

  it('선택 모듈을 쓰지 않는 사이트의 번들(공개·관리자)에는 그 모듈의 문구가 없다', async () => {
    await buildSite();

    // 견본 사이트는 게시판·회원·AI를 가져오지 않는다
    const code = readdirSync(path.join(dist, 'client/assets'))
      .filter((file) => file.endsWith('.js'))
      .map((file) => read(`client/assets/${file}`))
      .join('\n');
    const quoted = (key: string) => [`"${key}"`, `'${key}'`, `\`${key}\``];
    const found = [koBoard, koBoardAdmin, koMember, koMemberAdmin, koAi, koAiAdmin]
      .flatMap((messages) => Object.keys(messages))
      .filter((key) => quoted(key).some((literal) => code.includes(literal)));
    expect(found).toEqual([]);
    // 검사가 헛돌지 않는지: 코어 사전의 문구는 있다
    expect(quoted('kasl.route.loading').some((literal) => code.includes(literal))).toBe(true);
    expect(quoted('kasl.admin.name').some((literal) => code.includes(literal))).toBe(true);
    // 영어를 켠 사이트의 묶음에는 영어 사전이 있다
    expect(code).toContain(en['kasl.route.loading']);
    expect(code).toContain(en['kasl.a11y.skipToMain']);
  });

  it('번들에 든 npm 패키지의 고지(/assets/licenses.txt)와 SBOM을 쓰고 JS 번들 머리에 안내 한 줄을 붙인다', async () => {
    await buildSite();

    // Then: 고지 파일은 공개 번들 폴더에 고정 이름으로 있다(원문과 NOTICE 포함)
    const licenses = read('client/assets/licenses.txt');
    expect(licenses).toContain('fake-mit 2.0.0 — MIT <https://example.invalid/fake-mit>');
    expect(licenses).toContain('Copyright (c) 가짜 저작자');
    expect(licenses).toContain('fake-mit NOTICE: 이 패키지는 시험용이다.');
    expect(licenses).toMatch(/^react 19\.\S+ — MIT/m);
    expect(licenses).toMatch(/^@isaacwell\/kasl \S+ — Apache-2\.0/m);
    // 번들에 넣지 않은 개발 도구(vitest)는 없다
    expect(licenses).not.toMatch(/^vitest /m);

    // Then: 모든 JS 번들의 첫 줄이 안내다(압축 뒤에 붙여 지워지지 않았다)
    const scripts = readdirSync(path.join(dist, 'client/assets')).filter((file) =>
      file.endsWith('.js'),
    );
    expect(scripts.length).toBeGreaterThan(0);
    for (const file of scripts) {
      expect(read(`client/assets/${file}`).split('\n')[0]).toBe(
        '/*! 사용한 오픈소스와 라이선스: /assets/licenses.txt */',
      );
    }

    // Then: SBOM은 번들 폴더 밖(공개로 내주지 않는다)에 CycloneDX로 있다
    expect(existsSync(path.join(dist, 'client/kasl-sbom.cdx.json'))).toBe(false);
    const sbom = JSON.parse(read('kasl-sbom.cdx.json')) as {
      bomFormat: string;
      specVersion: string;
      components: { name: string; version: string; purl: string; licenses?: unknown[] }[];
    };
    expect(sbom.bomFormat).toBe('CycloneDX');
    expect(sbom.specVersion).toBe('1.6');
    expect(sbom.components).toContainEqual(
      expect.objectContaining({
        name: 'fake-mit',
        version: '2.0.0',
        purl: 'pkg:npm/fake-mit@2.0.0',
        licenses: [{ expression: 'MIT' }],
      }),
    );
    const kasl = sbom.components.find((component) => component.name === 'kasl');
    expect(kasl?.purl).toMatch(/^pkg:npm\/%40isaacwell\/kasl@/);

    // Then: 관리자 화면이 그리는 고지의 구조도 번들 폴더 밖에 있고, 평문 고지와 같은 원문과 패키지를 담는다
    expect(existsSync(path.join(dist, 'client/kasl-notices.json'))).toBe(false);
    const data = JSON.parse(read('kasl-notices.json')) as NoticeData;
    const fake = data.components.find((component) => component.name === 'fake-mit');
    expect(fake).toMatchObject({ version: '2.0.0', license: 'MIT' });
    const fakeTexts = data.texts.filter((text) => fake?.texts.includes(text.id));
    expect(fakeTexts.map((text) => text.kind).sort()).toEqual(['MIT', 'NOTICE']);
    expect(fakeTexts.every((text) => text.owners.includes('fake-mit 2.0.0'))).toBe(true);
    const kaslNotice = data.components.find((component) => component.name === '@isaacwell/kasl');
    expect(kaslNotice?.license).toBe('Apache-2.0');
    for (const text of data.texts) expect(licenses).toContain(text.text);
    expect(data.components.length).toBe(sbom.components.length);

    // Then: 사람용 문구(원문과 패키지 이름 밖)는 합니다체이고 결정 번호와 KASL이 없다
    let human = licenses;
    for (const text of data.texts) human = human.split(text.text).join('');
    for (const component of data.components) human = human.split(component.name).join('');
    expect(noticeStyleProblems(human)).toEqual([]);
  });

  it('고지 문체 검사는 평서체, 결정 번호, KASL을 잡는다', () => {
    expect(noticeStyleProblems('이 파일은 빌드가 만들었다.')).toHaveLength(1);
    expect(noticeStyleProblems('목록 (M70)')).toHaveLength(1);
    expect(noticeStyleProblems('KASL 목록')).toHaveLength(1);
    expect(noticeStyleProblems('빌드할 때 만들었습니다. SHA-256, UTF-8')).toEqual([]);
  });

  it('원문 종류는 NOTICE 파일, 본문의 특징 문구, 밝힌 라이선스 순으로 고른다', () => {
    expect(licenseKind('anything', 'NOTICE.md', [])).toBe('NOTICE');
    expect(
      licenseKind(
        'ISC License\n\nPermission to use, copy, modify, and/or distribute this software for any purpose with or without fee is hereby granted, provided that the above copyright notice',
        'LICENSE',
        [],
      ),
    ).toBe('ISC');
    expect(licenseKind('custom', 'LICENSE', ['Zlib'])).toBe('Zlib');
    expect(licenseKind('custom', 'LICENSE', ['Zlib', 'MIT'])).toBe('other');
  });

  it('원문에 특징 문구가 여럿이면 앞에 나온 것이 종류다(묶은 의존성의 원문이 뒤에 붙은 파일, 이중 라이선스)', () => {
    const kindOf = (text: string) => licenseKind(text, 'LICENSE.md', []);
    expect(
      kindOf(
        'MIT License ...\n\n# Licenses of bundled dependencies\n\nApache License, Version 2.0',
      ),
    ).toBe('MIT');
    expect(
      kindOf('Eclipse Public License v. 2.0 or the Eclipse Distribution License v. 1.0 ...'),
    ).toBe('EPL-2.0');
    expect(kindOf('Apache License Version 2.0 ... MIT License')).toBe('Apache-2.0');
  });
});

/** 고지의 사람용 문구 검사(서버의 `NoticesTest`와 같은 규칙): 결정 번호, KASL, 평서체 "~다." */
function noticeStyleProblems(text: string): string[] {
  const problems: string[] = [];
  for (const match of text.matchAll(/(?<![A-Za-z0-9])[A-Z]{1,2}[0-9]{1,3}(?![A-Za-z0-9-])/g)) {
    problems.push(`결정 번호: ${match[0]}`);
  }
  if (text.includes('KASL')) problems.push('KASL');
  for (const match of text.matchAll(/[가-힣]다\./g)) {
    if (!match[0].startsWith('니')) problems.push(`평서체: ${match[0]}`);
  }
  return problems;
}

describe('kasl 플러그인: 빌드를 멈추는 경우', () => {
  it('제목 선언이 없는 라우트', async () => {
    expect(await buildError('no-title')).toMatch(
      /라우트 선언 오류:\s+\/untitled: 제목 선언이 없습니다/,
    );
  });

  it('그리는 도중 브라우저 전용 값을 쓰는 고정 페이지', async () => {
    const message = await buildError('window');

    expect(message).toMatch(/\/broken: 프리렌더링 중 오류/);
    expect(message).toMatch(/window is not defined/);
    // 한 언어에서 멈추지 않고 모든 언어의 오류를 모은다
    expect(message).toMatch(/\/en\/broken: 프리렌더링 중 오류/);
  });

  it('Suspense 안에서 오류가 나는 고정 페이지 (그냥 두면 대체 화면이 나간다)', async () => {
    const message = await buildError('suspense');

    expect(message).toMatch(/\/broken: 프리렌더링 중 오류/);
    expect(message).toMatch(/KASL_FIXTURE_SUSPENSE_ERROR/);
    expect(existsSync(path.join(dist, 'prerendered'))).toBe(false);
  });

  it('<style> 블록을 끼워 넣는 고정 페이지', async () => {
    expect(await buildError('style')).toMatch(/\/broken: 프리렌더 결과에 <style> 블록이 있습니다/);
  });

  it('공개 번들이 관리자 모듈에 닿음 (나중에 불러오는 번들 포함)', async () => {
    expect(await buildError('admin-leak')).toMatch(
      /공개 번들 \S+에 관리자 모듈이 들어 있습니다: src\/features\/notice\/admin\/index\.tsx/,
    );
    expect(existsSync(path.join(dist, 'kasl-manifest.json'))).toBe(false);
  });

  it('토큰 대비가 기준에 못 미침 (어두운 테마)', async () => {
    const message = await buildError('contrast');

    expect(message).toMatch(/미달 .*--color-text-muted on --color-surface {2}\[dark\]/);
  });

  it('허용 라이선스 목록에 없는 패키지(GPL)가 번들에 들어감', async () => {
    const message = await buildError('gpl');

    expect(message).toMatch(/허용 라이선스 목록에 없는 npm 패키지가 화면 번들에 있습니다/);
    expect(message).toMatch(/fake-gpl@1\.0\.0 — GPL-3\.0-only \(거부\)/);
    expect(existsSync(path.join(dist, 'kasl-manifest.json'))).toBe(false);
  });

  it('관리자 주소가 빌드 파일에 들어 있음', async () => {
    // 견본 사이트의 문구 "KASL Sample"을 관리자 주소라고 치고 검사가 도는지 본다
    process.env['KASL_ADMIN_PATH'] = 'KASL Sample';
    try {
      expect(await buildError('none')).toMatch(/관리자 주소가 빌드 파일에 들어 있습니다/);
    } finally {
      delete process.env['KASL_ADMIN_PATH'];
    }
  });
});
