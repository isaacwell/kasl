// @vitest-environment jsdom
import { cleanup, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import { PolicyDiffTable } from '../src/ui/diff/PolicyDiff.tsx';
import {
  type PolicyBlock,
  diffPolicy,
  diffText,
  policyBlocks,
} from '../src/ui/diff/policy-diff.ts';

/*
 * 버전 비교의 계산(블록 나누기, 짝짓기, 바뀐 낱말)과 비교표의 의미. 화면은 `admin-site.test.tsx`(관리자)와
 * `public-privacy.test.tsx`·`public-terms.test.tsx`(공개)가 본다.
 */

afterEach(cleanup);

const p = (...texts: string[]): PolicyBlock[] => texts.map((text) => ({ text, heading: false }));
const h = (text: string): PolicyBlock => ({ text, heading: true });
const diff = (before: readonly PolicyBlock[], after: readonly PolicyBlock[]) =>
  diffPolicy(before, after).map((row) => [
    row.change,
    row.before?.text ?? null,
    row.after?.text ?? null,
  ]);

const JOIN = '회원은 가입 화면에서 이 약관에 동의하고 이메일을 확인하면 가입이 끝납니다.';
const REFUSE = '운영자는 다른 사람의 정보를 도용한 신청을 승인하지 않을 수 있습니다.';
const LEAVE = '회원은 언제든지 내 정보 화면에서 탈퇴를 요청할 수 있습니다.';
const TEENS = '만 14세 미만인 아동은 법정대리인의 동의를 받아 가입합니다.';

describe('블록 나누기', () => {
  it('문단·제목·목록 항목·표의 행 단위로 나누고, 요소 밖에 바로 적은 글도 빠뜨리지 않는다', () => {
    const blocks = policyBlocks(
      '<h2>가</h2><p>하나</p><ul><li><p>항목 1</p></li><li>항목 <strong>둘</strong></li></ul>' +
        '<table><caption><span>표 제목</span></caption><tbody><tr><th><p>칸</p></th><td><p>값</p></td></tr></tbody></table><p> </p>',
    );

    expect(blocks.map((block) => block.text)).toEqual([
      '가',
      '하나',
      '항목 1',
      '항목 둘',
      '표 제목',
      '칸 | 값',
    ]);
    expect(blocks.map((block) => block.heading)).toEqual([true, false, false, false, true, false]);
  });
});

describe('짝짓기', () => {
  it('항을 앞에 끼워 넣어 번호가 밀려도 같은 항끼리 짝이 되고 "번호만 바뀜"이다', () => {
    expect(
      diff(
        p(`① ${JOIN}`, `② ${REFUSE}`, `③ ${LEAVE}`),
        p(`① ${JOIN}`, `② ${TEENS}`, `③ ${REFUSE}`, `④ ${LEAVE}`),
      ),
    ).toEqual([
      ['same', `① ${JOIN}`, `① ${JOIN}`],
      ['added', null, `② ${TEENS}`],
      ['renumbered', `② ${REFUSE}`, `③ ${REFUSE}`],
      ['renumbered', `③ ${LEAVE}`, `④ ${LEAVE}`],
    ]);
  });

  it('항을 빼면 그 항만 "삭제됨"이다', () => {
    expect(diff(p(`① ${JOIN}`, `② ${REFUSE}`, `③ ${LEAVE}`), p(`① ${JOIN}`, `② ${LEAVE}`))).toEqual(
      [
        ['same', `① ${JOIN}`, `① ${JOIN}`],
        ['removed', `② ${REFUSE}`, null],
        ['renumbered', `③ ${LEAVE}`, `② ${LEAVE}`],
      ],
    );
  });

  it('번호가 밀리면서 문장 일부를 고친 항은 그 항끼리 "바뀜"이고, 무관한 항과 짝짓지 않는다', () => {
    const edited = REFUSE.replace('도용한', '도용하거나 거짓으로 적은');
    expect(diff(p(`① ${REFUSE}`, `② ${LEAVE}`), p(`① ${TEENS}`, `② ${edited}`))).toEqual([
      ['added', null, `① ${TEENS}`],
      ['changed', `① ${REFUSE}`, `② ${edited}`],
      ['removed', `② ${LEAVE}`, null],
    ]);
  });

  it.each([
    ['제3조(목적)', '제4조(목적)'],
    ['제3조의2 (목적)', '제4조 (목적)'],
    ['2. 처리 목적', '3. 처리 목적'],
    ['(2) 처리 목적', '(3) 처리 목적'],
    ['나. 처리 목적', '다. 처리 목적'],
  ])('%s → %s은 번호만 바뀐 것이다', (before, after) => {
    expect(diffPolicy([h(before)], [h(after)])[0]?.change).toBe('renumbered');
  });

  it('번호처럼 보이는 글의 시작(날짜, "가입")은 번호로 보지 않는다', () => {
    expect(diff(p('2026. 1. 1.부터 시행'), p('2027. 1. 1.부터 시행'))[0]?.[0]).not.toBe(
      'renumbered',
    );
    expect(diff(p('가입한 회원의 권리와 의무'), p('탈퇴한 회원의 권리와 의무'))[0]?.[0]).toBe(
      'changed',
    );
  });

  it('표의 행은 고친 행끼리 짝이 되고, 끼워 넣은 행은 "추가됨"이다', () => {
    const table = (rows: string[][]) =>
      policyBlocks(
        `<table><tbody>${rows
          .map((cells) => `<tr>${cells.map((cell) => `<td>${cell}</td>`).join('')}</tr>`)
          .join('')}</tbody></table>`,
      );
    expect(
      diff(
        table([
          ['문의 접수', '이름, 이메일 주소', '1년'],
          ['회원 관리', '이메일 주소, 별명', '탈퇴할 때까지'],
        ]),
        table([
          ['문의 접수', '이름, 이메일 주소', '2년'],
          ['행사 신청', '이름, 휴대전화 번호', '6개월'],
          ['회원 관리', '이메일 주소, 별명', '탈퇴할 때까지'],
        ]),
      ).map(([change, , after]) => [change, after]),
    ).toEqual([
      ['changed', '문의 접수 | 이름, 이메일 주소 | 2년'],
      ['added', '행사 신청 | 이름, 휴대전화 번호 | 6개월'],
      ['same', '회원 관리 | 이메일 주소, 별명 | 탈퇴할 때까지'],
    ]);
  });

  it('같은 제목 바로 아래의 짧은 값은 겹치는 글자가 없어도 "바뀜"이고, 제목과 문단은 짝짓지 않는다', () => {
    expect(
      diff([h('보유 기간'), ...p('6개월', '빠질 문단')], [h('보유 기간'), ...p('1년'), h('제공')]),
    ).toEqual([
      ['same', '보유 기간', '보유 기간'],
      ['changed', '6개월', '1년'],
      ['removed', '빠질 문단', null],
      ['added', null, '제공'],
    ]);
  });

  it('같은 글이 여러 번 나와도 순서대로 짝짓고, 한쪽이 비었거나 같으면 그대로다', () => {
    expect(diff(p('없음', '없음', LEAVE), p('없음', LEAVE)).map(([change]) => change)).toEqual([
      'same',
      'removed',
      'same',
    ]);
    expect(diffPolicy([], p(JOIN, LEAVE)).every((row) => row.change === 'added')).toBe(true);
    expect(diffPolicy(p(JOIN, LEAVE), []).every((row) => row.change === 'removed')).toBe(true);
    expect(diffPolicy(p(JOIN, LEAVE), p(JOIN, LEAVE)).every((row) => row.change === 'same')).toBe(
      true,
    );
  });

  it('조가 1,500개인 문서의 가운데에 조를 끼워 넣어도 끼워 넣은 것만 "추가됨"이고, 글은 하나도 빠지지 않는다', () => {
    const clause = (index: number) => `${JOIN} 예시 ${String(index)}번 조항입니다.`;
    const before = Array.from({ length: 1500 }, (_, index) => clause(index));
    const after = before.map((text, index) =>
      index % 50 === 0 ? text.replace('이메일을', '전화번호를') : text,
    );
    after.splice(700, 0, TEENS);
    const numbered = (texts: string[]) =>
      p(...texts.map((text, i) => `제${String(i + 1)}조 ${text}`));

    const rows = diffPolicy(numbered(before), numbered(after));

    expect(rows.filter((row) => row.change === 'added')).toHaveLength(1);
    expect(rows.filter((row) => row.change === 'changed')).toHaveLength(30);
    expect(rows.filter((row) => row.before !== null)).toHaveLength(1500);
    expect(rows.filter((row) => row.after !== null)).toHaveLength(1501);
  });
});

describe('바뀐 낱말', () => {
  const marked = (parts: { text: string; changed: boolean }[]) =>
    parts.map((part) => (part.changed ? `[${part.text}]` : part.text)).join('');

  it('바뀐 낱말만 가리고, 이어서 바뀐 낱말은 한 토막이다', () => {
    const { before, after } = diffText(
      '② 문의는 6개월 보관한 뒤 파기합니다.',
      '③ 문의는 접수한 날부터 1년 보관한 뒤 파기합니다.',
    );
    expect(marked(before)).toBe('[②] 문의는 [6개월] 보관한 뒤 파기합니다.');
    expect(marked(after)).toBe('[③] 문의는 [접수한 날부터 1년] 보관한 뒤 파기합니다.');
  });

  it('토막을 이으면 원래 글이다. 겹치는 낱말이 없으면 통째로 바뀐 것이다', () => {
    const { before, after } = diffText(JOIN, LEAVE);
    expect(before.map((part) => part.text).join('')).toBe(JOIN);
    expect(after.map((part) => part.text).join('')).toBe(LEAVE);
    expect(diffText('6개월', '1년')).toEqual({
      before: [{ text: '6개월', changed: true }],
      after: [{ text: '1년', changed: true }],
    });
  });
});

describe('비교표', () => {
  it('바뀐 부분은 del·ins로 적고, 칸마다 어느 쪽 글인지 이름표가 있다', () => {
    render(
      <PolicyDiffTable
        rows={diffPolicy(p(`① ${LEAVE}`, REFUSE), p(`② ${LEAVE}`))}
        caption="견본"
        beforeLabel="변경 전"
        afterLabel="변경 후"
      />,
    );

    const [, first, second] = within(screen.getByRole('table', { name: '견본' })).getAllByRole(
      'row',
    );
    expect(first?.querySelector('del')?.textContent).toBe('①');
    expect(first?.querySelector('ins')?.textContent).toBe('②');
    const cells = within(first!).getAllByRole('cell');
    expect(cells[0]?.textContent).toBe('번호만 바뀜');
    expect(
      cells.slice(1).map((cell) => cell.querySelector('[data-kasl-diff-label]')?.textContent),
    ).toEqual(['변경 전', '변경 후']);
    // 한쪽에만 있는 글도 안내("변경 전에서 취소선, 변경 후에서 밑줄")대로 통째로 긋는다
    expect(within(second!).getAllByRole('cell')[0]?.textContent).toBe('삭제됨');
    expect(second?.querySelector('del')?.textContent).toBe(REFUSE);
    expect(second?.querySelector('ins')).toBeNull();
  });

  it('바꾸기 전에 확인을 받는 표는 구분을 이미 한 일이 아니라 앞으로 할 일로 적는다', () => {
    render(
      <PolicyDiffTable
        rows={(['changed', 'added', 'removed', 'renumbered'] as const).map((change) => ({
          change,
          before: null,
          after: null,
        }))}
        caption="견본"
        beforeLabel="지금 본문"
        afterLabel="변경할 본문"
        pending
      />,
    );

    const [, ...rows] = within(screen.getByRole('table', { name: '견본' })).getAllByRole('row');
    expect(rows.map((row) => within(row).getAllByRole('cell')[0]?.textContent)).toEqual([
      '변경할 내용',
      '추가할 내용',
      '삭제할 내용',
      '번호만 변경할 내용',
    ]);
  });
});
