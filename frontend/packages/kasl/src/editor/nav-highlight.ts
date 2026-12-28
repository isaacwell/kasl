import { Extension } from '@tiptap/core';
import { type EditorState, Plugin, PluginKey, type Transaction } from '@tiptap/pm/state';
import { Decoration, DecorationSet } from '@tiptap/pm/view';

/** 지금 보이는 찾은 곳. `node`면 노드 전체(이미지·동영상·표)를 두른다 */
export interface NavMark {
  from: number;
  to: number;
  node: boolean;
}

const KEY = new PluginKey<NavMark | null>('kaslNavMark');

/** 트랜잭션에 찾은 곳 표시를 바꾸라는 메타를 붙인다. null이면 지운다 */
export function setNavMark(tr: Transaction, mark: NavMark | null): Transaction {
  return tr.setMeta(KEY, { mark });
}

export function navMarkOf(state: EditorState): NavMark | null {
  return KEY.getState(state) ?? null;
}

/**
 * 찾기·구조 단위 이동으로 옮겨 간 곳을 칠한다. 찾기 칸이나 도구 모음에 초점이 있는 동안에는 편집 영역의 선택이
 * 눈에 보이지 않고, 제목으로 옮긴 커서는 화면을 확대하면 찾기 어려우므로 이 표시로 어디인지 보인다. 바탕색만이 아니라 실선 테두리로도 구분한다(1.4.1, 작성할 자리의 점선과 다르다).
 * 편집 화면에만 있는 꾸밈이라 저장본에는 남지 않는다.
 */
export const NavHighlight = Extension.create({
  name: 'kaslNavMark',
  addProseMirrorPlugins() {
    return [
      new Plugin<NavMark | null>({
        key: KEY,
        state: {
          init: () => null,
          apply: (tr, old) => {
            const meta = tr.getMeta(KEY) as { mark: NavMark | null } | undefined;
            if (meta !== undefined) return meta.mark;
            // 글을 고치거나 다른 길로 커서를 옮기면 지운다(지난 자리를 가리키게 되므로)
            return tr.docChanged || tr.selectionSet ? null : old;
          },
        },
        props: {
          decorations: (state) => {
            const mark = KEY.getState(state);
            if (mark === null || mark === undefined) return DecorationSet.empty;
            const decoration = mark.node
              ? Decoration.node(mark.from, mark.to, { class: 'kasl-nav-current' })
              : Decoration.inline(mark.from, mark.to, { class: 'kasl-nav-current' });
            return DecorationSet.create(state.doc, [decoration]);
          },
        },
      }),
    ];
  },
});
