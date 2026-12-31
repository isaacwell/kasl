import { describe, expect, it, vi } from 'vitest';
import { createFileApi, toSlotInfo, uploadErrorFromApi } from '../src/admin/index.ts';
import { UploadError } from '../src/editor/upload/types.ts';
import { ApiError, CSRF_COOKIE, createApiClient } from '../src/api/index.ts';

const json = (status: number, body: unknown, problem = false) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': problem ? 'application/problem+json' : 'application/json' },
  });

function createServer(respond: (url: string, init: RequestInit) => Response) {
  const calls: { url: string; init: RequestInit }[] = [];
  const fetchMock = vi.fn<typeof fetch>((input, init = {}) => {
    const url = input instanceof Request ? input.url : input.toString();
    calls.push({ url, init });
    return Promise.resolve(respond(url, init));
  });
  const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });
  return { api: createFileApi(client), calls };
}

const context = () => ({ signal: new AbortController().signal, onProgress: vi.fn() });
const png = () => new File(['x'], 'photo.png', { type: 'image/png' });

describe('uploadErrorFromApi', () => {
  const failure = (status: number, code?: string) =>
    new ApiError('client', status, code === undefined ? {} : { code, detail: 'server text' });

  it('서버의 거부 사유(code)를 그대로 올리기 오류로 바꾼다', () => {
    for (const code of [
      'unsupported',
      'overLimit',
      'tooLarge',
      'interlaced',
      'tooTall',
      'blocked',
      'unscannable',
      'macro',
      'scanUnavailable',
      'failed',
    ]) {
      const mapped = uploadErrorFromApi(failure(422, code), 'image');

      expect(mapped).toBeInstanceOf(UploadError);
      expect((mapped as UploadError).code).toBe(code);
    }
  });

  it('413의 code: 이미지는 overLimit, 문서는 tooLarge. code가 없으면(앞단이 막음) 종류로 정한다', () => {
    expect((uploadErrorFromApi(failure(413, 'overLimit'), 'image') as UploadError).code).toBe(
      'overLimit',
    );
    expect((uploadErrorFromApi(failure(413, 'tooLarge'), 'document') as UploadError).code).toBe(
      'tooLarge',
    );
    expect((uploadErrorFromApi(failure(413), 'image') as UploadError).code).toBe('overLimit');
    expect((uploadErrorFromApi(failure(413), 'document') as UploadError).code).toBe('tooLarge');
  });

  it('올리기 거부가 아닌 실패(없는 슬롯 400 validation, 세션 종료)는 바꾸지 않는다', () => {
    const validation = failure(400, 'validation');
    const cause = new Error('boom');

    expect(uploadErrorFromApi(validation, 'image')).toBe(validation);
    expect(uploadErrorFromApi(cause, 'image')).toBe(cause);
  });
});

describe('createFileApi', () => {
  const uploaded = {
    fileId: 'f_1',
    name: 'photo.png',
    width: 1440,
    height: 960,
    sizeBytes: 1234,
    previewUrl: '/files/preview/f_1?sig=abc',
    previewExpiresAt: '2026-11-27T10:00:00Z',
    small: false,
  };

  it('uploadImage: 멀티파트로 file, slot, defaultAlt를 보내고 201의 내용을 돌려준다', async () => {
    const { api, calls } = createServer(() => json(201, uploaded));
    const upload = context();

    const result = await api.uploadImage('content', '행사 사진')(png(), upload);

    expect(result).toEqual(uploaded);
    expect(upload.onProgress).toHaveBeenCalledWith(1);
    const [call] = calls;
    expect(call?.url).toBe('/api/admin/files/images');
    expect(call?.init.method).toBe('POST');
    const form = call?.init.body as FormData;
    expect(form.get('slot')).toBe('content');
    expect(form.get('defaultAlt')).toBe('행사 사진');
    expect((form.get('file') as File).name).toBe('photo.png');
    // 경계가 들어간 Content-Type은 브라우저가 정한다
    expect(new Headers(call?.init.headers).has('Content-Type')).toBe(false);
  });

  it('uploadImage: 기본 대체 텍스트가 없으면 보내지 않는다', async () => {
    const { api, calls } = createServer(() => json(201, uploaded));

    await api.uploadImage('content')(png(), context());

    expect((calls[0]?.init.body as FormData).has('defaultAlt')).toBe(false);
  });

  it('uploadImage: 서버가 거부하면 그 사유의 UploadError를 던진다', async () => {
    const { api } = createServer(() =>
      json(422, { status: 422, code: 'tooTall', detail: '세로가 너무 깁니다.' }, true),
    );

    await expect(api.uploadImage('content')(png(), context())).rejects.toMatchObject({
      name: 'UploadError',
      code: 'tooTall',
    });
  });

  it('uploadDocument: 한도를 넘으면(413 tooLarge) tooLarge로 던진다', async () => {
    const { api, calls } = createServer(() => json(413, { status: 413, code: 'tooLarge' }, true));
    const file = new File(['x'], 'plan.pdf', { type: 'application/pdf' });

    await expect(api.uploadDocument(file, context())).rejects.toMatchObject({ code: 'tooLarge' });
    expect(calls[0]?.url).toBe('/api/admin/files/documents');
  });

  it('uploadDocumentFor: 글의 종류와 자리를 함께 보낸다. uploadDocument는 보내지 않는다', async () => {
    const { api, calls } = createServer(() =>
      json(201, { fileId: 'f_2', name: 'a.zip', sizeBytes: 1 }),
    );
    const file = new File(['x'], 'a.zip');

    await api.uploadDocumentFor({ ownerType: 'notice', role: 'form' })(file, context());
    await api.uploadDocument(file, context());

    const sent = calls.map(({ init }) => {
      const form = init.body as FormData;
      return [form.get('ownerType'), form.get('role')];
    });
    expect(sent).toEqual([
      ['notice', 'form'],
      [null, null],
    ]);
  });

  it('imageSource: 미리보기 주소를 받아 만료 시각을 epoch ms로 바꾼다. 없는 크기는 뺀다', async () => {
    const { api, calls } = createServer(() =>
      json(200, {
        url: '/files/preview/f_1?sig=abc',
        expiresAt: '2026-11-27T10:00:00Z',
        name: 'photo.png',
        width: 1440,
        height: null,
      }),
    );

    const source = await api.imageSource('f_1', new AbortController().signal);

    expect(calls[0]?.url).toBe('/api/admin/files/f_1/preview-url');
    expect(source).toEqual({
      url: '/files/preview/f_1?sig=abc',
      expiresAt: Date.parse('2026-11-27T10:00:00Z'),
      name: 'photo.png',
      width: 1440,
    });
  });

  it('previewUrl: 폭을 주면 쿼리로 보낸다', async () => {
    const { api, calls } = createServer(() => json(200, {}));

    await api.previewUrl('f_1', 480);

    expect(calls[0]?.url).toBe('/api/admin/files/f_1/preview-url?width=480');
  });

  it('toSlotInfo: 서버의 슬롯에서 올리기 부품이 쓰는 값만 옮기고 null은 뺀다', () => {
    const slot = {
      name: 'portrait',
      rule: 'fixed',
      aspect: '3:4',
      aspectMin: null,
      aspectMax: null,
      displayWidth: 320,
      recommendedWidth: 640,
      storeWidth: 960,
      storeHeight: 1280,
      maxHeight: null,
      format: 'webp',
      variants: [480],
    };

    expect(toSlotInfo(slot)).toEqual({
      name: 'portrait',
      displayWidth: 320,
      storeWidth: 960,
      aspect: '3:4',
    });
    expect(toSlotInfo({ ...slot, aspect: null, maxHeight: 4000 })).toEqual({
      name: 'portrait',
      displayWidth: 320,
      storeWidth: 960,
      maxHeight: 4000,
    });
  });
});
