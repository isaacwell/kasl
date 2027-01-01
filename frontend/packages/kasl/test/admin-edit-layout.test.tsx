// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { useImperativeHandle } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { EditorSnapshot, RichTextEditorProps } from '../src/admin/index.ts';
import type { PostCommentStatusProps } from '../src/admin/extensions.tsx';
import { EditLayout } from '../src/admin/content/EditLayout.tsx';
import type { BoardPostAdmin } from '../src/board/admin/api.ts';
import { createBoardAdmin } from '../src/board/admin/index.ts';
import { draftKey, writeDraft } from '../src/editor/draft.ts';
import { FieldRow, Form, FormSection, TextField } from '../src/ui/form.tsx';
import {
  BASE,
  ME,
  createBackend,
  heading,
  json,
  me,
  mountApp,
  problem,
} from './admin-fixtures.tsx';
import { unmountAll } from './mounted.ts';

/*
 * 편집 화면의 배치: 폼 구역·한 줄 칸·칸 폭, 글 편집 화면의 두 단(본문 단·게시 설정 단), 맨 위 요약 줄,
 * [저장하고 공개]. 두 단이 실제로 나란히 놓이는지(64rem container query)는 브라우저가 필요해 E2E가 본다.
 */

const editor = vi.hoisted((): { snapshot: unknown } => ({ snapshot: null }));

// 에디터 구현(Tiptap)은 jsdom에서 무겁다. 본문 칸이 에디터와 주고받는 약속만 가짜로 둔다
vi.mock('../src/editor/RichTextEditor.tsx', () => ({
  RichTextEditor: (props: RichTextEditorProps) => {
    const handle = {
      getSnapshot: () => editor.snapshot as EditorSnapshot,
      focus: () => undefined,
      goToFillIn: () => undefined,
      goToIssue: () => undefined,
    };
    useImperativeHandle(props.handleRef, () => handle);
    return (
      <textarea
        aria-label={props.label}
        defaultValue={props.initialValue?.html}
        onChange={() => props.onChange?.(handle)}
      />
    );
  },
}));

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
  editor.snapshot = {
    html: '<p>안내</p>',
    images: [],
    issues: [],
    canSave: true,
    hasRequestedImages: false,
  } satisfies EditorSnapshot;
});

afterEach(async () => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  // 칸이 화면에서 빠진 뒤 작성분을 지우는 일(다음 차례)까지 끝낸다: 다음 테스트가 보관한 것을 지우지 않게
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
  cleanup();
  sessionStorage.clear();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('폼 구역·한 줄 칸·칸 폭', () => {
  it('구역은 제목으로 이름 붙은 영역이고, 한 줄 칸은 코드 순서대로 놓이며, 폭은 정해진 값의 최대 폭이다', () => {
    render(
      <Form aria-label="견본">
        <FormSection title="게시 기간" description="한국 시간으로 읽습니다.">
          <FieldRow>
            <TextField
              label="시작 날짜"
              type="date"
              width="sm"
              autoComplete="off"
              value=""
              onChange={() => undefined}
            />
            <TextField
              label="주소"
              width="lg"
              autoComplete="off"
              value=""
              onChange={() => undefined}
            />
          </FieldRow>
        </FormSection>
      </Form>,
    );
    const section = screen.getByRole('region', { name: '게시 기간' });
    expect(within(section).getByRole('heading', { level: 2, name: '게시 기간' })).toBeDefined();
    expect(within(section).getByText('한국 시간으로 읽습니다.')).toBeDefined();
    const row = section.querySelector('[data-kasl-field-row]');
    const fields = [...(row?.children ?? [])];
    expect(fields.map((field) => field.getAttribute('data-kasl-width'))).toEqual(['sm', 'lg']);
    expect(fields[0]?.className).toContain('max-w-48');
    expect(fields[1]?.className).toContain('max-w-lg');
    // 폭을 주지 않은 칸은 폼 폭을 그대로 쓴다
    render(<TextField label="제목" autoComplete="off" value="" onChange={() => undefined} />);
    expect(
      screen.getByLabelText('제목').closest('[data-kasl-field]')?.hasAttribute('data-kasl-width'),
    ).toBe(false);
  });

  it('넓은 폼(wide)만 단의 폭 제한(kasl-form, 48rem)을 풀고 나머지 폼은 그대로다', () => {
    render(
      <>
        <Form aria-label="보통">{null}</Form>
        <Form aria-label="넓게" wide>
          {null}
        </Form>
      </>,
    );
    expect(screen.getByRole('form', { name: '보통' }).className).toContain('kasl-form');
    expect(screen.getByRole('form', { name: '넓게' }).className).not.toContain('kasl-form');
  });

  it('글 편집 화면의 본문 단도 폼과 같은 단이고, 제목은 편집기와 같은 너비(wide)로 둘 수 있다', () => {
    const { container } = render(
      <EditLayout
        main={
          <TextField
            label="제목"
            width="wide"
            autoComplete="off"
            value=""
            onChange={() => undefined}
          />
        }
        aside={null}
        footer={null}
      />,
    );
    expect(container.querySelector('[data-kasl-edit-main]')?.className).toContain('kasl-form');
    const title = screen.getByLabelText('제목').closest('[data-kasl-field]');
    expect(title?.className).toContain('max-w-none');
  });
});

describe('게시글 편집 화면의 배치와 [저장하고 공개]', () => {
  const board = createBoardAdmin({ locales: ['ko', 'en'] });
  const GET = 'GET /api/admin/board-posts/7';
  const PUT = 'PUT /api/admin/board-posts/7';
  const STATUS = 'POST /api/admin/board-posts/7/status';
  const CHOICES = 'GET /api/admin/board-posts/boards';
  const admin = me({
    superAdmin: false,
    superAdminFeatures: [],
    permissions: ['board:VIEW', 'board:CREATE', 'board:UPDATE', 'board:DELETE'],
    menus: [
      {
        key: 'board',
        label: '게시판',
        group: 'CONTENT',
        zone: 'CORE',
        order: 200,
        personalData: false,
        actions: ['VIEW', 'CREATE', 'UPDATE', 'DELETE'],
      },
    ],
  });
  const post = (overrides: Partial<BoardPostAdmin> = {}): BoardPostAdmin => ({
    id: 7,
    boardId: 1,
    categoryId: null,
    title: '겨울 강좌 안내',
    body: { html: '<p>안내</p>', images: [] },
    attachments: [],
    pinned: false,
    locale: 'ko',
    status: 'DRAFT',
    publishedAt: null,
    scheduledAt: null,
    missingDescriptions: 0,
    aiAssist: null,
    updatedAt: '2026-12-14T01:02:03Z',
    version: 3,
    ...overrides,
  });
  const CHOICE_LIST = [
    {
      id: 1,
      slug: 'notice',
      name: '공지사항',
      open: true,
      categories: [{ id: 1, name: '안내', locale: 'ko' }],
    },
  ];
  /** 댓글 모듈 자리에 놓을 가짜: 받은 값을 글로 보인다 */
  function FakeCommentStatus({ type, id }: PostCommentStatusProps) {
    return <p data-testid="comment-slot">{`${type}:${id}`}</p>;
  }
  const open = (routes: Parameters<typeof createBackend>[0], path = '/board-posts/7') => {
    const backend = createBackend({
      [ME]: () => json(200, admin),
      [CHOICES]: () => json(200, CHOICE_LIST),
      ...routes,
    });
    mountApp(backend.client, path, {
      ...board,
      extensions: { postCommentStatus: FakeCommentStatus },
    });
    return backend;
  };
  const notice = async () => within(await screen.findByRole('region', { name: '알림' }));

  it('맨 위 요약 줄, 본문 단 → 게시 설정 단 → 저장 줄의 순서, 게시 설정 단에 공개 상태·게시 칸·댓글 자리가 있다', async () => {
    open({ [GET]: () => json(200, post()) });
    await heading('게시글 편집');

    const summary = document.querySelector('[data-kasl-edit-summary]') as HTMLElement;
    expect(summary.tagName).toBe('DL');
    expect(summary.textContent).toContain('상태');
    expect(summary.textContent).toContain('임시');
    expect(summary.textContent).toContain('언어한국어');
    expect(summary.textContent).toContain('마지막 저장');

    const aside = screen.getByRole('region', { name: '게시 설정' });
    expect(within(aside).getByRole('heading', { level: 2, name: '게시 설정' })).toBeDefined();
    expect(within(aside).getByRole('heading', { level: 3, name: '공개 상태' })).toBeDefined();
    expect(within(aside).queryByRole('combobox')).toBeNull();
    expect(within(aside).getByLabelText('목록 맨 위에 고정')).toBeDefined();
    expect(within(aside).getByTestId('comment-slot').textContent).toBe('board-post:7');

    // 읽는 순서: 게시판·분류 → 제목(본문 단) → 게시 설정 단 → [저장]
    const boardField = screen.getByRole('combobox', { name: /게시판/ });
    const category = screen.getByRole('combobox', { name: /분류/ });
    const title = screen.getByLabelText(/^제목( \(필수\))?$/);
    const save = screen.getByRole('button', { name: '저장' });
    const follows = (a: Node, b: Node) =>
      (a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING) !== 0;
    expect(follows(boardField, category)).toBe(true);
    expect(follows(category, title)).toBe(true);
    expect(follows(title, aside)).toBe(true);
    expect(follows(aside, save)).toBe(true);
    expect(screen.getByRole('button', { name: '저장하고 공개' }).getAttribute('type')).toBe(
      'submit',
    );
  });

  it('임시 글의 [저장하고 공개]는 저장한 뒤 공개하고, 상태 줄에 "저장하고 공개했습니다"를 남긴다', async () => {
    const backend = open({
      [GET]: () => json(200, post()),
      [PUT]: () => json(200, post({ version: 4 })),
      [STATUS]: () =>
        json(200, post({ version: 5, status: 'PUBLISHED', publishedAt: '2026-12-14T02:00:00Z' })),
    });
    await heading('게시글 편집');
    fireEvent.change(screen.getByLabelText(/^제목( \(필수\))?$/), {
      target: { value: '겨울 강좌 안내(수정)' },
    });
    fireEvent.click(screen.getByRole('button', { name: '저장하고 공개' }));

    await waitFor(() => {
      expect(document.querySelector('[data-kasl-action-status="done"]')?.textContent).toMatch(
        /에 저장하고 공개했습니다\.$/,
      );
    });
    expect(backend.count(PUT)).toBe(1);
    expect(backend.bodyOf(STATUS)).toEqual({ status: 'PUBLISHED', version: 4 });
    // 공개한 글에는 [저장하고 공개]가 없다
    expect(screen.queryByRole('button', { name: '저장하고 공개' })).toBeNull();
  });

  it('[저장](칸에서 Enter도 같다)은 저장만 하고 공개하지 않는다', async () => {
    const backend = open({
      [GET]: () => json(200, post()),
      [PUT]: () => json(200, post({ version: 4 })),
    });
    await heading('게시글 편집');
    fireEvent.change(screen.getByLabelText(/^제목( \(필수\))?$/), {
      target: { value: '고친 제목' },
    });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-action-status="done"]')?.textContent).toMatch(
        /에 저장했습니다\.$/,
      );
    });
    expect(backend.count(STATUS)).toBe(0);
  });

  it('공개하지 못하면(설명이 필요한 이미지) 저장은 됐다는 것과 공개하지 못한 이유를 상태 줄에 알린다', async () => {
    const backend = open({
      [GET]: () => json(200, post()),
      [PUT]: () => json(200, post({ version: 4 })),
      [STATUS]: () => problem(409, 'description-required', { imageCount: 2 }),
    });
    await heading('게시글 편집');
    fireEvent.click(screen.getByRole('button', { name: '저장하고 공개' }));
    expect(
      await screen.findByText(
        '저장했지만 공개하지 못했습니다. 설명이 필요한 이미지 2개가 있어 공개하지 못했습니다. 이미지 설명을 채우고 저장한 뒤 다시 공개해 주세요.',
        { selector: '[data-kasl-action-status="failed"] *' },
      ),
    ).toBeDefined();
    expect(screen.queryByRole('region', { name: '알림' })).toBeNull();
    expect(backend.count(STATUS)).toBe(1);
  });

  it('새 글의 [저장하고 공개]는 만든 뒤 공개하고 편집 화면으로 옮겨 알린다', async () => {
    const backend = open(
      {
        'POST /api/admin/board-posts': () => json(201, post({ version: 0 })),
        [STATUS]: () => json(200, post({ version: 1, status: 'PUBLISHED' })),
        [GET]: () => json(200, post({ version: 1, status: 'PUBLISHED' })),
      },
      '/board-posts/new',
    );
    await heading('새 글');
    expect(document.querySelector('[data-kasl-edit-summary]')?.textContent).toContain(
      '새 글(아직 저장하지 않음)',
    );
    // 새 글에는 공개 상태 부품과 댓글 자리가 없다(아직 글이 없다)
    expect(screen.queryByTestId('comment-slot')).toBeNull();
    fireEvent.change(screen.getByLabelText(/^제목( \(필수\))?$/), { target: { value: '새 소식' } });
    fireEvent.click(screen.getByRole('button', { name: '저장하고 공개' }));
    expect(
      (await notice()).getByText('글을 만들고 공개했습니다. 방문자에게 표시됩니다.'),
    ).toBeDefined();
    expect(backend.bodyOf(STATUS)).toEqual({ status: 'PUBLISHED', version: 0 });
    await waitFor(() => {
      expect(window.location.pathname).toBe('/manage-7f3a/board-posts/7');
    });
  });

  it('보관해 둔 작성 내용을 복구하면 본문과 함께 제목도 돌아오고, 저장하면 그 제목으로 만든다', async () => {
    writeDraft(draftKey(window.location.host, '1', `${BASE}/board-posts/new`), {
      html: '<p>안내</p>',
      images: [],
      title: '쓰던 제목',
      version: null,
      savedAt: Date.now(),
    });
    const backend = open(
      {
        'POST /api/admin/board-posts': () => json(201, post({ version: 0 })),
        [GET]: () => json(200, post({ version: 0 })),
      },
      '/board-posts/new',
    );
    await heading('새 글');
    fireEvent.click(await screen.findByRole('button', { name: '복구' }));
    await waitFor(() => {
      expect(screen.getByLabelText<HTMLInputElement>(/^제목( \(필수\))?$/).value).toBe('쓰던 제목');
    });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(backend.bodyOf('POST /api/admin/board-posts')).toMatchObject({ title: '쓰던 제목' });
    });
  });

  it('새 글을 비운 채 저장하면 제목과 본문의 오류를 한 번에 보이고, 초점은 앞의 제목 칸으로 간다', async () => {
    editor.snapshot = { ...(editor.snapshot as EditorSnapshot), html: '' };
    const backend = open({}, '/board-posts/new');
    await heading('새 글');

    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(await screen.findByText('제목을 입력해 주세요.')).toBeDefined();
    expect(
      within(screen.getByRole('group', { name: /본문/ })).getByText(
        '본문 입력란이 비어 있습니다. 내용을 입력해 주세요.',
      ),
    ).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByLabelText(/^제목( \(필수\))?$/));
    });
    expect(backend.count('POST /api/admin/board-posts')).toBe(0);
  });

  it('[AI 표시 제거]를 누르고 저장하면 AI 작성 보조 기록을 지운다. 누르지 않으면 보내지 않는다', async () => {
    const backend = open({
      [GET]: () => json(200, post({ aiAssist: 'WRITING' })),
      [PUT]: () => json(200, post({ version: 4 })),
    });
    await heading('게시글 편집');
    expect(screen.getByText('AI 작성 보조')).toBeDefined();
    const clear = screen.getByRole('button', { name: 'AI 표시 제거' });
    clear.focus();
    fireEvent.click(clear);
    expect(screen.getByText(/^글을 저장하면 "AI 작성 보조" 표시가 삭제됩니다/)).toBeDefined();
    // 누른 버튼은 이름만 바뀌고 초점을 잃지 않는다. 다시 누르면 되돌린다
    expect(document.activeElement).toBe(screen.getByRole('button', { name: 'AI 표시 유지' }));
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(backend.count(PUT)).toBe(1);
    });
    expect(backend.bodyOf(PUT)).toMatchObject({ aiAssist: 'NONE' });
    await waitFor(() => {
      expect(screen.queryByRole('button', { name: /^AI 표시/ })).toBeNull();
    });
  });

  it('"AI 번역" 표시에는 지우는 버튼이 없다', async () => {
    open({ [GET]: () => json(200, post({ aiAssist: 'TRANSLATION' })) });
    await heading('게시글 편집');
    expect(screen.getByText('AI 번역')).toBeDefined();
    expect(screen.queryByRole('button', { name: /^AI 표시/ })).toBeNull();
  });

  it('수정 권한이 없으면 [저장하고 공개]를 두지 않는다', async () => {
    const backend = createBackend({
      [ME]: () =>
        json(200, {
          ...admin,
          permissions: ['board:VIEW', 'board:CREATE'],
          menus: admin.menus.map((menu) => ({ ...menu, actions: ['VIEW', 'CREATE'] })),
        }),
      [CHOICES]: () => json(200, CHOICE_LIST),
    });
    mountApp(backend.client, '/board-posts/new', board);
    await heading('새 글');
    expect(screen.getByRole('button', { name: '저장' })).toBeDefined();
    expect(screen.queryByRole('button', { name: '저장하고 공개' })).toBeNull();
  });
});
