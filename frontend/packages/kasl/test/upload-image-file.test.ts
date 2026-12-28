import { describe, expect, it, vi } from 'vitest';
import {
  CANVAS_SAFE_PIXELS,
  DEFAULT_IMAGE_LIMITS,
  type DecodedImage,
  type ImageCodec,
  ImageConvertError,
  type ImageHeader,
  convertImage,
  fitSize,
  outputTypeFor,
  precheckImage,
  recommendedWidth,
  readImageHeader,
  shrinkImage,
  sniffImage,
  storedHeight,
} from '../src/editor/upload/image-file.ts';
import type { ImageSlotInfo } from '../src/editor/upload/types.ts';
import {
  fileOf,
  gifBytes,
  heicBytes,
  jpegBytes,
  pngBytes,
  turnedJpegBytes,
  webpBytes,
  webpLossyBytes,
} from './upload-fixtures.ts';

const CONTENT: ImageSlotInfo = {
  name: 'content',
  displayWidth: 760,
  storeWidth: 1520,
  maxHeight: 4096,
};
const HERO: ImageSlotInfo = { name: 'hero', displayWidth: 1280, storeWidth: 2560, aspect: '16:9' };

function header(patch: Partial<ImageHeader>): ImageHeader {
  return {
    format: 'jpeg',
    width: 2000,
    height: 1000,
    progressive: false,
    interlaced: false,
    animated: false,
    alpha: false,
    ...patch,
  };
}

/** canvas 대신 쓰는 가짜 변환기. 요청받은 크기와 형식을 적어 둔다 */
function fakeCodec(source: { width: number; height: number }, outputBytes = 1000) {
  const close = vi.fn();
  const encode = vi.fn<ImageCodec['encode']>((_image, _width, _height, type) =>
    Promise.resolve(new Blob([new Uint8Array(outputBytes)], { type })),
  );
  const codec: ImageCodec = {
    decode: () =>
      Promise.resolve<DecodedImage>({ ...source, source: {} as CanvasImageSource, close }),
    encode,
  };
  return { codec, encode, close };
}

describe('sniffImage: 매직 바이트로 형식과 머리 정보를 읽는다', () => {
  it('일반 JPEG: 앞의 APP 구간을 건너뛰고 SOF0에서 가로·세로를 읽는다', () => {
    expect(sniffImage(jpegBytes(4000, 3000))).toMatchObject({
      format: 'jpeg',
      width: 4000,
      height: 3000,
      progressive: false,
    });
  });

  it('점진적 JPEG: SOF2면 progressive다', () => {
    expect(sniffImage(jpegBytes(4000, 3000, true))).toMatchObject({
      format: 'jpeg',
      width: 4000,
      progressive: true,
    });
  });

  it('SOF가 읽은 범위에 없으면 가로·세로는 null이다(서버에 맡긴다)', () => {
    const cut = jpegBytes(4000, 3000).slice(0, 20);

    expect(sniffImage(cut)).toMatchObject({ format: 'jpeg', width: null, height: null });
  });

  it.each([
    ['II', 6],
    ['MM', 8],
  ] as const)(
    'EXIF 방향(%s, %i)으로 눕혀 저장한 JPEG는 보이는 가로·세로로 읽어, 가로로 긴 사진을 세로가 길다고 거부하지 않는다',
    (order, orientation) => {
      const wide = sniffImage(turnedJpegBytes(3000, 9000, order, orientation));

      expect(wide).toMatchObject({ width: 9000, height: 3000 });
      expect(precheckImage(wide, 1, CONTENT).kind).toBe('ok');
    },
  );

  it('눕혀 저장해 세로로 길게 보이는 JPEG는 세로 상한으로 거부하고, 방향 값이 1이면 그대로 읽는다', () => {
    const tall = sniffImage(turnedJpegBytes(9000, 3000, 'MM', 6));

    expect(precheckImage(tall, 1, CONTENT).kind).toBe('tooTall');
    expect(sniffImage(turnedJpegBytes(9000, 3000, 'II', 1))).toMatchObject({
      width: 9000,
      height: 3000,
    });
  });

  it('PNG: IHDR의 가로·세로와 인터레이스 여부', () => {
    expect(sniffImage(pngBytes(800, 600))).toMatchObject({
      format: 'png',
      width: 800,
      height: 600,
      interlaced: false,
    });
    expect(sniffImage(pngBytes(800, 600, true)).interlaced).toBe(true);
  });

  it('GIF: 장면이 하나면 움직이지 않고, 둘 이상이면 움직이는 이미지다', () => {
    expect(sniffImage(gifBytes(320, 240, 1))).toMatchObject({
      format: 'gif',
      width: 320,
      height: 240,
      animated: false,
    });
    expect(sniffImage(gifBytes(320, 240, 3)).animated).toBe(true);
  });

  it('WebP(VP8X): 가로·세로, 투명도, 움직임 표시', () => {
    expect(sniffImage(webpBytes(1024, 768, { alpha: true, animated: true }))).toMatchObject({
      format: 'webp',
      width: 1024,
      height: 768,
      alpha: true,
      animated: true,
    });
  });

  it('WebP(손실 VP8): 가로·세로', () => {
    expect(sniffImage(webpLossyBytes(640, 480))).toMatchObject({
      format: 'webp',
      width: 640,
      height: 480,
      alpha: false,
    });
  });

  it('HEIC: 주 상표나 호환 상표에 heic 계열이 있으면 heic다', () => {
    expect(sniffImage(heicBytes('heic')).format).toBe('heic');
    expect(sniffImage(heicBytes('mif1')).format).toBe('heic');
  });

  it('그 밖의 것(SVG, 빈 파일, 확장자만 바꾼 글)은 unknown이다', () => {
    const svg = new TextEncoder().encode('<svg xmlns="http://www.w3.org/2000/svg"/>');

    expect(sniffImage(svg).format).toBe('unknown');
    expect(sniffImage(new Uint8Array()).format).toBe('unknown');
  });

  it('readImageHeader: 파일에서 머리를 읽는다', async () => {
    const file = fileOf(pngBytes(123, 45), 'a.png');

    await expect(readImageHeader(file)).resolves.toMatchObject({ format: 'png', width: 123 });
  });
});

describe('precheckImage: 올리기 전에 미리 보는 검사', () => {
  it('한도 안의 JPEG는 통과하고 변환하지 않는다', () => {
    expect(precheckImage(header({}), 1_000_000, CONTENT)).toEqual({
      kind: 'ok',
      convert: false,
      animated: false,
      small: false,
    });
  });

  it('용량이 25MB를 넘으면 한도 초과(bytes)다', () => {
    expect(precheckImage(header({}), 25 * 1024 * 1024 + 1, CONTENT)).toEqual({
      kind: 'overLimit',
      reason: 'bytes',
    });
  });

  it('일반 JPEG는 5,000만 화소까지 받는다(휴대폰 원본 4,800만 화소 통과)', () => {
    const phone = header({ width: 8000, height: 6000 });
    const over = header({ width: 10_000, height: 5001 });

    expect(precheckImage(phone, 1, HERO).kind).toBe('ok');
    expect(precheckImage(over, 1, HERO)).toEqual({ kind: 'overLimit', reason: 'pixels' });
  });

  it('점진적 JPEG는 1,600만 화소까지만 받는다', () => {
    const image = header({ width: 6000, height: 4000, progressive: true });

    expect(precheckImage(image, 1, HERO)).toEqual({
      kind: 'overLimit',
      reason: 'progressivePixels',
    });
  });

  it('PNG는 1,600만 화소까지, 인터레이스 PNG는 크기와 관계없이 거부한다', () => {
    const big = header({ format: 'png', width: 5000, height: 4000 });
    const interlaced = header({ format: 'png', width: 100, height: 100, interlaced: true });

    expect(precheckImage(big, 1, HERO)).toEqual({ kind: 'overLimit', reason: 'pixels' });
    expect(precheckImage(interlaced, 1, HERO)).toEqual({ kind: 'interlaced' });
  });

  it('HEIC와 알 수 없는 형식은 거부한다', () => {
    expect(precheckImage(header({ format: 'heic' }), 1, HERO)).toEqual({ kind: 'heic' });
    expect(precheckImage(header({ format: 'unknown' }), 1, HERO)).toEqual({ kind: 'unsupported' });
  });

  it('세로 상한은 보관 최대 폭으로 줄인 뒤의 세로로 본다', () => {
    // 3040×9000은 1520×4500으로 저장된다 → 4096 초과
    const tall = header({ width: 3040, height: 9000 });
    // 휴대폰 세로 사진 3000×4000은 1520×2027로 저장된다 → 통과
    const portrait = header({ width: 3000, height: 4000 });

    expect(precheckImage(tall, 1, CONTENT)).toEqual({
      kind: 'tooTall',
      storedHeight: 4500,
      maxHeight: 4096,
    });
    expect(precheckImage(portrait, 1, CONTENT).kind).toBe('ok');
    expect(storedHeight(1000, 5000, 1520)).toBe(5000);
  });

  it('WebP와 GIF는 변환 대상이고, 움직이는 것은 첫 장면만 남는다고 표시한다', () => {
    const gif = header({ format: 'gif', animated: true });

    expect(precheckImage(gif, 1, HERO)).toMatchObject({
      kind: 'ok',
      convert: true,
      animated: true,
    });
    expect(precheckImage(header({ format: 'webp' }), 1, HERO)).toMatchObject({ convert: true });
  });

  it('안내하는 권장 폭보다 1px이라도 좁으면 경고하고, 권장 폭이면 경고하지 않는다', () => {
    const smallAt = (width: number) =>
      precheckImage(header({ width, height: 300 }), 1, CONTENT) as { small: boolean };

    expect(recommendedWidth(CONTENT)).toBe(1520);
    expect(smallAt(1519).small).toBe(true);
    expect(smallAt(1520).small).toBe(false);
  });

  it('최대 표시 폭보다 좁으면 경고 표시(small)만 하고 통과시킨다', () => {
    expect(precheckImage(header({ width: 500, height: 300 }), 1, CONTENT)).toMatchObject({
      kind: 'ok',
      small: true,
    });
  });

  it('가로·세로를 읽지 못한 파일은 통과시킨다(서버가 판단한다)', () => {
    expect(precheckImage(header({ width: null, height: null }), 1, CONTENT).kind).toBe('ok');
  });
});

describe('변환과 줄이기', () => {
  it('결과 형식: 사진(JPEG, 투명도 없는 WebP)은 JPEG, 그림(PNG, GIF, 투명 WebP)은 PNG', () => {
    expect(outputTypeFor(header({ format: 'jpeg' }))).toBe('image/jpeg');
    expect(outputTypeFor(header({ format: 'webp' }))).toBe('image/jpeg');
    expect(outputTypeFor(header({ format: 'webp', alpha: true }))).toBe('image/png');
    expect(outputTypeFor(header({ format: 'gif' }))).toBe('image/png');
    expect(outputTypeFor(header({ format: 'png' }))).toBe('image/png');
  });

  it('fitSize: 폭과 화소 한도 안으로 비율을 지켜 줄이고, 작은 것은 키우지 않는다', () => {
    expect(fitSize(8000, 6000, 2560, 16_000_000)).toEqual({ width: 2560, height: 1920 });
    expect(fitSize(1000, 20_000, 1520, 16_000_000)).toEqual({ width: 894, height: 17_888 });
    expect(fitSize(800, 600, 2560, 16_000_000)).toEqual({ width: 800, height: 600 });
  });

  it('convertImage: WebP를 같은 크기의 JPEG 파일로 바꾸고 이름의 확장자를 고친다', async () => {
    const { codec, encode, close } = fakeCodec({ width: 1024, height: 768 });
    const file = fileOf(webpBytes(1024, 768), '행사 사진.webp', 'image/webp');

    const result = await convertImage(file, header({ format: 'webp' }), codec);

    expect(result.name).toBe('행사 사진.jpg');
    expect(result.type).toBe('image/jpeg');
    expect(encode).toHaveBeenCalledWith(expect.anything(), 1024, 768, 'image/jpeg');
    expect(close).toHaveBeenCalledOnce();
  });

  it('convertImage: canvas 한도(1,600만 화소)를 넘는 원본은 그 안으로 줄여 그린다', async () => {
    const { codec, encode } = fakeCodec({ width: 8000, height: 4000 });

    await convertImage(fileOf(gifBytes(8000, 4000), 'a.gif'), header({ format: 'gif' }), codec);

    const [, width, height] = encode.mock.calls[0]!;
    expect(width * height).toBeLessThanOrEqual(CANVAS_SAFE_PIXELS);
  });

  it('shrinkImage: 보관 최대 폭으로 줄여 다시 인코딩한다', async () => {
    const { codec, encode } = fakeCodec({ width: 10_000, height: 8000 });
    const file = fileOf(jpegBytes(10_000, 8000), 'IMG_0042.JPG', 'image/jpeg');

    const result = await shrinkImage(file, header({}), HERO, DEFAULT_IMAGE_LIMITS, codec);

    expect(encode).toHaveBeenCalledWith(expect.anything(), 2560, 2048, 'image/jpeg');
    expect(result.name).toBe('IMG_0042.jpg');
  });

  it('shrinkImage: 줄인 뒤에도 용량 한도를 넘으면 실패다', async () => {
    const { codec } = fakeCodec({ width: 10_000, height: 8000 }, 2000);
    const limits = { ...DEFAULT_IMAGE_LIMITS, maxBytes: 1000 };

    await expect(
      shrinkImage(fileOf(jpegBytes(1, 1), 'a.jpg'), header({}), HERO, limits, codec),
    ).rejects.toBeInstanceOf(ImageConvertError);
  });

  it('디코딩이나 인코딩이 실패하면(iOS canvas 한도 등) ImageConvertError로 알린다', async () => {
    const broken: ImageCodec = {
      decode: () => Promise.reject(new Error('decode')),
      encode: () => Promise.reject(new Error('unused')),
    };
    const { codec: noEncode, close } = fakeCodec({ width: 10, height: 10 });
    noEncode.encode = () => Promise.reject(new Error('encode'));
    const file = fileOf(webpBytes(10, 10), 'a.webp');

    await expect(convertImage(file, header({ format: 'webp' }), broken)).rejects.toBeInstanceOf(
      ImageConvertError,
    );
    await expect(convertImage(file, header({ format: 'webp' }), noEncode)).rejects.toBeInstanceOf(
      ImageConvertError,
    );
    expect(close).toHaveBeenCalledOnce();
  });
});
