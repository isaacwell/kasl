/** 업로드 테스트가 함께 쓰는 견본 바이트(파일 머리만 맞춘 것. 픽셀은 없다). */

const be16 = (value: number) => [(value >> 8) & 0xff, value & 0xff];
const be32 = (value: number) => [...be16(Math.floor(value / 0x1_00_00)), ...be16(value & 0xffff)];
const le16 = (value: number) => [value & 0xff, (value >> 8) & 0xff];
const le24 = (value: number) => [...le16(value), (value >> 16) & 0xff];
const text = (value: string) => Array.from(new TextEncoder().encode(value));

export function jpegBytes(width: number, height: number, progressive = false): Uint8Array {
  return new Uint8Array([
    0xff,
    0xd8,
    // APP0 (JFIF), 길이 16
    0xff,
    0xe0,
    0x00,
    0x10,
    ...text('JFIF\0'),
    ...new Array<number>(9).fill(0),
    // APP1 (EXIF 자리), 길이 6
    0xff,
    0xe1,
    0x00,
    0x06,
    1,
    2,
    3,
    4,
    // SOF0 또는 SOF2
    0xff,
    progressive ? 0xc2 : 0xc0,
    0x00,
    0x11,
    0x08,
    ...be16(height),
    ...be16(width),
    0x03,
    ...new Array<number>(9).fill(0),
    0xff,
    0xda,
  ]);
}

/** EXIF 방향 값이 든 JPEG. `width`·`height`는 파일에 저장된(바로 세우기 전) 크기다 */
export function turnedJpegBytes(
  width: number,
  height: number,
  order: 'II' | 'MM',
  orientation: number,
): Uint8Array {
  const n16 = (value: number) => (order === 'II' ? be16(value).reverse() : be16(value));
  const n32 = (value: number) => (order === 'II' ? [...n16(value), 0, 0] : [0, 0, ...n16(value)]);
  const exif = [
    ...text('Exif\0\0'),
    ...text(order),
    ...n16(42),
    ...n32(8),
    // 항목 하나: 방향(0x0112), SHORT, 1개
    ...n16(1),
    ...n16(0x01_12),
    ...n16(3),
    ...n32(1),
    ...n16(orientation),
    0,
    0,
    ...n32(0),
  ];
  const plain = jpegBytes(width, height);
  return new Uint8Array([
    ...plain.slice(0, 2),
    0xff,
    0xe1,
    ...be16(exif.length + 2),
    ...exif,
    ...plain.slice(2),
  ]);
}

export function pngBytes(width: number, height: number, interlaced = false): Uint8Array {
  return new Uint8Array([
    0x89,
    ...text('PNG\r\n'),
    0x1a,
    0x0a,
    ...be32(13),
    ...text('IHDR'),
    ...be32(width),
    ...be32(height),
    8,
    6,
    0,
    0,
    interlaced ? 1 : 0,
    0,
    0,
    0,
    0,
  ]);
}

export function gifBytes(width: number, height: number, frames = 1): Uint8Array {
  const frame = [
    // 그래픽 제어 확장
    0x21,
    0xf9,
    0x04,
    0,
    0,
    0,
    0,
    0,
    // 이미지 설명자 + LZW 최소 부호 크기 + 자료 블록
    0x2c,
    ...le16(0),
    ...le16(0),
    ...le16(width),
    ...le16(height),
    0,
    2,
    2,
    0x4c,
    0x01,
    0,
  ];
  return new Uint8Array([
    ...text('GIF89a'),
    ...le16(width),
    ...le16(height),
    0,
    0,
    0,
    ...Array.from({ length: frames }, () => frame).flat(),
    0x3b,
  ]);
}

export function webpBytes(
  width: number,
  height: number,
  options: { alpha?: boolean; animated?: boolean } = {},
): Uint8Array {
  const flags = (options.alpha === true ? 0x10 : 0) | (options.animated === true ? 0x02 : 0);
  return new Uint8Array([
    ...text('RIFF'),
    ...be32(0),
    ...text('WEBP'),
    ...text('VP8X'),
    10,
    0,
    0,
    0,
    flags,
    0,
    0,
    0,
    ...le24(width - 1),
    ...le24(height - 1),
  ]);
}

/** 손실 WebP(VP8 한 덩어리) */
export function webpLossyBytes(width: number, height: number): Uint8Array {
  return new Uint8Array([
    ...text('RIFF'),
    ...be32(0),
    ...text('WEBP'),
    ...text('VP8 '),
    ...be32(0),
    0,
    0,
    0,
    0x9d,
    0x01,
    0x2a,
    ...le16(width),
    ...le16(height),
  ]);
}

export function heicBytes(majorBrand = 'heic'): Uint8Array {
  return new Uint8Array([
    ...be32(24),
    ...text('ftyp'),
    ...text(majorBrand),
    ...be32(0),
    ...text('mif1'),
    ...text('heic'),
  ]);
}

export function fileOf(bytes: Uint8Array, name: string, type = ''): File {
  return new File([bytes as Uint8Array<ArrayBuffer>], name, { type });
}

/** 지정한 크기의 파일인 것처럼 보이게 한다(실제로 그만큼 채우지 않는다) */
export function withSize(file: File, size: number): File {
  Object.defineProperty(file, 'size', { value: size });
  return file;
}
