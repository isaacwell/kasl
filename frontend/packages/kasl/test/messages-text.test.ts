/// <reference types="vite/client" />
import { describe, expect, it } from 'vitest';

/**
 * 화면 문구 사전의 글에 내부 기록 번호와 프레임워크 이름(KASL)이 섞이지 않았는지 본다. 그 번호는 화면을 보는
 * 관리자·방문자에게는 뜻이 없다. 근거를 보여야 하면 법 조항이나 화면의 이름으로 적는다. 값만 보고 주석은 보지 않는다.
 */
const modules = import.meta.glob<Record<string, unknown>>('../src/**/messages/{ko,en}*.ts', {
  eager: true,
});

/** 영문 대문자 한두 자와 숫자. 단축키(Alt+F10)처럼 '+' 뒤에 붙은 것은 뺀다 */
const DECISION_NUMBER = /(?<![+\w])[A-Z]{1,2}\d{1,3}(?!\w)/u;

/**
 * 프레임워크 이름(대문자 낱말). 화면을 보는 관리자·방문자는 KASL을 모르므로 "KASL은 ~합니다" 대신 사이트 관점으로 쓴다
 * ("이 사이트는 ~", "자동으로 ~됩니다", 주어 없이). 키 이름(`kasl.holidays.source.KASL`)은 보지 않는다(값만 본다).
 */
const PRODUCT_NAME = /(?<!\w)KASL(?!\w)/u;

/**
 * 값에 KASL을 써도 되는 키와 이유. 파일 전체는 허용하지 않는다.
 * 버전 정보 화면도 "기반 소프트웨어 버전"으로 쓰므로 허용한 키가 없다
 */
const PRODUCT_NAME_ALLOWED: Record<string, string> = {};

function texts(value: unknown, path: string, found: [string, string, string][], key = ''): void {
  if (typeof value === 'string') {
    found.push([path, value, key]);
  } else if (value !== null && typeof value === 'object') {
    for (const [each, child] of Object.entries(value)) {
      texts(child, `${path} ${each}`, found, each);
    }
  }
}

describe('화면 문구 사전', () => {
  it('사전 파일을 찾는다', () => {
    expect(Object.keys(modules).length).toBeGreaterThan(20);
  });

  it('문구에 설계 결정 번호가 없다', () => {
    const found: [string, string, string][] = [];
    for (const [file, exports] of Object.entries(modules)) {
      texts(exports, file, found);
    }
    const leaked = found
      .filter(([, text]) => DECISION_NUMBER.test(text))
      .map(([path, text]) => `${path}: ${text}`);
    expect(leaked).toEqual([]);
  });

  it('문구에 프레임워크 이름(KASL)이 없다', () => {
    const found: [string, string, string][] = [];
    for (const [file, exports] of Object.entries(modules)) {
      texts(exports, file, found);
    }
    const leaked = found
      .filter(([, text, key]) => PRODUCT_NAME.test(text) && !(key in PRODUCT_NAME_ALLOWED))
      .map(([path, text]) => `${path}: ${text}`);
    expect(
      leaked,
      '화면을 보는 관리자·방문자는 KASL을 모릅니다. 사이트 관점으로 쓰세요("이 사이트는 ~", "자동으로 ~됩니다", 주어 없이). ' +
        '소프트웨어 이름을 꼭 보여야 하는 자리면 PRODUCT_NAME_ALLOWED에 키와 이유를 적으세요',
    ).toEqual([]);
  });

  it('허용 목록의 키는 실제로 KASL을 쓴다', () => {
    const found: [string, string, string][] = [];
    for (const [file, exports] of Object.entries(modules)) {
      texts(exports, file, found);
    }
    for (const key of Object.keys(PRODUCT_NAME_ALLOWED)) {
      expect(
        found.some(([, text, each]) => each === key && PRODUCT_NAME.test(text)),
        key,
      ).toBe(true);
    }
  });

  it('프레임워크 이름은 낱말로만 알아본다', () => {
    expect(PRODUCT_NAME.test('그래서 KASL은 마크 이미지를 넣어 두지 않습니다.')).toBe(true);
    expect(PRODUCT_NAME.test('Added by KASL')).toBe(true);
    expect(PRODUCT_NAME.test('KASL_SESSION, kasl, Kasl')).toBe(false);
  });

  it('결정 번호의 형식을 알아보고 단축키는 넘긴다', () => {
    expect(DECISION_NUMBER.test('그 댓글만 지킵니다(L51).')).toBe(true);
    expect(DECISION_NUMBER.test('L50~L56')).toBe(true);
    expect(DECISION_NUMBER.test('도구 모음은 Alt+F10')).toBe(false);
    expect(DECISION_NUMBER.test('AES-256, UTF-8')).toBe(false);
  });
});

/** 관리자 화면 사전(관리자 화면과 모듈의 관리자 화면) */
const adminModules = import.meta.glob<Record<string, unknown>>(
  ['../src/admin/messages/ko*.ts', '../src/*/admin/messages/ko*.ts'],
  { eager: true },
);

/** 처리방침·내부 관리계획의 개정 차수 "제N판". 관리 화면은 "버전 N"으로 쓴다(공개 화면 제목만 "제N판") */
const EDITION = /제\s?(?:\d+|\{\w+\})\s?판/u;

describe('관리자 화면 사전', () => {
  function adminTexts(): [string, string, string][] {
    const found: [string, string, string][] = [];
    for (const [file, exports] of Object.entries(adminModules)) {
      texts(exports, file, found);
    }
    return found;
  }

  it('사전 파일을 찾는다', () => {
    expect(Object.keys(adminModules).length).toBeGreaterThan(10);
  });

  it('개인정보 처리방침과 내부 관리계획의 버전을 "제N판"이 아니라 "버전 N"으로 쓴다', () => {
    const leaked = adminTexts()
      .filter(([, text]) => EDITION.test(text))
      .map(([path, text]) => `${path}: ${text}`);
    expect(
      leaked,
      '관리 화면은 "버전 N". 공개 화면 제목(src/i18n/messages)의 "제N판"은 그대로 두세요',
    ).toEqual([]);
  });

  it('"제N판" 형식을 알아본다', () => {
    expect(EDITION.test('{kind} 제{version}판 열기')).toBe(true);
    expect(EDITION.test('제1판')).toBe(true);
    expect(EDITION.test('고시 제{revision}호, 게시판, 판단')).toBe(false);
  });
});

/**
 * 안내문이 가리키는 버튼·메뉴 이름(`[적용]을 누르면`). 그 이름의 문구가 사전에 없으면 버튼 이름을 바꾸고 안내를 그대로 둔 것이다
 * (예: "[기간 적용]을 누르면"인데 버튼은 [적용]). 이름이 사전 문구와 같거나 문구의 앞부분이면 통과한다.
 */
const BRACKET_NAME = /\[([^[\]]+)\]/gu;

/** 버튼 이름이 아닌 대괄호와 사전 밖의 이름. 키 → 이유 */
const BRACKET_ALLOWED: Record<string, string> = {
  '작성 필요': '초안 본문에 남는 작성할 자리 표시다(버튼이 아니다)',
  '작성 필요: …': '초안 본문에 남는 작성할 자리 표시의 모양이다(버튼이 아니다)',
  '작성 필요: {label}': '미리보기에서 답하지 않은 질문의 자리 표시다(버튼이 아니다)',
  공지: '목록 제목 앞에 붙는 고정 글 표시다(버튼이 아니다)',
  '기관 요청': '메뉴 이름이다. 메뉴 이름은 백엔드 사전(admin.properties)에 있다',
};

const allModules = import.meta.glob<Record<string, unknown>>('../src/**/messages/{ko,en}*.ts', {
  eager: true,
});

describe('안내문의 [버튼 이름]', () => {
  for (const lang of ['ko', 'en'] as const) {
    it(`${lang}: 안내문이 가리키는 [이름]이 사전의 문구로 있다`, () => {
      const found: [string, string, string][] = [];
      for (const [file, exports] of Object.entries(allModules)) {
        if (file.split('/').at(-1)?.startsWith(lang) === true) texts(exports, file, found);
      }
      const values = found.map(([, text]) => text.trim());
      const missing: string[] = [];
      for (const [path, text] of found) {
        for (const match of text.matchAll(BRACKET_NAME)) {
          const name = (match[1] ?? '').trim();
          // "대괄호([ ])"처럼 대괄호 자체를 보이는 글은 이름이 없다
          if (name === '') continue;
          // 버튼 이름을 자리 표시로 받는 문구는 그 버튼의 사전 키를 그대로 쓰므로 어긋날 수 없다
          if (/^\{\w+\}$/u.test(name)) continue;
          if (lang === 'ko' && name in BRACKET_ALLOWED) continue;
          if (lang === 'en' && !/^[A-Z]/u.test(name)) continue;
          if (!values.some((value) => value === name || value.startsWith(`${name} `))) {
            missing.push(`${path}: [${name}]`);
          }
        }
      }
      expect(
        missing,
        '버튼 이름을 바꿨으면 그 버튼을 가리키는 안내문도 함께 고치세요. 버튼이 아닌 대괄호면 BRACKET_ALLOWED에 이유와 함께 두세요',
      ).toEqual([]);
    });
  }
});

const adminSources = import.meta.glob<string>('../src/**/*.tsx', {
  eager: true,
  query: '?raw',
  import: 'default',
});

/**
 * 하위 화면 머리의 상위 이름(`PageHeader`의 `parent.label`)은 "{상위}(으)로 돌아가기"에 들어가므로
 * "돌아가기"를 다시 붙이지 않는다
 */
describe('하위 화면 머리의 상위 이름', () => {
  it('상위 이름에 "돌아가기"를 넣지 않는다("편집기로 돌아가기로 돌아가기"가 된다)', () => {
    const dictionary: Record<string, string> = {};
    for (const [file, exports] of Object.entries(allModules)) {
      const found: [string, string, string][] = [];
      texts(exports, file, found);
      for (const [, text, key] of found)
        dictionary[`${file.includes('/en') ? 'en' : 'ko'}:${key}`] = text;
    }
    const bad: string[] = [];
    let keys = 0;
    for (const [file, source] of Object.entries(adminSources)) {
      for (const block of source.matchAll(
        /parent=\{([\s\S]{0,400}?)\}\s*\n?\s*(?:\/>|[a-z]+=)/gu,
      )) {
        for (const label of (block[1] ?? '').matchAll(/label: t\('([\w.-]+)'/gu)) {
          const key = label[1] ?? '';
          keys += 1;
          const ko = dictionary[`ko:${key}`] ?? '';
          const en = dictionary[`en:${key}`] ?? '';
          if (/돌아가기$/u.test(ko) || /^back to/iu.test(en))
            bad.push(`${file}: ${key} (${ko} / ${en})`);
        }
      }
    }
    expect(keys).toBeGreaterThan(10);
    expect(bad).toEqual([]);
  });
});
