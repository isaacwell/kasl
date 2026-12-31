// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { createRef } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../src/api/client.ts';
import { ApiError } from '../src/api/errors.ts';
import {
  MemberImageField,
  type MemberImageFieldHandle,
  type MemberImageFieldProps,
} from '../src/member/MemberImageField.tsx';

/*
 * 회원의 이미지 칸: 회원 업로드 API와의 연결, 저장할 값, 저장하지 못하는 이유. 파일 검사와 변환은 관리자와 같은 부품의 테스트
 * (`upload-parts.test.tsx`)가 본다.
 */

const USAGE = {
  enabled: true,
  usedBytes: 0,
  quotaBytes: 1_000_000,
  maxFileBytes: 500_000,
  slots: ['card'],
  imageSlots: [{ name: 'card', displayWidth: 480, storeWidth: 960, maxHeight: null, aspect: null }],
};

const UPLOADED = {
  fileId: 'f1',
  name: 'river.png',
  width: 960,
  height: 640,
  sizeBytes: 1000,
  previewUrl: 'https://media.example.com/f1',
  previewExpiresAt: '2026-01-01T00:00:00Z',
  usedBytes: 1000,
  quotaBytes: 1_000_000,
};

/** 960×640 PNG의 머리(서명과 IHDR). 화면은 머리만 읽고 그대로 올린다 */
function pngFile(): File {
  const bytes = new Uint8Array(33);
  bytes.set([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 13, 0x49, 0x48, 0x44, 0x52]);
  const view = new DataView(bytes.buffer);
  view.setUint32(16, 960);
  view.setUint32(20, 640);
  bytes.set([8, 6, 0, 0, 0], 24);
  return new File([bytes], 'river.png', { type: 'image/png' });
}

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

function renderField(
  props: Partial<MemberImageFieldProps> = {},
  routes: Record<string, (body?: unknown) => unknown> = {},
) {
  const handle = createRef<MemberImageFieldHandle>();
  const all: Record<string, (body?: unknown) => unknown> = {
    'GET /api/member/uploads/usage': () => USAGE,
    'POST /api/member/uploads/images': () => UPLOADED,
    ...routes,
  };
  const call = (key: string, body?: unknown) => {
    const route = all[key];
    return route === undefined
      ? Promise.reject(new ApiError('not-found', 404, {}))
      : Promise.resolve(route(body));
  };
  const client = {
    get: (url: string) => call(`GET ${url}`),
    post: (url: string, body?: unknown) => call(`POST ${url}`, body),
  } as unknown as ApiClient;
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemberImageField
        label="대표 사진"
        slot="card"
        client={client}
        handleRef={handle}
        {...props}
      />
    </QueryClientProvider>,
  );
  const read = () => {
    let result: ReturnType<MemberImageFieldHandle['read']> = null;
    act(() => {
      result = handle.current?.read() ?? null;
    });
    return result as ReturnType<MemberImageFieldHandle['read']>;
  };
  return { handle, read };
}

const pickButton = () => screen.findByRole('button', { name: '이미지 파일 선택' });
const pick = () => {
  const input = document.querySelector<HTMLInputElement>('input[type="file"]');
  if (input === null) throw new Error('파일 입력란이 없습니다');
  fireEvent.change(input, { target: { files: [pngFile()] } });
};

describe('MemberImageField', () => {
  it('업로드한 이미지와 설명을 저장할 값으로 주고, 설명을 정하지 않았으면 이유를 보인다', async () => {
    const onChange = vi.fn();
    const { read } = renderField({ onChange });
    await pickButton();
    expect(read()).toEqual({ image: null });
    pick();
    const described = await screen.findByRole('radio', { name: /대체 텍스트 입력/ });
    expect(onChange).toHaveBeenCalled();
    // 관리자끼리의 절차인 "설명 요청"은 없다
    expect(screen.getAllByRole('radio')).toHaveLength(2);
    expect(read()).toBeNull();
    expect(document.activeElement).toBe(described);
    fireEvent.click(described);
    fireEvent.change(screen.getByRole('textbox', { name: /대체 텍스트/ }), {
      target: { value: ' 강가를 걷는 회원들 ' },
    });
    expect(read()).toEqual({
      image: {
        fileId: 'f1',
        altState: 'DESCRIBED',
        alt: '강가를 걷는 회원들',
        longDescription: '',
      },
    });
  });

  it('필수인데 이미지가 없으면 파일 선택 버튼으로 초점을 옮기고, check()는 초점을 옮기지 않는다', async () => {
    const { handle, read } = renderField({ required: true });
    const button = await pickButton();
    let ok: boolean | undefined;
    act(() => {
      ok = handle.current?.check();
    });
    expect(ok).toBe(false);
    expect(screen.getByText('이미지를 선택해 업로드해 주세요.')).toBeTruthy();
    expect(document.activeElement).not.toBe(button);
    expect(read()).toBeNull();
    expect(document.activeElement).toBe(button);
  });

  it('업로드하는 중에는 저장하지 못한다: 선택한 이미지가 빠진 채 저장되지 않는다', async () => {
    let finish: (value: unknown) => void = () => undefined;
    const { read } = renderField(
      {},
      {
        'POST /api/member/uploads/images': () =>
          new Promise((resolve) => {
            finish = resolve;
          }),
      },
    );
    await pickButton();
    pick();
    await screen.findByRole('button', { name: /취소/ });
    expect(read()).toBeNull();
    expect(document.querySelector('[data-kasl-member-image]')?.textContent).toContain(
      '업로드가 끝난 뒤',
    );
    act(() => {
      finish(UPLOADED);
    });
    await screen.findByRole('radio', { name: /장식용/ });
    // 업로드가 끝났다는 신호는 이미지를 그린 다음에 온다. 알림 영역에 남은 글이 아니라 칸의 글이 사라졌는지 본다
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-member-image]')?.textContent).not.toContain(
        '업로드가 끝난 뒤',
      );
    });
  });

  it('이미 붙어 있는 이미지를 미리보기와 함께 되살리고 그대로 저장한다', async () => {
    const value = { fileId: 'f9', altState: 'DESCRIBED', alt: '강', longDescription: '' } as const;
    const { read } = renderField(
      { initialValue: value },
      {
        'GET /api/member/uploads/images/f9/source': () => ({
          url: 'https://media.example.com/f9',
          expiresAt: '2026-01-01T00:00:00Z',
          name: 'old.jpg',
          width: 960,
          height: 640,
          sizeBytes: 2000,
        }),
      },
    );
    await screen.findByText(/old\.jpg/);
    expect(document.querySelector('img')?.getAttribute('src')).toBe('https://media.example.com/f9');
    expect(read()).toEqual({ image: value });
  });

  it('회원 업로드를 비활성화한 사이트에서는 안내하고 붙어 있던 이미지를 그대로 보낸다', async () => {
    const value = { fileId: 'f9', altState: 'DECORATIVE', alt: '', longDescription: '' } as const;
    const { read } = renderField(
      { initialValue: value },
      {
        'GET /api/member/uploads/usage': () => ({
          ...USAGE,
          enabled: false,
          slots: [],
          imageSlots: [],
        }),
      },
    );
    await screen.findByText('지금은 이 사이트에 이미지를 업로드할 수 없습니다.');
    expect(read()).toEqual({ image: value });
  });

  it('설명 없이 붙어 있던 이미지는 설명을 정해야 저장할 수 있다', async () => {
    const { read } = renderField({
      initialValue: { fileId: 'f9', altState: 'REQUESTED', alt: '', longDescription: '' },
    });
    await screen.findByRole('radio', { name: /장식용/ });
    expect(read()).toBeNull();
    fireEvent.click(screen.getByRole('radio', { name: /장식용/ }));
    expect(read()?.image?.fileId).toBe('f9');
  });

  it('단체의 범위를 지정하면 그 단체의 사용량을 조회하고 업로드에도 함께 보낸다', async () => {
    const upload = vi.fn(() => UPLOADED);
    renderField(
      { scope: 'club:12' },
      {
        'GET /api/member/uploads/usage': () => {
          throw new Error('본인의 사용량을 조회했습니다');
        },
        'GET /api/member/uploads/usage?scope=club%3A12': () => USAGE,
        'POST /api/member/uploads/images': upload,
      },
    );
    await pickButton();
    pick();
    await screen.findByRole('radio', { name: /장식용/ });
    expect((upload.mock.calls as unknown as [FormData][])[0]?.[0].get('scope')).toBe('club:12');
  });

  it('회원에게 허용하지 않은 슬롯이면 콘솔에 설정 이름을 알린다', async () => {
    const error = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    renderField({ slot: 'hero' });
    await waitFor(() => {
      expect(error).toHaveBeenCalledWith(expect.stringContaining('kasl.member.upload.slots'));
    });
  });
});
