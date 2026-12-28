/**
 * 화면 코드의 글자를 읽어 하는 검사. 컴파일러가 잡지 못하는 화면 규칙을 테스트로 드러낸다.
 * KASL 자신의 테스트와 사이트의 기본 테스트(`kaslSuites`)가 함께 쓴다.
 */

const ANNOUNCE = /\bannounce\(/g;
const NAVIGATE = /\bnavigate\(/;

/** `index` 자리를 감싸는 가장 안쪽 중괄호 블록의 [시작, 끝). 블록 밖이면 파일 전체 */
function enclosingBlock(source: string, index: number): [number, number] {
  let depth = 0;
  let start = 0;
  for (let at = index - 1; at >= 0; at -= 1) {
    const char = source[at];
    if (char === '}') depth += 1;
    else if (char === '{') {
      if (depth === 0) {
        start = at + 1;
        break;
      }
      depth -= 1;
    }
  }
  depth = 0;
  let end = source.length;
  for (let at = index; at < source.length; at += 1) {
    const char = source[at];
    if (char === '{') depth += 1;
    else if (char === '}') {
      if (depth === 0) {
        end = at;
        break;
      }
      depth -= 1;
    }
  }
  return [start, end];
}

/** 안쪽 중괄호 블록을 지운 글자: 같은 깊이의 문장만 남긴다(다른 분기의 `if { … return; }` 안의 이동은 보지 않는다) */
function topLevel(block: string): string {
  let depth = 0;
  let kept = '';
  for (const char of block) {
    if (char === '{') depth += 1;
    else if (char === '}') depth -= 1;
    else if (depth === 0) kept += char;
  }
  return kept;
}

/** 줄 주석과 블록 주석을 같은 길이의 빈칸으로 바꾼다(자리와 줄 번호는 그대로) */
function blankComments(source: string): string {
  return source.replace(/\/\*[\s\S]*?\*\/|(?<![:'"`\\])\/\/[^\n]*/g, (comment) =>
    comment.replace(/[^\n]/g, ' '),
  );
}

/**
 * 화면 낭독기에만 결과를 알리고 다른 화면으로 옮기는 곳: `announce(`가 있는 블록의 같은 깊이에 `navigate(`도 있으면 그 `announce`의
 * 줄 번호(1부터). 알림 영역의 글은 눈에 보이지 않으므로, 눈으로 보는 사람은 아무 설명 없이 다른 화면을 본다.
 * 옮기면서 알릴 때는 `useNavigateWithNotice()`(`@isaacwell/kasl/site`)를 쓴다: 옮겨 간 화면의 안내 자리에 보이고 낭독기로도 읽힌다.
 */
export function announceThenNavigate(source: string): number[] {
  const code = blankComments(source);
  const lines: number[] = [];
  for (const match of code.matchAll(ANNOUNCE)) {
    const [start, end] = enclosingBlock(code, match.index);
    if (NAVIGATE.test(topLevel(code.slice(start, end)))) {
      lines.push(code.slice(0, match.index).split('\n').length);
    }
  }
  return lines;
}
