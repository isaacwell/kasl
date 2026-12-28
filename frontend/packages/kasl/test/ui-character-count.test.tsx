// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { LIVE_REGION_ATTRIBUTE } from '../src/headless/a11y/live-region.tsx';
import { countCharacters } from '../src/headless/form.ts';
import { Form, TextAreaField, TextField } from '../src/ui/form.tsx';

/*
 * 글자 수 (TextField·TextAreaField의 maxLength): "37/200"을 보이고, 넘친 글을 자르지 않고 오류로 알리며 제출을 막는다.
 */

afterEach(() => {
  cleanup();
  document.body.replaceChildren();
});

function Demo({
  onSubmit,
  initial = '',
  max = 10,
  characterCount,
}: {
  onSubmit: () => void;
  initial?: string;
  max?: number;
  characterCount?: boolean;
}) {
  const [memo, setMemo] = useState(initial);
  const [title, setTitle] = useState('');
  return (
    <Form
      aria-label="예시"
      onSubmit={(event) => {
        event.preventDefault();
        onSubmit();
      }}
    >
      <TextField label="제목" autoComplete="off" maxLength={5} value={title} onChange={setTitle} />
      <TextAreaField
        label="메모"
        help="다른 관리자에게만 보입니다."
        maxLength={max}
        {...(characterCount === undefined ? {} : { characterCount })}
        value={memo}
        onChange={setMemo}
      />
      <button type="submit">저장</button>
    </Form>
  );
}

const memo = () => screen.getByRole<HTMLTextAreaElement>('textbox', { name: '메모' });
const countOf = (field: HTMLElement) =>
  field.parentElement!.querySelector('[data-kasl-character-count]')!;

describe('글자 수', () => {
  it('칸 아래에 지금 글자 수와 한도를 보이고, 한도는 칸의 설명으로 읽힌다(보이는 수는 화면 낭독기에 숨김)', () => {
    render(<Demo onSubmit={vi.fn()} initial="안녕하세요" />);

    const count = countOf(memo());
    expect(count.textContent).toBe('5/10');
    expect(count.getAttribute('aria-hidden')).toBe('true');
    const described = memo().getAttribute('aria-describedby')!.split(' ');
    const limit = document.getElementById(`${memo().id}-limit`)!;
    expect(described).toContain(limit.id);
    expect(described).toContain(`${memo().id}-help`);
    expect(limit.textContent).toBe('최대 10자까지 입력할 수 있습니다.');
  });

  it('넘쳐도 브라우저 maxLength로 자르지 않고 글로 된 오류와 aria-invalid로 알린다', () => {
    render(<Demo onSubmit={vi.fn()} />);
    expect(memo().getAttribute('maxlength')).toBeNull();

    fireEvent.change(memo(), { target: { value: '가나다라마바사아자차카타파' } });

    expect(memo().value).toBe('가나다라마바사아자차카타파');
    expect(countOf(memo()).textContent).toBe('13/10');
    expect(memo().getAttribute('aria-invalid')).toBe('true');
    const over = document.getElementById(`${memo().id}-over`)!;
    expect(over.textContent).toBe('10자를 3자 넘었습니다. 3자를 줄여 주세요.');
    expect(memo().getAttribute('aria-describedby')!.split(' ')[0]).toBe(over.id);
  });

  it('넘친 칸이 있으면 제출을 막고 폼의 첫 넘친 칸으로 초점을 옮긴다', () => {
    const onSubmit = vi.fn();
    render(<Demo onSubmit={onSubmit} />);
    fireEvent.change(memo(), { target: { value: '01234567890' } });
    fireEvent.change(screen.getByRole('textbox', { name: '제목' }), {
      target: { value: '여섯 글자요' },
    });

    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(onSubmit).not.toHaveBeenCalled();
    expect(document.activeElement).toBe(screen.getByRole('textbox', { name: '제목' }));
  });

  it('한도 안으로 줄이면 오류가 사라지고 제출된다', () => {
    const onSubmit = vi.fn();
    render(<Demo onSubmit={onSubmit} />);
    fireEvent.change(memo(), { target: { value: '01234567890' } });
    fireEvent.change(memo(), { target: { value: '0123456789' } });

    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(memo().getAttribute('aria-invalid')).toBeNull();
    expect(document.getElementById(`${memo().id}-over`)).toBeNull();
    expect(onSubmit).toHaveBeenCalledTimes(1);
  });

  it('입력 중에는 매 글자가 아니라 넘을 때만 알린다(초점이 칸에 있을 때)', async () => {
    render(<Demo onSubmit={vi.fn()} max={100} />);
    memo().focus();

    fireEvent.change(memo(), { target: { value: 'a'.repeat(50) } });
    fireEvent.change(memo(), { target: { value: 'a'.repeat(101) } });

    const polite = () =>
      document.querySelector(`[${LIVE_REGION_ATTRIBUTE}] [role="status"]`)?.textContent ?? '';
    await waitFor(() => {
      expect(polite()).toBe('100자를 1자 넘었습니다. 1자를 줄여 주세요.');
    });
  });

  it('형식이 정해진 칸은 characterCount={false}로 끄면 글자 수 없이 maxLength를 그대로 쓴다', () => {
    render(<Demo onSubmit={vi.fn()} characterCount={false} />);

    expect(memo().getAttribute('maxlength')).toBe('10');
    expect(memo().parentElement!.querySelector('[data-kasl-character-count]')).toBeNull();
  });

  it('서버(Java String.length)와 브라우저 maxLength처럼 UTF-16 단위로 센다', () => {
    expect(countCharacters('가나다')).toBe(3);
    expect(countCharacters('😀')).toBe(2);
  });
});
