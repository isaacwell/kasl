/**
 * 댓글 본문의 링크 찾기. 서버의 `CommentTexts.links`와 같은 규칙이고 두 쪽의 테스트가 같은 테스트 표
 * (`test/fixtures/comment-links.json`)를 읽는다.
 *
 * - `http://`·`https://`로 시작해 공백·꺾쇠·따옴표 앞까지를 주소로 자르고, 끝의 `.`·`,`·`)`는 뺀다.
 * - URL로 다시 읽어 `http:`·`https:`이고 호스트가 있을 때만 링크다. `javascript:`·`data:`·상대 주소·`www.`만 있는 글은 링크가 아니다.
 */
const LINK = /https?:\/\/[^\s<>"']+/giu;
const TRAILING = '.,)';

/** 본문을 이루는 조각: 글자 또는 링크 */
export type TextPiece = { kind: 'text'; text: string } | { kind: 'link'; text: string };

function trimTrailing(candidate: string): string {
  let end = candidate.length;
  while (end > 0 && TRAILING.includes(candidate.charAt(end - 1))) end -= 1;
  return candidate.slice(0, end);
}

function isWebLink(candidate: string): boolean {
  try {
    const url = new URL(candidate);
    return (url.protocol === 'http:' || url.protocol === 'https:') && url.hostname !== '';
  } catch {
    return false;
  }
}

/** 본문에서 링크로 그릴 주소들(나온 순서) */
export function findLinks(text: string): string[] {
  return splitLinks(text)
    .filter((piece) => piece.kind === 'link')
    .map((piece) => piece.text);
}

/** 본문을 글자와 링크의 조각으로 나눈다. 링크가 아닌 것은 글자 그대로 둔다 */
export function splitLinks(text: string): TextPiece[] {
  const pieces: TextPiece[] = [];
  let position = 0;
  for (const match of text.matchAll(LINK)) {
    const start = match.index;
    const candidate = trimTrailing(match[0]);
    if (candidate === '' || !isWebLink(candidate)) continue;
    if (start > position) pieces.push({ kind: 'text', text: text.slice(position, start) });
    pieces.push({ kind: 'link', text: candidate });
    position = start + candidate.length;
  }
  if (position < text.length) pieces.push({ kind: 'text', text: text.slice(position) });
  return pieces;
}
