// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { useImperativeHandle, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  AdminForm,
  type Attachment,
  AttachmentsField,
  BodyField,
  type BodyFieldHandle,
  type BodyRequest,
  type BodyView,
  ConflictNotice,
  EMPTY_IMAGE_FIELD,
  type EditorIssue,
  type EditorSnapshot,
  type ImageFieldValue,
  ImageSlotField,
  ListSearchForm,
  MoveToTrashDialog,
  PreviewContent,
  PreviewFrame,
  PublishStatusCell,
  ReorderList,
  type RichTextEditorProps,
  SaveBar,
  TextField,
  useAuth,
  useForm,
  useLeaveGuard,
  useListParams,
  useActionStatus,
  useNotify,
  useReorderSave,
  useSaveFailure,
} from '../src/admin/index.ts';
import { LIVE_REGION_ATTRIBUTE } from '../src/headless/a11y/live-region.tsx';
import { PageHeading } from '../src/routing/RouterShell.tsx';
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
import { expectOpensRightAfter } from './more-help.ts';
import { unmountAll } from './mounted.ts';
import { rendered } from '../styleguide/rendered-html.ts';

/** 가짜 에디터가 내놓는 것. 테스트가 스냅숏을 바꾸고 부른 것을 본다 */
const editor = vi.hoisted(
  (): Record<'snapshot' | 'initial' | 'services' | 'focus' | 'goToIssue', unknown> => ({
    snapshot: null,
    initial: null,
    services: null,
    focus: null,
    goToIssue: null,
  }),
);

// 에디터 구현(Tiptap)은 jsdom에서 무겁다. 본문 칸이 에디터와 주고받는 약속(창구, onChange)만 가짜로 둔다.
// 에디터 자체는 editor-*.test.ts가 본다
vi.mock('../src/editor/RichTextEditor.tsx', () => ({
  RichTextEditor: (props: RichTextEditorProps) => {
    const handle = {
      getSnapshot: () => editor.snapshot as EditorSnapshot,
      focus: editor.focus as () => void,
      goToFillIn: () => undefined,
      goToIssue: editor.goToIssue as (issue: EditorIssue) => void,
    };
    useImperativeHandle(props.handleRef, () => handle);
    editor.initial = props.initialValue;
    editor.services = props.services;
    return (
      <textarea
        aria-label={props.label}
        defaultValue={props.initialValue?.html}
        onChange={() => props.onChange?.(handle)}
      />
    );
  },
}));

const snapshot = (overrides: Partial<EditorSnapshot> = {}): EditorSnapshot => ({
  html: '<p>안내</p>',
  images: [],
  issues: [],
  canSave: true,
  hasRequestedImages: false,
  ...overrides,
});
const issue = (overrides: Partial<EditorIssue>): EditorIssue => ({
  level: 'error',
  code: 'tableNoTitle',
  message: '표에 제목이 없습니다.',
  pos: 4,
  ...overrides,
});

const SAVE = 'PUT /api/admin/notices/7';
const BODY: BodyView = {
  html: '<p>처음</p><img data-kasl-file="f1">',
  images: [
    { fileId: 'f1', altState: 'DESCRIBED', alt: '포스터', longDescription: '', focalPoint: null },
  ],
};

interface Values {
  title: string;
}

/** 견본 편집 화면: 제목 칸, 본문 칸, 저장 줄, 나가기 경고, 저장 실패 잇기를 레시피대로 조립한 것 */
function EditPage() {
  const { client } = useAuth();
  const navigate = useNavigate();
  const notify = useNotify();
  const body = useRef<BodyFieldHandle>(null);
  /** 저장하지 않은 변경이 있는지. 칸을 고칠 때 켜고, 저장하거나 다시 불러오면 끈다 */
  const [changed, setChanged] = useState(false);
  const [reloads, setReloads] = useState(0);
  const status = useActionStatus();
  const failure = useSaveFailure<Values>({ status, body, fields: ['title'] });
  const leave = useLeaveGuard(changed);
  const form = useForm<Values>({
    initialValues: { title: '겨울 행사' },
    validate: (values) => (values.title.trim() === '' ? { title: '제목을 입력해 주세요.' } : {}),
    onSubmit: (values) =>
      failure.run(async () => {
        const request = body.current?.read();
        if (request === null || request === undefined) {
          status.failAtField();
          return;
        }
        await client.put(`/api/admin/notices/7`, {
          title: values.title,
          body: request,
          version: 3,
        });
        leave.allowNext();
        notify('저장했습니다.', { keepOnNavigate: true });
        void navigate('/notices');
      }),
  });
  const title = form.field('title');
  return (
    <>
      <PageHeading>공지 편집</PageHeading>
      {failure.conflict && (
        <ConflictNotice
          onReload={() => {
            failure.clear();
            form.reset();
            setChanged(false);
            setReloads((count) => count + 1);
          }}
        />
      )}
      <AdminForm onSubmit={form.handleSubmit}>
        <TextField
          label="제목"
          autoComplete="off"
          required
          value={title.value}
          onChange={(value) => {
            title.onChange(value);
            setChanged(true);
          }}
          error={title.error}
          inputRef={title.inputRef}
        />
        <BodyField
          key={reloads}
          label="본문"
          required
          initialValue={BODY}
          handleRef={body}
          error={failure.bodyError}
          onChange={() => {
            setChanged(true);
          }}
        />
        <SaveBar saving={form.submitting} cancelTo="/notices" status={status.state} />
      </AdminForm>
      <p>{`다시 불러온 횟수 ${reloads}`}</p>
      {leave.dialog}
    </>
  );
}

const stage = {
  bodyHandle: null as BodyFieldHandle | null,
  submitted: 0,
  save: vi.fn<(ids: number[]) => Promise<unknown>>(),
  settled: vi.fn(),
  refresh: vi.fn(),
};

/** 본문 칸만 놓은 화면. 창구를 테스트가 직접 부른다 */
function BodyPage() {
  const body = useRef<BodyFieldHandle>(null);
  const [result, setResult] = useState('');
  return (
    <>
      <PageHeading>본문 칸</PageHeading>
      <BodyField
        label="본문"
        required
        handleRef={body}
        help="안내와 일정을 적습니다."
        moreHelp="표와 이미지도 넣을 수 있습니다."
      />
      <button
        type="button"
        onClick={() => {
          stage.bodyHandle = body.current;
          setResult(JSON.stringify(body.current?.read() ?? null));
        }}
      >
        꺼내기
      </button>
      <output aria-label="꺼낸 값">{result}</output>
    </>
  );
}

function BarPage() {
  const [saving, setSaving] = useState(false);
  return (
    <>
      <PageHeading>저장 줄</PageHeading>
      <form
        onSubmit={(event) => {
          event.preventDefault();
          stage.submitted += 1;
          setSaving(true);
        }}
      >
        <SaveBar saving={saving} cancelTo="/notices" saveLabel="등록" />
      </form>
      <form
        aria-label="권한 없음"
        onSubmit={(event) => {
          event.preventDefault();
          stage.submitted += 100;
        }}
      >
        <SaveBar saving={false} cancelTo="/notices/3" back="detail" canSave={false} />
      </form>
    </>
  );
}

interface Item {
  id: number;
  name: string;
}
const ITEMS: Item[] = [
  { id: 1, name: '가' },
  { id: 2, name: '나' },
  { id: 3, name: '다' },
];

function OrderPage() {
  const [server, setServer] = useState(ITEMS);
  const order = useReorderSave({
    items: server,
    getId: (item: Item) => item.id,
    save: async (ids) => {
      await stage.save(ids);
      setServer(ids.map((id) => ITEMS.find((item) => item.id === id) ?? ITEMS[0]!));
    },
    onSettled: stage.settled,
  });
  return (
    <>
      <PageHeading>순서</PageHeading>
      <ReorderList
        label="항목 순서"
        items={order.items}
        getId={(item) => String(item.id)}
        getName={(item) => item.name}
        onReorder={order.reorder}
      />
      <p role="status">{order.saving ? '순서 저장 중' : ''}</p>
    </>
  );
}

function ListPage() {
  const list = useListParams();
  return (
    <>
      <PageHeading>목록</PageHeading>
      <ListSearchForm label="제목 검색" q={list.q} onSearch={list.setQuery} />
      <p>{`검색어 [${list.q}] ${list.page}쪽 ${list.size}개씩`}</p>
      <button
        type="button"
        onClick={() => {
          list.setSize(100);
        }}
      >
        100개씩
      </button>
      <button
        type="button"
        onClick={() => {
          list.setPage(3);
        }}
      >
        3쪽으로
      </button>
      <button
        type="button"
        onClick={() => {
          list.setPage(1);
        }}
      >
        1쪽으로
      </button>
      <Link to="/list?q=성탄&page=2&kind=a">다른 목록</Link>
      <PublishStatusCell status="SCHEDULED" scheduledAt="2026-11-27T15:30:00Z" />
      <PublishStatusCell status="PUBLISHED" scheduledAt={null} />
    </>
  );
}

function PreviewPage() {
  return (
    <PreviewFrame editTo="/notices/7" status="DRAFT" onRefresh={stage.refresh}>
      <PreviewContent
        title="겨울 행사 안내"
        publishedAt="2026-11-26T15:30:00Z"
        renderedHtml={rendered(
          '<h2>일정</h2><p>12월 1일 <a href="https://example.org" target="_blank" rel="noopener noreferrer">신청<span data-kasl-new-window> (새 창)</span></a></p>',
        )}
        attachments={[
          {
            name: '신청서.pdf',
            url: 'https://media.test/d1?sig=1',
            sizeBytes: 2 * 1024 * 1024,
            contentType: 'application/pdf',
          },
        ]}
      />
    </PreviewFrame>
  );
}

function FilesPage() {
  const [attachments, setAttachments] = useState<Attachment[]>([
    { fileId: 'd1', name: '신청서.pdf', sizeBytes: 1024 },
  ]);
  const [image, setImage] = useState<ImageFieldValue>(EMPTY_IMAGE_FIELD);
  const [trash, setTrash] = useState(false);
  return (
    <>
      <PageHeading>파일</PageHeading>
      <AttachmentsField label="첨부 파일" value={attachments} onChange={setAttachments} />
      <output aria-label="첨부 id">{attachments.map((item) => item.fileId).join(',')}</output>
      <ImageSlotField label="대표 이미지" slot="card" value={image} onChange={setImage} />
      <ImageSlotField label="없는 자리" slot="nope" value={image} onChange={setImage} />
      <button
        type="button"
        onClick={() => {
          setTrash(true);
        }}
      >
        삭제
      </button>
      <MoveToTrashDialog
        open={trash}
        name="겨울 행사 안내"
        onConfirm={() => {
          stage.submitted += 1;
          setTrash(false);
        }}
        onCancel={() => {
          setTrash(false);
        }}
      />
    </>
  );
}

function PlacedFilesPage() {
  const [forms, setForms] = useState<Attachment[]>([]);
  return (
    <>
      <PageHeading>자리별 파일</PageHeading>
      <AttachmentsField
        label="서식 묶음"
        place={{ ownerType: 'notice', role: 'form' }}
        value={forms}
        onChange={setForms}
      />
      <output aria-label="서식 id">{forms.map((item) => item.fileId).join(',')}</output>
      <AttachmentsField
        label="없는 자리"
        place={{ ownerType: 'notice', role: 'nope' }}
        value={[]}
        onChange={setForms}
      />
    </>
  );
}

const ROUTES = [
  { path: '/notices/:id', page: EditPage, title: '공지 편집', menu: 'notice' },
  { path: '/body', page: BodyPage, title: '본문 칸' },
  { path: '/bar', page: BarPage, title: '저장 줄' },
  { path: '/order', page: OrderPage, title: '순서' },
  { path: '/list', page: ListPage, title: '목록' },
  { path: '/preview', page: PreviewPage, title: '미리 보기' },
  { path: '/files', page: FilesPage, title: '파일' },
  { path: '/placed-files', page: PlacedFilesPage, title: '자리별 파일' },
];

function mount(path: string, routes: Parameters<typeof createBackend>[0] = {}) {
  const backend = createBackend({ [ME]: () => json(200, me()), ...routes });
  mountApp(backend.client, path, { routes: ROUTES });
  return backend;
}

const notice = async () => within(await screen.findByRole('region', { name: '알림' }));
/** 상태 줄에 보이는 실패(화면 밖 알림 영역의 같은 글과 가린다) */
const SHOWN = '[data-kasl-action-status="failed"] *';
/** 지금 바로 읽힌 글 */
const assertive = () =>
  document.querySelector(`[${LIVE_REGION_ATTRIBUTE}] [role="alert"]`)?.textContent;
const save = () => {
  fireEvent.click(screen.getByRole('button', { name: '저장' }));
};
const menuLink = () =>
  within(screen.getByRole('navigation', { name: '관리자 메뉴' })).getByRole('link', {
    name: '공지 관리',
  });

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
  editor.snapshot = snapshot();
  editor.focus = vi.fn();
  editor.goToIssue = vi.fn();
  stage.bodyHandle = null;
  stage.submitted = 0;
  stage.save = vi.fn(() => Promise.resolve());
  stage.settled = vi.fn();
  stage.refresh = vi.fn();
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

describe('나가기 경고', () => {
  const beforeUnload = () => {
    const event = new Event('beforeunload', { cancelable: true });
    window.dispatchEvent(event);
    return event.defaultPrevented;
  };

  it('바꾼 것이 없으면 묻지 않고 떠난다', async () => {
    mount('/notices/7');
    await heading('공지 편집');

    expect(beforeUnload()).toBe(false);
    fireEvent.click(menuLink());

    expect(await heading('Notice admin')).toBeDefined();
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('저장하지 않은 변경이 있으면 화면 안의 이동을 멈추고 묻는다. [계속 편집]이면 입력이 그대로다', async () => {
    mount('/notices/7');
    await heading('공지 편집');
    fireEvent.change(screen.getByLabelText(/제목/), { target: { value: '겨울 행사 (수정)' } });

    expect(beforeUnload()).toBe(true);
    fireEvent.click(menuLink());

    const dialog = within(
      await screen.findByRole('alertdialog', { name: '저장하지 않은 변경이 있습니다' }),
    );
    expect(dialog.getByText('이 화면에서 나가면 입력한 내용이 사라집니다.')).toBeDefined();
    expect(document.activeElement).toBe(dialog.getByRole('button', { name: '계속 편집' }));
    fireEvent.click(dialog.getByRole('button', { name: '계속 편집' }));

    await waitFor(() => {
      expect(screen.queryByRole('alertdialog')).toBeNull();
    });
    expect(window.location.pathname).toBe(`${BASE}/notices/7`);
    expect(screen.getByLabelText<HTMLInputElement>(/제목/).value).toBe('겨울 행사 (수정)');
  });

  it('[저장하지 않고 떠나기]를 누르면 가려던 곳으로 간다. 본문만 바꿔도 묻는다', async () => {
    mount('/notices/7');
    await heading('공지 편집');
    fireEvent.change(screen.getByRole('textbox', { name: '본문' }), {
      target: { value: '<p>바꿈</p>' },
    });

    fireEvent.click(screen.getByRole('link', { name: '목록으로' }));
    fireEvent.click(await screen.findByRole('button', { name: '저장하지 않고 나가기' }));

    expect(await heading('Notice admin')).toBeDefined();
    expect(beforeUnload()).toBe(false);
  });

  it('저장에 성공해 목록으로 옮길 때는 묻지 않는다', async () => {
    const backend = mount('/notices/7', { [SAVE]: () => json(200, {}) });
    await heading('공지 편집');
    fireEvent.change(screen.getByLabelText(/제목/), { target: { value: '새 제목' } });
    save();

    expect(await heading('Notice admin')).toBeDefined();
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect((await notice()).getByText('저장했습니다.')).toBeDefined();
    expect(backend.bodyOf(SAVE)).toEqual({
      title: '새 제목',
      body: { html: '<p>안내</p>', images: [] },
      version: 3,
    });
  });
});

describe('저장 실패 잇기', () => {
  it('서버의 칸 오류는 칸 옆에, 본문 오류는 본문 아래에 보이고 초점은 가장 앞의 오류 칸으로 간다', async () => {
    mount('/notices/7', {
      [SAVE]: () =>
        problem(400, 'validation', {
          errors: [
            { field: 'body.html', message: '제목이 없는 표가 있습니다.' },
            { field: 'title', message: '제목은 200자까지 입력할 수 있습니다.' },
          ],
        }),
    });
    await heading('공지 편집');
    save();

    const title = await screen.findByLabelText(/제목/);
    await waitFor(() => {
      expect(title.getAttribute('aria-invalid')).toBe('true');
    });
    expect(screen.getByText('제목은 200자까지 입력할 수 있습니다.')).toBeDefined();
    expect(
      within(screen.getByRole('group', { name: /본문/ })).getByText(
        '제목이 없는 표가 있습니다. 본문에서 해당 부분을 수정한 뒤 다시 저장해 주세요.',
      ),
    ).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(title);
    });
    expect(editor.focus).not.toHaveBeenCalled();
    // 입력한 값은 그대로다
    expect(screen.getByLabelText<HTMLInputElement>(/제목/).value).toBe('겨울 행사');
  });

  it('본문의 이미지 설명만 거부되면 본문 칸으로 초점을 옮기고, 본문을 고치면 저장 줄이 다시 열린다', async () => {
    mount('/notices/7', {
      [SAVE]: () =>
        problem(400, 'validation', {
          errors: [{ field: 'body.images', message: '대체 텍스트가 파일 이름입니다.' }],
        }),
    });
    await heading('공지 편집');
    save();

    const group = screen.getByRole('group', { name: /본문/ });
    const error = await within(group).findByText(
      '대체 텍스트가 파일 이름입니다. 본문의 이미지를 선택해 설명을 확인한 뒤 다시 저장해 주세요.',
    );
    expect(group.getAttribute('aria-describedby')).toBe(error.id);
    expect(editor.focus).toHaveBeenCalledTimes(1);
    expect(window.location.pathname).toBe(`${BASE}/notices/7`);
  });

  it('화면에 칸이 없는 필드의 오류는 저장 버튼 아래 상태 줄에 보인다', async () => {
    mount('/notices/7', {
      [SAVE]: () =>
        problem(400, 'validation', {
          errors: [{ field: 'attachmentFileIds[0]', message: '붙일 수 없는 파일입니다.' }],
        }),
    });
    await heading('공지 편집');
    save();

    expect(
      await screen.findByText('저장하지 못했습니다: 붙일 수 없는 파일입니다.', { selector: SHOWN }),
    ).toBeDefined();
  });

  it('다른 관리자가 먼저 고쳤으면(409) 입력을 그대로 두고, 누를 때만 다시 불러온다', async () => {
    const backend = mount('/notices/7', { [SAVE]: () => problem(409, 'conflict') });
    await heading('공지 편집');
    fireEvent.change(screen.getByLabelText(/제목/), { target: { value: '내가 고친 제목' } });
    save();

    expect(await screen.findByText('다른 관리자가 먼저 수정했습니다.')).toBeDefined();
    // 안내 상자는 폼 위에 있다. 누른 버튼 아래에도 이유와 할 일을 보인다
    expect(
      screen.getByText(
        /^저장하지 못했습니다: .*화면 위쪽의 \[최신 내용 다시 불러오기\]를 누르면 다시 저장할 수 있습니다\./,
        { selector: SHOWN },
      ),
    ).toBeDefined();
    expect(screen.getByLabelText<HTMLInputElement>(/제목/).value).toBe('내가 고친 제목');
    expect(screen.getByText('다시 불러온 횟수 0')).toBeDefined();
    expect(backend.count(SAVE)).toBe(1);

    fireEvent.click(screen.getByRole('button', { name: '최신 내용 다시 불러오기' }));

    expect(await screen.findByText('다시 불러온 횟수 1')).toBeDefined();
    expect(screen.queryByText('다른 관리자가 먼저 수정했습니다.')).toBeNull();
    expect(screen.getByLabelText<HTMLInputElement>(/제목/).value).toBe('겨울 행사');
  });

  it('공개 중인 글에 설명이 필요한 이미지를 넣었으면(409 description-required) 본문 아래에 알리고 그 이미지로 간다', async () => {
    const requested = issue({ level: 'warning', code: 'imageRequested', pos: 9 });
    editor.snapshot = snapshot({ issues: [requested], hasRequestedImages: true });
    mount('/notices/7', {
      [SAVE]: () =>
        problem(409, 'description-required', {
          detail: '설명이 필요한 이미지가 1개 있어 공개할 수 없습니다.',
        }),
    });
    await heading('공지 편집');
    save();

    expect(
      await within(screen.getByRole('group', { name: /본문/ })).findByText(
        /^설명이 필요한 이미지가 1개 있어 공개할 수 없습니다\. 공개 중인 글에는 설명이 끝나지 않은 이미지를 추가할 수 없습니다\./,
      ),
    ).toBeDefined();
    expect(editor.goToIssue).toHaveBeenCalledExactlyOnceWith(requested);
    expect(screen.queryByText('다른 관리자가 먼저 수정했습니다.')).toBeNull();
  });

  it('서버가 수(imageCount)를 실어 주면 몇 개인지 알리고, 다시 불러오기 안내와 섞지 않는다', async () => {
    const requested = issue({ level: 'warning', code: 'imageRequested', pos: 9 });
    editor.snapshot = snapshot({ issues: [requested], hasRequestedImages: true });
    mount('/notices/7', {
      [SAVE]: () => problem(409, 'description-required', { imageCount: 2 }),
    });
    await heading('공지 편집');
    save();

    expect(
      await within(screen.getByRole('group', { name: /본문/ })).findByText(
        /^공개 중인 글에는 설명을 요청한 이미지\(2개\)를 추가할 수 없어 저장하지 못했습니다\./,
      ),
    ).toBeDefined();
    expect(editor.goToIssue).toHaveBeenCalledExactlyOnceWith(requested);
    expect(screen.queryByText('다른 관리자가 먼저 수정했습니다.')).toBeNull();
  });

  it('말소리가 있는데 자막을 확인하지 않은 동영상을 서버가 거부하면(400 body.html) 본문 아래에 서버의 글로 알린다', async () => {
    mount('/notices/7', {
      [SAVE]: () =>
        problem(400, 'validation', {
          errors: [
            {
              field: 'body.html',
              message:
                '말소리가 있는데 자막을 확인하지 않은 동영상이 1개 있습니다. 자막이 있는지 확인해 체크해 주세요.',
            },
          ],
        }),
    });
    await heading('공지 편집');
    save();

    expect(
      await within(screen.getByRole('group', { name: /본문/ })).findByText(
        /^말소리가 있는데 자막을 확인하지 않은 동영상이 1개 있습니다\..*본문에서 해당 부분을 수정한 뒤 다시 저장해 주세요\.$/,
      ),
    ).toBeDefined();
  });

  it('그 밖의 실패는 저장 버튼 아래 상태 줄이 이유까지 알리고 초점은 버튼에 남는다', async () => {
    mount('/notices/7', { [SAVE]: () => problem(500, 'internal') });
    await heading('공지 편집');
    const button = screen.getByRole('button', { name: '저장' });
    button.focus();
    save();

    const shown = await screen.findByText(/^저장하지 못했습니다: ./, { selector: SHOWN });
    expect(assertive()).toBe(shown.textContent);
    expect(document.activeElement).toBe(button);
    expect(screen.queryByRole('region', { name: '알림' })).toBeNull();
    expect(window.location.pathname).toBe(`${BASE}/notices/7`);
    expect(screen.queryByText('다른 관리자가 먼저 수정했습니다.')).toBeNull();
  });

  it('화면의 검사에 걸리면 보내지 않는다(오류 요약과 초점은 useForm이 한다)', async () => {
    const backend = mount('/notices/7');
    await heading('공지 편집');
    fireEvent.change(screen.getByLabelText(/제목/), { target: { value: ' ' } });
    save();

    expect(await screen.findByText('제목을 입력해 주세요.')).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByLabelText(/제목/));
    });
    expect(backend.count(SAVE)).toBe(0);
  });
});

describe('본문 칸', () => {
  const read = () => {
    fireEvent.click(screen.getByRole('button', { name: '꺼내기' }));
    return JSON.parse(
      screen.getByRole('status', { name: '꺼낸 값' }).textContent || 'null',
    ) as BodyRequest | null;
  };

  it('레이블·필수·도움말을 갖춘 묶음이고, 서버가 준 본문을 에디터에 넣으며 이 화면의 API에 이은 서비스를 넘긴다', async () => {
    const backend = mount('/notices/7', {
      'GET /api/admin/editor/video-providers': () => json(200, [{ id: 'youtube' }]),
    });
    await heading('공지 편집');

    const group = screen.getByRole('group', { name: /^본문\s*\(필수\)$/ });
    expect(within(group).getByRole('textbox', { name: '본문' })).toBeDefined();
    // 에디터에는 설명만 넘긴다(서버 응답의 기준점은 본문 이미지에서 쓰지 않는다)
    expect(editor.initial).toEqual({
      html: BODY.html,
      images: [{ fileId: 'f1', altState: 'DESCRIBED', alt: '포스터', longDescription: '' }],
    });
    const services = editor.services as RichTextEditorProps['services'];
    await services.listVideoProviders();
    expect(backend.count('GET /api/admin/editor/video-providers')).toBe(1);
  });

  it('(?)의 글은 버튼 바로 다음, 늘 보이는 도움말과 에디터 앞에 펼친다', async () => {
    mount('/body');
    await heading('본문 칸');
    expectOpensRightAfter(screen.getByRole('button', { name: '본문 도움말' }), [
      screen.getByText('안내와 일정을 적습니다.'),
      await screen.findByRole('textbox', { name: '본문' }),
    ]);
  });

  it('저장할 수 있으면 저장 요청의 본문을 돌려준다', async () => {
    editor.snapshot = snapshot({
      html: '<img data-kasl-file="f1">',
      images: [{ fileId: 'f1', altState: 'DECORATIVE', alt: '', longDescription: '' }],
    });
    mount('/body');
    await heading('본문 칸');

    expect(read()).toEqual({
      html: '<img data-kasl-file="f1">',
      images: [{ fileId: 'f1', altState: 'DECORATIVE', alt: '', longDescription: '' }],
    });
    expect(screen.getByRole('group', { name: /본문/ }).getAttribute('aria-describedby')).toBe(
      screen.getByText('안내와 일정을 적습니다.').id,
    );
  });

  it('검사 오류가 있으면 null을 돌려주고 이유를 칸 아래에 보이며 첫 오류의 자리로 간다. 본문을 고치면 안내를 지운다', async () => {
    const first = issue({ pos: 4 });
    editor.snapshot = snapshot({
      canSave: false,
      issues: [
        issue({ level: 'warning', code: 'linkVague', pos: 1 }),
        first,
        issue({ code: 'imageNoDescription', pos: 20 }),
      ],
    });
    mount('/body');
    await heading('본문 칸');

    expect(read()).toBeNull();
    const group = screen.getByRole('group', { name: /본문/ });
    const message = within(group).getByText(/본문에 수정해야 저장할 수 있는 항목이 2개 있습니다\./);
    expect(group.getAttribute('aria-describedby')).toContain(message.id);
    expect(editor.goToIssue).toHaveBeenCalledExactlyOnceWith(first);

    fireEvent.change(screen.getByRole('textbox', { name: '본문' }), { target: { value: 'x' } });

    expect(within(group).queryByText(/본문에 수정해야 저장할 수 있는 항목/)).toBeNull();
  });

  it('필수인데 비었으면 null을 돌려주고 편집 영역으로 초점을 옮긴다', async () => {
    editor.snapshot = snapshot({ html: '' });
    mount('/body');
    await heading('본문 칸');

    expect(read()).toBeNull();
    expect(
      within(screen.getByRole('group', { name: /본문/ })).getByText(
        '본문 입력란이 비어 있습니다. 내용을 입력해 주세요.',
      ),
    ).toBeDefined();
    expect(editor.focus).toHaveBeenCalledTimes(1);
  });

  it('check는 막힌 이유를 칸 아래에 보이기만 하고 초점은 옮기지 않는다(다른 칸의 오류와 함께 보일 때)', async () => {
    editor.snapshot = snapshot({ html: '' });
    mount('/body');
    await heading('본문 칸');
    // 꺼내기로 창구를 잡고, 본문을 고쳐 그 안내를 지운 뒤 check만 부른다
    read();
    fireEvent.change(screen.getByRole('textbox', { name: '본문' }), { target: { value: 'x' } });
    expect(
      within(screen.getByRole('group', { name: /본문/ })).queryByText(
        '본문 입력란이 비어 있습니다. 내용을 입력해 주세요.',
      ),
    ).toBeNull();
    const focusCalls = vi.mocked(editor.focus as () => void).mock.calls.length;

    let checked: boolean | undefined;
    act(() => {
      checked = stage.bodyHandle?.check();
    });
    expect(checked).toBe(false);
    expect(
      within(screen.getByRole('group', { name: /본문/ })).getByText(
        '본문 입력란이 비어 있습니다. 내용을 입력해 주세요.',
      ),
    ).toBeDefined();
    expect(vi.mocked(editor.focus as () => void).mock.calls.length).toBe(focusCalls);
  });

  it('설명이 필요한 이미지(설명 요청, 설명 없음)로 간다. 본문에 없으면 false다', async () => {
    const requested = issue({ level: 'warning', code: 'imageRequested', pos: 30 });
    editor.snapshot = snapshot({ issues: [issue({ pos: 2 }), requested] });
    mount('/body');
    await heading('본문 칸');
    read();
    const handle = stage.bodyHandle;

    expect(handle?.goToImageNeedingDescription()).toBe(true);
    expect(editor.goToIssue).toHaveBeenLastCalledWith(requested);
    expect(handle?.snapshot()?.issues).toHaveLength(2);

    editor.snapshot = snapshot();
    expect(handle?.goToImageNeedingDescription()).toBe(false);
    handle?.focus();
    expect(editor.focus).toHaveBeenCalled();
  });
});

describe('저장 줄', () => {
  it('저장 중에는 다시 제출하지 않고 "저장하는 중"을 알린다. 취소는 목록으로 가는 링크다', async () => {
    mount('/bar');
    await heading('저장 줄');
    const button = screen.getByRole('button', { name: '등록' });

    expect(button.getAttribute('type')).toBe('submit');
    expect(button.hasAttribute('aria-disabled')).toBe(false);
    fireEvent.click(button);

    expect(stage.submitted).toBe(1);
    expect(button.getAttribute('aria-disabled')).toBe('true');
    expect(screen.getByText('저장하는 중입니다.').getAttribute('role')).toBe('status');
    fireEvent.click(button);
    expect(stage.submitted).toBe(1);
    expect(screen.getAllByRole('link', { name: '목록으로' })[0]?.getAttribute('href')).toBe(
      `${BASE}/notices`,
    );
  });

  it('권한이 없으면 저장 버튼을 쓸 수 없고 이유를 글로 적는다', async () => {
    mount('/bar');
    await heading('저장 줄');
    const form = within(screen.getByRole('form', { name: '권한 없음' }));

    expect(form.getByText('수정 권한이 없어 저장할 수 없습니다.')).toBeDefined();
    fireEvent.click(form.getByRole('button', { name: '저장' }));

    expect(stage.submitted).toBe(0);
  });

  it('상세 화면으로 돌아가는 폼은 `back="detail"`로 "상세 화면으로"를 보인다', async () => {
    mount('/bar');
    await heading('저장 줄');
    const form = within(screen.getByRole('form', { name: '권한 없음' }));

    expect(form.getByRole('link', { name: '상세 화면으로' }).getAttribute('href')).toBe(
      `${BASE}/notices/3`,
    );
  });
});

describe('순서 저장', () => {
  const names = () =>
    within(screen.getByRole('list', { name: '항목 순서' }))
      .getAllByRole('listitem')
      .map((row) => row.textContent.charAt(0));
  const down = (name: string) => {
    fireEvent.click(screen.getByRole('button', { name: `${name} 아래로` }));
  };

  it('옮기는 즉시 화면의 순서를 바꾸고 항목 전부의 id를 새 순서로 보낸다', async () => {
    mount('/order');
    await heading('순서');
    down('가');

    expect(names()).toEqual(['나', '가', '다']);
    await waitFor(() => {
      expect(stage.settled).toHaveBeenCalledTimes(1);
    });
    expect(stage.save).toHaveBeenCalledExactlyOnceWith([2, 1, 3]);
    await waitFor(() => {
      expect(screen.queryByText('순서 저장 중')).toBeNull();
    });
    expect(names()).toEqual(['나', '가', '다']);
  });

  it('저장 중에 또 옮기면 겹쳐 보내지 않고, 끝난 뒤 마지막 순서만 한 번 더 보낸다', async () => {
    const finish: (() => void)[] = [];
    stage.save = vi.fn(
      () =>
        new Promise<void>((resolve) => {
          finish.push(resolve);
        }),
    );
    mount('/order');
    await heading('순서');

    down('가');
    down('가');
    fireEvent.click(screen.getByRole('button', { name: '다 위로' }));

    expect(names()).toEqual(['다', '나', '가']);
    expect(stage.save).toHaveBeenCalledTimes(1);
    expect(screen.getByText('순서 저장 중')).toBeDefined();
    finish[0]?.();

    await waitFor(() => {
      expect(stage.save).toHaveBeenCalledTimes(2);
    });
    expect(stage.save).toHaveBeenLastCalledWith([3, 2, 1]);
    finish[1]?.();
    await waitFor(() => {
      expect(screen.queryByText('순서 저장 중')).toBeNull();
    });
    expect(names()).toEqual(['다', '나', '가']);
    expect(stage.settled).toHaveBeenCalledTimes(1);
  });

  it('실패하면 서버의 순서로 되돌리고 알린다', async () => {
    stage.save = vi.fn(() => Promise.reject(new Error('down')));
    mount('/order');
    await heading('순서');
    down('가');

    expect(
      await screen.findByRole('alertdialog', {
        name: '순서를 저장하지 못해 원래 순서로 되돌렸습니다.',
      }),
    ).toBeDefined();
    await waitFor(() => {
      expect(names()).toEqual(['가', '나', '다']);
    });
    expect(stage.settled).toHaveBeenCalledTimes(1);
  });

  it('그사이 목록이 달라져 서버가 거부하면(400) 서버의 이유에 다시 불러왔다는 안내를 붙인다', async () => {
    const backend = mount('/order');
    stage.save = vi.fn((ids) => backend.client.put('/api/admin/items/order', { ids }));
    backend.routes['PUT /api/admin/items/order'] = () =>
      problem(400, 'validation', { errors: [{ field: 'ids', message: '목록이 다릅니다.' }] });
    await heading('순서');
    down('나');

    expect(
      within(await screen.findByRole('alertdialog')).getByText(
        /목록이 다릅니다\. 목록을 다시 불러왔으니 확인한 뒤 다시 이동해 주세요\./,
      ),
    ).toBeDefined();
    expect(backend.bodyOf('PUT /api/admin/items/order')).toEqual({ ids: [1, 3, 2] });
  });
});

describe('목록의 검색과 쪽', () => {
  it('검색어와 쪽을 주소에 두고, 검색하면 1쪽으로 돌아간다', async () => {
    mount('/list');
    await heading('목록');
    const search = within(screen.getByRole('search'));

    fireEvent.change(search.getByLabelText('제목 검색'), { target: { value: '  행사 ' } });
    // [검색]을 누르기 전에는 바뀌지 않는다
    expect(screen.getByText('검색어 [] 1쪽 20개씩')).toBeDefined();
    fireEvent.click(search.getByRole('button', { name: '검색' }));

    expect(await screen.findByText('검색어 [행사] 1쪽 20개씩')).toBeDefined();
    expect(decodeURIComponent(window.location.search)).toBe('?q=행사');

    fireEvent.click(screen.getByRole('button', { name: '3쪽으로' }));
    expect(await screen.findByText('검색어 [행사] 3쪽 20개씩')).toBeDefined();
    expect(decodeURIComponent(window.location.search)).toBe('?q=행사&page=3');

    fireEvent.change(search.getByLabelText('제목 검색'), { target: { value: '' } });
    fireEvent.click(search.getByRole('button', { name: '검색' }));
    expect(await screen.findByText('검색어 [] 1쪽 20개씩')).toBeDefined();
    expect(window.location.search).toBe('');
  });

  it('주소의 검색어가 바뀌면 칸의 글도 따라가고, 그 밖의 쿼리는 지킨다', async () => {
    mount('/list');
    await heading('목록');

    fireEvent.click(screen.getByRole('link', { name: '다른 목록' }));

    expect(await screen.findByText('검색어 [성탄] 2쪽 20개씩')).toBeDefined();
    expect(screen.getByLabelText<HTMLInputElement>('제목 검색').value).toBe('성탄');
    fireEvent.click(screen.getByRole('button', { name: '1쪽으로' }));
    expect(await screen.findByText('검색어 [성탄] 1쪽 20개씩')).toBeDefined();
    expect(decodeURIComponent(window.location.search)).toBe('?q=성탄&kind=a');
  });

  it('잘못된 쪽 값은 1쪽으로, 선택지(20/50/100)에 없는 행 수는 20으로 읽는다', async () => {
    mount('/list?page=abc&size=30');
    await heading('목록');

    expect(screen.getByText('검색어 [] 1쪽 20개씩')).toBeDefined();
  });

  it('행 수를 바꾸면 주소에 남기고 1쪽으로 돌아가며, 검색해도 행 수는 남는다', async () => {
    mount('/list?q=행사&page=3');
    await heading('목록');

    fireEvent.click(screen.getByRole('button', { name: '100개씩' }));
    expect(await screen.findByText('검색어 [행사] 1쪽 100개씩')).toBeDefined();
    expect(decodeURIComponent(window.location.search)).toBe('?q=행사&size=100');

    const search = within(screen.getByRole('search'));
    fireEvent.change(search.getByLabelText('제목 검색'), { target: { value: '성탄' } });
    fireEvent.click(search.getByRole('button', { name: '검색' }));
    expect(await screen.findByText('검색어 [성탄] 1쪽 100개씩')).toBeDefined();
  });

  it('공개 상태 칸은 예약이면 예약 시각을 글자로 함께 보인다', async () => {
    mount('/list');
    await heading('목록');

    expect(screen.getByText('예약')).toBeDefined();
    expect(screen.getByText(/^예약 시각 2026\. 11\. 28\..*12:30$/)).toBeDefined();
    expect(screen.getByText('공개')).toBeDefined();
  });
});

describe('미리 보기 틀', () => {
  it('미리 보기임을 글자로 알리는 구역, 돌아가는 링크, 제목 구조를 갖춘 내용을 그린다', async () => {
    mount('/preview');
    await heading('겨울 행사 안내');

    const banner = within(screen.getByRole('region', { name: '미리 보기' }));
    expect(banner.getByText('임시 저장')).toBeDefined();
    expect(
      banner.getByText(
        '방문자에게 표시될 모습입니다. 이 화면은 관리자에게만 표시됩니다. 지금은 임시 저장 상태라 방문자에게 표시되지 않습니다.',
      ),
    ).toBeDefined();
    expect(banner.getByText(/임시 주소입니다\(약 10분\)/)).toBeDefined();
    expect(banner.getByRole('link', { name: '편집 화면으로 돌아가기' }).getAttribute('href')).toBe(
      `${BASE}/notices/7`,
    );
    fireEvent.click(banner.getByRole('button', { name: '미리 보기 새로 고침' }));
    expect(stage.refresh).toHaveBeenCalledTimes(1);

    const article = within(screen.getByRole('article'));
    expect(
      article.getAllByRole('heading').map((item) => `${item.tagName} ${item.textContent}`),
    ).toEqual(['H1 겨울 행사 안내', 'H2 일정', 'H2 첨부 파일']);
    // 2026-11-26T15:30Z = 11월 27일 KST
    expect(article.getByText('2026. 11. 27.').getAttribute('datetime')).toBe('2026-11-27');
    expect(article.getByRole('link', { name: /^신청\s*\(새 창\)$/ }).getAttribute('rel')).toBe(
      'noopener noreferrer',
    );
    expect(document.querySelector('[data-kasl-body] h2')?.textContent).toBe('일정');
    const attachments = within(article.getByRole('region', { name: '첨부 파일' }));
    expect(attachments.getByRole('link', { name: '신청서.pdf' }).getAttribute('href')).toBe(
      'https://media.test/d1?sig=1',
    );
    expect(attachments.getByText('(2 MB)')).toBeDefined();
  });
});

describe('첨부 파일과 이미지 자리', () => {
  const SLOTS = 'GET /api/admin/image-slots';
  const slots = (available = true) => ({
    available,
    limits: {
      maxBytes: 25_000_000,
      jpegPixels: 60_000_000,
      progressiveJpegPixels: 20_000_000,
      pngPixels: 40_000_000,
    },
    slots: [
      {
        name: 'card',
        displayWidth: 400,
        storeWidth: 800,
        storeHeight: null,
        maxHeight: null,
        rule: 'ASPECT',
        aspect: '4:3',
        aspectMin: null,
        aspectMax: null,
        format: 'jpeg',
        variants: [400, 800],
        recommendedWidth: 800,
      },
    ],
    changedSlots: [],
  });

  it('올린 문서를 목록 끝에 더하고, 빼면 값에서 빠진다', async () => {
    let next = 2;
    const backend = mount('/files', {
      [SLOTS]: () => json(200, slots()),
      'POST /api/admin/files/documents': () => {
        const id = `d${next}`;
        next += 1;
        return json(201, { fileId: id, name: `${id}.pdf`, sizeBytes: 10 });
      },
    });
    await heading('파일');
    const ids = () => screen.getByRole('status', { name: '첨부 id' }).textContent;
    const input = document.querySelector<HTMLInputElement>(
      '[data-kasl-attachments-field] input[type="file"]',
    );
    if (input === null) throw new Error('파일 입력이 없습니다');

    expect(ids()).toBe('d1');
    fireEvent.change(input, {
      target: { files: [new File(['a'], 'a.pdf'), new File(['b'], 'b.pdf')] },
    });

    await waitFor(() => {
      expect(ids()).toBe('d1,d2,d3');
    });
    expect(backend.count('POST /api/admin/files/documents')).toBe(2);
    const list = within(screen.getByRole('list', { name: '첨부 파일 순서' }));
    expect(list.getAllByRole('listitem')).toHaveLength(3);

    fireEvent.click(list.getByRole('button', { name: 'd2.pdf 제거' }));

    expect(ids()).toBe('d1,d3');
  });

  const RULES = 'GET /api/admin/document-rules';
  const rules = {
    rules: [
      {
        ownerType: 'notice',
        role: 'form',
        extensions: ['pdf', 'zip'],
        maxBytes: 5 * 1024 * 1024,
      },
    ],
  };

  it('자리를 정한 첨부 칸은 서버의 규칙으로 안내하고, 없는 규칙은 올릴 수 없다고 알린다', async () => {
    const backend = mount('/placed-files', { [RULES]: () => json(200, rules) });
    await heading('자리별 파일');

    expect(await screen.findByText(/PDF, ZIP/)).toBeDefined();
    expect(screen.getByText(/5\s?MB/)).toBeDefined();
    expect(
      screen.getByText(
        /없는 자리: 문서 규칙 "notice, nope"의 정의가 없어 파일을 업로드할 수 없습니다\./,
      ),
    ).toBeDefined();
    // 두 칸이 규칙을 한 번만 읽는다
    expect(backend.count(RULES)).toBe(1);
  });

  it('자리를 정한 첨부 칸은 그 자리의 규칙이 받는 ZIP을 올린다', async () => {
    mount('/placed-files', {
      [RULES]: () => json(200, rules),
      'POST /api/admin/files/documents': () =>
        json(201, { fileId: 'z1', name: 'a.zip', sizeBytes: 1 }),
    });
    await heading('자리별 파일');
    await screen.findByText(/PDF, ZIP/);
    const input = document.querySelector<HTMLInputElement>(
      '[data-kasl-attachments-field] input[type="file"]',
    );
    if (input === null) throw new Error('파일 입력이 없습니다');

    fireEvent.change(input, { target: { files: [new File(['a'], 'a.zip')] } });

    await waitFor(() => {
      expect(screen.getByRole('status', { name: '서식 id' }).textContent).toBe('z1');
    });
  });

  it('문서 규칙을 읽지 못하면 다시 시도할 수 있다', async () => {
    let fail = true;
    mount('/placed-files', {
      [RULES]: () => (fail ? problem(500, 'internal') : json(200, rules)),
    });
    await heading('자리별 파일');

    const retry = await screen.findAllByRole('button', { name: '다시 시도' }, { timeout: 5000 });
    expect(screen.getByText('서식 묶음 항목을 불러오지 못했습니다')).toBeDefined();
    fail = false;
    fireEvent.click(retry[0]!);

    expect(await screen.findByText(/PDF, ZIP/)).toBeDefined();
  });

  it('이미지 자리 칸은 서버의 슬롯 정의로 안내하고, 없는 슬롯은 올릴 수 없다고 알린다', async () => {
    const backend = mount('/files', { [SLOTS]: () => json(200, slots(false)) });
    await heading('파일');

    expect(await screen.findByText(/권장 크기: 가로 800px 이상\./)).toBeDefined();
    expect(
      screen.getByText(
        /없는 자리: 이미지 슬롯 "nope"의 정의가 없어 이미지를 업로드할 수 없습니다\./,
      ),
    ).toBeDefined();
    expect(screen.getByText(/지금은 이미지 처리 기능을 사용할 수 없어/)).toBeDefined();
    // 두 칸이 슬롯 정의를 한 번만 읽는다
    expect(backend.count(SLOTS)).toBe(1);
    // 서버의 요청에 기준점이 없어 기준점 선택은 기본으로 보이지 않는다
    expect(screen.queryByRole('radiogroup', { name: /기준점/ })).toBeNull();
  });

  it('슬롯 정의를 읽지 못하면 다시 시도할 수 있다', async () => {
    let fail = true;
    mount('/files', {
      [SLOTS]: () => (fail ? problem(500, 'internal') : json(200, slots())),
    });
    await heading('파일');

    const retry = await screen.findAllByRole('button', { name: '다시 시도' }, { timeout: 5000 });
    expect(screen.getByText('대표 이미지 항목을 불러오지 못했습니다')).toBeDefined();
    fail = false;
    fireEvent.click(retry[0]!);

    expect(await screen.findByText(/권장 크기: 가로 800px 이상\./)).toBeDefined();
  });

  it('휴지통으로 이동 전에 공개가 내려가는 것과 되살릴 수 있다는 것을 알린다(보관 일수는 적지 않는다)', async () => {
    mount('/files', { [SLOTS]: () => json(200, slots()) });
    await heading('파일');
    fireEvent.click(screen.getByRole('button', { name: '삭제' }));

    const dialog = within(screen.getByRole('alertdialog', { name: '휴지통으로 이동' }));
    const text = dialog.getByText(/"겨울 행사 안내"를 휴지통으로 이동합니다\./).textContent;
    expect(text).toContain('공개가 내려갑니다');
    expect(text).toContain('보관 기간이 지나면 영구 삭제됩니다');
    expect(text).not.toMatch(/\d+일/);
    fireEvent.click(dialog.getByRole('button', { name: '휴지통으로 이동' }));

    expect(stage.submitted).toBe(1);
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });
});
