// @vitest-environment jsdom
import { type UseQueryResult, useQuery } from '@tanstack/react-query';
import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { type ReactNode, useState } from 'react';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import {
  Button,
  FormDialog,
  LinkButton,
  PageHeader,
  TextField,
  WhenSettled,
  useFirstLoadsSettled,
  useForm,
  useManageAction,
  useReloadLatest,
} from '../src/admin/index.ts';
import { ApiError } from '../src/api/errors.ts';
import { ME, createBackend, heading, json, me, mountApp } from './admin-fixtures.tsx';
import { unmountAll } from './mounted.ts';

/*
 * 사이트의 관리자 화면이 공개된 부품(`FormDialog`, `useManageAction`, `useReloadLatest`, `WhenSettled`)만으로 목록과 수정 대화상자를
 * 만드는 견본(`docs/recipes/admin-screen.md` "입력 대화상자").
 */

interface Course {
  id: number;
  name: string;
  version: number;
}

const server = { courses: [] as Course[], sent: [] as Course[] };

const list = () => Promise.resolve(server.courses.map((course) => ({ ...course })));
const save = (sent: Course) => {
  server.sent.push(sent);
  const now = server.courses.find((course) => course.id === sent.id);
  if (now?.version !== sent.version) {
    return Promise.reject(new ApiError('conflict', 409, { code: 'conflict' }));
  }
  server.courses = [{ ...sent, version: sent.version + 1 }];
  return Promise.resolve();
};

function CoursesPage() {
  const courses = useQuery({ queryKey: ['courses'], queryFn: list });
  const settled = useFirstLoadsSettled(!courses.isPending);
  const reloadLatest = useReloadLatest();
  const [opened, setOpened] = useState<Course | null>(null);
  if (courses.data === undefined) return <WhenSettled settled={false} />;
  const find = (rows: readonly Course[] | undefined) =>
    rows?.find((course) => course.id === opened?.id) ?? null;
  const stale = opened !== null && find(courses.data)?.version !== opened.version;
  return (
    <WhenSettled settled={settled}>
      <PageHeader title="강좌" />
      {courses.data.map((course) => (
        <Button
          key={course.id}
          onClick={() => {
            setOpened(course);
          }}
        >
          {course.name} 수정
        </Button>
      ))}
      {opened !== null && (
        <CourseDialog
          key={opened.version}
          course={opened}
          onReload={
            stale
              ? () => {
                  reloadLatest(courses, ({ data }) => {
                    setOpened(find(data));
                  });
                }
              : undefined
          }
          onConflict={async () => {
            const { data } = await courses.refetch();
            return find(data)?.version === opened.version ? 'reloaded' : 'kept';
          }}
          onSaved={async () => {
            setOpened(null);
            await courses.refetch();
          }}
          onClose={() => {
            setOpened(null);
          }}
        />
      )}
    </WhenSettled>
  );
}

function CourseDialog({
  course,
  onReload,
  onConflict,
  onSaved,
  onClose,
}: {
  course: Course;
  onReload: (() => void) | undefined;
  onConflict: () => Promise<unknown>;
  onSaved: () => Promise<void>;
  onClose: () => void;
}) {
  const { busy, run } = useManageAction({ onConflict });
  const form = useForm({
    initialValues: { name: course.name },
    validate: ({ name }) => (name.trim() === '' ? { name: '이름을 입력해 주세요.' } : {}),
    onSubmit: ({ name }) => {
      run(async () => {
        await save({ ...course, name: name.trim() });
        await onSaved();
        return '강좌를 수정했습니다.';
      });
      return undefined;
    },
  });
  return (
    <FormDialog
      title="강좌 수정"
      submitLabel="저장"
      busy={busy}
      onReload={onReload}
      onSubmit={form.handleSubmit}
      onClose={onClose}
    >
      <TextField label="이름" required autoComplete="off" {...form.field('name')} />
    </FormDialog>
  );
}

const nameField = () => screen.getByRole<HTMLInputElement>('textbox', { name: /^이름/ });
const dialog = () => screen.getByRole('dialog', { name: '강좌 수정' });

async function open(page: () => ReactNode = CoursesPage) {
  const backend = createBackend({ [ME]: () => json(200, me()) });
  mountApp(backend.client, '/courses', {
    routes: [
      { path: '/courses', page, title: '강좌' },
      { path: '/done', page: () => <PageHeader title="끝" />, title: '끝' },
    ],
  });
  await heading('강좌');
}

beforeEach(() => {
  server.courses = [{ id: 1, name: '수채화', version: 1 }];
  server.sent = [];
});

afterEach(() => {
  cleanup();
  unmountAll();
});

describe('공개된 부품으로 만든 수정 대화상자', () => {
  it('첫 입력란에 초점이 있고, 빈 이름은 보내지 않으며, 저장하면 닫히고 결과를 알린다', async () => {
    await open();
    fireEvent.click(await screen.findByRole('button', { name: '수채화 수정' }));
    expect(document.activeElement).toBe(nameField());

    fireEvent.change(nameField(), { target: { value: ' ' } });
    fireEvent.submit(nameField().closest('form')!);
    expect(await screen.findByText('이름을 입력해 주세요.')).toBeDefined();
    expect(server.sent).toEqual([]);

    fireEvent.change(nameField(), { target: { value: '유화' } });
    fireEvent.submit(nameField().closest('form')!);
    expect(await screen.findByRole('button', { name: '유화 수정' })).toBeDefined();
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(await screen.findByText('강좌를 수정했습니다.')).toBeDefined();
  });

  it('409면 입력한 내용을 남기고, 최신 내용을 다시 불러오면 그 버전으로 폼을 만들어 저장된다', async () => {
    await open();
    fireEvent.click(await screen.findByRole('button', { name: '수채화 수정' }));
    fireEvent.change(nameField(), { target: { value: '유화' } });
    server.courses = [{ id: 1, name: '판화', version: 2 }];
    fireEvent.submit(nameField().closest('form')!);

    const reload = await within(dialog()).findByRole('button', {
      name: '최신 내용 다시 불러오기',
    });
    expect(nameField().value).toBe('유화');
    // 누르기 직전에 한 번 더 바뀌었다: 화면이 받아 둔 버전이 아니라 다시 받은 내용을 쓴다
    server.courses = [{ id: 1, name: '목판화', version: 3 }];
    fireEvent.click(reload);
    await waitFor(() => {
      expect(nameField().value).toBe('목판화');
    });
    // 새로 만든 대화상자의 첫 입력란에 있고 뒤의 본문으로 가지 않는다
    expect(document.activeElement).toBe(nameField());

    fireEvent.change(nameField(), { target: { value: '동판화' } });
    fireEvent.submit(nameField().closest('form')!);
    expect(await screen.findByRole('button', { name: '동판화 수정' })).toBeDefined();
    expect(server.sent.map((sent) => sent.version)).toEqual([1, 3]);
  });
});

describe('useReloadLatest', () => {
  it('다시 불러온 내용이 화면에 반영된 뒤에 부르고 조회 결과를 넘긴다: 값을 상위에서 받는 폼이 이전 버전으로 만들어지지 않게', async () => {
    const seen: { shown: string | null; received: number | undefined }[] = [];
    /** 조회는 상위 화면이 하고 이 부품은 값만 받는다 */
    function Editor({
      course,
      query,
    }: {
      course: Course;
      query: Pick<UseQueryResult<Course[]>, 'refetch'>;
    }) {
      const reloadLatest = useReloadLatest();
      return (
        <>
          <p data-testid="shown">버전 {course.version}</p>
          <button
            type="button"
            onClick={() => {
              reloadLatest(query, ({ data }) => {
                seen.push({
                  shown: screen.getByTestId('shown').textContent,
                  received: data?.[0]?.version,
                });
              });
            }}
          >
            다시
          </button>
        </>
      );
    }
    function Page() {
      const courses = useQuery({ queryKey: ['courses'], queryFn: list });
      const course = courses.data?.[0];
      if (course === undefined) return null;
      return (
        <>
          <PageHeader title="강좌" />
          <Editor course={course} query={courses} />
        </>
      );
    }
    await open(Page);
    server.courses = [{ id: 1, name: '판화', version: 2 }];
    fireEvent.click(screen.getByRole('button', { name: '다시' }));

    await waitFor(() => {
      expect(seen).toEqual([{ shown: '버전 2', received: 2 }]);
    });
  });
});

describe('useManageAction', () => {
  it('`keepOnNavigate`를 주면 옮겨 간 화면에서 결과를 알린다', async () => {
    function Page() {
      const { run } = useManageAction();
      return (
        <>
          <PageHeader title="강좌" />
          <Button
            onClick={() => {
              run(() => Promise.resolve('강좌를 마감했습니다.'), { keepOnNavigate: true });
            }}
          >
            마감
          </Button>
          <LinkButton to="/done">다음</LinkButton>
        </>
      );
    }
    await open(Page);
    fireEvent.click(screen.getByRole('button', { name: '마감' }));
    await screen.findByText('강좌를 마감했습니다.');
    fireEvent.click(screen.getByRole('link', { name: '다음' }));

    await heading('끝');
    expect(screen.getByRole('region', { name: '알림' }).textContent).toContain(
      '강좌를 마감했습니다.',
    );
  });
});
