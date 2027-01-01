/// <reference types="vite/client" />
import { describe, expect, it } from 'vitest';

/**
 * 화면 사이의 일관성 가운데 사전 문구와 화면 소스로 굳힐 수 있는 규칙. 부품이 아니라 화면마다 사전 문구로 정하는 것(목록 요약,
 * 빈 값, 날짜, 대화상자 제목)이 화면마다 달라지지 않게 한다.
 */
const koModules = import.meta.glob<Record<string, Record<string, string>>>(
  ['../src/**/messages/ko*.ts', '../src/**/messages/*-ko.ts'],
  { eager: true },
);

/** 한국어 사전: 키 → [파일, 값] */
function koDictionary(): Map<string, [string, string]> {
  const found = new Map<string, [string, string]>();
  for (const [file, exports] of Object.entries(koModules)) {
    for (const value of Object.values(exports)) {
      if (typeof value !== 'object') continue;
      for (const [key, text] of Object.entries(value)) {
        if (typeof text === 'string') found.set(key, [file, text]);
      }
    }
  }
  return found;
}

/** 목록 요약 문장: "모두 N건." 뒤에 순서·안내 문장. 단위는 기록·글 "건", 사람 "명", 기관 "곳" */
const LIST_SUMMARY = /^모두 \{total\}(?:건|명|곳)\.(?: .+\.)?$/u;

/** 목록 요약 키(`{total}`을 쓰는 `*.summary`) */
function isListSummary(key: string, text: string): boolean {
  return /\.summary$/u.test(key) && text.includes('{total}');
}

/** 날짜 범위의 물결은 띄운다("{from} ~ {to}") */
const GLUED_DATE_RANGE = /\{\w*(?:from|From)\}~\{\w*(?:to|To|until|Until)\}/u;

/** 빈 값 표시에 쓰는 말 */
const EMPTY_VALUES = new Set(['없음', '입력하지 않음', '해당 없음']);

/** 빈 값 표시로 보이는 값(괄호로 감싼 것, "입력한 내용 없음" 같은 다른 이름 포함) */
const EMPTY_LIKE = /^\(?(?:없음|입력하지 않음|입력한 내용 없음|해당 없음|비어 있음|내용 없음)\)?$/u;

describe('목록 요약 문장', () => {
  it('모든 목록 요약은 "모두 N건. ○○ 순서입니다." 형식이고 단위는 건·명·곳이다', () => {
    const summaries = [...koDictionary()].filter(([key, [, text]]) => isListSummary(key, text));
    expect(summaries.length).toBeGreaterThan(15);
    const bad = summaries
      .filter(([, [, text]]) => !LIST_SUMMARY.test(text))
      .map(([key, [file, text]]) => `${file} ${key}: ${text}`);
    expect(
      bad,
      '목록 요약은 "모두 {total}건. ○○부터 보입니다." 형식으로 쓰세요(단위 건·명·곳)',
    ).toEqual([]);
  });

  it('형식을 알아본다', () => {
    expect(LIST_SUMMARY.test('모두 {total}건. 최근에 접수한 순서입니다.')).toBe(true);
    expect(LIST_SUMMARY.test('모두 {total}명.')).toBe(true);
    expect(LIST_SUMMARY.test('최근에 만든 글부터 표시됩니다. 모두 {total}건입니다.')).toBe(false);
    expect(LIST_SUMMARY.test('모두 {total}개. 최근 버전부터 표시됩니다.')).toBe(false);
    expect(LIST_SUMMARY.test('모두 {total}건')).toBe(false);
  });
});

describe('기간과 빈 값', () => {
  it('날짜 범위의 물결은 띄운다("{from} ~ {to}")', () => {
    const bad = [...koDictionary()]
      .filter(([, [, text]]) => GLUED_DATE_RANGE.test(text))
      .map(([key, [file, text]]) => `${file} ${key}: ${text}`);
    expect(bad).toEqual([]);
    expect(GLUED_DATE_RANGE.test('{from}~{to}번')).toBe(true);
    expect(GLUED_DATE_RANGE.test('{min}~{max}자, {start}~{end}')).toBe(false);
  });

  it('빈 값 표시는 "없음"·"입력하지 않음"·"해당 없음" 가운데 하나다(괄호 없이)', () => {
    const bad = [...koDictionary()]
      .filter(([, [, text]]) => EMPTY_LIKE.test(text) && !EMPTY_VALUES.has(text))
      .map(([key, [file, text]]) => `${file} ${key}: ${text}`);
    expect(bad).toEqual([]);
  });
});

/** 화면 소스(테스트·견본 제외) */
const sources = import.meta.glob<string>('../src/**/*.tsx', {
  eager: true,
  query: '?raw',
  import: 'default',
});

/** `t('키', { … })`의 값 묶음(중괄호가 한 겹인 것) */
const T_CALL = /\bt\(\s*'([\w.-]+)',\s*\{([^{}]*)\}/gu;

/** 날짜·시각 이름의 값을 포맷터 없이 그대로 넘기는 자리: `date: mark.expiresOn`, `from: notice.postingFrom ?? ''` */
const RAW_DATE_VALUE =
  /\w+:\s*[\w?.]+\.(?!renameFrom\b)\w*(?:On|At|From|Until)\b(?!\s*\()(?:\s*\?\?\s*'[^']*')?\s*(?:,|$)/u;

describe('화면의 날짜', () => {
  it('문구에 넘기는 날짜·시각 값은 포맷터(format*)를 거친다("2026-12-20"이 아니라 "2026. 12. 20.")', () => {
    const bad: string[] = [];
    let calls = 0;
    for (const [file, source] of Object.entries(sources)) {
      for (const match of source.matchAll(T_CALL)) {
        calls += 1;
        for (const part of (match[2] ?? '').split('\n')) {
          if (RAW_DATE_VALUE.test(part.trim()))
            bad.push(`${file}: ${match[1] ?? ''} ${part.trim()}`);
        }
      }
    }
    expect(calls).toBeGreaterThan(100);
    expect(bad).toEqual([]);
  });

  it('포맷터를 거치지 않은 날짜 값을 알아본다', () => {
    expect(RAW_DATE_VALUE.test('date: mark.expiresOn,')).toBe(true);
    expect(RAW_DATE_VALUE.test("from: notice.postingFrom ?? '',")).toBe(true);
    expect(RAW_DATE_VALUE.test('date: formatDate(mark.expiresOn, locale),')).toBe(false);
    expect(RAW_DATE_VALUE.test('count: data.total,')).toBe(false);
    // 처리방침의 옛 개인정보처리자 이름(날짜가 아니다)
    expect(RAW_DATE_VALUE.test('from: detail.renameFrom,')).toBe(false);
  });
});

/** 확인 대화상자(제목·설명·확인 버튼). 공개 화면의 `ConfirmDialog`도 이름이 같다 */
const ADMIN_DIALOG = /<(ConfirmDialog|ReasonDialog|AdminDialog)\b/gu;

/**
 * 공개 화면의 확인 대화상자(`headless`·`site-ui`의 `ConfirmDialog.tsx`)를 쓰는 소스. 관리자의 것은 `AdminDialog.tsx`에서 온다.
 * 공개 화면의 제목은 방문자에게 묻는 말("댓글을 삭제할까요?")이라 물음표 규칙만 빼고 나머지는 똑같이 본다
 */
const PUBLIC_DIALOG_IMPORT = /from '[^']*\/ConfirmDialog\.tsx'/u;

/** 대화상자 여는 태그의 속성 글(중괄호 안의 `>`는 건너뛴다) */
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

/** 속성 값 안의 사전 키(`title={t('kasl.x')}`). 조건으로 고르는 값은 키가 여럿이다 */
function keysOf(tag: string, name: string): string[] {
  const match = new RegExp(`\\b${name}=\\{`, 'u').exec(tag);
  if (match === null) return [];
  const start = match.index + match[0].length;
  let depth = 1;
  let end = start;
  while (end < tag.length && depth > 0) {
    if (tag[end] === '{') depth += 1;
    else if (tag[end] === '}') depth -= 1;
    end += 1;
  }
  return [...tag.slice(start, end).matchAll(/\bt\(\s*'([\w.-]+)'/gu)].map((each) => each[1] ?? '');
}

describe('관리자 확인 대화상자', () => {
  it('제목은 물음이 아니라 동작 이름이고, 설명은 확인 버튼 글을 되풀이하지 않으며, 삭제는 위험 표시를 한다', () => {
    const dictionary = koDictionary();
    const text = (key: string) => dictionary.get(key)?.[1] ?? '';
    const bad: string[] = [];
    let dialogs = 0;
    for (const [file, source] of Object.entries(sources)) {
      const asks = PUBLIC_DIALOG_IMPORT.test(source);
      for (const match of source.matchAll(ADMIN_DIALOG)) {
        if (!asks) dialogs += 1;
        const tag = openingTag(source, match.index + match[0].length);
        const line = source.slice(0, match.index).split('\n').length;
        const where = `${file}:${String(line)}`;
        const titles = keysOf(tag, 'title');
        const confirms = keysOf(tag, 'confirmLabel');
        const descriptions = keysOf(tag, 'description');
        for (const key of titles) {
          if (!asks && text(key).trim().endsWith('?'))
            bad.push(`${where}: 제목이 물음입니다 ${key} "${text(key)}"`);
        }
        for (const key of descriptions) {
          if (confirms.includes(key)) bad.push(`${where}: 설명이 확인 버튼 글과 같습니다 ${key}`);
        }
        const deleting = [...titles, ...confirms].some((key) => text(key).includes('삭제'));
        if (deleting && !/\bdanger\b/u.test(tag)) bad.push(`${where}: 삭제인데 danger가 없습니다`);
      }
    }
    expect(dialogs).toBeGreaterThan(40);
    expect(
      bad,
      '관리자 대화상자의 제목은 동작 이름("규칙 삭제"), 설명은 무엇이 되는지, 삭제는 danger',
    ).toEqual([]);
  });
});

/**
 * 입력란이 있는 화면. 조회의 `isError`만 보고 화면을 오류 안내로 바꾸면, 탭을 다녀온 사이 다시 받기에 실패했을 때 쓰던 폼이
 * 사라진다. 입력란이 있는 화면을 더하면 여기에도 적는다
 */
const FORM_SCREENS: Record<string, readonly string[]> = {
  'member/MePage.tsx': ['member'],
  'site-ui/SiteForm.tsx': ['definition'],
  'site/PrivacyRequest.tsx': ['profile'],
  'member/auth-pages.tsx': ['signupOptions'],
  'board/BoardPublic.tsx': ['post'],
  'board/admin/BoardPostEditPage.tsx': ['boards', 'post'],
  'board/admin/BoardSettingsEditPage.tsx': ['board'],
  'board/admin/BoardPostListPage.tsx': ['posts'],
  'ai/admin/GlossaryPage.tsx': ['glossary'],
  'moderation/admin/LegalRequestPages.tsx': ['bases', 'request'],
  'moderation/admin/ReportPages.tsx': ['report', 'same'],
  'comment/admin/CommentPages.tsx': ['comments', 'comment', 'thread'],
  'comment/admin/CommentSettingsPage.tsx': ['settings'],
  'commerce/admin/OrderDetailPage.tsx': ['order'],
  'commerce/admin/parts.tsx': ['list'],
  'commerce/admin/withdrawal-parts.tsx': ['withdrawal'],
  'member/admin/MemberDetailPage.tsx': ['member'],
  'member/admin/MemberListPage.tsx': ['members'],
  'member/admin/MemberUsageNoticePage.tsx': ['preview'],
  'admin/access/AccessRulesPage.tsx': ['status'],
  'admin/audit/AuditExplanationsPage.tsx': ['requests'],
  'admin/exposure/ExposurePage.tsx': ['overview', 'findings'],
  'admin/forms/FormSubmissionDetailPage.tsx': ['detail'],
  'admin/forms/FormSubmissionsPage.tsx': ['list'],
  'admin/manage/AccountCreatePage.tsx': ['roles'],
  'admin/manage/AccountDetailPage.tsx': ['account'],
  'admin/manage/RoleEditPage.tsx': ['catalog', 'role'],
  'admin/popupzone/PopupZoneEditPage.tsx': ['placements', 'loaded'],
  'admin/privacy/ChannelNoticeForm.tsx': ['incident'],
  'admin/privacy/PrivacyIncidentPages.tsx': ['incident'],
  'admin/privacy/PrivacyProvisionPages.tsx': ['profile', 'next', 'detail'],
  'admin/privacy/PrivacyRequestPages.tsx': ['profile', 'request'],
  'admin/privacy/ProvisionRecipientPages.tsx': ['profile', 'detail'],
  'admin/retention/RetentionHoldNewPage.tsx': ['types'],
  'admin/retention/RetentionHoldsPage.tsx': ['types'],
  'admin/review/AccessReviewPage.tsx': ['summary'],
  'admin/review/AccountReviewPage.tsx': ['current'],
  'admin/review/HolidaysPage.tsx': ['holidays'],
  'admin/review/InternalPlanOmission.tsx': ['omission'],
  'admin/review/PlanReviewPage.tsx': ['form'],
  'admin/review/WorkHoursPage.tsx': ['workHours'],
  'admin/sales/TradeRecordsPage.tsx': ['records', 'record'],
  'admin/site/AccessibilityMarkPage.tsx': ['state'],
  'admin/site/BusinessInfoPage.tsx': ['info'],
  'admin/site/LegalProfilePage.tsx': ['state'],
  'admin/site/MaintenanceSchedulePage.tsx': ['state'],
  'admin/site/PolicyComparisonPage.tsx': ['comparison'],
  'admin/site/PolicyDetailPage.tsx': ['policy'],
  'admin/site/PolicyEnforcePage.tsx': ['enforcement'],
  'admin/site/PolicyQuestionsPage.tsx': ['questions'],
  'admin/site/RedirectsPage.tsx': ['rules'],
  'admin/site/SiteSettingsPage.tsx': ['settings'],
  'admin/trash/TrashPage.tsx': ['trash'],
};

describe('입력란이 있는 화면의 조회 실패', () => {
  it('화면을 오류 안내로 바꿀지는 `isError`가 아니라 `isLoadFailed`로 정한다(쓰던 폼을 지우지 않게)', () => {
    const bad: string[] = [];
    for (const [file, queries] of Object.entries(FORM_SCREENS)) {
      const source = sources[`../src/${file}`];
      if (source === undefined) {
        bad.push(`${file}: 파일이 없습니다`);
        continue;
      }
      for (const query of queries) {
        if (new RegExp(`\\b${query}\\.isError\\b`, 'u').test(source))
          bad.push(`${file}: ${query}.isError`);
        if (!source.includes(`isLoadFailed(${query})`))
          bad.push(`${file}: isLoadFailed(${query})가 없습니다`);
      }
    }
    expect(bad).toEqual([]);
  });

  it('[최신 내용 다시 불러오기]는 받은 뒤에만 폼을 새로 만든다(`useReloadLatest`)', () => {
    const bad = Object.entries(sources)
      .filter(([, source]) => /\.refetch\(\)\s*\.then\(/u.test(source))
      .map(([file]) => file);
    expect(bad).toEqual([]);
  });
});
