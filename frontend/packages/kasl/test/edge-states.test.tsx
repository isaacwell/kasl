// @vitest-environment jsdom
/**
 * 경계 상태: 나가기 확인을 폼에 붙이는 두 방법과, 목록 화면이 다시 불러오는 동안의 표시가 빠지지 않았는지 본다.
 */
import { readFileSync, readdirSync, statSync } from 'node:fs';
import path from 'node:path';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { useState } from 'react';
import { Link, RouterProvider, createMemoryRouter, useNavigate } from 'react-router';
import { afterEach, describe, expect, it } from 'vitest';
import { AdminForm, TextAreaField, useFormGuard } from '../src/admin/AdminForm.tsx';
import { useForm } from '../src/headless/form.ts';

afterEach(() => {
  cleanup();
});

const beforeUnload = () => {
  const event = new Event('beforeunload', { cancelable: true });
  window.dispatchEvent(event);
  return event.defaultPrevented;
};

describe('AdminForm의 guardLeave', () => {
  /** `save`가 거절하면(false) 저장되지 않았다 */
  function ReplyPage({ save, stay = false }: { save: () => boolean; stay?: boolean }) {
    const guard = useFormGuard();
    const [text, setText] = useState('');
    const navigate = useNavigate();
    return (
      <>
        <Link to="/other">other menu</Link>
        <AdminForm
          guardLeave={guard}
          onSubmit={(event) => {
            event.preventDefault();
            if (!save()) return;
            guard.saved();
            if (!stay) void navigate('/other');
          }}
        >
          <TextAreaField label="Reply" value={text} onChange={setText} />
          <button type="submit">Send</button>
        </AdminForm>
      </>
    );
  }

  const mount = (save: () => boolean = () => true, stay = false) => {
    const router = createMemoryRouter([
      { path: '/', element: <ReplyPage save={save} stay={stay} /> },
      { path: '/other', element: <h1>Other</h1> },
    ]);
    render(<RouterProvider router={router} />);
    return router;
  };

  it('입력하지 않았으면 묻지 않고 떠난다', async () => {
    const router = mount();
    expect(beforeUnload()).toBe(false);
    fireEvent.click(screen.getByRole('link', { name: 'other menu' }));
    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/other');
    });
  });

  it('입력한 뒤 메뉴를 누르면 확인하고, [계속 편집]이면 입력이 남는다', async () => {
    const router = mount();
    fireEvent.change(screen.getByRole('textbox', { name: 'Reply' }), {
      target: { value: 'Thanks' },
    });

    expect(beforeUnload()).toBe(true);
    fireEvent.click(screen.getByRole('link', { name: 'other menu' }));
    fireEvent.click(await screen.findByRole('button', { name: '계속 편집' }));
    await waitFor(() => {
      expect(screen.queryByRole('alertdialog')).toBeNull();
    });
    expect(router.state.location.pathname).toBe('/');
    expect(screen.getByRole<HTMLTextAreaElement>('textbox', { name: 'Reply' }).value).toBe(
      'Thanks',
    );
  });

  it('제출했지만 저장되지 않았으면(입력 오류, 서버의 거절, 확인 취소) 계속 묻는다', async () => {
    const router = mount(() => false);
    fireEvent.change(screen.getByRole('textbox', { name: 'Reply' }), {
      target: { value: 'Thanks' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));

    expect(beforeUnload()).toBe(true);
    fireEvent.click(screen.getByRole('link', { name: 'other menu' }));
    expect(await screen.findByRole('button', { name: '계속 편집' })).toBeDefined();
    expect(router.state.location.pathname).toBe('/');
  });

  it('저장하고 같은 화면에 남으면 묻지 않고, 다시 입력하면 다시 묻는다', () => {
    mount(() => true, true);
    const reply = screen.getByRole('textbox', { name: 'Reply' });
    fireEvent.change(reply, { target: { value: 'Thanks' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    expect(beforeUnload()).toBe(false);

    fireEvent.change(reply, { target: { value: 'Thanks again' } });
    expect(beforeUnload()).toBe(true);
  });

  it('저장한 뒤 옮기는 이동은 묻지 않는다', async () => {
    const router = mount();
    fireEvent.change(screen.getByRole('textbox', { name: 'Reply' }), {
      target: { value: 'Thanks' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/other');
    });
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });
});

describe('보내지 못했는데 보일 칸 오류가 없을 때 (`{}`)', () => {
  it('입력한 값은 바뀐 것으로 남고 초점은 그대로 둔다', async () => {
    function Inquiry() {
      const form = useForm({
        initialValues: { body: '' },
        onSubmit: () => ({}),
      });
      const body = form.field('body');
      return (
        <form aria-label="inquiry" data-changed={form.changed} onSubmit={form.handleSubmit}>
          <textarea
            aria-label="Body"
            ref={body.inputRef}
            value={body.value}
            onChange={(event) => {
              body.onChange(event.target.value);
            }}
          />
          <button type="submit">Send</button>
        </form>
      );
    }
    render(<Inquiry />);
    fireEvent.change(screen.getByRole('textbox', { name: 'Body' }), { target: { value: 'Hi' } });
    const send = screen.getByRole('button', { name: 'Send' });
    send.focus();
    await act(async () => {
      fireEvent.click(send);
      await new Promise((resolve) => setTimeout(resolve, 10));
    });
    expect(screen.getByRole('form').dataset['changed']).toBe('true');
    expect(document.activeElement).toBe(send);
  });
});

describe('목록 화면의 다시 불러오는 중 표시', () => {
  const roots = ['src', '../../../examples/demo-site/frontend/src'].map((dir) =>
    path.resolve(import.meta.dirname, '..', dir),
  );

  function* sources(dir: string): Generator<string> {
    for (const name of readdirSync(dir)) {
      const file = path.join(dir, name);
      if (statSync(file).isDirectory()) yield* sources(file);
      else if (file.endsWith('.tsx')) yield file;
    }
  }

  /** 여는 태그의 글(제네릭과 중괄호 안의 `>`는 건너뛴다) */
  function openingTag(text: string, from: number): string {
    let depth = 0;
    let i = from + '<DataTable'.length;
    if (text[i] === '<') i = text.indexOf('>', i) + 1;
    for (; i < text.length; i += 1) {
      if (text[i] === '{') depth += 1;
      else if (text[i] === '}') depth -= 1;
      else if (text[i] === '>' && depth === 0) break;
    }
    return text.slice(from, i);
  }

  /** 같은 파일에 있지만 이전 결과를 남기지 않는 조회의 표: `파일 rows의 값`과 까닭 */
  const OTHER_TABLES: Readonly<Record<string, string>> = {
    'admin/exposure/ExposurePage.tsx allowed.data': '쪽이 없는 예외 목록이다',
    'admin/privacy/PrivacyIncidentPages.tsx data.notices': '사고 상세에 든 통지 기록이다',
    'commerce/admin/parts.tsx lines': '주문 상세에 포함된 상품이다',
    'moderation/admin/LegalRequestPages.tsx request.siblings': '요청 상세에 든 관련 요청이다',
    'moderation/admin/ReportPages.tsx rows': '신고 상세에 든 처리 이력이다',
  };

  it('이전 결과를 남기는 목록(placeholderData)을 그리는 DataTable은 busy를 넘긴다', () => {
    const missing: string[] = [];
    const checked = roots.map(() => 0);
    const usedExceptions = new Set<string>();
    for (const [index, root] of roots.entries()) {
      for (const file of sources(root)) {
        const text = readFileSync(file, 'utf8');
        const queries = [...text.matchAll(/placeholderData: \(previous/g)].map(
          ({ index: at }) => [...text.slice(0, at).matchAll(/const (\w+) = \w+\(/g)].at(-1)?.[1],
        );
        if (queries.length === 0) continue;
        const name = path.relative(root, file).split(path.sep).join('/');
        for (const { index: at } of text.matchAll(/<DataTable\b/g)) {
          const tag = openingTag(text, at);
          const exception = `${name} ${/\brows=\{([^}]*)\}/.exec(tag)?.[1] ?? ''}`;
          if (OTHER_TABLES[exception] !== undefined) {
            usedExceptions.add(exception);
            continue;
          }
          checked[index] = (checked[index] ?? 0) + 1;
          const busy = /\bbusy=\{(\w+)\.isPlaceholderData\}/.exec(tag)?.[1];
          if (busy === undefined || !queries.includes(busy)) missing.push(exception);
        }
      }
    }
    expect(missing).toEqual([]);
    // 코어와 데모 둘 다에서 찾았다(폴더나 쓰는 방식이 바뀌어 아무것도 보지 않고 통과하지 않게)
    expect(checked.every((count) => count > 0)).toBe(true);
    expect([...usedExceptions].sort()).toEqual(Object.keys(OTHER_TABLES).sort());
  });
});
