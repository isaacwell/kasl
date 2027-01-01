// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../src/api/client.ts';
import { ApiError } from '../src/api/errors.ts';
import { LiveRegion } from '../src/headless/a11y/live-region.tsx';
import {
  type MemberDocument,
  MemberDocumentUpload,
  type MemberDocumentUploadProps,
} from '../src/member/MemberDocumentUpload.tsx';

/*
 * 회원의 문서 첨부: 받는 형식·크기·남은 용량의 안내, 화면의 미리 확인, 거부 이유, 목록에서 제외.
 */

afterEach(cleanup);

const USAGE = {
  enabled: true,
  usedBytes: 1024 * 1024,
  quotaBytes: 5 * 1024 * 1024,
  maxFileBytes: 1024,
  slots: ['content'],
  documents: { maxFileBytes: 2 * 1024, types: ['pdf', 'txt'] },
};

function renderField(
  get: () => Promise<unknown>,
  post: ApiClient['post'],
  props: Partial<MemberDocumentUploadProps> = {},
) {
  const never = () => Promise.reject(new Error('호출하지 않는 요청'));
  const getSpy = vi.fn(get);
  const client: ApiClient = {
    request: never,
    get: getSpy as unknown as ApiClient['get'],
    post,
    put: never,
    patch: never,
    delete: never,
    download: never,
    use: () => () => undefined,
  };
  function Host() {
    const [value, setValue] = useState<readonly MemberDocument[]>([
      { fileId: 'old', name: '지난 회의록.pdf', sizeBytes: 1024 },
    ]);
    return (
      <MemberDocumentUpload
        label="첨부 문서"
        value={value}
        onChange={setValue}
        client={client}
        {...props}
      />
    );
  }
  render(
    <QueryClientProvider client={new QueryClient()}>
      {/* 사이트의 레이아웃처럼 알림 영역을 미리 만든다. 나중에 만들면 처음 100ms 동안만 알림이 늦어져, 실행이 느릴 때만 결과가 달라진다 */}
      <LiveRegion />
      <Host />
    </QueryClientProvider>,
  );
  return getSpy;
}

/** 입력란 안의 글. 같은 오류가 화면 낭독기의 알림 영역(`<body>` 끝)에도 들어가므로 입력란 안에서만 찾는다 */
const field = () => within(screen.getByRole('group', { name: '첨부 문서' }));

async function choose(name: string, size = 10) {
  await screen.findByRole('button', { name: '첨부 문서 선택' });
  const input = document.querySelector<HTMLInputElement>('input[type="file"]');
  if (input === null) throw new Error('파일 입력란이 없습니다');
  fireEvent.change(input, { target: { files: [new File(['a'.repeat(size)], name)] } });
}

const items = () => screen.queryAllByRole('listitem').map((item) => item.textContent);

describe('회원의 문서 첨부', () => {
  it('받는 형식, 크기, 남은 용량, 개인정보 확인을 안내한다', async () => {
    renderField(() => Promise.resolve(USAGE), vi.fn());

    expect(await screen.findByText(/PDF, TXT.*2 KB/)).toBeTruthy();
    expect(screen.getByText(/4 MB.*5 MB/)).toBeTruthy();
    expect(screen.getByText(/주민등록번호.*자동으로 검사하지 않습니다/)).toBeTruthy();
    expect(document.querySelector('input[type="file"]')?.getAttribute('accept')).toBe('.pdf,.txt');
  });

  it('업로드하면 목록에 더하고 단체의 범위를 함께 보낸다', async () => {
    const post = vi.fn((_url: string, _body?: unknown) =>
      Promise.resolve({ fileId: 'new', name: '회의록.txt', sizeBytes: 10 }),
    );
    const get = renderField(() => Promise.resolve(USAGE), post as unknown as ApiClient['post'], {
      scope: 'club:12',
    });

    await choose('회의록.txt');

    await waitFor(() => {
      expect(items()).toHaveLength(2);
    });
    expect(get.mock.calls[0]).toEqual(['/api/member/uploads/usage?scope=club%3A12']);
    const [url, form] = post.mock.calls[0] ?? [];
    expect(url).toBe('/api/member/uploads/documents');
    expect((form as FormData).get('scope')).toBe('club:12');
  });

  it('받지 않는 형식과 너무 큰 파일은 보내지 않고 이유를 표시한다', async () => {
    const post = vi.fn();
    renderField(() => Promise.resolve(USAGE), post);

    await choose('자료.zip');
    expect(field().getByText(/자료\.zip.*받지 않는 형식/)).toBeTruthy();
    await choose('큰 글.txt', 2 * 1024 + 1);
    expect(field().getByText(/큰 글\.txt.*2 KB 이하/)).toBeTruthy();

    expect(post).not.toHaveBeenCalled();
    expect(items()).toHaveLength(1);
  });

  it('서버가 거부하면 이유를 버튼의 설명에 연결한다', async () => {
    const post = vi.fn(() =>
      Promise.reject(new ApiError('client', 413, { code: 'upload-quota-exceeded' })),
    );
    renderField(() => Promise.resolve(USAGE), post);

    await choose('회의록.txt');

    const text = await field().findByText(/총 용량을 넘어/);
    const button = screen.getByRole('button', { name: '첨부 문서 선택' });
    expect(button.getAttribute('aria-describedby')?.split(' ')).toContain(text.id);
  });

  it('업로드를 취소하면 늦게 온 응답을 목록에 더하지 않는다', async () => {
    let finish: (value: unknown) => void = () => undefined;
    const post = vi.fn(() => new Promise((resolve) => (finish = resolve)));
    renderField(() => Promise.resolve(USAGE), post as unknown as ApiClient['post']);
    await choose('회의록.txt');

    fireEvent.click(await screen.findByRole('button', { name: '업로드 취소' }));
    finish({ fileId: 'late', name: '회의록.txt', sizeBytes: 10 });

    await waitFor(() => {
      expect(screen.queryByRole('button', { name: '업로드 취소' })).toBeNull();
    });
    expect(items()).toHaveLength(1);
  });

  it('목록에서 제외하면 초점을 선택 버튼으로 옮긴다', async () => {
    renderField(() => Promise.resolve(USAGE), vi.fn());
    const remove = await screen.findByRole('button', { name: '지난 회의록.pdf 제외' });
    await screen.findByRole('button', { name: '첨부 문서 선택' });
    remove.focus();

    fireEvent.click(remove);

    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('button', { name: '첨부 문서 선택' }));
    });
    expect(items()).toHaveLength(0);
  });

  it('문서 업로드를 받지 않는 사이트는 버튼 없이 이유를 알리고, 확인하지 못하면 다시 확인할 수 있다', async () => {
    renderField(() => Promise.resolve({ ...USAGE, documents: null }), vi.fn());
    expect(await screen.findByText(/문서 업로드를 받지 않습니다/)).toBeTruthy();
    expect(screen.queryByRole('button', { name: '첨부 문서 선택' })).toBeNull();
    cleanup();

    const get = renderField(() => Promise.reject(new ApiError('server', 500, {})), vi.fn());
    fireEvent.click(await screen.findByRole('button', { name: '다시 확인하기' }));
    await waitFor(() => {
      expect(get).toHaveBeenCalledTimes(2);
    });
  });
});
