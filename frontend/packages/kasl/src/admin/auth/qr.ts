/**
 * QR 코드 생성 (ISO/IEC 18004). 기기 추가 링크를 휴대폰 카메라로 읽게 하는 데만 쓴다.
 *
 * 외부 서비스나 라이브러리를 쓰지 않는다: 링크에 일회용 토큰이 들어 있어 밖으로 보내면 안 되고,
 * 필요한 것은 짧은 주소 하나라 바이트 모드·오류 정정 M·버전 1~10(213바이트까지)이면 충분하다.
 */

/** 모듈의 행렬. `matrix[y][x]`가 true면 어두운 칸이다. 여백(quiet zone)은 들어 있지 않다 */
export type QrMatrix = readonly (readonly boolean[])[];

export interface QrOptions {
  /** 마스크 무늬(0~7). 기본은 벌점이 가장 낮은 것을 고른다. 테스트에서 고정할 때만 쓴다 */
  mask?: number;
}

/** 버전별 블록 구성(오류 정정 M): [블록당 오류 정정 코드워드, 1묶음 블록 수, 1묶음 데이터, 2묶음 블록 수, 2묶음 데이터] */
const BLOCKS: readonly (readonly [number, number, number, number, number])[] = [
  [10, 1, 16, 0, 0],
  [16, 1, 28, 0, 0],
  [26, 1, 44, 0, 0],
  [18, 2, 32, 0, 0],
  [24, 2, 43, 0, 0],
  [16, 4, 27, 0, 0],
  [18, 4, 31, 0, 0],
  [22, 2, 38, 2, 39],
  [22, 3, 36, 2, 37],
  [26, 4, 43, 1, 44],
];

/** 버전별 정렬 무늬의 중심 좌표 */
const ALIGNMENT: readonly (readonly number[])[] = [
  [],
  [6, 18],
  [6, 22],
  [6, 26],
  [6, 30],
  [6, 34],
  [6, 22, 38],
  [6, 24, 42],
  [6, 26, 46],
  [6, 28, 50],
];

const MAX_VERSION = BLOCKS.length;

const MASKS: readonly ((x: number, y: number) => boolean)[] = [
  (x, y) => (x + y) % 2 === 0,
  (_x, y) => y % 2 === 0,
  (x) => x % 3 === 0,
  (x, y) => (x + y) % 3 === 0,
  (x, y) => (Math.floor(x / 3) + Math.floor(y / 2)) % 2 === 0,
  (x, y) => ((x * y) % 2) + ((x * y) % 3) === 0,
  (x, y) => (((x * y) % 2) + ((x * y) % 3)) % 2 === 0,
  (x, y) => (((x + y) % 2) + ((x * y) % 3)) % 2 === 0,
];

/** GF(2^8) 곱셈 (기약 다항식 0x11D) */
function multiply(a: number, b: number): number {
  let result = 0;
  for (let bit = 7; bit >= 0; bit -= 1) {
    result = (result << 1) ^ ((result >>> 7) * 0x11d);
    result ^= ((b >>> bit) & 1) * a;
  }
  return result;
}

/** 리드 솔로몬 생성 다항식의 계수(최고차항 제외) */
function divisor(degree: number): number[] {
  const result = new Array<number>(degree).fill(0);
  result[degree - 1] = 1;
  let root = 1;
  for (let i = 0; i < degree; i += 1) {
    for (let j = 0; j < degree; j += 1) {
      result[j] = multiply(result[j] ?? 0, root) ^ (result[j + 1] ?? 0);
    }
    root = multiply(root, 2);
  }
  return result;
}

/** 데이터 블록의 오류 정정 코드워드 */
function remainder(data: readonly number[], generator: readonly number[]): number[] {
  const result = new Array<number>(generator.length).fill(0);
  for (const byte of data) {
    const factor = byte ^ (result.shift() ?? 0);
    result.push(0);
    generator.forEach((coefficient, index) => {
      result[index] = (result[index] ?? 0) ^ multiply(coefficient, factor);
    });
  }
  return result;
}

function dataCapacity(version: number): number {
  const [, blocks1, data1, blocks2, data2] = BLOCKS[version - 1] ?? [0, 0, 0, 0, 0];
  return blocks1 * data1 + blocks2 * data2;
}

/** 글자 수를 적는 비트 수(바이트 모드) */
const countBits = (version: number) => (version < 10 ? 8 : 16);

/** 데이터를 담을 수 있는 가장 작은 버전 */
function versionFor(length: number): number {
  for (let version = 1; version <= MAX_VERSION; version += 1) {
    if (4 + countBits(version) + length * 8 <= dataCapacity(version) * 8) return version;
  }
  throw new RangeError('QR 코드에 담기에는 너무 긴 글입니다');
}

/** 모드·길이·데이터·채움을 이어 데이터 코드워드를 만든다 */
function dataCodewords(bytes: Uint8Array, version: number): number[] {
  const capacity = dataCapacity(version);
  const bits: number[] = [];
  const push = (value: number, length: number) => {
    for (let bit = length - 1; bit >= 0; bit -= 1) bits.push((value >>> bit) & 1);
  };
  push(0b0100, 4);
  push(bytes.length, countBits(version));
  for (const byte of bytes) push(byte, 8);
  push(0, Math.min(4, capacity * 8 - bits.length));
  push(0, (8 - (bits.length % 8)) % 8);
  const codewords: number[] = [];
  for (let at = 0; at < bits.length; at += 8) {
    let value = 0;
    for (let bit = 0; bit < 8; bit += 1) value = (value << 1) | (bits[at + bit] ?? 0);
    codewords.push(value);
  }
  for (let pad = 0xec; codewords.length < capacity; pad ^= 0xec ^ 0x11) codewords.push(pad);
  return codewords;
}

/** 데이터를 블록으로 나눠 오류 정정을 붙이고 번갈아 섞는다 */
function interleave(data: readonly number[], version: number): number[] {
  const [ecLength, blocks1, data1, blocks2, data2] = BLOCKS[version - 1] ?? [0, 0, 0, 0, 0];
  const generator = divisor(ecLength);
  const dataBlocks: number[][] = [];
  const ecBlocks: number[][] = [];
  let at = 0;
  for (let block = 0; block < blocks1 + blocks2; block += 1) {
    const length = block < blocks1 ? data1 : data2;
    const chunk = data.slice(at, at + length);
    at += length;
    dataBlocks.push(chunk);
    ecBlocks.push(remainder(chunk, generator));
  }
  const result: number[] = [];
  for (let index = 0; index < Math.max(data1, data2); index += 1) {
    for (const block of dataBlocks) {
      const value = block[index];
      if (value !== undefined) result.push(value);
    }
  }
  for (let index = 0; index < ecLength; index += 1) {
    for (const block of ecBlocks) result.push(block[index] ?? 0);
  }
  return result;
}

interface Grid {
  size: number;
  modules: boolean[][];
  /** 기능 무늬(위치·정렬·타이밍·형식 정보)의 자리. 데이터와 마스크가 건드리지 않는다 */
  reserved: boolean[][];
}

function createGrid(version: number): Grid {
  const size = version * 4 + 17;
  const rows = () => Array.from({ length: size }, () => new Array<boolean>(size).fill(false));
  return { size, modules: rows(), reserved: rows() };
}

function setFunction(grid: Grid, x: number, y: number, dark: boolean): void {
  const row = grid.modules[y];
  const reservedRow = grid.reserved[y];
  if (row === undefined || reservedRow === undefined || x < 0 || x >= grid.size) return;
  row[x] = dark;
  reservedRow[x] = true;
}

function drawFunctionPatterns(grid: Grid, version: number): void {
  const { size } = grid;
  for (let i = 0; i < size; i += 1) {
    setFunction(grid, 6, i, i % 2 === 0);
    setFunction(grid, i, 6, i % 2 === 0);
  }
  for (const [centerX, centerY] of [
    [3, 3],
    [size - 4, 3],
    [3, size - 4],
  ] as const) {
    for (let dy = -4; dy <= 4; dy += 1) {
      for (let dx = -4; dx <= 4; dx += 1) {
        const distance = Math.max(Math.abs(dx), Math.abs(dy));
        setFunction(grid, centerX + dx, centerY + dy, distance !== 2 && distance !== 4);
      }
    }
  }
  const positions = ALIGNMENT[version - 1] ?? [];
  const last = positions.length - 1;
  positions.forEach((centerY, i) => {
    positions.forEach((centerX, j) => {
      // 위치 무늬와 겹치는 세 모서리에는 그리지 않는다
      if ((i === 0 && j === 0) || (i === 0 && j === last) || (i === last && j === 0)) return;
      for (let dy = -2; dy <= 2; dy += 1) {
        for (let dx = -2; dx <= 2; dx += 1) {
          setFunction(grid, centerX + dx, centerY + dy, Math.max(Math.abs(dx), Math.abs(dy)) !== 1);
        }
      }
    });
  });
  drawFormat(grid, 0);
  if (version >= 7) {
    let rest = version;
    for (let i = 0; i < 12; i += 1) rest = (rest << 1) ^ ((rest >>> 11) * 0x1f25);
    const bits = (version << 12) | rest;
    for (let i = 0; i < 18; i += 1) {
      const dark = ((bits >>> i) & 1) === 1;
      const a = size - 11 + (i % 3);
      const b = Math.floor(i / 3);
      setFunction(grid, a, b, dark);
      setFunction(grid, b, a, dark);
    }
  }
}

/** 형식 정보(오류 정정 수준 M과 마스크 번호)를 두 군데에 적는다 */
function drawFormat(grid: Grid, mask: number): void {
  const { size } = grid;
  // 오류 정정 수준 M의 표시는 00이라 마스크 번호만 남는다
  const data = mask;
  let rest = data;
  for (let i = 0; i < 10; i += 1) rest = (rest << 1) ^ ((rest >>> 9) * 0x537);
  const bits = ((data << 10) | rest) ^ 0x5412;
  const bit = (index: number) => ((bits >>> index) & 1) === 1;
  for (let i = 0; i <= 5; i += 1) setFunction(grid, 8, i, bit(i));
  setFunction(grid, 8, 7, bit(6));
  setFunction(grid, 8, 8, bit(7));
  setFunction(grid, 7, 8, bit(8));
  for (let i = 9; i < 15; i += 1) setFunction(grid, 14 - i, 8, bit(i));
  for (let i = 0; i < 8; i += 1) setFunction(grid, size - 1 - i, 8, bit(i));
  for (let i = 8; i < 15; i += 1) setFunction(grid, 8, size - 15 + i, bit(i));
  setFunction(grid, 8, size - 8, true);
}

/** 오른쪽 아래부터 두 줄씩 지그재그로 코드워드를 놓는다 */
function drawCodewords(grid: Grid, codewords: readonly number[]): void {
  const { size } = grid;
  let index = 0;
  for (let right = size - 1; right >= 1; right -= 2) {
    if (right === 6) right = 5;
    for (let step = 0; step < size; step += 1) {
      for (let j = 0; j < 2; j += 1) {
        const x = right - j;
        const upward = ((right + 1) & 2) === 0;
        const y = upward ? size - 1 - step : step;
        const row = grid.modules[y];
        if (row === undefined || grid.reserved[y]?.[x] === true) continue;
        if (index < codewords.length * 8) {
          row[x] = (((codewords[index >>> 3] ?? 0) >>> (7 - (index & 7))) & 1) === 1;
          index += 1;
        }
      }
    }
  }
}

function applyMask(grid: Grid, mask: number): void {
  const test = MASKS[mask];
  if (test === undefined) throw new RangeError('마스크 번호는 0~7이어야 합니다');
  grid.modules.forEach((row, y) => {
    row.forEach((dark, x) => {
      if (grid.reserved[y]?.[x] !== true && test(x, y)) row[x] = !dark;
    });
  });
}

const FINDER_LIKE = [
  [true, false, true, true, true, false, true, false, false, false, false],
  [false, false, false, false, true, false, true, true, true, false, true],
];

/** 마스크를 고르는 벌점: 같은 색이 이어진 줄, 2×2 덩어리, 위치 무늬를 닮은 줄, 어두운 칸의 비율 */
function penalty(grid: Grid): number {
  const { size, modules } = grid;
  const at = (x: number, y: number) => modules[y]?.[x] === true;
  let result = 0;
  for (const horizontal of [true, false]) {
    for (let line = 0; line < size; line += 1) {
      const cell = (index: number) => (horizontal ? at(index, line) : at(line, index));
      let run = 1;
      for (let index = 1; index <= size; index += 1) {
        if (index < size && cell(index) === cell(index - 1)) {
          run += 1;
        } else {
          if (run >= 5) result += run - 2;
          run = 1;
        }
      }
      for (let start = 0; start + 11 <= size; start += 1) {
        for (const pattern of FINDER_LIKE) {
          if (pattern.every((dark, offset) => cell(start + offset) === dark)) result += 40;
        }
      }
    }
  }
  let dark = 0;
  for (let y = 0; y < size; y += 1) {
    for (let x = 0; x < size; x += 1) {
      if (at(x, y)) dark += 1;
      if (
        x + 1 < size &&
        y + 1 < size &&
        at(x, y) === at(x + 1, y) &&
        at(x, y) === at(x, y + 1) &&
        at(x, y) === at(x + 1, y + 1)
      ) {
        result += 3;
      }
    }
  }
  const total = size * size;
  result += Math.max(0, Math.ceil(Math.abs(dark * 20 - total * 10) / total) - 1) * 10;
  return result;
}

function build(codewords: readonly number[], version: number, mask: number): Grid {
  const grid = createGrid(version);
  drawFunctionPatterns(grid, version);
  drawCodewords(grid, codewords);
  applyMask(grid, mask);
  drawFormat(grid, mask);
  return grid;
}

/**
 * 글(UTF-8)을 QR 코드의 모듈 행렬로 바꾼다.
 *
 * @throws RangeError 213바이트보다 길 때
 */
export function encodeQr(text: string, options: QrOptions = {}): QrMatrix {
  const bytes = new TextEncoder().encode(text);
  const version = versionFor(bytes.length);
  const codewords = interleave(dataCodewords(bytes, version), version);
  if (options.mask !== undefined) return build(codewords, version, options.mask).modules;
  let best: Grid | null = null;
  let bestPenalty = Infinity;
  for (let mask = 0; mask < MASKS.length; mask += 1) {
    const grid = build(codewords, version, mask);
    const score = penalty(grid);
    if (score < bestPenalty) {
      best = grid;
      bestPenalty = score;
    }
  }
  return (best ?? build(codewords, version, 0)).modules;
}

/** 행렬을 SVG `path`의 `d`로 바꾼다. 한 칸이 1이고 `margin`칸만큼 여백을 둔다 */
export function qrPath(matrix: QrMatrix, margin = 4): string {
  const parts: string[] = [];
  matrix.forEach((row, y) => {
    let start = -1;
    for (let x = 0; x <= row.length; x += 1) {
      const dark = row[x] === true;
      if (dark && start === -1) start = x;
      if (!dark && start !== -1) {
        parts.push(`M${start + margin} ${y + margin}h${x - start}v1h-${x - start}z`);
        start = -1;
      }
    }
  });
  return parts.join('');
}
