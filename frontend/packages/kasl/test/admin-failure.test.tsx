// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { type ReactNode, useState } from 'react';
import {
  MemoryRouter,
  Route,
  RouterProvider,
  Routes,
  createMemoryRouter,
  useNavigate,
} from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  ActionStatus,
  AdminLayout,
  ConfirmDialog,
  type FailOptions,
  ReasonDialog,
  useActionStatus,
  useNotify,
  useShowFailure,
} from '../src/admin/index.ts';
import { ApiError } from '../src/api/errors.ts';
import { LIVE_REGION_ATTRIBUTE, LiveRegion } from '../src/headless/a11y/live-region.tsx';

const REASON = '이미 지난 휴일은 삭제할 수 없습니다.';
const conflict = () =>
  new ApiError('conflict', 409, { code: 'conflict', status: 409, detail: REASON });
const sessionEnded = () =>
  new ApiError('unauthorized', 401, { code: 'authentication-required', status: 401 });

beforeEach(() => {
  render(<LiveRegion />);
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: false,
    media: query,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
  }));
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
});

function inLayout(page: ReactNode) {
  return render(
    <MemoryRouter>
      <Routes>
        <Route element={<AdminLayout siteName="Sample site" nav={[]} />}>
          <Route path="/" element={page} />
          <Route path="/other" element={<h1>Other page</h1>} />
        </Route>
      </Routes>
    </MemoryRouter>,
  );
}

const press = (name: string) => {
  const button = screen.getByRole('button', { name });
  button.focus();
  fireEvent.click(button);
  return button;
};
const shown = () => document.querySelector('[data-kasl-action-status="failed"]:not([role])');
const ALERT = '[data-kasl-alert]';
/** 열려 있는 대화상자 안에 보이는 실패 */
const failureIn = (dialog: HTMLElement) =>
  waitFor(() => {
    const alert = dialog.querySelector(ALERT);
    if (alert === null) throw new Error('대화상자 안에 실패가 없습니다');
    return alert;
  });
const notices = () => screen.queryByRole('region', { name: '알림' });

describe('상태 줄의 실패 (useActionStatus().fail)', () => {
  function Page({ cause, options }: { cause: unknown; options?: FailOptions }) {
    const status = useActionStatus();
    const navigate = useNavigate();
    return (
      <>
        <h1>Page</h1>
        <button
          type="button"
          onClick={() => {
            status.fail(cause, options);
          }}
        >
          save
        </button>
        <button
          type="button"
          onClick={() => {
            status.failAtField();
          }}
        >
          field
        </button>
        <button
          type="button"
          onClick={() => {
            void navigate('/other');
            setTimeout(() => {
              status.fail(cause, options);
            }, 0);
          }}
        >
          leave
        </button>
        <ActionStatus state={status.state} />
      </>
    );
  }

  it('버튼 아래에 이유까지 보이고 assertive로 한 번만 읽히며 초점은 누른 버튼에 남는다', async () => {
    /** 바로 읽는 영역에 들어간 글. 같은 글을 두 번 넣으면 두 번 남는다 */
    const read: string[] = [];
    const observer = new MutationObserver((records) => {
      for (const record of records) {
        for (const node of record.addedNodes) read.push(node.textContent ?? '');
      }
    });
    const region = document.querySelector(`[${LIVE_REGION_ATTRIBUTE}] [role="alert"]`);
    observer.observe(region as Element, { childList: true });
    inLayout(<Page cause={conflict()} />);

    const button = press('save');

    const text = `저장하지 못했습니다: ${REASON}`;
    expect(shown()?.textContent).toContain(text);
    // 색만으로 알리지 않는다: 글과 아이콘
    expect(shown()?.querySelector('svg')).not.toBeNull();
    // 보이는 줄은 읽히는 영역이 아니다. 읽는 것은 화면 밖 알림 영역 하나다
    expect(shown()?.closest('[role="alert"], [role="status"], [aria-live]')).toBeNull();
    await act(() => Promise.resolve());
    observer.disconnect();
    // 보이는 글 그대로 한 번
    expect(read).toEqual([shown()?.textContent]);
    expect(document.activeElement).toBe(button);
    expect(notices()).toBeNull();
  });

  it('앞에 붙는 글을 동작에 맞게 고른다', () => {
    inLayout(<Page cause="다시 시도해 주세요." options={{ as: 'action' }} />);
    press('save');
    expect(shown()?.textContent).toContain('처리하지 못했습니다: 다시 시도해 주세요.');
  });

  it('칸이 이유를 알리는 실패는 이유 없이 보이고 읽지 않는다(같은 이유를 두 번 읽지 않게)', () => {
    inLayout(<Page cause={conflict()} />);
    press('field');
    expect(shown()?.textContent).toMatch(/^저장하지 못했습니다\.?$/);
    expect(screen.getAllByRole('alert').every((element) => element.textContent === '')).toBe(true);
  });

  it('세션이 끝난 실패는 "로그아웃되었습니다" 창이 안내하므로 읽지 않는다', () => {
    inLayout(<Page cause={sessionEnded()} />);
    press('save');
    expect(shown()?.textContent).toMatch(/^저장하지 못했습니다\.?$/);
    expect(screen.getAllByRole('alert').every((element) => element.textContent === '')).toBe(true);
  });

  it('이미 다른 화면으로 갔으면 이유를 잃지 않게 본문 위 알림으로 알린다', async () => {
    inLayout(<Page cause={conflict()} />);
    press('leave');
    expect(await screen.findByRole('heading', { name: 'Other page' })).toBeDefined();
    await waitFor(() => {
      expect(notices()?.textContent).toContain(REASON);
    });
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });
});

describe('상태 줄이 없는 동작의 실패 (useShowFailure)', () => {
  function Page({ onNotify }: { onNotify?: boolean }) {
    const showFailure = useShowFailure();
    const notify = useNotify();
    const [row, setRow] = useState(true);
    const [asking, setAsking] = useState(false);
    const [reasoning, setReasoning] = useState(false);
    return (
      <>
        <h1>Page</h1>
        {row && (
          <button
            type="button"
            onClick={() => {
              if (onNotify === true) notify('먼저 한 일');
              showFailure(conflict());
            }}
          >
            remove
          </button>
        )}
        {row && (
          <button
            type="button"
            onClick={() => {
              showFailure(conflict());
              setTimeout(() => {
                setRow(false);
              }, 0);
            }}
          >
            vanish
          </button>
        )}
        <button
          type="button"
          onClick={() => {
            setAsking(true);
          }}
        >
          ask
        </button>
        <button
          type="button"
          onClick={() => {
            setReasoning(true);
          }}
        >
          reason
        </button>
        <button
          type="button"
          onClick={() => {
            showFailure(sessionEnded());
          }}
        >
          ended
        </button>
        <ConfirmDialog
          open={asking}
          title="삭제할까요?"
          description="되돌릴 수 없습니다."
          confirmLabel="삭제"
          cancelLabel="취소"
          onConfirm={() => {
            showFailure(conflict());
          }}
          onCancel={() => {
            setAsking(false);
          }}
        />
        <ReasonDialog
          open={reasoning}
          title="정지할까요?"
          description="로그인할 수 없게 됩니다."
          confirmLabel="정지"
          reasonExample="예: 퇴사함"
          onConfirm={(reason) => {
            showFailure(conflict());
            if (reason === '닫기') setReasoning(false);
          }}
          onCancel={() => {
            setReasoning(false);
          }}
        />
      </>
    );
  }
  const failure = () => screen.findByRole('alertdialog', { name: '처리하지 못했습니다' });

  it('이유를 설명으로 단 대화상자로 보이고, 닫으면 초점이 누른 버튼으로 돌아온다', async () => {
    inLayout(<Page />);
    const button = press('remove');

    const dialog = await failure();
    const description = document.getElementById(dialog.getAttribute('aria-describedby') ?? '');
    expect(description?.textContent).toContain(REASON);
    expect(document.activeElement).toBe(within(dialog).getByRole('button', { name: '닫기' }));
    // 대화상자가 열리며 읽힌다. 알림 영역으로 또 읽지 않는다
    expect(screen.getAllByRole('alert').every((element) => element.textContent === '')).toBe(true);
    expect(notices()).toBeNull();

    fireEvent.click(within(dialog).getByRole('button', { name: '닫기' }));
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(document.activeElement).toBe(button);
  });

  it('누른 버튼이 그사이 사라졌으면 닫을 때 초점이 본문으로 간다', async () => {
    inLayout(<Page />);
    press('vanish');
    const dialog = await failure();
    await waitFor(() => {
      expect(screen.queryByText('vanish')).toBeNull();
    });
    fireEvent.click(within(dialog).getByRole('button', { name: '닫기' }));
    expect(document.activeElement).toBe(screen.getByRole('main'));
  });

  it('확인 대화상자가 열려 있으면 겹치지 않고 그 안에 보이며, 닫았다 다시 열면 남아 있지 않다', async () => {
    inLayout(<Page />);
    const opener = press('ask');
    const dialog = screen.getByRole('alertdialog', { name: '삭제할까요?' });
    const confirm = within(dialog).getByRole('button', { name: '삭제' });
    confirm.focus();
    fireEvent.click(confirm);

    expect((await failureIn(dialog)).textContent).toContain(REASON);
    expect(screen.getAllByRole('alertdialog')).toHaveLength(1);
    expect(document.activeElement).toBe(confirm);

    // 다시 실패해도 하나만 보인다
    fireEvent.click(confirm);
    expect(dialog.querySelectorAll(ALERT)).toHaveLength(1);

    fireEvent.click(within(dialog).getByRole('button', { name: '취소' }));
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(document.activeElement).toBe(opener);
    press('ask');
    expect(
      screen.getByRole('alertdialog', { name: '삭제할까요?' }).querySelector(ALERT),
    ).toBeNull();
  });

  it('사유 대화상자: 실패해 열려 있으면 입력한 사유가 남고, 함께 닫으면 오류 대화상자가 뜨고 다시 열 때 비어 있다', async () => {
    inLayout(<Page />);
    const opener = press('reason');
    const dialog = () => screen.getByRole('dialog', { name: '정지할까요?' });
    const field = () =>
      within(dialog()).getByRole<HTMLTextAreaElement>('textbox', { name: /사유/ });
    fireEvent.change(field(), { target: { value: '이용 수칙 위반' } });
    fireEvent.click(within(dialog()).getByRole('button', { name: '정지' }));
    expect((await failureIn(dialog())).textContent).toContain(REASON);
    expect(field().value).toBe('이용 수칙 위반');

    fireEvent.change(field(), { target: { value: '닫기' } });
    fireEvent.click(within(dialog()).getByRole('button', { name: '정지' }));
    const own = await failure();
    expect(screen.queryByRole('dialog', { name: '정지할까요?' })).toBeNull();
    fireEvent.click(within(own).getByRole('button', { name: '닫기' }));
    expect(document.activeElement).toBe(opener);
    press('reason');
    expect(field().value).toBe('');
  });

  it('세션이 끝난 실패는 보이지 않는다', async () => {
    inLayout(<Page />);
    press('ended');
    await act(() => Promise.resolve());
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(notices()).toBeNull();
  });
});

it('맨 위 알림에는 화면을 옮긴 뒤의 결과가 아니면 오류를 낼 수 없다(타입)', () => {
  const check = (notify: ReturnType<typeof useNotify>) => {
    // @ts-expect-error -- 같은 화면의 실패는 `status.fail`이나 `useShowFailure`로 보인다
    notify('저장하지 못했습니다.', { tone: 'danger' });
    // @ts-expect-error -- 경고도 같은 규칙이다
    notify('이미 없습니다.', { tone: 'warning' });
    notify('저장했지만 공개하지 못했습니다.', { tone: 'danger', keepOnNavigate: true });
  };
  expect(check).toBeTypeOf('function');
});

it('화면을 옮겨 닫은 실패는 그 뒤에 다시 그려도 되살아나지 않는다', async () => {
  function Page() {
    const showFailure = useShowFailure();
    const [open, setOpen] = useState(false);
    return (
      <>
        <button
          onClick={() => {
            showFailure(conflict());
          }}
        >
          Delete
        </button>
        <button
          onClick={() => {
            setOpen(!open);
          }}
        >
          Toggle
        </button>
        <ConfirmDialog
          open={open}
          title="Confirm"
          description="Continue?"
          confirmLabel="OK"
          onCancel={() => undefined}
          onConfirm={() => undefined}
        />
      </>
    );
  }
  const router = createMemoryRouter([
    {
      element: <AdminLayout siteName="Sample site" nav={[]} />,
      children: [
        { path: '/', element: <Page /> },
        { path: '/other', element: <h1>Other page</h1> },
      ],
    },
  ]);
  render(<RouterProvider router={router} />);
  const toggle = screen.getByRole('button', { name: 'Toggle' });
  fireEvent.click(screen.getByRole('button', { name: 'Delete' }));
  expect(screen.getByRole('alertdialog').textContent).toContain(REASON);
  // 대화상자를 닫을 때마다 바꿀 것이 없는 갱신이 대기열에 남는다
  for (let each = 0; each < 6; each += 1) fireEvent.click(toggle);
  await act(() => router.navigate('/other'));
  expect(screen.getByRole('heading', { name: 'Other page' })).toBeDefined();
  expect(screen.queryByText(REASON, { ignore: `[${LIVE_REGION_ATTRIBUTE}] *` })).toBeNull();
  expect(screen.queryByRole('alertdialog')).toBeNull();
});
