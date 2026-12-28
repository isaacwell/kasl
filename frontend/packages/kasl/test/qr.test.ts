import { createHash } from 'node:crypto';
import { describe, expect, it } from 'vitest';
import { type QrMatrix, encodeQr, qrPath } from '../src/admin/auth/qr.ts';

const draw = (matrix: QrMatrix) =>
  matrix.map((row) => row.map((dark) => (dark ? '#' : '.')).join('')).join('\n');
const digest = (matrix: QrMatrix) => createHash('sha256').update(draw(matrix)).digest('hex');

/**
 * 알려진 값: 다른 구현(qrcode-generator 2.0.4, 오류 정정 M, 바이트 모드)이 같은 글과 같은 마스크로 만든 행렬이다.
 * 큰 행렬은 그린 글의 SHA-256으로 비교한다.
 */
const HELLO_WORLD_MASK_3 = `
#######.#...#.#######
#.....#.#...#.#.....#
#.###.#.......#.###.#
#.###.#.#.#.#.#.###.#
#.###.#..###..#.###.#
#.....#...###.#.....#
#######.#.#.#.#######
........#####........
#.##.###.#.##.#..#.##
.##....#.#######.##..
.....#####.#.#.#...##
#.#.##.##..#...#.#.#.
#...#.##.##.##....#.#
........#.##..##..#.#
#######.#.#######....
#.....#.###..#.#.####
#.###.#..#..#.#..#...
#.###.#.###...#..###.
#.###.#.##..#..#..#..
#.....#..###.####...#
#######.##.#.#.#.....`.trim();

describe('encodeQr', () => {
  it('버전 1: 알려진 행렬과 같다', () => {
    const matrix = encodeQr('HELLO WORLD', { mask: 3 });

    expect(draw(matrix)).toBe(HELLO_WORLD_MASK_3);
  });

  it('버전 7(버전 정보, 블록 4개): 알려진 행렬과 같다', () => {
    const matrix = encodeQr(`https://example.org/admin/device#${'k'.repeat(80)}`, { mask: 6 });

    expect(matrix).toHaveLength(45);
    expect(digest(matrix)).toBe('471098521bbca7d3a1bd590aa9655ecbf3ef1ccb09a774dcbce3a670171a3518');
  });

  it('버전 9(길이가 다른 블록, 한글 UTF-8): 알려진 행렬과 같다', () => {
    const matrix = encodeQr('가'.repeat(60), { mask: 3 });

    expect(matrix).toHaveLength(53);
    expect(digest(matrix)).toBe('0aad767f55d9bd0b04c92ac1a1990af9e7d2542f350654675191991d16a6b7f7');
  });

  it('마스크를 주지 않으면 여덟 가지 가운데 하나를 고른다(같은 글이면 늘 같다)', () => {
    const text = 'http://localhost:8080/mgr-7f3k2q/device#Zm9vYmFyYmF6cXV4MTIzNDU2Nzg5MGFiY2RlZg';
    const candidates = [0, 1, 2, 3, 4, 5, 6, 7].map((mask) => draw(encodeQr(text, { mask })));

    const chosen = draw(encodeQr(text));

    expect(candidates).toContain(chosen);
    expect(draw(encodeQr(text))).toBe(chosen);
  });

  it('글이 길어지면 버전(크기)이 커진다', () => {
    const sizes = [1, 20, 40, 60, 100, 213].map((length) => encodeQr('a'.repeat(length)).length);

    expect(sizes).toEqual([21, 25, 29, 33, 41, 57]);
  });

  it('213바이트보다 길면 던진다', () => {
    expect(() => encodeQr('a'.repeat(214))).toThrow(RangeError);
  });
});

describe('qrPath', () => {
  it('이어진 어두운 칸을 한 조각으로 그리고 여백만큼 민다', () => {
    const matrix: QrMatrix = [
      [true, true, false],
      [false, false, true],
    ];

    expect(qrPath(matrix, 4)).toBe('M4 4h2v1h-2zM6 5h1v1h-1z');
  });
});
