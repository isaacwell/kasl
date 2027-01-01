// @vitest-environment jsdom
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { useImperativeHandle, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  AdminForm,
  BodyField,
  type BodyFieldHandle,
  type RichTextEditorProps,
  SaveBar,
  useAuth,
  useSaveFailure,
  useActionStatus,
} from '../src/admin/index.ts';
import {
  DRAFT_SAVE_DELAY,
  clearDraftsOf,
  draftKey,
  flushDraftsForSessionEnd,
  readDraft,
  registerDraftField,
  resumeDrafts,
  writeDraft,
} from '../src/editor/draft.ts';
import { IssuesHelp, MANUAL_CHECKS, ManualChecks } from '../src/editor/ManualChecks.tsx';
import { EditorHostProvider } from '../src/editor/host.tsx';
import { KWCAG_VERSION } from '../src/editor/standards.ts';
import { Dialog } from '../src/ui/Dialog.tsx';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { BASE, ME, createBackend, heading, json, me, mountApp } from './admin-fixtures.tsx';
import { expectOpensRightAfter } from './more-help.ts';
import { unmountAll } from './mounted.ts';

/** 에디터 구현은 글 상자 하나로 흉내 낸다: 처음 값을 보이고, 고치면 `onChange`를 부르고, 저장본은 상자의 글이다 */
vi.mock('../src/editor/EditorImpl.tsx', () => {
  function FakeEditor(props: RichTextEditorProps) {
    const [html, setHtml] = useState(props.initialValue?.html ?? '');
    useImperativeHandle(
      props.handleRef,
      () => ({
        getSnapshot: () => ({
          html,
          images: [],
          issues: [],
          canSave: true,
          hasRequestedImages: false,
        }),
        focus: () => undefined,
        goToFillIn: () => undefined,
        goToIssue: () => undefined,
      }),
      [html],
    );
    return (
      <textarea
        aria-label={props.label}
        value={html}
        onChange={(event) => {
          setHtml(event.target.value);
          props.onChange?.({
            getSnapshot: () => ({
              html: event.target.value,
              images: [],
              issues: [],
              canSave: true,
              hasRequestedImages: false,
            }),
            focus: () => undefined,
            goToFillIn: () => undefined,
            goToIssue: () => undefined,
          });
        }}
      />
    );
  }
  return { default: FakeEditor };
});

const SAVE = 'PUT /api/admin/notices/7';
const LOAD = 'GET /api/admin/notices/7';
const HOST = window.location.host;
const keyOf = (path: string, adminId = '1') => draftKey(HOST, adminId, `${BASE}${path}`);

/** 레시피대로 조립한 편집 화면: 읽은 글의 버전을 본문 칸에 주고, 저장할 때 `baseVersion`으로 싣는다 */
function EditPage() {
  const { client } = useAuth();
  const body = useRef<BodyFieldHandle>(null);
  const [post, setPost] = useState<{ html: string; version: number } | null>(null);
  const status = useActionStatus();
  const failure = useSaveFailure({ status, body });
  if (post === null) {
    void client.get<{ html: string; version: number }>('/api/admin/notices/7').then(setPost);
    return <PageHeading>공지 편집</PageHeading>;
  }
  return (
    <>
      <PageHeading>공지 편집</PageHeading>
      <AdminForm
        onSubmit={(event) => {
          event.preventDefault();
          void failure.run(async () => {
            const request = body.current?.read();
            if (request === null || request === undefined) return;
            const saved = await client.put<{ html: string; version: number }>(
              '/api/admin/notices/7',
              { body: request, version: body.current?.baseVersion(post.version) ?? post.version },
            );
            setPost(saved);
          });
        }}
      >
        <BodyField
          label="본문"
          initialValue={{ html: post.html, images: [] }}
          version={post.version}
          handleRef={body}
        />
        <SaveBar saving={false} cancelTo="/notices" status={status.state} />
      </AdminForm>
    </>
  );
}

const routes = [{ path: '/notices/:id', page: EditPage, title: '공지 편집', menu: 'notice' }];

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
  sessionStorage.clear();
  localStorage.clear();
});

/** 칸이 화면에서 빠진 뒤 작성분을 지우는 일(다음 차례)까지 끝낸다 */
const settle = () =>
  act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });

afterEach(async () => {
  unmountAll();
  await settle();
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('작성 중인 본문의 탭 저장소 자동 저장', () => {
  it('입력을 멈추면 사이트·관리자·화면을 묶은 키로 탭 저장소에 저장한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LOAD]: () => json(200, { html: '<p>원래</p>', version: 3 }),
    });
    mountApp(backend.client, '/notices/7', { routes });
    const editor = await screen.findByRole('textbox', { name: '본문' });
    fireEvent.change(editor, { target: { value: '<p>고친 글</p>' } });
    expect(readDraft(keyOf('/notices/7'))).toBeNull();
    await waitFor(
      () => {
        expect(readDraft(keyOf('/notices/7'))).toMatchObject({
          html: '<p>고친 글</p>',
          version: 3,
        });
      },
      { timeout: DRAFT_SAVE_DELAY * 3 },
    );
    // localStorage에는 두지 않는다(공용 PC)
    expect(localStorage.length).toBe(0);
  });

  it('남은 작성분이 있으면 묻고, 복구하면 그 버전으로 저장해 대조받고, 저장에 성공하면 지운다', async () => {
    writeDraft(keyOf('/notices/7'), {
      html: '<p>보관한 글</p>',
      images: [],
      version: 2,
      savedAt: Date.now(),
    });
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LOAD]: () => json(200, { html: '<p>서버 글</p>', version: 3 }),
      [SAVE]: () => json(200, { html: '<p>보관한 글</p>', version: 4 }),
    });
    mountApp(backend.client, '/notices/7', { routes });
    await heading('공지 편집');
    const prompt = await screen.findByText('저장하지 않은 작성 내용이 있습니다');
    const box = prompt.closest<HTMLElement>('[data-kasl-body-draft]');
    expect(box).not.toBeNull();
    // 초점은 그대로다(안내 상자). 서버의 글이 그 뒤에 고쳐졌다는 것도 글로 알린다
    expect(document.activeElement).not.toBe(box);
    expect(box?.textContent).toContain('보관한 뒤 이 글이 다시 저장되었습니다');

    fireEvent.click(within(box as HTMLElement).getByRole('button', { name: '복구' }));
    const restored = await screen.findByText('작성 내용을 복구했습니다. 저장해야 반영됩니다.');
    await waitFor(() => {
      expect(document.activeElement).toBe(restored.closest('p'));
    });
    expect(screen.getByRole<HTMLTextAreaElement>('textbox', { name: '본문' }).value).toBe(
      '<p>보관한 글</p>',
    );

    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(backend.count(SAVE)).toBe(1);
    });
    // 복구한 작성분이 바탕으로 한 버전으로 보내 서버의 더 새 버전과 대조받는다(409)
    expect(backend.bodyOf(SAVE)).toEqual({
      body: { html: '<p>보관한 글</p>', images: [] },
      version: 2,
    });
    await waitFor(() => {
      expect(readDraft(keyOf('/notices/7'))).toBeNull();
    });
  });

  it('버리면 지우고 묻지 않는다', async () => {
    writeDraft(keyOf('/notices/7'), {
      html: '<p>보관한 글</p>',
      images: [],
      version: 3,
      savedAt: Date.now(),
    });
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LOAD]: () => json(200, { html: '<p>서버 글</p>', version: 3 }),
    });
    mountApp(backend.client, '/notices/7', { routes });
    const prompt = await screen.findByText('저장하지 않은 작성 내용이 있습니다');
    const box = prompt.closest<HTMLElement>('[data-kasl-body-draft]') as HTMLElement;
    expect(box.textContent).not.toContain('보관한 뒤 이 글이 다시 저장되었습니다');
    fireEvent.click(within(box).getByRole('button', { name: '삭제' }));
    await screen.findByText('보관한 작성 내용을 삭제했습니다.');
    expect(screen.queryByText('저장하지 않은 작성 내용이 있습니다')).toBeNull();
    expect(readDraft(keyOf('/notices/7'))).toBeNull();
    expect(screen.getByRole<HTMLTextAreaElement>('textbox', { name: '본문' }).value).toBe(
      '<p>서버 글</p>',
    );
  });

  /** 새 글 화면: 저장하면 서버가 준 번호의 편집 화면으로 옮긴다 */
  function NewPage() {
    const { client } = useAuth();
    const navigate = useNavigate();
    const body = useRef<BodyFieldHandle>(null);
    const status = useActionStatus();
    const failure = useSaveFailure({ status, body });
    return (
      <>
        <PageHeading>새 공지</PageHeading>
        <AdminForm
          onSubmit={(event) => {
            event.preventDefault();
            void failure.run(async () => {
              await client.post('/api/admin/notices', { body: body.current?.read() });
              void navigate('/notices/7');
            });
          }}
        >
          <BodyField label="본문" handleRef={body} />
          <SaveBar saving={false} cancelTo="/notices" status={status.state} />
        </AdminForm>
        <button type="button" onClick={() => void navigate('/notices/7')}>
          떠나기
        </button>
      </>
    );
  }
  const newRoutes = [
    { path: '/notices/new', page: NewPage, title: '새 공지', menu: 'notice' },
    ...routes,
  ];
  const openNew = () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LOAD]: () => json(200, { html: '<p>서버 글</p>', version: 0 }),
      'POST /api/admin/notices': () => json(200, { id: 7 }),
    });
    mountApp(backend.client, '/notices/new', { routes: newRoutes });
  };

  it('새 글을 저장해 그 글의 화면으로 옮기면 새 글 화면의 작성분을 지우고, 늦은 자동 저장도 다시 쓰지 않는다', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    openNew();
    const editor = await screen.findByRole('textbox', { name: '본문' });
    fireEvent.change(editor, { target: { value: '<p>새 글</p>' } });
    await act(() => vi.advanceTimersByTimeAsync(DRAFT_SAVE_DELAY));
    expect(readDraft(keyOf('/notices/new'))?.html).toBe('<p>새 글</p>');
    // 자동 저장을 기다리는 중에 저장한다
    fireEvent.change(editor, { target: { value: '<p>새 글 끝</p>' } });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await heading('공지 편집');
    await act(() => vi.advanceTimersByTimeAsync(DRAFT_SAVE_DELAY * 2));
    expect(readDraft(keyOf('/notices/new'))).toBeNull();
  });

  it('새 글을 저장하지 않고 다른 화면으로 떠나면 새 글 화면의 작성분을 지운다', async () => {
    const other = { html: '<p>7번 글</p>', images: [], version: 0, savedAt: Date.now() };
    writeDraft(keyOf('/notices/7'), other);
    openNew();
    fireEvent.change(await screen.findByRole('textbox', { name: '본문' }), {
      target: { value: '<p>버릴 글</p>' },
    });
    fireEvent.click(screen.getByRole('button', { name: '떠나기' }));
    await heading('공지 편집');
    await settle();
    expect(readDraft(keyOf('/notices/new'))).toBeNull();
    // 옮겨 간 화면의 작성분은 그대로 두고 복구할지 묻는다
    expect(readDraft(keyOf('/notices/7'))).toEqual(other);
  });

  it('복구할지 고르지 않고 다른 내용을 저장하면 묻던 작성분은 남긴다', async () => {
    writeDraft(keyOf('/notices/new'), {
      html: '<p>앞서 쓴 글</p>',
      images: [],
      version: null,
      savedAt: Date.now(),
    });
    openNew();
    await screen.findByText('저장하지 않은 작성 내용이 있습니다');
    fireEvent.change(screen.getByRole('textbox', { name: '본문' }), {
      target: { value: '<p>다른 글</p>' },
    });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await heading('공지 편집');
    await settle();
    expect(readDraft(keyOf('/notices/new'))?.html).toBe('<p>앞서 쓴 글</p>');
  });

  it('다른 관리자나 다른 글의 작성분, 서버 글과 같은 작성분은 묻지 않는다', async () => {
    const draft = { html: '<p>남의 글</p>', images: [], version: 3, savedAt: Date.now() };
    writeDraft(keyOf('/notices/7', '2'), draft);
    writeDraft(keyOf('/notices/8'), draft);
    writeDraft(keyOf('/notices/new'), draft);
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LOAD]: () => json(200, { html: '<p>서버 글</p>', version: 3 }),
    });
    mountApp(backend.client, '/notices/7', { routes });
    await screen.findByRole('textbox', { name: '본문' });
    expect(screen.queryByText('저장하지 않은 작성 내용이 있습니다')).toBeNull();

    unmountAll();
    await settle();
    writeDraft(keyOf('/notices/7'), { ...draft, html: '<p>서버 글</p>' });
    mountApp(backend.client, '/notices/7', { routes });
    await screen.findByRole('textbox', { name: '본문' });
    expect(screen.queryByText('저장하지 않은 작성 내용이 있습니다')).toBeNull();
  });

  it('로그아웃하면 그 관리자의 작성분만 지운다', () => {
    const draft = { html: '<p>글</p>', images: [], version: null, savedAt: 1 };
    writeDraft(draftKey(HOST, '1', '/a'), draft);
    writeDraft(draftKey(HOST, '1', '/b?locale=en'), draft);
    writeDraft(draftKey(HOST, '12', '/a'), draft);
    sessionStorage.setItem('other', 'x');
    clearDraftsOf('1');
    expect(readDraft(draftKey(HOST, '1', '/a'))).toBeNull();
    expect(readDraft(draftKey(HOST, '1', '/b?locale=en'))).toBeNull();
    expect(readDraft(draftKey(HOST, '12', '/a'))).not.toBeNull();
    expect(sessionStorage.getItem('other')).toBe('x');
  });

  it('화면 안의 이동으로 칸이 빠지면 지우고, 세션이 끝나 로그인 화면으로 갈 때는 남긴다', async () => {
    const draft = { html: '<p>글</p>', images: [], version: null, savedAt: 1 };
    const field = (key: string) => {
      const flush = vi.fn();
      const unregister = registerDraftField({
        key: () => key,
        flush,
        stop: () => undefined,
        keep: () => false,
      });
      return { flush, unregister };
    };
    writeDraft('kasl-admin-draft:x:1:/a', draft);
    const left = field('kasl-admin-draft:x:1:/a');
    left.unregister();
    expect(left.flush).toHaveBeenCalledOnce();
    await settle();
    expect(readDraft('kasl-admin-draft:x:1:/a')).toBeNull();

    writeDraft('kasl-admin-draft:x:1:/b', draft);
    const ended = field('kasl-admin-draft:x:1:/b');
    flushDraftsForSessionEnd();
    expect(ended.flush).toHaveBeenCalledOnce();
    ended.unregister();
    await settle();
    expect(readDraft('kasl-admin-draft:x:1:/b')).not.toBeNull();
    resumeDrafts();
  });

  it('모양이 맞지 않는 값은 작성분으로 읽지 않는다', () => {
    sessionStorage.setItem(draftKey(HOST, '1', '/a'), '{"html":1}');
    sessionStorage.setItem(draftKey(HOST, '1', '/b'), 'not json');
    expect(readDraft(draftKey(HOST, '1', '/a'))).toBeNull();
    expect(readDraft(draftKey(HOST, '1', '/b'))).toBeNull();
  });
});

describe('저장 전 검사의 도움말과 직접 확인할 내용', () => {
  it('자동 검사가 모두 찾지는 못한다는 안내는 제목 옆의 (?)로 펼치고, 제목의 이름은 그대로다', () => {
    const { container } = render(
      <>
        <IssuesHelp>
          <h2>저장 전 검사: 문제가 없습니다</h2>
        </IssuesHelp>
        <ManualChecks />
      </>,
    );
    const view = within(container);
    expect(view.getByRole('heading', { name: '저장 전 검사: 문제가 없습니다' })).not.toBeNull();
    const button = view.getByRole('button', { name: '저장 전 검사 도움말' });
    expect(button.closest('h2')).toBeNull();
    const panel = view.getByText(
      '자동 검사로 웹 접근성 문제를 모두 찾지는 못합니다. 저장하기 전에 "웹 접근성을 위해 직접 확인할 내용"을 펼쳐 직접 확인해 주세요.',
    );
    expect(panel.hidden).toBe(true);
    // 펼쳐도 본문의 높이를 줄이지 않는 부분이다
    expect(panel.closest('[data-kasl-status-grows]')).not.toBeNull();
    fireEvent.click(button);
    expect(panel.hidden).toBe(false);
    // 버튼이 든 줄의 바로 다음, 확인 목록의 앞에 펼친다(높이를 세지 않게 감싼 요소가 있어 공용 확인을 쓰지 못한다)
    const wrapper = panel.closest('[data-kasl-status-grows]');
    expect(wrapper?.children).toHaveLength(1);
    expect(button.closest('div')?.nextElementSibling).toBe(wrapper);
    expect(wrapper?.nextElementSibling?.querySelector('summary')).not.toBeNull();
  });

  it('자동으로 못 잡는 일곱 가지는 접어 둔다', () => {
    const { container } = render(<ManualChecks />);
    const details = container.querySelector('details') as HTMLDetailsElement;
    expect(details.open).toBe(false);
    const items = within(details).getAllByRole('listitem');
    expect(items).toHaveLength(MANUAL_CHECKS.length);
    // 목록의 문장에는 기준 번호를 적지 않는다. (?)를 눌러야 나온다
    for (const item of items) expect(item.querySelector('p')?.textContent).not.toMatch(/WCAG|\(/);
    expect(details.querySelector('summary')?.textContent).toBe(
      '웹 접근성을 위해 직접 확인할 내용 (7가지)',
    );
  });

  it('도구를 말하는 문장은 도구 모음의 묶음 이름을 적고, 다른 언어 표시는 같은 아이콘도 보인다', () => {
    const { container } = render(<ManualChecks />);
    const text = container.querySelector('[data-kasl-manual-check="language"] p');
    expect(text?.textContent.trim()).toBe(
      '외국어 문장에 도구 모음 "서식"의 "다른 언어 표시"로 언어를 지정했는지',
    );
    expect(text?.querySelector('svg')?.getAttribute('aria-hidden')).toBe('true');
    expect(container.textContent).toContain('도구 모음 "편집"의 "현재 서식 읽기"를');
    expect(container.textContent).toContain('도구 모음 "서식"의 "문단 모양"을');
    expect(container.textContent).toContain('도구 모음 "삽입"의 "표 추가"로');
    // 채우지 않은 자리 표시가 남지 않는다
    expect(container.textContent).not.toMatch(/[{}]/);
  });

  it('이미지를 넣을 수 없는 본문에서는 이미지를 보는 두 가지를 뺀다', () => {
    const { container } = render(<ManualChecks images={false} />);
    expect(container.querySelector('summary')?.textContent).toBe(
      '웹 접근성을 위해 직접 확인할 내용 (5가지)',
    );
    expect(container.textContent).not.toContain('5.1.1');
  });

  it('(?)를 누르면 버튼 바로 다음에 지침의 버전·번호·이름과 자세한 설명이 나온다', () => {
    const { container } = render(<ManualChecks />);
    (container.querySelector('details') as HTMLDetailsElement).open = true;
    const names = within(container)
      .getAllByRole('button')
      .map((button) => button.getAttribute('aria-label'));
    expect(names).toHaveLength(MANUAL_CHECKS.length);
    expect(new Set(names).size).toBe(MANUAL_CHECKS.length);

    const panel = expectOpensRightAfter(
      within(container).getByRole('button', { name: '제목과 목록의 모양 도움말' }),
      [within(container).getByRole('button', { name: '모양이나 위치로 가리키는 말 도움말' })],
    );
    expect(
      within(panel)
        .getAllByRole('term')
        .map((term) => term.textContent),
    ).toEqual([
      '관련 기준',
      '확인하는 이유',
      '확인하는 방법',
      '수정하는 방법',
      '좋은 예',
      '나쁜 예',
    ]);
    expect(
      within(panel)
        .getAllByRole('definition')
        .slice(0, 2)
        .map((definition) => definition.textContent),
    ).toEqual([
      '한국형 웹 콘텐츠 접근성 지침(KWCAG) 2.2의 6.4.2 제목 제공',
      '웹 콘텐츠 접근성 지침(WCAG) 2.2의 1.3.1 정보 및 관계',
    ]);
  });

  it('회원 글쓰기에서는 지침의 이름과 번호 없이 설명만 나온다', () => {
    const { container } = render(
      <EditorHostProvider host={{ Dialog, AltTextSuggest: null, accessibility: 'advice' }}>
        <ManualChecks />
      </EditorHostProvider>,
    );
    expect(within(container).getAllByRole('button', { hidden: true })).toHaveLength(
      MANUAL_CHECKS.length,
    );
    expect(container.textContent).toContain('확인하는 이유');
    expect(container.textContent).not.toContain('관련 기준');
    expect(container.textContent).not.toMatch(/WCAG|지침/);
  });

  it('화면에 적는 KWCAG의 버전은 반영한 법령·표준 목록의 버전과 같다', () => {
    const laws = readFileSync(join(import.meta.dirname, '../../../../scripts/laws.txt'), 'utf8');
    expect(/^R-KWCAG .* name=한국형 웹 콘텐츠 접근성 지침 (.+)$/mu.exec(laws)?.[1]).toBe(
      KWCAG_VERSION,
    );
  });
});
