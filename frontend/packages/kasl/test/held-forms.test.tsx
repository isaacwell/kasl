// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useLayoutEffect } from 'react';
import { afterEach, describe, expect, it } from 'vitest';
import {
  type HeldForm,
  type HeldForms,
  useHeldDraft,
  useHeldForms,
} from '../src/admin/held-forms.ts';

/*
 * 고치는 동안 폼의 바탕을 붙들어 두는 훅: 쓰던 글이 사라지지 않고, 다른 관리자가 바꾼 것을 모르고 덮어쓰지도 않는다.
 */

interface Row {
  version: number;
  name: string;
  memo: string;
}

const row = (
  version: number,
  name = `이름 ${String(version)}`,
  memo = `메모 ${String(version)}`,
) => ({
  version,
  name,
  memo,
});

/** 마지막으로 그린 화면의 훅 */
let forms: HeldForms<Row>;

/** 칸의 값을 스스로 갖는 폼(`key`가 바뀌면 새로 채운다) */
function Uncontrolled({ form }: { form: HeldForm<Row> }) {
  return (
    <input
      aria-label="메모"
      defaultValue={form.data.memo}
      onChange={() => {
        form.edit();
      }}
    />
  );
}

/** 칸마다 최신 값을 보이는 폼 */
function Draft({ form, latest }: { form: HeldForm<Row>; latest: Row }) {
  const { values, change } = useHeldDraft(form, {
    name: latest.name,
    memo: latest.memo,
  });
  return (
    <>
      <input
        aria-label="고치는 이름"
        value={values.name}
        onChange={(event) => {
          change({ name: event.target.value });
        }}
      />
      <input aria-label="고치지 않은 메모" value={values.memo} readOnly />
    </>
  );
}

function Screen({ latest }: { latest: Row }) {
  const held = useHeldForms(latest, (each) => each.version);
  useLayoutEffect(() => {
    forms = held;
  });
  const memo = held.form('memo');
  return (
    <>
      <Uncontrolled key={memo.key} form={memo} />
      <Draft form={held.form('draft')} latest={latest} />
      <output>{held.stale ? '바뀜' : '그대로'}</output>
    </>
  );
}

const value = (name: string) => screen.getByRole<HTMLInputElement>('textbox', { name }).value;
const type = (name: string, text: string) => {
  fireEvent.change(screen.getByRole('textbox', { name }), { target: { value: text } });
};
const stale = () => screen.getByRole('status').textContent;

afterEach(cleanup);

describe('useHeldForms', () => {
  it('고치지 않은 폼은 새 내용으로 다시 채운다', () => {
    const { rerender } = render(<Screen latest={row(0)} />);
    rerender(<Screen latest={row(1)} />);
    expect(value('메모')).toBe('메모 1');
    expect(value('고치는 이름')).toBe('이름 1');
    expect(forms.form('memo').data.version).toBe(1);
    expect(stale()).toBe('그대로');
  });

  it('뒤에서 새 버전을 받아도 고치던 폼과 그 버전을 그대로 두고 바뀌었다고 알린다', () => {
    const { rerender } = render(<Screen latest={row(0)} />);
    type('메모', '쓰던 글');
    rerender(<Screen latest={row(1)} />);
    expect(value('메모')).toBe('쓰던 글');
    expect(forms.form('memo').data.version).toBe(0);
    expect(stale()).toBe('바뀜');
  });

  it('칸마다 기억하는 폼은 고친 칸만 남기고 고치지 않은 칸에는 새 값을 보인다', () => {
    const { rerender } = render(<Screen latest={row(0)} />);
    type('고치는 이름', '쓰던 이름');
    rerender(<Screen latest={row(1)} />);
    expect(value('고치는 이름')).toBe('쓰던 이름');
    expect(value('고치지 않은 메모')).toBe('메모 1');
    expect(forms.form('draft').data.version).toBe(0);
  });

  it('같은 화면의 다른 처리가 성공하면 쓰던 글을 남기고 새 버전을 이어받는다. 그 사이에도 바뀌었다고 알리지 않는다', () => {
    const { rerender } = render(<Screen latest={row(0)} />);
    type('메모', '쓰던 글');
    type('고치는 이름', '저장할 이름');
    act(() => {
      forms.done(forms.form('draft').data, row(1), 'draft');
    });
    expect(stale()).toBe('그대로');
    rerender(<Screen latest={row(1)} />);
    expect(value('메모')).toBe('쓰던 글');
    expect(forms.form('memo').data.version).toBe(1);
    expect(value('고치는 이름')).toBe('이름 1');
    expect(stale()).toBe('그대로');
  });

  it('이미 옛 버전에서 고치던 폼은 다른 처리가 성공해도 새 버전을 이어받지 않는다', () => {
    const { rerender } = render(<Screen latest={row(0)} />);
    type('메모', '쓰던 글');
    rerender(<Screen latest={row(1)} />);
    act(() => {
      forms.done(row(1), row(2));
    });
    rerender(<Screen latest={row(2)} />);
    expect(forms.form('memo').data.version).toBe(0);
    expect(stale()).toBe('바뀜');
  });

  it('409: 고치던 폼이 있으면 남겼다고, 없으면 다시 불러왔다고 답한다. 버리면 최신 값으로 다시 채운다', async () => {
    const { rerender } = render(<Screen latest={row(0)} />);
    const load = () => {
      rerender(<Screen latest={row(1)} />);
      return Promise.resolve({ data: row(1) });
    };
    type('메모', '쓰던 글');
    let result: string | undefined;
    await act(async () => {
      result = await forms.conflict(load);
    });
    expect(result).toBe('kept');
    expect(value('메모')).toBe('쓰던 글');

    act(() => {
      forms.discard();
    });
    expect(value('메모')).toBe('메모 1');
    expect(stale()).toBe('그대로');
    await act(async () => {
      result = await forms.conflict(load);
    });
    expect(result).toBe('reloaded');
  });
});
