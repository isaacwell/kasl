// @vitest-environment jsdom
import { act } from 'react';
import { hydrateRoot } from 'react-dom/client';
import { renderToString } from 'react-dom/server';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { type FormFieldBinding, useForm } from '../src/headless/form.ts';
import { useHydrated } from '../src/headless/hydrated.ts';
import { Button } from '../src/ui/Button.tsx';
import { Form } from '../src/ui/form.tsx';

/*
 * 미리 만든 HTML의 폼: 스크립트가 준비되기 전에 입력하거나 브라우저가 채운 값을 폼이 이어받는다.
 * 비밀번호가 주소에 실리지 않는 것은 화면 E2E(데모의 `first-html.spec.ts`)가 실제 브라우저로 본다.
 */

const onSubmit = vi.fn();

interface RowProps<Value> extends FormFieldBinding<Value> {
  label: string;
}

const EmailRow = ({ label, name, inputRef, value, onChange }: RowProps<string>) => (
  <input
    aria-label={label}
    name={name}
    ref={inputRef}
    value={value}
    onChange={(event) => {
      onChange(event.target.value);
    }}
  />
);

const MemoRow = ({ label, inputRef, value, onChange }: RowProps<string>) => (
  <textarea
    aria-label={label}
    ref={inputRef}
    value={value}
    onChange={(event) => {
      onChange(event.target.value);
    }}
  />
);

const KeepRow = ({ label, inputRef, value, onChange }: RowProps<boolean>) => (
  <input
    aria-label={label}
    type="checkbox"
    ref={inputRef}
    checked={value}
    onChange={(event) => {
      onChange(event.target.checked);
    }}
  />
);

const AgeRow = ({ name, inputRef, value, onChange }: RowProps<string>) =>
  ['under', 'over'].map((choice, index) => (
    <input
      key={choice}
      aria-label={choice}
      type="radio"
      name={name}
      value={choice}
      ref={index === 0 ? inputRef : undefined}
      checked={value === choice}
      onChange={() => {
        onChange(choice);
      }}
    />
  ));

const TopicRow = ({ label, inputRef, value, onChange }: RowProps<string>) => (
  <select
    aria-label={label}
    ref={inputRef}
    value={value}
    onChange={(event) => {
      onChange(event.target.value);
    }}
  >
    <option value="a">가</option>
    <option value="b">나</option>
  </select>
);

function SampleForm() {
  // 이어 붙인 직후 한 번 더 그리게 한다: 이때 React가 폼의 값으로 칸을 덮는다
  const ready = useHydrated();
  const form = useForm({
    initialValues: { email: '', memo: '', keep: false, age: '', topic: 'a', count: 1 },
    onSubmit: (values) => {
      onSubmit(values);
      return undefined;
    },
  });
  return (
    <Form onSubmit={form.handleSubmit} data-ready={ready} data-changed={form.changed}>
      <EmailRow label="이메일" {...form.field('email')} />
      <MemoRow label="메모" {...form.field('memo')} />
      <KeepRow label="유지" {...form.field('keep')} />
      <AgeRow label="나이" {...form.field('age')} />
      <TopicRow label="주제" {...form.field('topic')} />
      <Button type="submit">보내기</Button>
    </Form>
  );
}

const pick = (selector: string) => {
  const element = document.querySelector(selector);
  if (element === null) throw new Error(`${selector} 요소가 없습니다`);
  return element;
};

let unmount = () => {};
afterEach(() => {
  act(unmount);
  document.body.replaceChildren();
  onSubmit.mockReset();
});

/** 미리 만든 HTML을 넣고, 준비되기 전의 일을 한 뒤 이어 붙인다 */
function join(before: () => void): unknown[] {
  const container = document.createElement('div');
  container.innerHTML = renderToString(<SampleForm />);
  document.body.append(container);
  before();
  const errors: unknown[] = [];
  act(() => {
    const root = hydrateRoot(container, <SampleForm />, {
      onRecoverableError: (error) => errors.push(error),
    });
    unmount = () => {
      root.unmount();
    };
  });
  return errors;
}

describe('미리 만든 HTML의 폼', () => {
  it('준비되기 전에는 보내기 버튼이 disabled이고 폼은 POST다. 입력 칸은 막지 않는다', () => {
    join(() => {
      expect((pick('button') as HTMLButtonElement).disabled).toBe(true);
      expect((pick('form') as HTMLFormElement).method).toBe('post');
      expect(document.querySelectorAll('input:disabled')).toHaveLength(0);
    });

    expect((pick('button') as HTMLButtonElement).disabled).toBe(false);
  });

  it('준비되기 전에 입력한 글, 체크, 라디오, 선택을 이어받아 그대로 보낸다', async () => {
    const errors = join(() => {
      // 자동 채움처럼 이벤트 없이 값만 바뀐다
      (pick('[name="email"]') as HTMLInputElement).value = 'kim@example.org';
      (pick('textarea') as HTMLTextAreaElement).value = '첫 줄\n둘째 줄';
      (pick('[type="checkbox"]') as HTMLInputElement).checked = true;
      (pick('[value="over"]') as HTMLInputElement).checked = true;
      (pick('select') as HTMLSelectElement).value = 'b';
      const email = pick('[name="email"]') as HTMLInputElement;
      email.focus();
      email.setSelectionRange(3, 3);
    });

    expect(errors).toEqual([]);
    expect((pick('form') as HTMLFormElement).dataset).toMatchObject({
      ready: 'true',
      changed: 'true',
    });
    const email = pick('[name="email"]') as HTMLInputElement;
    expect(email.value).toBe('kim@example.org');
    expect(document.activeElement).toBe(email);
    expect(email.selectionStart).toBe(3);

    await act(async () => {
      (pick('button') as HTMLButtonElement).click();
      await Promise.resolve();
    });
    expect(onSubmit).toHaveBeenCalledWith({
      email: 'kim@example.org',
      memo: '첫 줄\n둘째 줄',
      keep: true,
      age: 'over',
      topic: 'b',
      count: 1,
    });
  });

  it('입력하지 않았으면 처음 값 그대로이고 바뀌지 않은 폼이다', () => {
    join(() => undefined);

    expect((pick('form') as HTMLFormElement).dataset).toMatchObject({
      ready: 'true',
      changed: 'false',
    });
    expect((pick('select') as HTMLSelectElement).value).toBe('a');
  });
});
