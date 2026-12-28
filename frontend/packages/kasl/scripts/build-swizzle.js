// swizzle로 꺼낼 원본(`swizzle.json`의 `source`)을 만든다: 사이트에 그대로 놓여 컴파일되는 파일이어야 한다.
// 기본 배치(`src/site-ui/DefaultLayout.tsx`)는 패키지 안의 상대 경로를 쓰므로, 가져오는 경로를 공개 진입점으로 바꾸고
// 이름을 `SiteLayout`으로 바꾼다. 진입 HTML 둘은 Vite 플러그인이 쓰는 생성 함수로 만든다(기본 설정: 한국어, 다크 모드 끔).
// `npm run build:dist`가 tsc 다음에 부른다.
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

const packageDir = path.resolve(import.meta.dirname, '..');
const outDir = path.join(packageDir, 'dist/swizzle');
mkdirSync(outDir, { recursive: true });

/** 패키지 안의 경로 → 사이트가 쓰는 공개 진입점 */
function publicEntry(specifier) {
  if (specifier === '../headless/index.ts') return '@isaacwell/kasl/headless';
  // 공개 앱·라우트·사이트 설정은 `@isaacwell/kasl/site`가 내보낸다
  if (/^\.\.\/(?:site|routing|config)\//.test(specifier)) return '@isaacwell/kasl/site';
  if (specifier.startsWith('./')) return '@isaacwell/kasl/site-ui';
  if (!specifier.startsWith('.')) return specifier;
  throw new Error(`공개 진입점으로 바꿀 수 없는 경로: ${specifier}`);
}

const source = readFileSync(path.join(packageDir, 'src/site-ui/DefaultLayout.tsx'), 'utf8');
const IMPORT = /^import (type )?\{([^}]*)\} from '([^']+)';\n/gm;
/** 진입점마다 가져오는 이름 (값과 타입을 나눈다) */
const groups = new Map();
for (const match of source.matchAll(IMPORT)) {
  const [, typeOnly = '', names = '', specifier = ''] = match;
  const key = `${typeOnly === '' ? 'value' : 'type'} ${publicEntry(specifier)}`;
  const list = groups.get(key) ?? [];
  for (const name of names.split(',').map((item) => item.trim())) {
    if (name !== '' && !list.includes(name)) list.push(name);
  }
  groups.set(key, list);
}
const imports = [...groups.entries()]
  .sort(([a], [b]) => a.split(' ')[1].localeCompare(b.split(' ')[1]))
  .map(([key, names]) => {
    const [kind, specifier] = key.split(' ');
    return `import ${kind === 'type' ? 'type ' : ''}{ ${names.join(', ')} } from '${specifier}';`;
  });
const body = source
  .replace(IMPORT, '')
  .replace('export function DefaultLayout(', 'export function SiteLayout(')
  .trimStart();
const header = [
  '/*',
  ' * 사이트의 공개 배치: KASL의 기본 배치를 통째로 꺼낸 것이다 (`./kasl site customize layout --copy`).',
  ' * 이제 사이트가 소유하므로 KASL을 올려도 바뀌지 않는다. 올릴 때 `./kasl upgrade`가 꺼낸 버전과 새 버전의',
  ' * 기본 배치의 차이를 보인다. 지킬 것: 건너뛰기 링크가 맨 앞, 랜드마크 하나씩, 화면 순서와 코드 순서가 같음(KWCAG 5.3.2),',
  ' * `<KaslNotices />`를 머리글 아래에 둠, 푸터의 처리방침 링크 앞에 사이트맵 링크(`SITE_MAP_PATH`)를 둠(빠지면 빌드가 막는다, WCAG 2.4.5).',
  ' */',
];
writeFileSync(
  path.join(outDir, 'SiteLayout.copy.tsx'),
  `${imports.join('\n')}\n\n${header.join('\n')}\n${body}`,
);

// import()에는 파일 주소를 준다. Windows의 절대 경로(`C:\…`)를 그대로 주면 `C:`를 주소의 프로토콜로 읽어 실패한다
// (ERR_UNSUPPORTED_ESM_URL_SCHEME)
/** @param {string} file 패키지 폴더 기준 경로 */
const importBuilt = (file) => import(pathToFileURL(path.join(packageDir, file)).href);
const { adminHtml, publicHtml } = await importBuilt('dist/vite/site.js');
const { defaultSiteConfig } = await importBuilt('dist/config/site-config.js');
writeFileSync(path.join(outDir, 'index.html'), publicHtml(defaultSiteConfig, false));
writeFileSync(path.join(outDir, 'admin.html'), adminHtml(false));
