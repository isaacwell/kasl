// 테스트가 `list-exports.js`를 부를 때 쓰는 타입
export function packageLines(dir: string, options: { names: boolean }): string[];
export function listText(lines: string[]): string;
export function writeList(options?: {
  out?: string;
  dir?: string;
  lines?: () => string[];
}): 'skipped' | 'same' | 'written';
