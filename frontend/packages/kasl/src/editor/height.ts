import type { Editor } from '@tiptap/core';
import { NodeSelection } from '@tiptap/pm/state';
import { visibleTop } from '../headless/a11y/visible-top.ts';

/**
 * 스크롤해 보일 때 가장자리에 남기는 자리(px). 틀은 `editor.css`의 위아래 여백 2rem의 반이고, 커서는 편집 영역의 안쪽 여백과 같다.
 * ProseMirror의 `scrollMargin`에도 쓴다
 */
export const SCROLL_MARGIN = 16;

/** 편집기 틀의 위아래 테두리(px, `editor.css`) */
const FRAME_BORDER = 2;

/**
 * 편집기 틀이 창보다 높아지지 않게 하는 데 쓰는 높이를 재어 CSS 변수로 넣는다(한도의 셈과 이유는 `editor.css`에 있다).
 *
 * - `--kasl-editor-tools`: 도구 모음. "작성할 자리" 줄(처리방침 편집)이 틀 위에 있으면 그것까지. 폭이 바뀌면 줄 수가 달라진다.
 * - `--kasl-editor-extra`: 도구 모음 아래에 열린 찾기 줄·현재 서식 상자.
 *
 * - `--kasl-editor-below`: 틀 아래 상태 영역의 접힌 높이. 길어지는 부분(`data-kasl-status-grows`)은 빼므로 검사 목록이 늘거나 펼쳐도 편집 영역이
 *   줄지 않는다.
 *
 * 돌려준 함수로 재기를 멈춘다. 열린 줄만큼 편집 영역이 줄면서 커서가 아래로 가려지면 그만큼 스크롤해 계속 보이게 한다.
 */
export function trackEditorHeight(
  wrapper: HTMLElement | null,
  frame: HTMLElement | null,
  head: HTMLElement | null,
  editor: Editor,
): (() => void) | undefined {
  const toolbar = head?.firstElementChild;
  if (wrapper === null || frame === null || head === null || !(toolbar instanceof HTMLElement)) {
    return undefined;
  }
  const status = frame.nextElementSibling;
  let extra = 0;
  const measure = () => {
    const above = frame.getBoundingClientRect().top - wrapper.getBoundingClientRect().top;
    const tools = toolbar.getBoundingClientRect().height;
    const opened = Math.max(0, head.getBoundingClientRect().height - tools);
    // 편집 영역의 한도를 다시 정하기 전이라 틀은 새로 열린 줄만큼만 늘어나 있다
    const bottomBefore = frame.getBoundingClientRect().bottom - (opened - extra);
    const keepCaret = opened > extra && !editor.isDestroyed ? caretKeeper(editor) : undefined;
    frame.style.setProperty('--kasl-editor-tools', `${String(above + tools)}px`);
    frame.style.setProperty('--kasl-editor-extra', `${String(opened)}px`);
    frame.style.setProperty('--kasl-editor-below', `${String(restingHeight(status))}px`);
    keepCaret?.();
    // 새로 열린 줄은 도구 모음 아래에 있다. 도구 모음이 창 밖이면 열어도 보이지 않으므로 함께 보이게 한다
    if (keepCaret !== undefined) revealTools(editor);
    // 틀의 안쪽 여백과 테두리만 창 밖이었으면 맨 아래 줄은 보이던 것이다
    if (opened > extra && bottomBefore - SCROLL_MARGIN - FRAME_BORDER <= window.innerHeight) {
      revealBottom(frame);
    }
    extra = opened;
  };
  measure();
  if (typeof ResizeObserver === 'undefined') return undefined;
  const observer = new ResizeObserver(measure);
  observer.observe(toolbar);
  observer.observe(head);
  if (status !== null) observer.observe(status);
  // 틀 위의 "작성할 자리" 줄(있을 때만)
  if (frame.previousElementSibling !== null) observer.observe(frame.previousElementSibling);
  return () => {
    observer.disconnect();
  };
}

/** 상태 영역의 높이에서 내용에 따라 길어지는 부분을 뺀 높이 */
function restingHeight(status: Element | null): number {
  if (status === null) return 0;
  let height = status.getBoundingClientRect().height;
  for (const part of status.querySelectorAll('[data-kasl-status-grows]')) {
    // 닫힌 `<details>`의 내용은 자리를 차지하지 않는다
    if (part.closest('details:not([open])') !== null) continue;
    const { marginTop } = getComputedStyle(part);
    height -= part.getBoundingClientRect().height + (Number.parseFloat(marginTop) || 0);
  }
  return Math.max(0, height);
}

/** 지금 보이는 커서가 편집 영역이 줄어든 뒤에도 보이게 스크롤하는 함수. 커서가 이미 보이지 않으면 아무 일도 하지 않는다 */
function caretKeeper({ view, state }: Editor): () => void {
  const content = view.dom;
  // 편집 영역이 줄면 브라우저가 페이지를 함께 스크롤하기도 하므로 창이 아니라 편집 영역의 처음부터 잰다
  const caret = view.coordsAtPos(state.selection.head).bottom - content.getBoundingClientRect().top;
  if (caret > content.clientHeight) return () => undefined;
  return () => {
    const hidden = caret - content.clientHeight;
    if (hidden > 0) content.scrollTop += hidden + SCROLL_MARGIN;
  };
}

/**
 * 열린 줄 때문에 창 아래로 나간 편집기 틀의 끝을 다시 보이게 한다. 편집 영역이 상태 영역의 자리를 내주느라 이미 작으면 줄이는 대신
 * 틀이 상태 영역의 자리로 늘어나기 때문이다(`editor.css`의 16rem). 도구 모음이 창 위로 나갈 만큼은 스크롤하지 않는다.
 */
function revealBottom(frame: HTMLElement): void {
  const { top, bottom } = frame.getBoundingClientRect();
  const above =
    (frame.parentElement?.getBoundingClientRect().top ?? top) - visibleTop() - SCROLL_MARGIN;
  if (bottom <= window.innerHeight || above <= 0) return;
  window.scrollBy({
    top: Math.min(bottom - window.innerHeight + SCROLL_MARGIN, above),
    behavior: 'instant',
  });
}

/**
 * 도구 모음이 창 위로(고정한 머리글 밑으로) 나가 있으면 편집기 틀의 처음을 창에 맞춘다. 커서를 보이게 스크롤하기 직전에 부른다. 틀이 창보다 높지 않으므로
 * 그 뒤에는 도구 모음과 커서가 함께 보인다. 한도를 두지 않은 낮은 창에서 틀이 창보다 높으면 두 가지를 함께 보일 수 없어 그대로 둔다.
 */
export function revealTools({ view }: Pick<Editor, 'view'>): void {
  const frame = view.dom.closest('.kasl-editor-frame');
  // 틀 위의 "작성할 자리" 줄까지 함께 보인다
  const top = frame?.parentElement?.getBoundingClientRect().top;
  const edge = visibleTop();
  if (frame === null || top === undefined || top >= edge) return;
  if (frame.getBoundingClientRect().bottom - top + SCROLL_MARGIN > window.innerHeight - edge)
    return;
  window.scrollBy({ top: top - edge - SCROLL_MARGIN, behavior: 'instant' });
}

/**
 * 지금 선택(이동한 자리, 찾은 글)을 도구 모음과 함께 보이게 스크롤한다. ProseMirror의 `scrollIntoView`는 초점이 편집 영역에 있을
 * 때만 스크롤하므로, 찾기 칸·도구 모음·검사 목록의 [이동]처럼 초점이 밖에 있는 동작은 이것을 쓴다.
 */
export function showSelection({ view, state }: Editor): void {
  revealTools({ view });
  const { selection } = state;
  const node = selection instanceof NodeSelection ? view.nodeDOM(selection.from) : null;
  const rect = () =>
    node instanceof Element ? node.getBoundingClientRect() : view.coordsAtPos(selection.head);
  const area = view.dom.getBoundingClientRect();
  view.dom.scrollTop += distance(rect(), area.top, area.bottom);
  window.scrollBy({ top: distance(rect(), visibleTop(), window.innerHeight), behavior: 'instant' });
}

/** 상자를 위아래 경계 안에 들이려면 스크롤할 거리. 이미 들어 있으면 0이고, 경계보다 높은 상자(큰 이미지)는 처음부터 보인다 */
function distance(rect: { top: number; bottom: number }, top: number, bottom: number): number {
  if (rect.top < top || rect.bottom - rect.top > bottom - top) {
    return rect.top - top - SCROLL_MARGIN;
  }
  return rect.bottom > bottom ? rect.bottom - bottom + SCROLL_MARGIN : 0;
}
