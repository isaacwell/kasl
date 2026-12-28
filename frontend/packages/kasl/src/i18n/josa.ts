/**
 * 한국어 문구의 조사 고르기. 문구는 값을 미리 모르므로 `{name}을(를)`처럼 두 조사를 함께 적고,
 * 값을 끼워 넣을 때 값의 끝 글자를 보고 하나만 남긴다. 판정할 수 없는 값(기호, 이모지, 빈 값,
 * 한글·숫자·영문이 아닌 글자, 애매한 영어 끝소리)이면 적은 표기를 그대로 둔다.
 *
 * 백엔드의 `KoreanJosa`(kasl-core `dev.isaacwell.kasl.i18n.internal`)와 같은 규칙이다. 한쪽을 고치면 다른 쪽도 고친다.
 * 두 쪽 테스트가 같은 사례 표(`test/fixtures/korean-josa.json`)를 읽는다.
 */

/** 값의 끝소리: 받침 없음, ㄹ 받침, ㄹ이 아닌 받침 */
export type JosaEnding = 'none' | 'rieul' | 'other';

/** 짝 조사: 짝마다 (받침이 있을 때, 없을 때) 두 글자 */
const PAIRS = '을를이가은는과와아야';

/** 자리 표시와 조사 사이에 올 수 있는 문구의 닫는 글자(`"{name}"을(를)`의 따옴표) */
const CLOSERS = '"\'”’」』》〉)\\]';

/**
 * 조사 표기(앞의 닫는 글자 포함): 짝 조사 `을(를)`·`를(을)`·`(은)는` 형식과
 * `(으)로`·`(이)나`처럼 괄호 글자를 붙이거나 빼는 형식. 자리 표시 뒤에 이어 붙여 쓴다(잡는 묶음 없음).
 */
export const JOSA_MARKER_SOURCE = `[${CLOSERS}]*(?:[${PAIRS}]\\([${PAIRS}]\\)|\\([${PAIRS}으]\\)[가-힣])`;

const MARKER = new RegExp(
  `^([${CLOSERS}]*)(?:([${PAIRS}])\\(([${PAIRS}])\\)|\\(([${PAIRS}으])\\)([가-힣]))`,
);

/**
 * 값의 끝에서 건너뛰는 글자: 공백(줄 바꿈 없는 공백 포함), 문장 부호, 닫는 따옴표·괄호.
 * 대괄호(`]`)는 건너뛰지 않아 판정하지 않는다(사람이 나중에 바꿔 쓸 `[작성 필요: …]` 같은 자리).
 */
const TRAILING = new Set(' \t\n\r\u00a0.,!?;:…·"\'”’」』》〉)}>');

/** 0~9의 한국어 읽기(영, 일, 이, 삼, 사, 오, 육, 칠, 팔, 구)의 끝소리 */
const DIGITS: readonly JosaEnding[] = [
  'other',
  'rieul',
  'none',
  'other',
  'none',
  'none',
  'other',
  'rieul',
  'rieul',
  'none',
];

/** 끝의 0이 4개씩 늘 때 읽기 단위(만, 억, 조, 경)의 끝소리. 1~3개(십, 백, 천)는 모두 받침이 있다 */
const LARGE_UNITS: readonly JosaEnding[] = ['other', 'other', 'none', 'other'];

const HANGUL_FIRST = 0xac00;
const HANGUL_LAST = 0xd7a3;

function isDigit(c: string): boolean {
  return c >= '0' && c <= '9';
}

function isLatin(c: string): boolean {
  return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
}

/** 숫자: 마지막 자리의 읽기. 정수의 끝이 0이면 읽기 단위(십, 백, 천, 만, 억, 조, 경)로 */
function numberEnding(value: string, end: number): JosaEnding | undefined {
  let start = end;
  while (start > 0) {
    const c = value.charAt(start - 1);
    if (isDigit(c) || c === ',' || c === '.') start--;
    else break;
  }
  const number = value.slice(start, end);
  if (number.includes('.')) {
    // 소수와 점으로 나눈 번호(IP 주소, 버전 번호)는 끝자리를 하나씩 읽는다
    return DIGITS[Number(number.charAt(number.length - 1))];
  }
  const digits = number.replaceAll(',', '');
  let zeros = 0;
  while (zeros < digits.length && digits.charAt(digits.length - 1 - zeros) === '0') zeros++;
  if (zeros === 0 || zeros === digits.length) {
    return DIGITS[Number(digits.charAt(digits.length - 1))];
  }
  if (zeros < 4) return 'other';
  return LARGE_UNITS[Math.floor(zeros / 4) - 1];
}

/** 알파벳 이름: 엘(L)·알(R)은 ㄹ 받침, 엠(M)·엔(N)은 받침, 그 밖(에이, 비, 씨, …)은 받침 없음 */
function letterName(letter: string): JosaEnding {
  if (letter === 'l' || letter === 'r') return 'rieul';
  if (letter === 'm' || letter === 'n') return 'other';
  return 'none';
}

/** 영어 낱말의 끝소리 근사. 외래어 표기가 갈리는 끝(t, b, k, j, q 등)은 판정하지 않는다 */
function wordEnding(word: string): JosaEnding | undefined {
  const last = word.charAt(word.length - 1);
  const before = word.charAt(word.length - 2);
  if (word.endsWith('ng') || last === 'm' || last === 'n' || /(?:me|ne)$/.test(word)) {
    return 'other'; // 팀, 플랜, 링, 홈, 폰
  }
  if (last === 'l' || word.endsWith('le')) return 'rieul'; // 메일, 파일, 애플
  if (word.endsWith('ck') || last === 'c') return 'other'; // 클릭, 매직
  if (last === 'p') return 'aeiouyp'.includes(before) ? 'other' : 'none'; // 앱·그룹, 헬프·램프
  if ('aeiouywrsxzfhdgv'.includes(last)) return 'none'; // 서버, 뉴스, 코드, 블로그, 페이지
  return undefined;
}

/** 영문: 약어(낱자, 짧은 대문자, 모음 없는 글자, 파일 확장자)는 끝 글자의 알파벳 이름으로, 그 밖은 끝소리의 영어 발음 근사로 */
function latinEnding(value: string, end: number): JosaEnding | undefined {
  let start = end;
  while (start > 0 && isLatin(value.charAt(start - 1))) start--;
  const word = value.slice(start, end);
  const lower = word.toLowerCase();
  const upper = word === word.toUpperCase();
  const vowel = /[aeiouy]/.test(lower);
  const extension = start > 0 && value.charAt(start - 1) === '.' && word.length <= 4;
  if (word.length === 1 || (upper && word.length <= 4) || !vowel || extension) {
    return letterName(lower.charAt(lower.length - 1));
  }
  return wordEnding(lower);
}

/** 값의 마지막 의미 있는 글자로 끝소리를 판정한다. 판정할 수 없으면 `undefined` */
export function josaEnding(value: string): JosaEnding | undefined {
  let end = value.length;
  while (end > 0 && TRAILING.has(value.charAt(end - 1))) end--;
  if (end === 0) return undefined;
  const last = value.charAt(end - 1);
  const code = last.charCodeAt(0);
  if (code >= HANGUL_FIRST && code <= HANGUL_LAST) {
    const jong = (code - HANGUL_FIRST) % 28;
    return jong === 0 ? 'none' : jong === 8 ? 'rieul' : 'other';
  }
  if (isDigit(last)) return numberEnding(value, end);
  if (isLatin(last)) return latinEnding(value, end);
  return undefined;
}

/** 두 글자가 한 짝이면 그 짝의 첫 자리(받침이 있을 때 글자)의 위치, 아니면 -1 */
function pairOf(first: string, second: string): number {
  for (let index = 0; index < PAIRS.length; index += 2) {
    const batchim = PAIRS.charAt(index);
    const open = PAIRS.charAt(index + 1);
    if ((first === batchim && second === open) || (first === open && second === batchim)) {
      return index;
    }
  }
  return -1;
}

/**
 * 값 바로 뒤에 적힌 조사 표기(`JOSA_MARKER_SOURCE`에 맞는 글)를 고른다.
 * 고를 수 없으면 표기를 그대로 돌려준다.
 */
export function chooseJosa(value: string, marker: string): string {
  const match = MARKER.exec(marker);
  if (match === null) return marker;
  const [whole, closers = ''] = match;
  const optional = match[2] === undefined;
  const first = (optional ? match[4] : match[2]) ?? '';
  const second = (optional ? match[5] : match[3]) ?? '';
  const pair = pairOf(first, second);
  if (pair < 0 && !(optional && (first === '으' || first === '이'))) return marker;
  const ending = josaEnding(value);
  if (ending === undefined) return marker;
  const rest = marker.slice(whole.length);
  if (pair >= 0) return closers + PAIRS.charAt(pair + (ending === 'none' ? 1 : 0)) + rest;
  // (으)로: 받침이 없거나 ㄹ 받침이면 "로". (이)나: 받침이 없으면 "나"
  const add = first === '으' ? ending === 'other' : ending !== 'none';
  return closers + (add ? first + second : second) + rest;
}
