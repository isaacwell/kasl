import { deflateSync } from 'node:zlib';

/* 올리기 E2E가 함께 쓰는 견본 파일. 테스트 안에서 바이트로 만든다(저장소에 파일을 두지 않는다). */

function crc32(bytes: Uint8Array): number {
  let crc = 0xffffffff;
  for (const byte of bytes) {
    crc ^= byte;
    for (let bit = 0; bit < 8; bit += 1) crc = (crc >>> 1) ^ (crc & 1 ? 0xedb88320 : 0);
  }
  return (crc ^ 0xffffffff) >>> 0;
}

/** 브라우저가 실제로 디코딩할 수 있는 단색 PNG를 만든다 */
export function png(width: number, height: number): Buffer {
  // 줄마다 필터 바이트 0 + RGB
  const row = Buffer.concat([Buffer.from([0]), Buffer.alloc(width * 3, 0x66)]);
  return encodePng(width, height, 2, Buffer.concat(Array.from({ length: height }, () => row)));
}

/** 바탕이 투명하고 짙은 색 세로줄만 있는 PNG(어두운 바탕에 묻히는 로고) */
export function darkTransparentLogo(width: number, height: number): Buffer {
  const pixels = Array.from({ length: width }, (_, x) =>
    Math.floor(x / 10) % 2 === 0 ? [0x12, 0x1e, 0x33, 0xff] : [0, 0, 0, 0],
  ).flat();
  const row = Buffer.from([0, ...pixels]);
  return encodePng(width, height, 6, Buffer.concat(Array.from({ length: height }, () => row)));
}

/** `colorType`은 2(RGB)나 6(RGBA). `pixels`는 줄마다 필터 바이트가 앞에 붙은 8비트 값 */
function encodePng(width: number, height: number, colorType: 2 | 6, pixels: Buffer): Buffer {
  const chunk = (type: string, data: Buffer): Buffer => {
    const body = Buffer.concat([Buffer.from(type, 'ascii'), data]);
    const length = Buffer.alloc(4);
    length.writeUInt32BE(data.length);
    const crc = Buffer.alloc(4);
    crc.writeUInt32BE(crc32(body));
    return Buffer.concat([length, body, crc]);
  };
  const header = Buffer.alloc(13);
  header.writeUInt32BE(width, 0);
  header.writeUInt32BE(height, 4);
  header.set([8, colorType, 0, 0, 0], 8);
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', header),
    chunk('IDAT', deflateSync(pixels)),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

/** 가짜 서버는 문서의 내용을 보지 않는다(이름과 확장자만 본다). PDF의 머리만 둔다 */
export const PDF = Buffer.from('%PDF-1.7\n');
