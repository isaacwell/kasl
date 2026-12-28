// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import { useImperativeHandle, useRef } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  AdminForm,
  BodyField,
  type BodyFieldHandle,
  type RichTextEditorProps,
  SaveBar,
  useAuth,
} from '../src/admin/index.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { ME, createBackend, heading, json, me, mountApp } from './admin-fixtures.tsx';
import { unmountAll } from './mounted.ts';

/**
 * 에디터 구현(`EditorImpl.tsx`)을 받는 일을 테스트가 붙잡고 놓는다. 받은 횟수도 센다(모듈을 처음 읽을 때 한 번 불린다).
 * 구현 자체(Tiptap)는 jsdom에서 무거워 저장본만 내놓는 가짜로 둔다
 */
const gate = vi.hoisted(() => {
  let open = (): void => undefined;
  const opened = new Promise<void>((resolve) => {
    open = resolve;
  });
  return {
    opened,
    open: () => {
      open();
    },
    loads: 0,
  };
});

vi.mock('../src/editor/EditorImpl.tsx', async () => {
  gate.loads += 1;
  await gate.opened;
  function FakeEditor(props: RichTextEditorProps) {
    useImperativeHandle(props.handleRef, () => ({
      getSnapshot: () => ({
        html: '<p>본문</p>',
        images: [],
        issues: [],
        canSave: true,
        hasRequestedImages: false,
      }),
      focus: () => undefined,
      goToFillIn: () => undefined,
      goToIssue: () => undefined,
    }));
    return <div role="textbox" aria-label={props.label} />;
  }
  return { default: FakeEditor };
});

const SAVE = 'PUT /api/admin/notices/7';

/** 레시피대로 조립한 편집 화면: 저장할 때 본문 칸의 `read()`로 꺼낸다(글 편집, 처리방침, 번역, 게시판 글이 모두 같다) */
function EditPage() {
  const { client } = useAuth();
  const body = useRef<BodyFieldHandle>(null);
  return (
    <>
      <PageHeading>공지 편집</PageHeading>
      <AdminForm
        onSubmit={(event) => {
          event.preventDefault();
          const request = body.current?.read();
          if (request === null || request === undefined) return;
          void client.put('/api/admin/notices/7', { body: request });
        }}
      >
        <BodyField label="본문" handleRef={body} />
        <SaveBar saving={false} cancelTo="/notices" />
      </AdminForm>
    </>
  );
}

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('본문 에디터를 불러오는 중의 저장', () => {
  it('불러오기 전에 저장을 누르면 빈 본문을 보내지 않고 다시 저장하라고 안내한다. 불러온 뒤에는 저장한다', async () => {
    const backend = createBackend({ [ME]: () => json(200, me()), [SAVE]: () => json(200, {}) });
    mountApp(backend.client, '/notices/7', {
      routes: [{ path: '/notices/:id', page: EditPage, title: '공지 편집', menu: 'notice' }],
    });
    await heading('공지 편집');
    expect(screen.getByText('본문 편집기를 불러오는 중입니다.').getAttribute('role')).toBe(
      'status',
    );

    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    // 칸 아래에 이유를 보이고(칸의 설명으로 이어 둔다) 알림 영역으로도 알린다
    const notReady = '본문 편집기를 아직 불러오는 중입니다. 잠시 뒤 다시 저장해 주세요.';
    const field = screen.getByRole('group', { name: /본문/ });
    await waitFor(() => {
      expect(field.textContent).toContain(notReady);
    });
    const describedBy = field.getAttribute('aria-describedby') ?? '';
    expect(document.getElementById(describedBy)?.textContent).toBe(notReady);
    expect(backend.count(SAVE)).toBe(0);

    await act(async () => {
      gate.open();
      await gate.opened;
    });
    await screen.findByRole('textbox', { name: '본문' });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(backend.count(SAVE)).toBe(1);
    });
    expect(backend.bodyOf(SAVE)).toEqual({ body: { html: '<p>본문</p>', images: [] } });
    // 에디터 칸과 관리자 화면의 미리 받기가 같은 함수를 써서 구현을 한 번만 받았다
    expect(gate.loads).toBe(1);
  });
});

describe('에디터 미리 받기', () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.resetModules();
  });

  it('쉬는 틈에 한 번 받고, 받기 전에 정리하면 받지 않는다', async () => {
    vi.resetModules();
    const load = vi.fn(() => Promise.resolve());
    vi.doMock('../src/editor/EditorImpl.tsx', async () => {
      await load();
      return { default: () => null };
    });
    const idle: (() => void)[] = [];
    vi.stubGlobal(
      'requestIdleCallback',
      vi.fn((callback: () => void) => idle.push(callback)),
    );
    const cancel = vi.fn();
    vi.stubGlobal('cancelIdleCallback', cancel);
    const { prefetchEditor, loadEditor } = await import('../src/editor/load.ts');

    const stop = prefetchEditor();
    expect(load).not.toHaveBeenCalled();
    stop();
    expect(cancel).toHaveBeenCalledWith(1);

    prefetchEditor();
    idle[1]?.();
    await loadEditor();
    await loadEditor();
    expect(load).toHaveBeenCalledTimes(1);
  });

  it('requestIdleCallback이 없으면 잠시 뒤에 받는다', async () => {
    vi.resetModules();
    const load = vi.fn(() => Promise.resolve());
    vi.doMock('../src/editor/EditorImpl.tsx', async () => {
      await load();
      return { default: () => null };
    });
    vi.stubGlobal('requestIdleCallback', undefined);
    vi.useFakeTimers();
    const { prefetchEditor, loadEditor } = await import('../src/editor/load.ts');

    prefetchEditor();
    expect(load).not.toHaveBeenCalled();
    await vi.advanceTimersByTimeAsync(2000);
    await loadEditor();
    expect(load).toHaveBeenCalledTimes(1);
  });

  it('저장 데이터 절약 모드면 미리 받지 않는다', async () => {
    vi.resetModules();
    const load = vi.fn(() => Promise.resolve());
    vi.doMock('../src/editor/EditorImpl.tsx', async () => {
      await load();
      return { default: () => null };
    });
    const request = vi.fn();
    vi.stubGlobal('requestIdleCallback', request);
    vi.stubGlobal('cancelIdleCallback', vi.fn());
    vi.stubGlobal(
      'navigator',
      Object.assign(Object.create(navigator) as Navigator, { connection: { saveData: true } }),
    );
    const { prefetchEditor } = await import('../src/editor/load.ts');

    prefetchEditor();
    expect(request).not.toHaveBeenCalled();
    expect(load).not.toHaveBeenCalled();
  });
});
