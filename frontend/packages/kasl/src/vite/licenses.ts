/**
 * 화면 번들의 오픈소스 고지·SBOM·라이선스 검사. `kasl()` Vite 플러그인이 빌드 끝에 부른다.
 *
 * - 묶음에 실제로 든 모듈(과 글꼴 같은 자산)의 파일에서 가장 가까운 `package.json`을 찾아 npm 패키지 목록을 만든다.
 *   사이트 자신의 코드(빌드 루트의 패키지)는 넣지 않는다. 개발 의존성은 묶음에 없으므로 저절로 빠진다.
 * - `/assets/licenses.txt`: 패키지 목록과 패키지 폴더의 라이선스·NOTICE 원문(같은 글은 한 번만). 공개로 내준다.
 * - `kasl-sbom.cdx.json`(CycloneDX 1.6): 번들 폴더 밖(`dist/`)에 둔다. 실행 jar에 들어가 서버 명령 `sbom`과 릴리스 빌드가 읽는다.
 * - `kasl-notices.json`: `/assets/licenses.txt`와 같은 내용의 구조. 번들 폴더 밖(`dist/`)에 두고 실행 jar에 들어가 관리자 화면이 그린다.
 * - 허용 라이선스 목록 검사: 거부·모름이 있으면 빌드를 멈춘다. 예외는 `kasl({ licenses: { allow: { 이름: 사유 } } })`.
 */
import { createHash } from 'node:crypto';
import { existsSync, readFileSync, readdirSync, statSync } from 'node:fs';
import path from 'node:path';
import {
  type LicenseJudgement,
  judgeLicenseExpression,
  judgeLicenseName,
  pickLicense,
} from './license-policy.ts';

/** JS 번들 머리에 붙이는 한 줄. 압축한 뒤에 붙여 지워지지 않는다 */
export const LICENSE_BANNER = '/*! 사용한 오픈소스와 라이선스: /assets/licenses.txt */';

/** 고지 파일의 자리(번들 폴더 기준). 주소는 `/assets/licenses.txt` */
export const LICENSES_FILE = 'assets/licenses.txt';

/** 프론트 SBOM의 자리(번들 폴더의 부모 `dist/` 기준). 사이트 Gradle 플러그인이 jar의 `kasl-frontend/`에 넣는다 */
export const SBOM_FILE = 'kasl-sbom.cdx.json';

/**
 * 관리자 화면이 그리는 고지의 구조(JSON)의 자리(`dist/` 기준). `/assets/licenses.txt`와 같은 원본에서 만든다.
 * 번들 폴더 밖이라 공개로 내주지 않고, 사이트 Gradle 플러그인이 jar의 `kasl-frontend/`에 넣는다
 */
export const NOTICES_FILE = 'kasl-notices.json';

export interface LicenseOptions {
  /** 허용 목록에 없지만 사람이 판단해 받아들인 패키지(이름 → 사유) */
  allow?: Readonly<Record<string, string>>;
}

export interface BundledPackage {
  name: string;
  version: string;
  /** `package.json`의 `license`(또는 옛 `licenses`)를 그대로 적은 것 */
  license: string;
  judgement: LicenseJudgement;
  homepage: string | null;
  /** 패키지 폴더의 라이선스·NOTICE 파일(이름, 내용) */
  texts: { file: string; text: string }[];
}

interface PackageJson {
  name?: unknown;
  version?: unknown;
  license?: unknown;
  licenses?: unknown;
  homepage?: unknown;
  repository?: unknown;
}

const TEXT_FILE = /^(?:licen[cs]e|copying|notice)(?:[.-].*)?$/i;

function readPackageJson(file: string): PackageJson | null {
  try {
    return JSON.parse(readFileSync(file, 'utf8')) as PackageJson;
  } catch {
    return null;
  }
}

function licenseOf(json: PackageJson): { license: string; judgement: LicenseJudgement } {
  if (typeof json.license === 'string' && json.license.trim() !== '') {
    return { license: json.license, judgement: judgeLicenseExpression(json.license) };
  }
  // 옛 모양: { "license": { "type": "MIT" } }, { "licenses": [{ "type": "MIT" }] }
  const listed: unknown[] = Array.isArray(json.licenses) ? (json.licenses as unknown[]) : [];
  const legacy = [json.license, ...listed]
    .map((item) =>
      typeof item === 'object' && item !== null && 'type' in item ? String(item.type) : null,
    )
    .filter((item): item is string => item !== null && item !== '');
  if (legacy.length === 0) {
    return { license: '', judgement: { verdict: 'unknown', label: '(라이선스 정보 없음)' } };
  }
  const judged = legacy.map((item) => {
    const byId = judgeLicenseExpression(item);
    return byId.verdict === 'unknown' ? judgeLicenseName(item) : byId;
  });
  return { license: legacy.join(' OR '), judgement: pickLicense(judged, legacy.join(' / ')) };
}

function homepageOf(json: PackageJson): string | null {
  if (typeof json.homepage === 'string') return json.homepage;
  if (typeof json.repository === 'string') return json.repository;
  if (typeof json.repository === 'object' && json.repository !== null) {
    const url = (json.repository as { url?: unknown }).url;
    if (typeof url === 'string') return url.replace(/^git\+/, '');
  }
  return null;
}

/**
 * 같은 폴더인가. Windows에서는 Vite의 모듈 id(`C:/site/src/a.ts`)와 `path.resolve`의 결과(`C:\site`)가 구분자와 드라이브 글자의
 * 대소문자로 달라질 수 있어 둘 다 가리지 않는다(Windows의 파일 시스템도 대소문자를 가리지 않는다).
 */
export function sameDir(
  a: string,
  b: string,
  platform: NodeJS.Platform = process.platform,
): boolean {
  if (platform !== 'win32') return path.posix.resolve(a) === path.posix.resolve(b);
  return path.win32.resolve(a).toLowerCase() === path.win32.resolve(b).toLowerCase();
}

/**
 * 묶음에 든 파일들의 npm 패키지. 파일마다 위로 올라가며 `name`과 `version`이 있는 `package.json`을 찾는다
 * (`dist/esm/package.json`처럼 이름이 없는 것은 지나간다). 빌드 루트의 패키지(사이트 자신)는 뺀다.
 *
 * @param files 묶음에 든 모듈과 자산의 절대 경로(질의 문자열이 붙어 있어도 된다)
 * @param root 빌드 루트(사이트의 프론트 폴더)
 */
export function collectPackages(files: Iterable<string>, root: string): BundledPackage[] {
  const ownRoot = path.resolve(root);
  const byDir = new Map<string, string | null>();
  const packages = new Map<string, BundledPackage>();

  const packageDirOf = (start: string): string | null => {
    const seen: string[] = [];
    let dir = start;
    for (;;) {
      const cached = byDir.get(dir);
      if (cached !== undefined) {
        for (const item of seen) byDir.set(item, cached);
        return cached;
      }
      seen.push(dir);
      const json = path.join(dir, 'package.json');
      if (existsSync(json)) {
        const parsed = readPackageJson(json);
        if (typeof parsed?.name === 'string' && typeof parsed.version === 'string') {
          for (const item of seen) byDir.set(item, dir);
          return dir;
        }
      }
      const parent = path.dirname(dir);
      if (parent === dir) {
        for (const item of seen) byDir.set(item, null);
        return null;
      }
      dir = parent;
    }
  };

  for (const raw of files) {
    if (raw.startsWith('\0')) continue;
    const file = raw.replace(/[?#].*$/, '');
    if (!path.isAbsolute(file) || !existsSync(file)) continue;
    const dir = packageDirOf(path.dirname(file));
    if (dir === null || sameDir(dir, ownRoot) || packages.has(dir)) continue;
    const json = readPackageJson(path.join(dir, 'package.json'));
    if (json === null || typeof json.name !== 'string' || typeof json.version !== 'string') {
      continue;
    }
    const { license, judgement } = licenseOf(json);
    const texts = readdirSync(dir)
      .filter((name) => TEXT_FILE.test(name) && statSync(path.join(dir, name)).isFile())
      .sort()
      .map((name) => ({ file: name, text: readFileSync(path.join(dir, name), 'utf8').trim() }));
    packages.set(dir, {
      name: json.name,
      version: json.version,
      license,
      judgement,
      homepage: homepageOf(json),
      texts,
    });
  }
  // 같은 패키지가 여러 폴더에 있을 수 있다(같은 버전의 사본). 이름과 버전으로 하나만 남긴다
  const unique = new Map<string, BundledPackage>();
  for (const item of packages.values()) {
    const key = `${item.name}@${item.version}`;
    // 원문 파일이 있는 사본을 남긴다
    if ((unique.get(key)?.texts.length ?? 0) === 0) unique.set(key, item);
  }
  return [...unique.values()].sort((a, b) =>
    a.name === b.name ? a.version.localeCompare(b.version) : a.name.localeCompare(b.name),
  );
}

/** 허용 목록 검사: 받아들일 수 없는 패키지(예외 목록에 없는 거부·모름)의 알림 줄 */
export function licenseProblems(
  packages: readonly BundledPackage[],
  options: LicenseOptions = {},
): string[] {
  const allow = options.allow ?? {};
  return packages
    .filter((item) => item.judgement.verdict !== 'allowed' && allow[item.name] === undefined)
    .map(
      (item) =>
        `${item.name}@${item.version} — ${item.judgement.label} (${item.judgement.verdict === 'denied' ? '거부' : '모름'})`,
    );
}

/** 고지의 구조. 사이트 Gradle 플러그인의 서버 고지 JSON(`Notices.kt`)과 같은 모양이다 */
export interface NoticeData {
  components: { name: string; version: string; license: string; texts: string[] }[];
  dataSources: { name: string; provider: string; description: string; texts: string[] }[];
  texts: { id: string; kind: string; text: string; owners: string[] }[];
}

const SIMPLE_ID = /^[A-Za-z0-9.+-]+$/;

/**
 * 원문의 라이선스 종류. 파일 이름이 NOTICE면 `NOTICE`, 아니면 본문의 특징 문구로 고른다. 고르지 못하면 담은 패키지가 밝힌
 * 라이선스(모두 같고 식별자 하나일 때), 그것도 없으면 `other`. 특징 문구가 여럿이면 가장 앞에 나온 것이다: 자기 라이선스를 먼저 적고
 * 뒤에 묶은 의존성의 원문이나 이중 라이선스의 다른 쪽을 붙인 파일이 있다. 서버(`Notices.kt`의 `licenseKind`)와 같은 규칙이다
 */
export function licenseKind(text: string, file: string, declared: readonly string[]): string {
  if (file.toUpperCase().startsWith('NOTICE')) return 'NOTICE';
  const body = text.toLowerCase().replace(/\s+/g, ' ');
  const has = (phrase: string) => body.includes(phrase);
  // [특징 문구, 종류]. 종류가 null이면 이 문구로는 고르지 않는다
  const candidates: readonly (readonly [string, string | null])[] = [
    ['apache license', has('version 2.0') ? 'Apache-2.0' : null],
    ['mit license', 'MIT'],
    ['permission is hereby granted, free of charge, to any person obtaining a copy', 'MIT'],
    ['eclipse distribution license', 'EDL-1.0'],
    ['eclipse public license', has('2.0') ? 'EPL-2.0' : 'EPL-1.0'],
    ['mozilla public license', has('2.0') ? 'MPL-2.0' : null],
    ['sil open font license', 'OFL-1.1'],
    ['universal permissive license', 'UPL-1.0'],
    ['blue oak model license', 'BlueOak-1.0.0'],
    ['this is free and unencumbered software released into the public domain', 'Unlicense'],
    ['cc0', 'CC0-1.0'],
    [
      'permission to use, copy, modify, and/or distribute this software for any purpose',
      has('provided that the above copyright notice') ? 'ISC' : '0BSD',
    ],
    [
      'redistribution and use in source and binary forms',
      has('neither the name') || has('endorse or promote') ? 'BSD-3-Clause' : 'BSD-2-Clause',
    ],
    ['gnu lesser general public license', 'LGPL'],
    ['gnu general public license', 'GPL'],
  ];
  let found: { at: number; kind: string } | null = null;
  for (const [phrase, kind] of candidates) {
    const at = body.indexOf(phrase);
    if (kind !== null && at >= 0 && (found === null || at < found.at)) found = { at, kind };
  }
  if (found !== null) return found.kind;
  const unique = [...new Set(declared)];
  return unique.length === 1 && SIMPLE_ID.test(unique[0] ?? '') ? (unique[0] ?? 'other') : 'other';
}

const KIND_ORDER = (kind: string) => (kind === 'NOTICE' ? 1 : kind === 'other' ? 2 : 0);

/**
 * 관리자 화면이 그리는 고지의 구조(`kasl-notices.json`). `/assets/licenses.txt`와 같은 패키지 목록에서 만든다.
 * 같은 원문은 한 번만 싣고 쓰는 패키지를 모은다
 */
export function buildNoticeData(packages: readonly BundledPackage[]): NoticeData {
  const collected = new Map<string, { file: string; owners: string[]; declared: string[] }>();
  for (const item of packages) {
    for (const { file, text } of item.texts) {
      if (text === '') continue;
      const entry = collected.get(text) ?? { file, owners: [], declared: [] };
      entry.owners.push(`${item.name} ${item.version}`);
      if (item.license !== '') entry.declared.push(item.license);
      collected.set(text, entry);
    }
  }
  const texts = [...collected.entries()]
    .map(([text, entry]) => ({
      id: createHash('sha256').update(text).digest('hex').slice(0, 16),
      kind: licenseKind(text, entry.file, entry.declared),
      text,
      owners: [...new Set(entry.owners)].sort(),
    }))
    .sort(
      (a, b) =>
        KIND_ORDER(a.kind) - KIND_ORDER(b.kind) ||
        a.kind.localeCompare(b.kind) ||
        (a.owners[0] ?? '').localeCompare(b.owners[0] ?? '') ||
        a.id.localeCompare(b.id),
    );
  return {
    components: packages.map((item) => {
      const owner = `${item.name} ${item.version}`;
      return {
        name: item.name,
        version: item.version,
        license: item.license === '' ? item.judgement.label : item.license,
        texts: texts.filter((text) => text.owners.includes(owner)).map((text) => text.id),
      };
    }),
    dataSources: [],
    texts,
  };
}

/** `kasl-notices.json`의 내용 */
export function renderNoticeData(packages: readonly BundledPackage[]): string {
  return `${JSON.stringify(buildNoticeData(packages), null, 2)}\n`;
}

/** `/assets/licenses.txt`의 내용. 순서가 고정이라 같은 묶음이면 같은 파일이 나온다 */
export function renderLicenses(packages: readonly BundledPackage[]): string {
  const lines: string[] = [
    '사용한 오픈소스와 라이선스 (화면)',
    'Third-party software notices (browser)',
    '',
    '이 파일은 빌드할 때 화면에 쓰인 npm 패키지에서 만들었습니다. 패키지마다 이름, 버전, 라이선스와 패키지에 든 라이선스·NOTICE 원문을 적었습니다.',
    '',
    `==== 패키지 (${packages.length}개) ====`,
    '',
  ];
  for (const item of packages) {
    lines.push(
      `${item.name} ${item.version} — ${item.license === '' ? item.judgement.label : item.license}` +
        (item.homepage === null ? '' : ` <${item.homepage}>`),
    );
  }
  // 같은 원문은 한 번만 싣고 쓰는 패키지를 모은다
  const texts = new Map<string, { text: string; owners: string[] }>();
  for (const item of packages) {
    for (const { file, text } of item.texts) {
      if (text === '') continue;
      const entry = texts.get(text) ?? { text, owners: [] };
      entry.owners.push(`${item.name}@${item.version} (${file})`);
      texts.set(text, entry);
    }
  }
  if (texts.size > 0) {
    lines.push('', '==== 라이선스·NOTICE 원문 ====');
    for (const { text, owners } of texts.values()) {
      lines.push('', `---- ${owners.join(', ')} ----`, '', text);
    }
  }
  const missing = packages.filter((item) => item.texts.length === 0);
  if (missing.length > 0) {
    lines.push(
      '',
      '==== 원문 파일이 없는 패키지 ====',
      '',
      '아래 패키지는 라이선스 파일을 함께 내지 않았습니다. 라이선스는 위 목록에 적은 것입니다.',
      '',
      ...missing.map((item) => `${item.name} ${item.version}`),
    );
  }
  return `${lines.join('\n')}\n`;
}

function purl(name: string, version: string): string {
  const encoded = name.startsWith('@') ? `%40${name.slice(1)}` : name;
  return `pkg:npm/${encoded}@${encodeURIComponent(version)}`;
}

/** CycloneDX 1.6 SBOM. 만든 시각·일련번호를 넣지 않아 같은 묶음이면 같은 파일이다 */
export function renderSbom(
  packages: readonly BundledPackage[],
  subject: { name: string; version: string },
  tool: { name: string; version: string },
): string {
  const components = packages.map((item) => {
    const slash = item.name.startsWith('@') ? item.name.indexOf('/') : -1;
    const licenses =
      item.license === ''
        ? []
        : item.judgement.verdict === 'unknown' && !/^[A-Za-z0-9.+-]+$/.test(item.license)
          ? [{ license: { name: item.license } }]
          : [{ expression: item.license }];
    return {
      type: 'library',
      'bom-ref': purl(item.name, item.version),
      ...(slash > 0 ? { group: item.name.slice(0, slash) } : {}),
      name: slash > 0 ? item.name.slice(slash + 1) : item.name,
      version: item.version,
      purl: purl(item.name, item.version),
      ...(licenses.length > 0 ? { licenses } : {}),
      ...(item.homepage === null
        ? {}
        : { externalReferences: [{ type: 'website', url: item.homepage }] }),
    };
  });
  const bom = {
    bomFormat: 'CycloneDX',
    specVersion: '1.6',
    version: 1,
    metadata: {
      tools: { components: [{ type: 'application', name: tool.name, version: tool.version }] },
      component: { type: 'application', name: subject.name, version: subject.version },
    },
    components,
  };
  return `${JSON.stringify(bom, null, 2)}\n`;
}

/** 소스 맵의 줄을 하나 내린다: 머리에 한 줄을 더한 묶음에 맞춘다 */
export function shiftSourceMap(source: string): string {
  const map = JSON.parse(source) as { mappings?: unknown };
  if (typeof map.mappings !== 'string') return source;
  return JSON.stringify({ ...map, mappings: `;${map.mappings}` });
}
