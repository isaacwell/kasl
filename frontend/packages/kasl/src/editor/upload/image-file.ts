import type { ImageSlotInfo } from './types.ts';

/*
 * 이미지 파일의 사전 검사와 브라우저 변환.
 * 모두 편의 기능이다. 최종 판단은 서버가 한다(매직 바이트, 헤더의 가로·세로와 부호화 방식).
 */

export type ImageFormat = 'jpeg' | 'png' | 'webp' | 'gif' | 'heic' | 'unknown';

/** 파일 머리에서 읽은 값. 읽지 못한 값은 null이고 그 판단은 서버에 맡긴다 */
export interface ImageHeader {
  format: ImageFormat;
  /** 보이는 방향의 가로·세로(JPEG는 EXIF 방향을 반영한다) */
  width: number | null;
  height: number | null;
  /** 점진적 JPEG (SOF2 계열). 통째로 메모리에 올라가 화소 한도가 낮다 */
  progressive: boolean;
  /** 인터레이스 PNG. 받지 않는다 */
  interlaced: boolean;
  /** 장면이 둘 이상인 GIF·WebP. 변환하면 첫 장면만 남는다 */
  animated: boolean;
  /** 투명도가 있을 수 있는지 (WebP의 알파 표시). 변환 형식을 고르는 데 쓴다 */
  alpha: boolean;
}

const EMPTY_HEADER: ImageHeader = {
  format: 'unknown',
  width: null,
  height: null,
  progressive: false,
  interlaced: false,
  animated: false,
  alpha: false,
};

const at = (bytes: Uint8Array, index: number): number => bytes[index] ?? 0;
const u16be = (bytes: Uint8Array, index: number) => (at(bytes, index) << 8) | at(bytes, index + 1);
const u16le = (bytes: Uint8Array, index: number) => at(bytes, index) | (at(bytes, index + 1) << 8);
const u24le = (bytes: Uint8Array, index: number) =>
  u16le(bytes, index) | (at(bytes, index + 2) << 16);
const u32be = (bytes: Uint8Array, index: number) =>
  u16be(bytes, index) * 0x1_00_00 + u16be(bytes, index + 2);

function ascii(bytes: Uint8Array, start: number, length: number): string {
  let text = '';
  for (let index = start; index < start + length && index < bytes.length; index += 1) {
    text += String.fromCharCode(at(bytes, index));
  }
  return text;
}

/**
 * EXIF(TIFF 구조)의 첫 목록에서 방향 값(1~8)을 찾는다. 없거나 이상하면 1이다. 서버의 머리 검사와 같은 규칙이다.
 * `start`는 "Exif\0\0" 뒤, `end`는 그 구간의 끝이다.
 */
function exifOrientation(bytes: Uint8Array, start: number, end: number): number {
  const order = ascii(bytes, start, 2);
  if (order !== 'II' && order !== 'MM') return 1;
  const u16 = order === 'II' ? u16le : u16be;
  const u32 = (index: number) =>
    order === 'II'
      ? u16le(bytes, index) + u16le(bytes, index + 2) * 0x1_00_00
      : u32be(bytes, index);
  if (u16(bytes, start + 2) !== 42) return 1;
  const directory = start + u32(start + 4);
  if (directory + 2 > end) return 1;
  const entries = u16(bytes, directory);
  for (let index = 0; index < entries; index += 1) {
    const entry = directory + 2 + 12 * index;
    if (entry + 12 > end) return 1;
    if (u16(bytes, entry) === 0x01_12) {
      const value = u16(bytes, entry + 8);
      const valid = u16(bytes, entry + 2) === 3 && u32(entry + 4) === 1;
      return valid && value >= 1 && value <= 8 ? value : 1;
    }
  }
  return 1;
}

function sniffJpeg(bytes: Uint8Array): ImageHeader {
  const header: ImageHeader = { ...EMPTY_HEADER, format: 'jpeg' };
  let offset = 2;
  let orientation: number | null = null;
  while (offset + 4 <= bytes.length) {
    if (at(bytes, offset) !== 0xff) break;
    const marker = at(bytes, offset + 1);
    // 채움 바이트(FF FF)와 길이가 없는 표식(RSTn, SOI, TEM)
    if (marker === 0xff) {
      offset += 1;
      continue;
    }
    if ((marker >= 0xd0 && marker <= 0xd8) || marker === 0x01) {
      offset += 2;
      continue;
    }
    // 압축 자료가 시작되면(SOS) 그 뒤에는 SOF가 없다
    if (marker === 0xda || marker === 0xd9) break;
    const isFrame = marker >= 0xc0 && marker <= 0xcf && ![0xc4, 0xc8, 0xcc].includes(marker);
    if (isFrame) {
      if (offset + 9 > bytes.length) break;
      const height = u16be(bytes, offset + 5);
      const width = u16be(bytes, offset + 7);
      // 5~8은 옆으로 눕혀 저장한 사진이다. 서버가 바로 세우므로 보이는 가로·세로로 적는다
      const turned = (orientation ?? 1) >= 5;
      header.width = turned ? height : width;
      header.height = turned ? width : height;
      // SOF2·6·10·14가 점진적 방식이다
      header.progressive = [0xc2, 0xc6, 0xca, 0xce].includes(marker);
      break;
    }
    const length = u16be(bytes, offset + 2);
    if (marker === 0xe1 && orientation === null && ascii(bytes, offset + 4, 6) === 'Exif\0\0') {
      orientation = exifOrientation(
        bytes,
        offset + 10,
        Math.min(offset + 2 + length, bytes.length),
      );
    }
    offset += 2 + length;
  }
  return header;
}

function sniffPng(bytes: Uint8Array): ImageHeader {
  const header: ImageHeader = { ...EMPTY_HEADER, format: 'png' };
  if (bytes.length >= 29 && ascii(bytes, 12, 4) === 'IHDR') {
    header.width = u32be(bytes, 16);
    header.height = u32be(bytes, 20);
    const colorType = at(bytes, 25);
    header.alpha = colorType === 4 || colorType === 6 || colorType === 3;
    header.interlaced = at(bytes, 28) === 1;
  }
  return header;
}

/** GIF의 블록을 따라가며 장면(이미지 설명자)이 둘 이상인지 센다. 파일이 잘렸으면 센 데까지만 본다 */
function sniffGif(bytes: Uint8Array): ImageHeader {
  const header: ImageHeader = { ...EMPTY_HEADER, format: 'gif', alpha: true };
  if (bytes.length < 13) return header;
  header.width = u16le(bytes, 6);
  header.height = u16le(bytes, 8);
  const colorTable = (flags: number) => ((flags & 0x80) === 0 ? 0 : 3 * 2 ** ((flags & 0x07) + 1));
  const skipSubBlocks = (start: number): number => {
    let offset = start;
    while (offset < bytes.length) {
      const size = at(bytes, offset);
      offset += 1 + size;
      if (size === 0) break;
    }
    return offset;
  };
  let offset = 13 + colorTable(at(bytes, 10));
  let frames = 0;
  while (offset < bytes.length && frames < 2) {
    const block = at(bytes, offset);
    if (block === 0x2c) {
      frames += 1;
      // 설명자 10바이트 + 지역 색상표 + LZW 최소 부호 크기 1바이트 + 자료 블록
      offset = skipSubBlocks(offset + 10 + colorTable(at(bytes, offset + 9)) + 1);
    } else if (block === 0x21) {
      offset = skipSubBlocks(offset + 2);
    } else {
      break;
    }
  }
  header.animated = frames >= 2;
  return header;
}

function sniffWebp(bytes: Uint8Array): ImageHeader {
  const header: ImageHeader = { ...EMPTY_HEADER, format: 'webp' };
  const chunk = ascii(bytes, 12, 4);
  if (chunk === 'VP8X' && bytes.length >= 30) {
    const flags = at(bytes, 20);
    header.animated = (flags & 0x02) !== 0;
    header.alpha = (flags & 0x10) !== 0;
    header.width = u24le(bytes, 24) + 1;
    header.height = u24le(bytes, 27) + 1;
  } else if (chunk === 'VP8 ' && bytes.length >= 30) {
    header.width = u16le(bytes, 26) & 0x3f_ff;
    header.height = u16le(bytes, 28) & 0x3f_ff;
  } else if (chunk === 'VP8L' && bytes.length >= 25) {
    const b1 = at(bytes, 21);
    const b2 = at(bytes, 22);
    const b3 = at(bytes, 23);
    const b4 = at(bytes, 24);
    header.width = (b1 | ((b2 & 0x3f) << 8)) + 1;
    header.height = ((b2 >> 6) | (b3 << 2) | ((b4 & 0x0f) << 10)) + 1;
    header.alpha = (b4 & 0x10) !== 0;
  }
  return header;
}

const HEIC_BRANDS = new Set(['heic', 'heix', 'hevc', 'hevx', 'heim', 'heis', 'hevm', 'hevs']);

/**
 * 파일 머리(매직 바이트)로 형식을 판별하고 가로·세로와 부호화 방식을 읽는다.
 * 확장자와 `File.type`은 믿지 않는다(서버도 매직 바이트로 본다).
 */
export function sniffImage(bytes: Uint8Array): ImageHeader {
  if (at(bytes, 0) === 0xff && at(bytes, 1) === 0xd8 && at(bytes, 2) === 0xff) {
    return sniffJpeg(bytes);
  }
  if (u32be(bytes, 0) === 0x89_50_4e_47 && u32be(bytes, 4) === 0x0d_0a_1a_0a) {
    return sniffPng(bytes);
  }
  const head = ascii(bytes, 0, 6);
  if (head === 'GIF87a' || head === 'GIF89a') return sniffGif(bytes);
  if (ascii(bytes, 0, 4) === 'RIFF' && ascii(bytes, 8, 4) === 'WEBP') return sniffWebp(bytes);
  if (ascii(bytes, 4, 4) === 'ftyp') {
    const brands = [ascii(bytes, 8, 4)];
    // 호환 상표 목록도 본다(주 상표가 mif1인 HEIC가 있다)
    const boxSize = Math.min(u32be(bytes, 0), bytes.length);
    for (let offset = 16; offset + 4 <= boxSize; offset += 4) brands.push(ascii(bytes, offset, 4));
    if (brands.some((brand) => HEIC_BRANDS.has(brand))) return { ...EMPTY_HEADER, format: 'heic' };
  }
  return EMPTY_HEADER;
}

/** JPEG의 SOF는 EXIF·색 프로파일 뒤에 온다. 이만큼 읽어도 없으면 서버 판단에 맡긴다 */
const HEAD_BYTES = 1024 * 1024;

/** 파일에서 머리를 읽어 `sniffImage`에 넘긴다. GIF는 장면 수를 세려고 끝까지 읽는다 */
export async function readImageHeader(file: Blob): Promise<ImageHeader> {
  const head = new Uint8Array(await file.slice(0, HEAD_BYTES).arrayBuffer());
  const header = sniffImage(head);
  if (header.format !== 'gif' || file.size <= HEAD_BYTES) return header;
  return sniffImage(new Uint8Array(await file.arrayBuffer()));
}

/** 원본 한도. 서버가 형식별로 검사한다 */
export interface ImageLimits {
  /** 용량(바이트) */
  maxBytes: number;
  /** 일반 JPEG의 화소 수 */
  jpegPixels: number;
  /** 점진적 JPEG의 화소 수 */
  progressiveJpegPixels: number;
  /** PNG의 화소 수. 브라우저가 변환하는 WebP·GIF에도 쓴다 */
  pngPixels: number;
}

/** `standard`(imaging 256MB) 기준 */
export const DEFAULT_IMAGE_LIMITS: ImageLimits = {
  maxBytes: 25 * 1024 * 1024,
  jpegPixels: 50_000_000,
  progressiveJpegPixels: 16_000_000,
  pngPixels: 16_000_000,
};

/** 아이폰 Safari의 canvas 한도(약 1,670만 화소)보다 조금 작게 잡은 값 */
export const CANVAS_SAFE_PIXELS = 16_000_000;

export type OverLimitReason = 'bytes' | 'pixels' | 'progressivePixels';

/** 사전 검사 결과. `ok`가 아니면 올리지 않고 이유를 알린다 */
export type ImagePrecheck =
  | {
      kind: 'ok';
      /** 브라우저가 JPEG·PNG로 바꿔야 하는지 (WebP, GIF) */
      convert: boolean;
      /** 움직이는 이미지라 첫 장면만 남는지 */
      animated: boolean;
      /** 안내한 권장 폭(`recommendedWidth`)보다 작은지 (경고만) */
      small: boolean;
    }
  /** 원본 한도 초과. [줄여서 업로드]를 함께 보인다 */
  | { kind: 'overLimit'; reason: OverLimitReason }
  | { kind: 'interlaced' }
  | { kind: 'heic' }
  | { kind: 'unsupported' }
  | { kind: 'tooTall'; storedHeight: number; maxHeight: number };

function pixelLimit(header: ImageHeader, limits: ImageLimits): number {
  if (header.format === 'jpeg') {
    return header.progressive ? limits.progressiveJpegPixels : limits.jpegPixels;
  }
  return limits.pngPixels;
}

/**
 * 권장 폭. 업로드 전의 안내("권장 크기")와 업로드 뒤의 경고가 함께 쓴다: 안내한 크기를 지키면 경고가 없고, 어기면 같은 수로 알린다.
 * 보관 최대 폭이다. 화소가 촘촘한 화면(배율 2)에서도 선명하도록 최대 표시 폭의 두 배이고, 이보다 큰 폭은 서버가 줄여 더 나아지지 않는다
 */
export function recommendedWidth(slot: Pick<ImageSlotInfo, 'storeWidth'>): number {
  return slot.storeWidth;
}

/** 보관 최대 폭으로 줄였을 때의 세로. 폭이 그보다 작으면 그대로다 */
export function storedHeight(width: number, height: number, storeWidth: number): number {
  return width > storeWidth ? Math.round((height * storeWidth) / width) : height;
}

/**
 * 올리기 전에 화면이 미리 보는 검사. 서버가 같은 것을 다시 판단한다.
 * 가로·세로를 읽지 못한 파일은 통과시키고 서버에 맡긴다.
 */
export function precheckImage(
  header: ImageHeader,
  sizeBytes: number,
  slot: ImageSlotInfo,
  limits: ImageLimits = DEFAULT_IMAGE_LIMITS,
): ImagePrecheck {
  if (header.format === 'heic') return { kind: 'heic' };
  if (header.format === 'unknown') return { kind: 'unsupported' };
  if (header.interlaced) return { kind: 'interlaced' };
  if (sizeBytes > limits.maxBytes) return { kind: 'overLimit', reason: 'bytes' };
  const { width, height } = header;
  if (width !== null && height !== null) {
    if (width * height > pixelLimit(header, limits)) {
      return {
        kind: 'overLimit',
        reason: header.progressive ? 'progressivePixels' : 'pixels',
      };
    }
    if (slot.maxHeight !== undefined) {
      const stored = storedHeight(width, height, slot.storeWidth);
      if (stored > slot.maxHeight) {
        return { kind: 'tooTall', storedHeight: stored, maxHeight: slot.maxHeight };
      }
    }
  }
  return {
    kind: 'ok',
    convert: header.format === 'webp' || header.format === 'gif',
    animated: header.animated,
    small: width !== null && width < recommendedWidth(slot),
  };
}

/** 저장 형식은 JPEG와 PNG뿐이다 */
export type OutputType = 'image/jpeg' | 'image/png';

/**
 * 브라우저가 바꿀 때의 결과 형식.
 * 사진(JPEG, 투명도 없는 WebP)은 JPEG로, 그림(PNG, GIF, 투명도 있는 WebP)은 PNG로 한다.
 * 사진을 PNG로 바꾸면 용량이 몇 배가 되고, 그림을 JPEG로 바꾸면 투명한 곳이 검게 된다.
 */
export function outputTypeFor(header: ImageHeader): OutputType {
  if (header.format === 'jpeg') return 'image/jpeg';
  if (header.format === 'webp' && !header.alpha) return 'image/jpeg';
  return 'image/png';
}

const JPEG_QUALITY = 0.9;

/** 디코딩한 이미지. 다 쓰면 `close`로 메모리를 돌려준다 */
export interface DecodedImage {
  width: number;
  height: number;
  source: CanvasImageSource;
  close: () => void;
}

/** canvas를 감싼 얇은 층. 테스트에서는 가짜로 바꾼다(jsdom에는 canvas가 없다) */
export interface ImageCodec {
  decode: (file: Blob) => Promise<DecodedImage>;
  /** `width`×`height`로 그려 `type`으로 인코딩한다. 실패하면 던진다 */
  encode: (image: DecodedImage, width: number, height: number, type: OutputType) => Promise<Blob>;
}

/** 브라우저가 이미지를 바꾸지 못했다 (canvas 한도, 디코딩 실패). 원본을 그대로 보낼지는 부르는 쪽이 정한다 */
export class ImageConvertError extends Error {
  constructor(message: string, options?: ErrorOptions) {
    super(message, options);
    this.name = 'ImageConvertError';
  }
}

/** 브라우저의 `createImageBitmap`과 canvas로 만든 변환기 */
export const browserCodec: ImageCodec = {
  async decode(file) {
    const bitmap = await createImageBitmap(file);
    return {
      width: bitmap.width,
      height: bitmap.height,
      source: bitmap,
      close: () => {
        bitmap.close();
      },
    };
  },
  encode(image, width, height, type) {
    const canvas = document.createElement('canvas');
    canvas.width = width;
    canvas.height = height;
    const context = canvas.getContext('2d');
    if (context === null) return Promise.reject(new ImageConvertError('canvas 2d 없음'));
    context.drawImage(image.source, 0, 0, width, height);
    return new Promise((resolve, reject) => {
      canvas.toBlob(
        (blob) => {
          // 한도를 넘은 canvas는 빈 결과를 낸다(iOS Safari)
          if (blob === null || blob.size === 0) reject(new ImageConvertError('인코딩 실패'));
          else resolve(blob);
        },
        type,
        JPEG_QUALITY,
      );
    });
  },
};

function renamed(name: string, type: OutputType): string {
  const stem = name.replace(/\.[^./\\]+$/, '');
  return `${stem === '' ? 'image' : stem}.${type === 'image/jpeg' ? 'jpg' : 'png'}`;
}

async function recode(
  file: File,
  type: OutputType,
  codec: ImageCodec,
  size: (image: DecodedImage) => { width: number; height: number },
): Promise<File> {
  let image: DecodedImage;
  try {
    image = await codec.decode(file);
  } catch (error) {
    throw new ImageConvertError('디코딩 실패', { cause: error });
  }
  try {
    const { width, height } = size(image);
    const blob = await codec.encode(image, width, height, type);
    return new File([blob], renamed(file.name, type), { type });
  } catch (error) {
    if (error instanceof ImageConvertError) throw error;
    throw new ImageConvertError('인코딩 실패', { cause: error });
  } finally {
    image.close();
  }
}

/** 화소 수가 `maxPixels`를, 폭이 `maxWidth`를 넘지 않게 줄인 크기. 키우지는 않는다 */
export function fitSize(
  width: number,
  height: number,
  maxWidth: number,
  maxPixels: number,
): { width: number; height: number } {
  const scale = Math.min(1, maxWidth / width, Math.sqrt(maxPixels / (width * height)));
  return {
    width: Math.max(1, Math.floor(width * scale)),
    height: Math.max(1, Math.floor(height * scale)),
  };
}

/**
 * WebP·GIF를 JPEG·PNG로 바꾼다. 크기는 그대로 두되 canvas 한도 안으로만 맞춘다.
 * 움직이는 이미지는 첫 장면만 남는다.
 */
export function convertImage(
  file: File,
  header: ImageHeader,
  codec: ImageCodec = browserCodec,
): Promise<File> {
  return recode(file, outputTypeFor(header), codec, (image) =>
    fitSize(image.width, image.height, image.width, CANVAS_SAFE_PIXELS),
  );
}

/**
 * [줄여서 업로드]: 보관 최대 폭과 화소 한도 안으로 줄여 다시 인코딩한다.
 * 관리자가 버튼을 누를 때만 부른다. 결과가 여전히 용량 한도를 넘으면 실패로 본다.
 */
export async function shrinkImage(
  file: File,
  header: ImageHeader,
  slot: ImageSlotInfo,
  limits: ImageLimits = DEFAULT_IMAGE_LIMITS,
  codec: ImageCodec = browserCodec,
): Promise<File> {
  const type = outputTypeFor(header);
  const maxPixels = Math.min(
    CANVAS_SAFE_PIXELS,
    type === 'image/jpeg' ? limits.jpegPixels : limits.pngPixels,
  );
  const result = await recode(file, type, codec, (image) =>
    fitSize(image.width, image.height, slot.storeWidth, maxPixels),
  );
  if (result.size > limits.maxBytes) throw new ImageConvertError('줄인 뒤에도 용량 한도 초과');
  return result;
}
