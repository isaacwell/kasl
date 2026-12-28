/*
 * 작성할 자리(`[작성 필요: …]`)를 센다. 처리방침·내부 관리계획·아동용 안내의 초안에서 사이트가 채워야 하는 곳이다.
 * 세는 규칙은 서버의 `PolicyDocuments.placeholders`와 같다: 두 쪽이 같은 테스트 표(`test/fixtures/policy-fill-in.json`)를 읽는다.
 * 편집기 구현(Tiptap)을 가져오지 않는다: 화면이 관리자 기본 번들에서 쓴다.
 */

/** 표시의 시작. 낱말 사이의 빈칸은 몇 개여도(없어도) 된다 */
const START = /\[작성\s*필요/g;

/** 편집기에서 칠할 범위: 시작부터 닫는 대괄호까지. 닫는 괄호가 없으면 그 문단 끝까지 */
export const FILL_IN_WHOLE = /\[작성\s*필요[^\]]*\]?/g;

const TAG = /<[^>]*>/g;
const ENTITY = /&(#x[0-9a-f]+|#[0-9]+|[a-z]+);/gi;
const NAMED: Readonly<Record<string, string>> = {
  amp: '&',
  lt: '<',
  gt: '>',
  quot: '"',
  apos: "'",
  nbsp: ' ',
};

function unescapeHtml(text: string): string {
  return text.replace(ENTITY, (whole, name: string) => {
    if (name.startsWith('#x') || name.startsWith('#X')) {
      return String.fromCodePoint(Number.parseInt(name.slice(2), 16));
    }
    if (name.startsWith('#')) return String.fromCodePoint(Number.parseInt(name.slice(1), 10));
    return NAMED[name.toLowerCase()] ?? whole;
  });
}

/** 저장본 HTML에 남은 작성할 자리의 수. 태그 사이에 걸친 표시도 센다 */
export function fillInCount(html: string): number {
  const text = unescapeHtml(html.replace(TAG, '')).replace(/\s+/g, ' ');
  return text.match(START)?.length ?? 0;
}
