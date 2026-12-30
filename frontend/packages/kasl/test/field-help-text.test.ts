/// <reference types="vite/client" />
import { describe, expect, it } from 'vitest';

/**
 * 칸 아래에 늘 보이는 도움말(`help`)이 너무 길거나 조문 인용을 담고 있지 않은지 본다.
 * 늘 보이는 도움말은 칸을 채우는 데 꼭 필요한 한두 문장이다. 조문은 `basis`(근거 버튼)에,
 * 배경·해석·예시는 `moreHelp`((?) 버튼)에 둔다.
 *
 * 화면 코드의 `help={t('키')}`·`help: t('키')`와 문구 표의 `help: 'kasl.…'`(처리방침 질문처럼 표에서 골라
 * `t()`에 넘기는 화면)에 적힌 키의 한국어 문구를 본다. 키를 조립하거나 변수로 넘기는 것은 찾지 못한다.
 */
const sources = import.meta.glob<string>('../src/**/*.{ts,tsx}', {
  eager: true,
  query: '?raw',
  import: 'default',
});
const dictionaries = import.meta.glob<Record<string, unknown>>(
  '../src/**/messages/{ko,legal-ko}*.ts',
  {
    eager: true,
  },
);

/** 늘 보이는 도움말의 최대 글자 수. 넘으면 (?)로 접을 문장이 섞였는지 본다 */
const MAX_LENGTH = 160;

/** 괄호 안의 조문 인용("(… 제N조 …)"), 낫표로 쓴 법령 이름, 본문에 박은 "근거: …" 인용 */
const CITATION = /\([^)]*제\d+조[^)]*\)|「|근거\s*:/u;

/** 늘 보이는 도움말에 인용·긴 글을 둘 수밖에 없는 키와 이유. 키마다 이유를 적는다 */
const ALLOWED: Record<string, string> = {
  'kasl.retention.field.legalBasis.help': '입력할 값(법령 조항)의 예시라 근거가 아니다',
};

/**
 * 조문이 근거의 인용이 아니라 안내의 내용인 도움말과 이유. 무슨 법의 조문인지 빠지면 뜻을 알 수 없어 법 이름을 적는다.
 * 인용만 허용하고 길이는 그대로 본다.
 */
const OPTIONS_ARE_ARTICLES = '선택지가 조문이라, 무슨 법의 조문인지를 이 도움말이 알린다';
const OPTION_HELP =
  '선택지의 설명에는 근거 버튼을 둘 수 없고, 어느 조문이 근거여야 하는지가 안내의 내용이다';
const INPUT_EXAMPLE = '입력할 값(법령의 이름과 조문)의 예시라 근거가 아니다';
const FORM_NAME = '받은 서류가 어느 법의 서식인지 알리는 글이라 근거가 아니다';
const LAW_NAMED: Record<string, string> = {
  'kasl.privacyRequests.field.kinds.help': OPTIONS_ARE_ARTICLES,
  'kasl.privacyRequests.field.refusalBasis.help': OPTIONS_ARE_ARTICLES,
  'kasl.provisionRecipients.field.basisArticle.help': OPTIONS_ARE_ARTICLES,
  'kasl.provisionRecipients.field.basisItem.A17_1_2.help': OPTIONS_ARE_ARTICLES,
  'kasl.retention.field.provisionBasis.help': OPTIONS_ARE_ARTICLES,
  'kasl.policy.questions.q.identity-basis.help': OPTIONS_ARE_ARTICLES,
  'kasl.policy.questions.q.invite-basis.help': OPTIONS_ARE_ARTICLES,
  'kasl.privacyProvisions.requestType.VOLUNTARY.help': OPTION_HELP,
  'kasl.privacyProvisions.entry.OTHER.help': OPTION_HELP,
  'kasl.policy.questions.q.identity-basis.f.text.help': INPUT_EXAMPLE,
  'kasl.policy.questions.q.invite-basis.f.text.help': INPUT_EXAMPLE,
  'kasl.policy.questions.q.other-processing.f.rows.c.law.help': INPUT_EXAMPLE,
  'kasl.legalRequests.action.RESUME_REQUESTED.help': FORM_NAME,
  'kasl.legalRequests.field.resumeTargets.help': FORM_NAME,
};

const HELP_KEY = /\bhelp(?:=\{|:\s*)(?:t\(\s*'([^'$`]+)'|'(kasl\.[^'$`]+)')/gu;

function koMessages(): Map<string, string> {
  const result = new Map<string, string>();
  for (const exports of Object.values(dictionaries)) {
    for (const value of Object.values(exports)) {
      if (value === null || typeof value !== 'object') continue;
      for (const [key, text] of Object.entries(value)) {
        if (typeof text === 'string' && !result.has(key)) result.set(key, text);
      }
    }
  }
  return result;
}

function helpKeys(): Map<string, string> {
  const result = new Map<string, string>();
  for (const [file, text] of Object.entries(sources)) {
    if (file.includes('/messages/')) continue;
    for (const match of text.matchAll(HELP_KEY)) {
      const key = match[1] ?? match[2];
      if (key !== undefined && !result.has(key)) result.set(key, file);
    }
  }
  return result;
}

describe('늘 보이는 칸 도움말', () => {
  const messages = koMessages();
  const keys = helpKeys();

  it('화면 코드와 사전을 찾는다', () => {
    expect(keys.size).toBeGreaterThan(100);
    expect(messages.size).toBeGreaterThan(1000);
    // 문구 표에 적은 도움말 키도 찾는다(처리방침 입력 단계)
    expect(keys.has('kasl.policy.questions.q.trustees.help')).toBe(true);
  });

  it('조문 인용이 없다(근거 버튼에 둔다)', () => {
    const found = [...keys]
      .filter(
        ([key]) =>
          !(key in ALLOWED) && !(key in LAW_NAMED) && CITATION.test(messages.get(key) ?? ''),
      )
      .map(([key, file]) => `${file} ${key}: ${messages.get(key) ?? ''}`);
    expect(found).toEqual([]);
  });

  it(`${String(MAX_LENGTH)}자를 넘지 않는다(배경·해석은 (?)로 접는다)`, () => {
    const found = [...keys]
      .filter(([key]) => !(key in ALLOWED) && (messages.get(key) ?? '').length > MAX_LENGTH)
      .map(([key, file]) => `${file} ${key}: ${String((messages.get(key) ?? '').length)}자`);
    expect(found).toEqual([]);
  });

  it('허용 목록의 키는 아직 쓰인다', () => {
    expect(Object.keys(ALLOWED).filter((key) => !keys.has(key))).toEqual([]);
  });

  it('공개 폼의 칸 도움말도 찾는다', () => {
    expect(keys.get('kasl.member.password.rule')).toMatch(/\/member\//u);
    expect(keys.get('kasl.comment.field.email.help')).toMatch(/\/comment\//u);
    expect(keys.get('kasl.report.formal.email.help')).toMatch(/\/moderation\//u);
  });
});

/**
 * 여러 줄 입력란은 글을 짓는 칸이라 이름만으로는 무엇을 어떻게 입력할지 알기 어렵다. 관리자 화면의 `<TextAreaField>`는
 * 도움말(`help`)을 꼭 준다. 한 줄 입력란은 이름·주소·번호처럼 레이블로 분명한 칸이 섞여 있어 보지 않는다.
 */
describe('관리자 화면의 자유 입력란', () => {
  const messages = koMessages();
  /** 도움말을 속성 하나로 주지 않는 곳과 이유. 값은 그 파일에서 허용하는 수 */
  const WITHOUT_HELP: Record<string, { count: number; reason: string }> = {
    '../src/admin/privacy/PrivacyRequestPages.tsx': {
      count: 2,
      reason: '단계마다 다른 도움말을 identity-check-help.ts가 펼쳐 넣는다',
    },
    '../src/admin/privacy/WithdrawnContentDecision.tsx': {
      count: 1,
      reason: '단계마다 다른 도움말을 identity-check-help.ts가 펼쳐 넣는다',
    },
    '../src/admin/site/SiteSettingsPage.tsx': {
      count: 1,
      reason: '설정의 도움말을 서버가 주고 묶음으로 펼쳐 넣는다',
    },
    '../src/admin/site/policy-question-fields.tsx': {
      count: 1,
      reason: '질문의 도움말을 질문 표에서 펼쳐 넣는다',
    },
    '../src/comment/admin/CommentPages.tsx': {
      count: 1,
      reason: '다른 사람이 쓴 댓글의 본문을 고치는 칸이라 새로 짓는 글이 아니다',
    },
  };

  /** 여는 태그의 글(중괄호 안의 `>`는 건너뛴다) */
  function openingTag(source: string, from: number): string {
    let depth = 0;
    for (let i = from; i < source.length; i += 1) {
      const ch = source[i];
      if (ch === '{') depth += 1;
      else if (ch === '}') depth -= 1;
      else if (ch === '>' && depth === 0) return source.slice(from, i);
    }
    return source.slice(from);
  }

  it('무엇을 입력하는지 도움말을 준다', () => {
    let fields = 0;
    const found: Record<string, number> = {};
    for (const [file, text] of Object.entries(sources)) {
      if (!file.includes('/admin/')) continue;
      for (const match of text.matchAll(/<TextAreaField\b/gu)) {
        fields += 1;
        if (!/\bhelp(?:=|:)/u.test(openingTag(text, match.index))) {
          found[file] = (found[file] ?? 0) + 1;
        }
      }
    }
    expect(fields).toBeGreaterThan(50);
    expect(found).toEqual(
      Object.fromEntries(Object.entries(WITHOUT_HELP).map(([file, { count }]) => [file, count])),
    );
  });

  it('사유 칸은 공용 글만 쓰지 않고 그 화면의 예를 붙인다(useReasonHelp)', () => {
    const direct = Object.entries(sources)
      .filter(([file, text]) => !file.includes('/messages/') && text.includes("'kasl.reason.help'"))
      .map(([file]) => file);
    expect(direct).toEqual(['../src/admin/reason-help.ts']);
  });

  it(`공용 글에 예를 붙여도 ${String(MAX_LENGTH)}자를 넘지 않는다`, () => {
    const common = messages.get('kasl.reason.help') ?? '';
    const examples = [...messages].filter(([key]) =>
      /^kasl\.reason\.example\.|\.reason(?:\.e|E)xample$/u.test(key),
    );
    expect(examples.length).toBeGreaterThan(20);
    for (const [key, text] of examples) {
      expect(text, key).toMatch(/^예: /u);
      expect(`${common} ${text}`.length, key).toBeLessThanOrEqual(MAX_LENGTH);
    }
  });
});

/**
 * 칸이 아닌 도움말 문단(절·구역 설명, 안내 상자, 대화상자 설명, 머리말 설명)도 칸 도움말과 같은 규칙을 따른다.
 * 화면 코드에서 `<HelpParagraph …>{t('키')}`로 그리거나 `description={t('키')}`로 넘기는 키와, 관리자 사전에서 이름이
 * 도움말 문단인 키(`….help`·`….description`·`….lead`·`….intro`)를 본다. 문단은 한 덩어리의 안내라 칸보다 길 수 있어
 * 한도를 200자로 둔다(칸 160자). 넘으면 첫 부분만 남기고 배경·예시·자세한 이유를 (?)로 접는다.
 */
describe('늘 보이는 도움말 문단', () => {
  const messages = koMessages();
  /** 도움말 문단의 최대 글자 수 */
  const PARAGRAPH_MAX_LENGTH = 200;
  const PARAGRAPH_SOURCE =
    /<HelpParagraph\b[^>]*?>\s*(?:<span[^>]*>)?\{\s*t\(\s*'([^'$`]+)'|\bdescription=\{\s*t\(\s*'([^'$`]+)'/gu;
  const PARAGRAPH_NAME = /(?:^|\.)(?:[A-Za-z]*[hH]elp|description|lead|intro)$/u;
  /** 보조 설명·근거 요약은 (?)·근거 버튼 안의 글이라 보지 않는다. 편집기 단축키 표는 문단이 아니라 표의 칸이다 */
  const NOT_PARAGRAPH = /\.more$|\.basis\.|^kasl\.editor\.help\.|^kasl\.form\.(?:moreHelp|basis)/u;
  /** 문단에 인용·긴 글을 둘 수밖에 없는 키와 이유. 키마다 이유를 적는다 */
  const PARAGRAPH_ALLOWED: Record<string, string> = {
    'kasl.retention.field.legalBasis.help': '입력할 값(법령 조항)의 예시라 근거가 아니다',
    'kasl.legal.q6.sme.lead':
      '법적 성격 화면은 원문을 함께 보이며 운영 주체가 직접 판단하게 하는 곳이라, 어느 조항의 기준인지가 안내의 내용이다',
    'kasl.retention.accessResponse.help.secrecy':
      '이 설정이 왜 필요한지를 알리는 문장이고, 어느 법이 외부에 알리지 못하게 하는지의 예가 안내의 내용이다',
    'kasl.launch.omission.entity.SMALL_BUSINESS.help':
      '생략 기록에서 운영 주체가 직접 판단하도록 법령이 정한 소상공인의 뜻을 옮긴 것이라, 어느 법령의 뜻인지가 안내의 내용이다',
  };

  function paragraphKeys(): Map<string, string> {
    const result = new Map<string, string>();
    for (const [file, text] of Object.entries(sources)) {
      if (file.includes('/messages/')) continue;
      for (const match of text.matchAll(PARAGRAPH_SOURCE)) {
        const key = match[1] ?? match[2];
        if (key !== undefined && !result.has(key)) result.set(key, file);
      }
    }
    for (const [file, exports] of Object.entries(dictionaries)) {
      if (!/\/(?:admin|moderation\/admin|member\/admin|comment\/admin|ai\/admin)\//u.test(file))
        continue;
      for (const value of Object.values(exports)) {
        if (value === null || typeof value !== 'object') continue;
        for (const key of Object.keys(value)) {
          if (PARAGRAPH_NAME.test(key) && !result.has(key)) result.set(key, file);
        }
      }
    }
    for (const key of [...result.keys()]) if (NOT_PARAGRAPH.test(key)) result.delete(key);
    return result;
  }
  const keys = paragraphKeys();

  it('화면 코드와 사전에서 문단을 찾는다', () => {
    expect(keys.size).toBeGreaterThan(200);
    // 안내 상자 안의 문단, 머리말 설명, 대화상자 설명
    expect(keys.has('kasl.legalRequests.claimant.disclosure')).toBe(true);
    expect(keys.has('kasl.privacyRequests.description')).toBe(true);
    expect(keys.has('kasl.exposure.warning.body')).toBe(true);
  });

  it('조문 인용이 없다(근거 버튼에 둔다)', () => {
    const found = [...keys]
      .filter(
        ([key]) =>
          !(key in PARAGRAPH_ALLOWED) &&
          !(key in LAW_NAMED) &&
          CITATION.test(messages.get(key) ?? ''),
      )
      .map(([key, file]) => `${file} ${key}: ${messages.get(key) ?? ''}`);
    expect(found).toEqual([]);
  });

  it(`${String(PARAGRAPH_MAX_LENGTH)}자를 넘지 않는다(배경·예시는 (?)로 접는다)`, () => {
    const found = [...keys]
      .filter(
        ([key]) =>
          !(key in PARAGRAPH_ALLOWED) && (messages.get(key) ?? '').length > PARAGRAPH_MAX_LENGTH,
      )
      .map(([key, file]) => `${file} ${key}: ${String((messages.get(key) ?? '').length)}자`);
    expect(found).toEqual([]);
  });

  it('허용 목록의 키는 아직 쓰인다', () => {
    expect(Object.keys(PARAGRAPH_ALLOWED).filter((key) => !keys.has(key))).toEqual([]);
    expect(
      Object.keys(LAW_NAMED).filter(
        (key) => !keys.has(key) || !CITATION.test(messages.get(key) ?? ''),
      ),
    ).toEqual([]);
  });
});

/**
 * 공개 화면(관리자 폴더 밖의 모듈 화면)의 도움말. 공개 화면에는 법 근거 버튼(`basis`)을 두지 않으므로
 * 칸 도움말·(?) 보조 도움말·도움말 문단(`classNames.help`) 어디에도 괄호 조문 인용이 없어야 한다: 쉬운 말로 쓴다.
 */
describe('공개 화면의 도움말', () => {
  const messages = koMessages();
  const PUBLIC_HELP =
    /\b(?:help=\{|help:\s*|moreHelp=\{|className=\{classNames\.(?:help|lead)\}[^>]*>\s*\{)\s*t\(\s*'([^'$`]+)'/gu;
  const publicSources = Object.entries(sources).filter(
    ([file]) =>
      !file.includes('/admin/') &&
      !file.includes('/messages/') &&
      /\/src\/(?:member|comment|moderation|site|site-ui|board|ai)\//u.test(file),
  );

  it('법 근거 버튼(basis)을 쓰지 않는다', () => {
    const found = publicSources
      .filter(([, text]) => /\bbasis=\{|useLegalBasis\(/u.test(text))
      .map(([file]) => file);
    expect(found).toEqual([]);
  });

  it('도움말에 괄호 조문 인용이 없다', () => {
    const keys = new Map<string, string>();
    for (const [file, text] of publicSources) {
      for (const match of text.matchAll(PUBLIC_HELP)) {
        if (match[1] !== undefined && !keys.has(match[1])) keys.set(match[1], file);
      }
    }
    expect(keys.has('kasl.member.password.rule.more')).toBe(true);
    expect(keys.has('kasl.member.accessInfo.lead')).toBe(true);
    const found = [...keys]
      .filter(([key]) => CITATION.test(messages.get(key) ?? ''))
      .map(([key, file]) => `${file} ${key}: ${messages.get(key) ?? ''}`);
    expect(found).toEqual([]);
  });
});

/**
 * 칸의 오류는 도움말("2~20자. …")을 되풀이하지 않고 무엇을 고칠지 알린다("닉네임을 입력해 주세요.").
 * 화면 코드의 검사 함수에서 칸에 넣는 오류(`errors.칸 = t('키'`, `errors['칸'] = t('키'`)를 본다.
 * 그 키가 도움말 키이거나 한국어 문구가 어느 칸 도움말과 같으면 실패한다.
 */
describe('칸 오류와 도움말', () => {
  const messages = koMessages();
  const helps = helpKeys();
  const ERROR_SOURCE = /\berrors(?:\.\w+|\[\s*'\w+'\s*\])\s*=\s*t\(\s*'([^'$`]+)'/gu;

  function errorKeys(): Map<string, string> {
    const result = new Map<string, string>();
    for (const [file, text] of Object.entries(sources)) {
      if (file.includes('/messages/')) continue;
      for (const match of text.matchAll(ERROR_SOURCE)) {
        const key = match[1];
        if (key !== undefined && !result.has(key)) result.set(key, file);
      }
    }
    return result;
  }
  const errors = errorKeys();

  it('화면 코드에서 칸 오류를 찾는다', () => {
    expect(errors.size).toBeGreaterThan(30);
    expect(errors.has('kasl.comment.error.nicknameRequired')).toBe(true);
  });

  it('오류가 도움말 키나 도움말 문구와 같지 않다', () => {
    const helpTexts = new Map<string, string>();
    for (const key of helps.keys()) {
      const text = messages.get(key);
      if (text !== undefined) helpTexts.set(text, key);
    }
    const found = [...errors]
      .filter(([key]) => helps.has(key) || helpTexts.has(messages.get(key) ?? '\u0000'))
      .map(([key, file]) => `${file} ${key}: ${messages.get(key) ?? ''}`);
    expect(found).toEqual([]);
  });
});
