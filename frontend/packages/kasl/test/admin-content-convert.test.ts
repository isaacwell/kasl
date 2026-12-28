import { describe, expect, it, vi } from 'vitest';
import {
  EMPTY_IMAGE_FIELD,
  type EditorSnapshot,
  type ImageFieldValue,
  bodyErrorFromApi,
  createEditorServices,
  describeBodyError,
  descriptionRequiredCount,
  imageFieldProblem,
  instantToKst,
  isDescriptionRequired,
  kstToEpochMs,
  kstToInstant,
  listUrl,
  loadImageFieldValue,
  toAttachmentFileIds,
  toAttachments,
  toBodyRequest,
  toEditorDocument,
  toFocalChoice,
  toFocalCoordinates,
  toImageFieldValue,
  toImageRequest,
  toKnownStatus,
  trashUrl,
} from '../src/admin/index.ts';
import { ApiError, CSRF_COOKIE, createApiClient } from '../src/api/index.ts';
import { kaslEditorI18n } from '../src/editor/messages/index.ts';

const validation = (errors: { field: string; message: string }[]) =>
  new ApiError('validation', 400, { code: 'validation', errors });

describe('본문 변환', () => {
  const snapshot: EditorSnapshot = {
    html: '<p>안내</p><img data-kasl-file="f1"><img data-kasl-file="f2"><img data-kasl-file="f3">',
    images: [
      {
        fileId: 'f1',
        altState: 'DESCRIBED',
        alt: '행사 포스터',
        longDescription: '일시: 12월 1일',
      },
      { fileId: 'f2', altState: 'DECORATIVE', alt: '남은 글', longDescription: '' },
      { fileId: 'f3', altState: 'REQUESTED', alt: '', longDescription: '' },
    ],
    issues: [],
    canSave: true,
    hasRequestedImages: true,
  };

  it('스냅숏을 저장 요청으로 바꾼다: 저장본과 이미지 설명만 담고, 대체 텍스트는 입력한 상태일 때만 보낸다', () => {
    expect(toBodyRequest(snapshot)).toEqual({
      html: snapshot.html,
      images: [
        {
          fileId: 'f1',
          altState: 'DESCRIBED',
          alt: '행사 포스터',
          longDescription: '일시: 12월 1일',
        },
        { fileId: 'f2', altState: 'DECORATIVE', alt: '', longDescription: '' },
        { fileId: 'f3', altState: 'REQUESTED', alt: '', longDescription: '' },
      ],
    });
  });

  it('서버가 준 본문으로 에디터에 넣을 값을 만든다. 상태를 정하지 않은 이미지는 목록에 없다', () => {
    const view = {
      html: '<img data-kasl-file="f1"><img data-kasl-file="f9">',
      images: [
        {
          fileId: 'f1',
          altState: 'DESCRIBED' as const,
          alt: '포스터',
          longDescription: '',
          focalPoint: null,
        },
      ],
    };

    const document = toEditorDocument(view);

    // 에디터가 쓰는 값(설명)만 옮긴다. 기준점은 본문 이미지에서 쓰지 않는다
    expect(document).toEqual({
      html: view.html,
      images: [{ fileId: 'f1', altState: 'DESCRIBED', alt: '포스터', longDescription: '' }],
    });
    // 서버 응답의 배열을 그대로 쥐지 않는다
    expect(document.images).not.toBe(view.images);
    expect(toEditorDocument(null)).toEqual({ html: '', images: [] });
    expect(toEditorDocument(undefined)).toEqual({ html: '', images: [] });
  });

  it('저장본 → 요청 → 응답 → 에디터 값이 같은 내용이다', () => {
    const request = toBodyRequest(snapshot);
    const view = {
      html: request.html,
      images: (request.images ?? []).map((image) => ({
        fileId: image.fileId,
        altState: image.altState,
        alt: image.alt ?? '',
        longDescription: image.longDescription ?? '',
        focalPoint: null,
      })),
    };

    expect(toBodyRequest(toEditorDocument(view))).toEqual(request);
  });
});

describe('본문의 서버 오류', () => {
  const t = ((key: string) => key) as Parameters<typeof describeBodyError>[1];

  it('`<필드>.html`과 `<필드>.images`를 본문 오류로 읽고 어느 쪽인지에 맞는 안내를 붙인다', () => {
    const html = bodyErrorFromApi(
      validation([
        { field: 'title', message: '제목을 입력해 주세요.' },
        { field: 'body.html', message: '제목이 없는 표가 있습니다.' },
      ]),
    );
    const images = bodyErrorFromApi(
      validation([{ field: 'content.images', message: '대체 텍스트가 설명이 아닙니다.' }]),
      'content',
    );

    expect(html).toEqual({ part: 'html', message: '제목이 없는 표가 있습니다.' });
    expect(images).toEqual({ part: 'images', message: '대체 텍스트가 설명이 아닙니다.' });
    expect(describeBodyError(html ?? { part: 'images', message: '' }, t)).toBe(
      '제목이 없는 표가 있습니다. kasl.content.body.error.htmlGuide',
    );
    expect(describeBodyError(images ?? { part: 'html', message: '' }, t)).toBe(
      '대체 텍스트가 설명이 아닙니다. kasl.content.body.error.imagesGuide',
    );
  });

  it('이미지 하나의 설명이 너무 길면 몇 번째 이미지인지와 최대 길이를 알린다', () => {
    const error = bodyErrorFromApi(
      validation([
        { field: 'body.images[2].longDescription', message: '길이 오류' },
        { field: 'body.images[0].alt', message: '길이 오류' },
      ]),
    );

    expect(error?.part).toBe('images');
    const text = (locale: string) =>
      describeBodyError(error ?? { part: 'html', message: '' }, (key, ...args) =>
        kaslEditorI18n.t(locale, key, ...args),
      );
    expect(text('ko')).toContain(
      '본문의 1번째 이미지 설명이 너무 깁니다(최대 500자). 본문의 3번째 이미지 설명이 너무 깁니다(최대 5000자).',
    );
    expect(text('en')).toContain(
      'The description of image 1 in the body is too long (up to 500 characters).',
    );
  });

  it('이미지의 다른 칸이 틀렸으면 서버의 글을 이미지 쪽 오류로 보인다', () => {
    expect(
      bodyErrorFromApi(validation([{ field: 'body.images[1].altState', message: '골라 주세요.' }])),
    ).toEqual({ part: 'images', message: '골라 주세요.' });
  });

  it('본문 오류가 없거나 검증 오류가 아니면 null이다', () => {
    expect(bodyErrorFromApi(validation([{ field: 'title', message: 'x' }]))).toBeNull();
    expect(
      bodyErrorFromApi(validation([{ field: 'body.html', message: 'x' }]), 'other'),
    ).toBeNull();
    expect(bodyErrorFromApi(new ApiError('conflict', 409, { code: 'conflict' }))).toBeNull();
    expect(bodyErrorFromApi(new Error('x'))).toBeNull();
  });

  it('409 description-required를 가려내고, 서버가 실어 준 수(imageCount)를 읽는다', () => {
    const plain = new ApiError('conflict', 409, {
      code: 'description-required',
      detail: '설명이 필요한 이미지가 2개 있어 공개할 수 없습니다.',
    });
    const counted = new ApiError('conflict', 409, {
      code: 'description-required',
      imageCount: 2,
    });
    const conflict = new ApiError('conflict', 409, { code: 'conflict' });

    expect(isDescriptionRequired(plain)).toBe(true);
    expect(isDescriptionRequired(conflict)).toBe(false);
    expect(descriptionRequiredCount(plain)).toBeNull();
    expect(descriptionRequiredCount(counted)).toBe(2);
  });
});

describe('에디터 서비스', () => {
  it('이미지 주소, 이미지 올리기(슬롯), 동영상 출처를 실제 API에 잇는다', async () => {
    const calls: { url: string; method: string; body: unknown }[] = [];
    const fetchMock = vi.fn<typeof fetch>((input, init) => {
      const url = input instanceof Request ? input.url : input.toString();
      calls.push({ url, method: init?.method ?? 'GET', body: init?.body });
      const body = url.endsWith('/preview-url')
        ? {
            url: 'https://media.test/f1?sig=1',
            expiresAt: '2026-11-27T03:10:00Z',
            name: 'poster.jpg',
            width: 1200,
            height: 800,
          }
        : url.endsWith('/video-providers')
          ? [{ id: 'youtube', label: 'YouTube', urlPatterns: ['v=([\\w-]+)'] }]
          : { fileId: 'f2', name: 'a.png', width: 10, height: 10, sizeBytes: 3, small: false };
      return Promise.resolve(
        new Response(JSON.stringify(body), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        }),
      );
    });
    const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });
    const services = createEditorServices(client, { slot: 'card' });
    const signal = new AbortController().signal;

    const source = await services.getImageSource('f1', signal);
    const providers = await services.listVideoProviders();
    const uploaded = await services.uploadImage(new File(['x'], 'a.png', { type: 'image/png' }), {
      signal,
    });

    expect(source).toEqual({
      url: 'https://media.test/f1?sig=1',
      expiresAt: Date.parse('2026-11-27T03:10:00Z'),
      name: 'poster.jpg',
      width: 1200,
      height: 800,
    });
    expect(providers).toEqual([{ id: 'youtube', label: 'YouTube', urlPatterns: ['v=([\\w-]+)'] }]);
    expect(uploaded.fileId).toBe('f2');
    expect(calls.map((call) => `${call.method} ${call.url}`)).toEqual([
      'GET /api/admin/files/f1/preview-url',
      'GET /api/admin/editor/video-providers',
      'POST /api/admin/files/images',
    ]);
    expect((calls[2]?.body as FormData).get('slot')).toBe('card');
  });
});

describe('첨부 파일 변환', () => {
  it('서버 목록 ↔ 칸의 값 ↔ attachmentFileIds. 목록의 순서가 첨부의 순서다', () => {
    const server = [
      { fileId: 'd2', name: '안내문.hwp', sizeBytes: 2048 },
      { fileId: 'd1', name: '신청서.pdf', sizeBytes: 1024 },
    ];

    const value = toAttachments(server);

    expect(value).toEqual(server);
    expect(toAttachmentFileIds(value)).toEqual(['d2', 'd1']);
    expect(toAttachmentFileIds([])).toEqual([]);
  });
});

describe('이미지 자리 변환', () => {
  const view = {
    fileId: 'f1',
    altState: 'DESCRIBED' as const,
    alt: '교회 전경',
    longDescription: '',
    focalPoint: null,
  };
  const preview = {
    url: 'https://media.test/f1?sig=1',
    expiresAt: '2026-11-27T03:10:00Z',
    name: 'church.jpg',
    width: 1600,
    height: 900,
    sizeBytes: 0,
    readOnly: false,
  };

  it('서버가 준 설명과 미리보기 주소로 칸의 값을 되살린다', () => {
    expect(toImageFieldValue(view, preview)).toEqual({
      image: {
        fileId: 'f1',
        name: 'church.jpg',
        width: 1600,
        height: 900,
        sizeBytes: 0,
        previewUrl: 'https://media.test/f1?sig=1',
        previewExpiresAt: '2026-11-27T03:10:00Z',
      },
      description: { altState: 'DESCRIBED', alt: '교회 전경', longDescription: '' },
      focalPoint: 'center',
    });
    expect(toImageFieldValue(null)).toBe(EMPTY_IMAGE_FIELD);
  });

  it('미리보기 주소를 그 폭으로 받아 되살리고, 받지 못해도 설명은 되살린다', async () => {
    const previewUrl = vi.fn(() => Promise.resolve(preview));
    const failing = vi.fn(() => Promise.reject(new Error('gone')));

    const loaded = await loadImageFieldValue({ previewUrl }, view, 320);
    const withoutPreview = await loadImageFieldValue({ previewUrl: failing }, view);
    const none = await loadImageFieldValue({ previewUrl }, null);

    expect(previewUrl).toHaveBeenCalledExactlyOnceWith('f1', 320, undefined);
    expect(loaded.image?.previewUrl).toBe('https://media.test/f1?sig=1');
    expect(withoutPreview.image).toEqual({
      fileId: 'f1',
      name: '',
      width: 0,
      height: 0,
      sizeBytes: 0,
    });
    expect(withoutPreview.description.alt).toBe('교회 전경');
    expect(none).toBe(EMPTY_IMAGE_FIELD);
  });

  it('칸의 값을 요청으로 바꾼다. 이미지가 없으면 null(이미지를 뗀다)', () => {
    const value = toImageFieldValue(view, preview);
    const decorative: ImageFieldValue = {
      ...value,
      description: { altState: 'DECORATIVE', alt: '남은 글', longDescription: '' },
    };

    expect(toImageRequest(value)).toEqual({
      fileId: 'f1',
      altState: 'DESCRIBED',
      alt: '교회 전경',
      longDescription: '',
    });
    expect(toImageRequest(decorative)?.alt).toBe('');
    expect(toImageRequest(EMPTY_IMAGE_FIELD)).toBeNull();
  });

  it('미리보기 응답의 용량과 서버의 기준점을 되살린다(가장 가까운 선택지로)', () => {
    const value = toImageFieldValue(
      { ...view, focalPoint: { x: 0.52, y: 0.1 } },
      { ...preview, sizeBytes: 34_567 },
    );

    expect(value.image?.sizeBytes).toBe(34_567);
    expect(value.focalPoint).toBe('top');
    expect(toFocalChoice(null)).toBe('center');
    expect(toFocalChoice({ x: 0.95, y: 0.5 })).toBe('right');
    expect(toFocalCoordinates('left')).toEqual({ x: 0, y: 0.5 });
  });

  it('기준점은 고르는 칸이 있을 때만 보낸다: 보내지 않으면 서버의 값이 그대로 남는다', () => {
    const value: ImageFieldValue = { ...toImageFieldValue(view, preview), focalPoint: 'bottom' };

    expect(toImageRequest(value)).not.toHaveProperty('focalPoint');
    expect(toImageRequest(value, { focalPoint: true })?.focalPoint).toEqual({ x: 0.5, y: 1 });
    // 가운데는 "기준점 없음"과 같은 값이다
    expect(
      toImageRequest({ ...value, focalPoint: 'center' }, { focalPoint: true })?.focalPoint,
    ).toEqual({ x: 0.5, y: 0.5 });
  });

  it('설명 상태를 고르지 않았거나 설명이 아닌 값은 문제로 알리고, 고르지 않은 채로는 요청을 만들지 않는다', () => {
    const value = toImageFieldValue(view, preview);
    const undecided: ImageFieldValue = {
      ...value,
      description: { altState: null, alt: '', longDescription: '' },
    };
    const fileName: ImageFieldValue = {
      ...value,
      description: { altState: 'DESCRIBED', alt: 'church.jpg', longDescription: '' },
    };

    expect(imageFieldProblem(value)).toBeUndefined();
    expect(imageFieldProblem(EMPTY_IMAGE_FIELD)).toBeUndefined();
    expect(imageFieldProblem(undecided)).toBe('kasl.altFields.error.missingState');
    expect(imageFieldProblem(fileName)).toBe('kasl.altFields.error.fileName');
    expect(() => toImageRequest(undecided)).toThrow();
  });
});

describe('KST 변환', () => {
  it('KST의 날짜와 시각을 UTC 시각으로 바꾼다 (UTC+9 고정)', () => {
    expect(kstToInstant('2026-11-27', '09:30')).toBe('2026-11-27T00:30:00.000Z');
    expect(kstToInstant('2026-11-27', '09:30:00')).toBe('2026-11-27T00:30:00.000Z');
    expect(kstToEpochMs('2026-11-27', '09:30')).toBe(Date.parse('2026-11-27T00:30:00Z'));
  });

  it('자정과 그 앞뒤: 날짜가 하루 앞의 UTC가 된다', () => {
    expect(kstToInstant('2026-11-27', '00:00')).toBe('2026-11-26T15:00:00.000Z');
    expect(kstToInstant('2026-11-27', '08:59')).toBe('2026-11-26T23:59:00.000Z');
    expect(kstToInstant('2026-11-27', '23:59')).toBe('2026-11-27T14:59:00.000Z');
  });

  it('월말, 연말, 윤년', () => {
    expect(kstToInstant('2026-12-01', '00:00')).toBe('2026-11-30T15:00:00.000Z');
    expect(kstToInstant('2027-01-01', '00:00')).toBe('2026-12-31T15:00:00.000Z');
    expect(kstToInstant('2028-02-29', '12:00')).toBe('2028-02-29T03:00:00.000Z');
    expect(kstToInstant('2028-03-01', '08:00')).toBe('2028-02-29T23:00:00.000Z');
    // 2027년은 윤년이 아니다
    expect(kstToInstant('2027-02-29', '12:00')).toBeNull();
    expect(kstToInstant('2100-02-29', '12:00')).toBeNull();
  });

  it('형식이 틀렸거나 없는 날짜·시각은 null이다', () => {
    expect(kstToInstant('', '09:00')).toBeNull();
    expect(kstToInstant('2026-11-27', '')).toBeNull();
    expect(kstToInstant('2026-13-01', '09:00')).toBeNull();
    expect(kstToInstant('2026-11-31', '09:00')).toBeNull();
    expect(kstToInstant('2026-11-27', '24:00')).toBeNull();
    expect(kstToInstant('2026-11-27', '09:60')).toBeNull();
    expect(kstToInstant('27/11/2026', '9am')).toBeNull();
  });

  it('시각을 KST의 날짜와 시각으로 되돌린다', () => {
    expect(instantToKst('2026-11-26T15:00:00Z')).toEqual({ date: '2026-11-27', time: '00:00' });
    expect(instantToKst('2026-12-31T15:30:00Z')).toEqual({ date: '2027-01-01', time: '00:30' });
    expect(instantToKst(Date.parse('2028-02-29T14:59:59Z'))).toEqual({
      date: '2028-02-29',
      time: '23:59',
    });
    const round = instantToKst('2026-11-27T00:30:00.000Z');
    expect(kstToInstant(round.date, round.time)).toBe('2026-11-27T00:30:00.000Z');
  });

  it('브라우저의 시간대가 달라도 결과가 같다', () => {
    // 이 계산은 Date의 지역 시간 함수를 쓰지 않는다. 지역 시간 함수가 엉뚱한 값을 내도 결과가 같아야 한다
    const local = [
      vi.spyOn(Date.prototype, 'getTimezoneOffset').mockReturnValue(480),
      vi.spyOn(Date.prototype, 'getHours').mockReturnValue(3),
      vi.spyOn(Date.prototype, 'getDate').mockReturnValue(1),
      vi.spyOn(Date.prototype, 'getMonth').mockReturnValue(0),
      vi.spyOn(Date.prototype, 'getFullYear').mockReturnValue(1999),
    ];

    expect(kstToInstant('2026-11-27', '00:00')).toBe('2026-11-26T15:00:00.000Z');
    expect(instantToKst('2026-11-26T15:00:00Z')).toEqual({ date: '2026-11-27', time: '00:00' });
    for (const spy of local) expect(spy).not.toHaveBeenCalled();
  });
});

describe('목록 주소', () => {
  it('쪽, 크기, 검색어, 그 밖의 쿼리로 주소를 만든다. 빈 값은 붙이지 않는다', () => {
    expect(listUrl('/api/admin/notices', { page: 1 })).toBe('/api/admin/notices?page=1&size=20');
    expect(listUrl('/api/admin/notices', { page: 3, size: 50, q: '예배 안내' })).toBe(
      '/api/admin/notices?page=3&size=50&q=%EC%98%88%EB%B0%B0+%EC%95%88%EB%82%B4',
    );
    expect(trashUrl('', 1, 20)).toBe('/api/admin/trash?page=1&size=20');
    expect(trashUrl('notice', 2, 20)).toBe('/api/admin/trash?page=2&size=20&type=notice');
  });

  it('공개 상태를 상태 표시의 이름으로 바꾼다', () => {
    expect(
      (['DRAFT', 'SCHEDULED', 'PUBLISHED', 'HIDDEN'] as const).map((status) =>
        toKnownStatus(status),
      ),
    ).toEqual(['draft', 'scheduled', 'published', 'hidden']);
  });
});
