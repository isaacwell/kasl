// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it } from 'vitest';
import {
  CheckboxField,
  Form,
  RadioGroupField,
  SelectField,
  TextAreaField,
  TextField,
} from '../src/ui/form.tsx';

/*
 * 칸의 배치와 도움말: 레이블 → 칸 → 한 줄에 도움말(왼쪽)과 글자 수(오른쪽), 보조 도움말은 (?) 버튼 바로 아래(칸 앞)에 펼침,
 * 법 근거는 도움말 끝의 [관련 법령] 버튼으로 같은 자리에 펼침.
 */

afterEach(() => {
  cleanup();
  document.body.replaceChildren();
});

const BASIS = {
  law: '디지털포용법 시행령',
  article: '제23조 ①, 별표 3 제3호',
  summary: '도안에는 인증기관과 유효기간을 명확히 표시해야 합니다.',
  href: 'https://www.law.go.kr/법령/디지털포용법시행령',
};

function Demo() {
  const [name, setName] = useState('');
  const [memo, setMemo] = useState('');
  const [kind, setKind] = useState('a');
  const [agree, setAgree] = useState(false);
  const [color, setColor] = useState('red');
  return (
    <Form aria-label="예시">
      <TextField
        label="인증기관"
        required
        autoComplete="off"
        maxLength={50}
        help="마크에 적힌 이름 그대로 입력합니다."
        basis={BASIS}
        moreHelp="지정된 인증기관의 목록은 과학기술정보통신부가 알립니다."
        value={name}
        onChange={setName}
      />
      <TextAreaField label="메모" value={memo} onChange={setMemo} />
      <RadioGroupField
        label="종류"
        name="kind"
        moreHelp="종류에 따라 보관 기간이 다릅니다."
        value={kind}
        onChange={setKind}
        options={[
          { value: 'a', label: '가' },
          { value: 'b', label: '나' },
        ]}
      />
      <CheckboxField
        label="동의"
        moreHelp="동의하지 않아도 됩니다."
        value={agree}
        onChange={setAgree}
      />
      <SelectField
        label="색"
        moreHelp="고른 색은 바로 보입니다."
        value={color}
        onChange={setColor}
        options={[
          { value: 'red', label: '빨강' },
          { value: 'blue', label: '파랑' },
        ]}
      />
    </Form>
  );
}

const fieldOf = (element: HTMLElement) => element.closest<HTMLElement>('[data-kasl-field]')!;

describe('칸의 배치와 도움말', () => {
  it('필수 칸의 레이블에 "(필수)"를 글자로 붙이고, 레이블은 굵기 600이다', () => {
    render(<Demo />);

    const input = screen.getByRole('textbox', { name: /^인증기관\s?\(필수\)$/ });
    const label = fieldOf(input).querySelector('label')!;
    expect(label.textContent).toBe('인증기관 (필수)');
    expect(label.className).toContain('font-semibold');
  });

  it('늘 보이는 도움말과 글자 수는 칸 아래 한 줄에 있고, 도움말만 칸의 설명이다(근거 버튼의 글은 섞이지 않는다)', () => {
    render(<Demo />);
    const input = screen.getByRole('textbox', { name: /^인증기관\s?\(필수\)$/ });
    const help = screen.getByText('마크에 적힌 이름 그대로 입력합니다.');
    const count = fieldOf(input).querySelector('[data-kasl-character-count]')!;

    // 같은 줄(같은 부모 줄)에 도움말과 글자 수
    expect(help.parentElement!.parentElement).toBe(count.parentElement);
    // 칸 → 도움말 줄 순서
    expect(input.compareDocumentPosition(help) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(input.getAttribute('aria-describedby')?.split(' ')).toContain(help.id);
    expect(help.textContent).toBe('마크에 적힌 이름 그대로 입력합니다.');
  });

  it('보조 도움말은 접혀 있고, (?) 버튼("〈레이블〉 도움말")을 누르면 버튼 바로 다음, 칸 앞에 펼쳐진다', () => {
    render(<Demo />);
    const button = screen.getByRole('button', { name: '인증기관 도움말' });
    const panelId = button.getAttribute('aria-controls')!;
    const panel = document.getElementById(panelId)!;

    expect(button.getAttribute('aria-expanded')).toBe('false');
    expect(panel.hidden).toBe(true);
    expect(panel.textContent).toBe('지정된 인증기관의 목록은 과학기술정보통신부가 알립니다.');

    fireEvent.click(button);
    expect(button.getAttribute('aria-expanded')).toBe('true');
    expect(panel.hidden).toBe(false);
    // 펼친 글은 그 칸의 틀 안, 버튼 바로 다음이고 칸보다 앞에 있다(팝업이 아니다)
    const input = screen.getByRole('textbox', { name: /^인증기관\s?\(필수\)$/ });
    expect(fieldOf(input).contains(panel)).toBe(true);
    expect(button.nextElementSibling).toBe(panel);
    expect(panel.compareDocumentPosition(input) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    // 접은 글은 칸의 설명에 넣지 않는다
    expect(input.getAttribute('aria-describedby')?.split(' ')).not.toContain(panelId);

    fireEvent.click(button);
    expect(panel.hidden).toBe(true);
  });

  it('보조 도움말이 없는 칸에는 (?) 버튼이 없다', () => {
    render(<Demo />);

    expect(screen.queryByRole('button', { name: '메모 도움말' })).toBeNull();
  });

  it('라디오·체크박스·선택 칸도 같은 (?) 버튼을 쓰고, 버튼의 이름은 칸의 이름에 섞이지 않는다', () => {
    render(<Demo />);

    for (const name of ['종류 도움말', '동의 도움말', '색 도움말']) {
      const button = screen.getByRole('button', { name });
      fireEvent.click(button);
      expect(document.getElementById(button.getAttribute('aria-controls')!)!.hidden).toBe(false);
    }
    expect(screen.getByRole('radiogroup', { name: '종류' })).toBeDefined();
    expect(screen.getByRole('checkbox', { name: '동의' })).toBeDefined();
    expect(screen.getByRole('combobox', { name: '색' })).toBeDefined();
  });

  it('법 근거는 도움말 끝의 [관련 법령] 버튼으로 같은 자리 아래에 법령·조항·요약·원문 링크(새 창)를 펼친다', () => {
    render(<Demo />);
    const button = screen.getByRole('button', { name: '인증기관의 관련 법령' });
    const panel = document.getElementById(button.getAttribute('aria-controls')!)!;

    expect(button.textContent).toBe('관련 법령');
    expect(button.getAttribute('aria-expanded')).toBe('false');
    expect(panel.hidden).toBe(true);

    fireEvent.click(button);
    expect(button.getAttribute('aria-expanded')).toBe('true');
    expect(panel.hidden).toBe(false);
    // 초점은 버튼에 남고 펼친 내용은 버튼 바로 뒤다
    expect(button.nextElementSibling).toBe(panel);
    const content = within(panel);
    expect(content.getByText('「디지털포용법 시행령」 제23조 ①, 별표 3 제3호')).toBeDefined();
    expect(content.getByText(BASIS.summary)).toBeDefined();
    const link = content.getByRole('link', { name: /원문 보기 \(새 창\)$/ });
    expect(link.getAttribute('href')).toBe(BASIS.href);
    expect(link.getAttribute('target')).toBe('_blank');
  });
});

it('레이블이 문장인 체크박스는 짧은 이름을 받아 [관련 법령] 버튼의 이름에 쓴다', () => {
  render(
    <CheckboxField
      label="회원에게 불리한 변경이 있습니까?"
      subject="불리한 변경"
      help="변경을 알리는 기간이 달라집니다."
      basis={BASIS}
      value={false}
      onChange={() => undefined}
    />,
  );
  expect(screen.getByRole('button', { name: '불리한 변경의 관련 법령' })).toBeDefined();
  expect(screen.getByRole('checkbox', { name: '회원에게 불리한 변경이 있습니까?' })).toBeDefined();
});

function UnselectableDemo({ onPick }: { onPick: (value: string) => void }) {
  const [basis, setBasis] = useState('2');
  return (
    <RadioGroupField
      label="법적 근거"
      name="basis"
      value={basis}
      onChange={(value) => {
        onPick(value);
        setBasis(value);
      }}
      options={[
        { value: '2', label: '제2호' },
        {
          value: '7',
          label: '제7호',
          disabled: true,
          help: '계약을 이행하려고 모은 정보는 이 근거로 제공할 수 없습니다.',
        },
        { value: '9', label: '제9호', disabled: true },
      ]}
    />
  );
}

describe('고를 수 없는 라디오 선택지', () => {
  it('이유가 있으면 초점은 가고(aria-disabled) 이유가 선택지의 설명으로 읽힌다', () => {
    render(<UnselectableDemo onPick={() => undefined} />);
    const seventh = screen.getByRole<HTMLInputElement>('radio', { name: '제7호' });

    seventh.focus();

    const reasonIds = (seventh.getAttribute('aria-describedby') ?? '').split(' ');
    expect([
      document.activeElement === seventh,
      seventh.disabled,
      seventh.getAttribute('aria-disabled'),
      reasonIds.map((id) => document.getElementById(id)?.textContent).join(' '),
    ]).toEqual([
      true,
      false,
      'true',
      '계약을 이행하려고 모은 정보는 이 근거로 제공할 수 없습니다.',
    ]);
  });

  it('이유가 있는 선택지는 눌러도 고르지 않고 지금 값을 그대로 둔다', () => {
    const picked: string[] = [];
    render(<UnselectableDemo onPick={(value) => picked.push(value)} />);
    const seventh = screen.getByRole<HTMLInputElement>('radio', { name: '제7호' });

    fireEvent.click(seventh);

    expect([
      picked,
      seventh.checked,
      screen.getByRole<HTMLInputElement>('radio', { name: '제2호' }).checked,
    ]).toEqual([[], false, true]);
  });

  it('이유가 없는 선택지는 쓸 수 없어(disabled) 초점도 가지 않는다', () => {
    render(<UnselectableDemo onPick={() => undefined} />);
    const ninth = screen.getByRole<HTMLInputElement>('radio', { name: '제9호' });

    ninth.focus();

    expect([
      ninth.disabled,
      ninth.getAttribute('aria-disabled'),
      document.activeElement === ninth,
    ]).toEqual([true, null, false]);
  });
});
