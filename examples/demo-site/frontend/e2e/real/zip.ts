import { inflateRawSync } from 'node:zlib';

/**
 * zip 파일의 내용을 이름 → 글자로 푼다(테스트가 내려받은 파일의 내용을 보려는 것이라 저장·DEFLATE 두 방식만 안다).
 * 중앙 디렉터리를 따라 읽는다: 크기가 뒤에 적히는 스트리밍 zip도 읽힌다.
 */
export function unzip(data: Buffer): Map<string, string> {
  const entries = new Map<string, string>();
  const end = data.lastIndexOf(Buffer.from([0x50, 0x4b, 0x05, 0x06]));
  if (end < 0) throw new Error('zip 파일이 아닙니다');
  const count = data.readUInt16LE(end + 10);
  let offset = data.readUInt32LE(end + 16);
  for (let index = 0; index < count; index += 1) {
    if (data.readUInt32LE(offset) !== 0x02014b50) throw new Error('zip의 파일 목록이 손상됐습니다');
    const method = data.readUInt16LE(offset + 10);
    const compressedSize = data.readUInt32LE(offset + 20);
    const nameLength = data.readUInt16LE(offset + 28);
    const extraLength = data.readUInt16LE(offset + 30);
    const commentLength = data.readUInt16LE(offset + 32);
    const local = data.readUInt32LE(offset + 42);
    const name = data.subarray(offset + 46, offset + 46 + nameLength).toString('utf8');
    const start = local + 30 + data.readUInt16LE(local + 26) + data.readUInt16LE(local + 28);
    const body = data.subarray(start, start + compressedSize);
    if (method !== 0 && method !== 8) throw new Error(`모르는 압축 방식: ${String(method)}`);
    entries.set(name, (method === 8 ? inflateRawSync(body) : body).toString('utf8'));
    offset += 46 + nameLength + extraLength + commentLength;
  }
  return entries;
}
