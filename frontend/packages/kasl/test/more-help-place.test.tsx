// @vitest-environment jsdom
import { readFileSync, readdirSync } from 'node:fs';
import { join } from 'node:path';
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { type ReactElement } from 'react';
import { afterEach, describe, expect, it } from 'vitest';
import { FieldHelpDemo } from '../styleguide/components/FieldHelpDemo.tsx';
import { FilterBar } from '../src/admin/FilterBar.tsx';
import { TargetPicker } from '../src/admin/TargetPicker.tsx';
import { PasswordRow, TextRow as MemberTextRow } from '../src/member/parts.tsx';
import { TextRow as ReportTextRow } from '../src/moderation/parts.tsx';
import { CheckboxChoiceField, SelectField, TextField } from '../src/ui/form.tsx';
import { expectOpensRightAfter } from './more-help.ts';

/*
 * (?)를 눌러 펼친 글은 버튼이 있는 줄 바로 다음, 입력란·선택지·늘 보이는 도움말보다 앞에 있다: 고르거나 적기 전에 읽을 글이고,
 * 버튼에서 멀리 나오면 눌러도 아무 일이 없는 것처럼 보인다.
 */

afterEach(() => {
  cleanup();
  document.body.replaceChildren();
});

const noop = () => undefined;
const more = (label: string) => screen.getByRole('button', { name: `${label} 도움말` });

describe('펼친 보조 도움말의 자리', () => {
  it.each([
    ['한 줄 입력', '행사 이름', 'textbox'],
    ['여러 줄 입력', '행사 메모', 'textbox'],
    ['선택 칸', '표시 색', 'combobox'],
    ['스위치', '담당자 알림', 'none'],
    ['슬라이더', '대기 비율', 'slider'],
    ['스핀 버튼', '신청 정원', 'spinbutton'],
  ])('%s: 버튼 바로 다음, 입력란 앞이다', (_kind, label, role) => {
    render(<FieldHelpDemo />);
    if (role === 'none') {
      // 스위치는 레이블과 한 줄이라 펼친 글이 그 줄 바로 다음이다
      const control = screen.getByRole('switch', { name: label });
      const panel = expectOpensRightAfter(more(label), [screen.getByLabelText('대기 비율')]);
      expect(control.parentElement!.nextElementSibling).toBe(panel);
      return;
    }
    expectOpensRightAfter(more(label), [screen.getByRole(role, { name: new RegExp(`^${label}`) })]);
  });

  it('날짜 칸: 버튼 바로 다음, 입력란 앞이다', () => {
    render(
      <TextField
        label="시작 날짜"
        type="date"
        autoComplete="off"
        moreHelp="이날 0시부터 신청을 받습니다."
        value=""
        onChange={noop}
      />,
    );
    expectOpensRightAfter(more('시작 날짜'), [
      screen.getByLabelText('시작 날짜', { selector: 'input' }),
    ]);
  });

  it('라디오 묶음: 버튼 바로 다음, 모든 선택지와 늘 보이는 도움말 앞이다', () => {
    render(<FieldHelpDemo />);
    const group = within(screen.getByRole('radiogroup', { name: /^신청서 보관 기간/ }));
    expectOpensRightAfter(more('신청서 보관 기간'), [
      ...group.getAllByRole('radio'),
      group.getByText('기간이 지나면 자동으로 삭제됩니다.'),
    ]);
  });

  it('하나만 고르는 체크박스 묶음: 버튼 바로 다음, 늘 보이는 설명과 모든 체크박스 앞이다', () => {
    render(
      <CheckboxChoiceField
        label="첨부 서류"
        lead="하나만 선택할 수 있습니다"
        moreHelp="서류가 필요 없는 신청이면 해당 없음을 체크합니다."
        value=""
        options={[
          { value: 'yes', label: '있음' },
          { value: 'no', label: '해당 없음' },
        ]}
        onChange={noop}
      />,
    );
    expectOpensRightAfter(more('첨부 서류'), [
      screen.getByText('하나만 선택할 수 있습니다'),
      ...screen.getAllByRole('checkbox'),
    ]);
  });

  it('단독 체크박스: 체크박스와 레이블이 있는 줄 바로 다음, 늘 보이는 도움말 앞이다', () => {
    render(<FieldHelpDemo />);
    const label = '신청자에게 확인 메일 보내기';
    const panel = expectOpensRightAfter(more(label), [
      screen.getByText('접수한 뒤 바로 보냅니다.'),
    ]);
    expect(screen.getByRole('checkbox', { name: label }).parentElement!.nextElementSibling).toBe(
      panel,
    );
  });

  it('도움말 문단: 문단 바로 다음에 (?)의 글, 그다음에 관련 법령을 둔다', () => {
    render(<FieldHelpDemo />);
    const basis = screen.getByRole('button', { name: '신청 접수의 관련 법령' });
    const panel = document.getElementById(more('신청 접수').getAttribute('aria-controls')!)!;
    expect(more('신청 접수').closest('p')!.nextElementSibling).toBe(panel);
    expect(panel.nextElementSibling?.id).toBe(basis.getAttribute('aria-controls'));
  });

  it('필터 줄: 펼친 글이 레이블과 같은 직계 자식 안에 있어 입력칸은 그대로 두 번째 줄이다', () => {
    render(
      <FilterBar>
        <TextField
          label="검색어"
          autoComplete="off"
          moreHelp="제목에서 찾습니다."
          value=""
          onChange={noop}
        />
        <SelectField
          label="종류"
          moreHelp="종류의 뜻입니다."
          value="a"
          options={[{ value: 'a', label: '가' }]}
          onChange={noop}
        />
      </FilterBar>,
    );
    const inputs = [
      screen.getByRole('textbox', { name: '검색어' }),
      screen.getByRole('combobox', { name: '종류' }),
    ];
    expectOpensRightAfter(more('검색어'), [inputs[0]!]);
    expectOpensRightAfter(more('종류'), [inputs[1]!]);
    expect(inputs.map((input) => [...input.parentElement!.children].indexOf(input))).toEqual([
      1, 1,
    ]);
  });

  it('대상 찾기: 버튼 바로 다음, 늘 보이는 도움말과 찾기 버튼 앞이다', () => {
    render(
      <TargetPicker
        type="post"
        typeName="게시물"
        label="대상 글"
        help="글을 찾아서 선택합니다."
        moreHelp="지운 글은 나오지 않습니다."
        value={[]}
        onChange={noop}
        search={() => Promise.reject(new Error('부르지 않습니다'))}
      />,
    );
    expectOpensRightAfter(more('대상 글'), [
      screen.getByText('글을 찾아서 선택합니다.'),
      screen.getByRole('button', { name: '게시물 찾기' }),
    ]);
  });

  it('대상 찾기의 검색어 설명: 댓글은 제목이 없으므로 내용과 작성자로 찾는다고 적는다', () => {
    render(
      <TargetPicker
        type="comment"
        typeName="댓글"
        label="대상 댓글"
        value={[]}
        onChange={noop}
        search={() => Promise.reject(new Error('부르지 않습니다'))}
      />,
    );
    fireEvent.click(screen.getByRole('button', { name: '댓글 찾기' }));
    expect(
      screen.getByRole('searchbox', {
        name: /^검색어/,
        description: /^댓글 내용이나 작성자 닉네임의 일부를 입력합니다/,
      }),
    ).toBeDefined();
  });

  const row = {
    label: '별명',
    name: 'nickname',
    value: '',
    onChange: noop,
    error: undefined,
    inputRef: noop,
    help: '두 글자 이상 입력해 주세요.',
    moreHelp: '댓글에 이 이름이 보입니다.',
    classNames: {},
  };
  it.each<[string, ReactElement]>([
    ['회원의 글자 칸', <MemberTextRow key="a" {...row} autoComplete="nickname" />],
    ['회원의 비밀번호 칸', <PasswordRow key="b" {...row} autoComplete="new-password" />],
    ['신고의 글자 칸', <ReportTextRow key="c" {...row} autoComplete="nickname" />],
  ])('%s: 버튼 바로 다음, 입력란과 늘 보이는 도움말 앞이다', (_name, element) => {
    render(element);
    const input = screen.getByLabelText(/^별명 \(필수\)$/);
    expectOpensRightAfter(more('별명'), [input, screen.getByText(row.help)]);
    expect(input.getAttribute('aria-describedby')).toBe(screen.getByText(row.help).id);
  });

  it('(?)를 직접 그리는 파일은 펼치는 자리를 테스트로 확인한 곳뿐이다', () => {
    const root = join(import.meta.dirname, '../src');
    const using = readdirSync(root, { recursive: true, encoding: 'utf8' })
      .map((path) => path.replaceAll('\\', '/'))
      .filter((path) => path.endsWith('.tsx'))
      .filter((path) => /\buseMoreHelp\(/.test(readFileSync(join(root, path), 'utf8')))
      .sort();
    // 새로 더하면 `expectOpensRightAfter`로 그 부품의 자리를 확인하고 여기에 적는다
    expect(using).toEqual([
      'admin/SearchPicker.tsx',
      'admin/site/AdminThemeSection.tsx', // admin-site.test.tsx
      'editor/BodyField.tsx', // admin-content-edit.test.tsx
      'editor/ManualChecks.tsx', // admin-body-autosave.test.tsx
      'member/parts.tsx',
      'moderation/admin/LegalRequestPages.tsx', // moderation-legal-admin.test.tsx
      'moderation/parts.tsx',
      'ui/form.tsx',
    ]);
  });
});
