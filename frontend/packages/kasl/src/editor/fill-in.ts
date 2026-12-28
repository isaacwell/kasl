import { Extension } from '@tiptap/core';
import type { Node as PMNode } from '@tiptap/pm/model';
import { type EditorState, Plugin, PluginKey } from '@tiptap/pm/state';
import { Decoration, DecorationSet } from '@tiptap/pm/view';
import { FILL_IN_WHOLE } from './fill-in-count.ts';

/*
 * 편집기에서 작성할 자리(`[작성 필요: …]`)를 찾아 칠한다. 세는 규칙은 `fill-in-count.ts`에 있다.
 */

/** 본문 안의 자리 하나 */
export interface FillInRange {
  from: number;
  to: number;
  /** 화면에 보이는 글(빈칸은 한 칸으로) */
  text: string;
}

/** 문서에서 작성할 자리를 찾는다. 꾸밈(굵게 등)을 넘어 걸친 표시도 한 자리다 */
export function findFillIns(doc: PMNode): FillInRange[] {
  const found: FillInRange[] = [];
  doc.descendants((node, pos) => {
    if (!node.isTextblock) return true;
    // 잎 노드(줄 나눔, 이미지)를 한 글자로 바꿔 글의 자리와 문서의 자리를 하나씩 맞춘다
    const text = node.textBetween(0, node.content.size, undefined, ' ');
    for (const match of text.matchAll(FILL_IN_WHOLE)) {
      const from = pos + 1 + match.index;
      found.push({
        from,
        to: from + match[0].length,
        text: match[0].replace(/\s+/g, ' '),
      });
    }
    return false;
  });
  return found;
}

interface FillInState {
  ranges: readonly FillInRange[];
  decorations: DecorationSet;
}

const KEY = new PluginKey<FillInState>('kaslFillIn');

function build(doc: PMNode): FillInState {
  const ranges = findFillIns(doc);
  return {
    ranges,
    decorations: DecorationSet.create(
      doc,
      ranges.map((range) => Decoration.inline(range.from, range.to, { class: 'kasl-fill-in' })),
    ),
  };
}

/** 지금 문서의 작성할 자리. 강조를 켜지 않았으면 빈 목록이다 */
export function fillInsOf(state: EditorState): readonly FillInRange[] {
  return KEY.getState(state)?.ranges ?? [];
}

/**
 * 작성할 자리를 칠한다. 편집 화면에만 있는 꾸밈이라 저장본에는 남지 않는다.
 * 처리방침 편집기만 켠다(`RichTextEditorProps.highlightFillIns`).
 */
export const FillInHighlight = Extension.create({
  name: 'kaslFillIn',
  addProseMirrorPlugins() {
    return [
      new Plugin<FillInState>({
        key: KEY,
        state: {
          init: (_, state) => build(state.doc),
          apply: (tr, old) => (tr.docChanged ? build(tr.doc) : old),
        },
        props: {
          decorations: (state) => KEY.getState(state)?.decorations ?? DecorationSet.empty,
        },
      }),
    ];
  },
});
