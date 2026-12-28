/*
 * 본문의 상태를 글로 풀어 쓰는 함수들. `aria-live` 알림과 "현재 서식 읽기"가 쓴다.
 * 화면 낭독기의 서식 알림 설정에 기대지 않고 에디터가 직접 읽어 준다 (ATAG A.2.2.2).
 */
import type { Mark, Node as PMNode } from '@tiptap/pm/model';
import { type EditorState, NodeSelection } from '@tiptap/pm/state';
import { type BlockType, type BlockTypeValue, headingName, isHeadingLevel } from './block-type.ts';
import { describeColor } from './contrast.ts';
import type { Translate } from './i18n.ts';
import { imageAttrs } from './lint.ts';
import { type CellPosition, cellPosition } from './table-info.ts';
import type { EditorLanguage } from './types.ts';
import { cleanVideoTitle, videoAttrs, videoProblems } from './video.ts';

/** 이미지 노드의 설명 상태 */
export function describeImage(node: PMNode, t: Translate): string {
  const image = imageAttrs(node);
  switch (image.altState) {
    case 'DESCRIBED':
      return t('kasl.editor.image.described', { alt: image.alt });
    case 'DECORATIVE':
      return t('kasl.editor.image.decorative');
    case 'REQUESTED':
      return t('kasl.editor.image.requested');
    default:
      return t('kasl.editor.image.noDescription');
  }
}

/** 동영상 노드 (편집 화면의 표시와 선택했을 때의 알림). 고칠 것이 있으면 끝에 그것을 말한다 */
export function describeVideo(node: PMNode, t: Translate | undefined): string {
  if (t === undefined) return '';
  const video = videoAttrs(node);
  const title = cleanVideoTitle(video.title);
  const sound =
    video.sound === 'speech'
      ? t(
          video.hasCaptions
            ? 'kasl.editor.video.state.speech'
            : 'kasl.editor.video.state.speechNoCaptions',
        )
      : video.sound === 'music'
        ? t('kasl.editor.video.state.music')
        : video.sound === 'none'
          ? t('kasl.editor.video.state.none')
          : t('kasl.editor.video.state.noSound');
  const summary = t('kasl.editor.video.summary', {
    title: title === '' ? t('kasl.editor.video.untitled') : title,
    provider: video.provider,
    id: video.videoId,
    sound,
    transcript: t(
      video.transcript.trim() === ''
        ? 'kasl.editor.video.transcriptNo'
        : 'kasl.editor.video.transcriptYes',
    ),
  });
  return videoProblems(video).length === 0
    ? summary
    : t('kasl.editor.video.summaryProblem', { summary });
}

/** 칸의 자리: "2행 3열 (전체 4행 3열)" */
export function describeCell(position: CellPosition, t: Translate): string {
  const merged = position.toRow !== position.row || position.toColumn !== position.column;
  return merged
    ? t('kasl.editor.table.positionMerged', { ...position })
    : t('kasl.editor.table.position', { ...position });
}

/** 색: "어두운 파랑 #1a56db" */
export function describeColorValue(hex: string, t: Translate): string {
  const { name, tone } = describeColor(hex);
  const base = t(`kasl.editor.color.${name}`);
  const named =
    tone === 'plain'
      ? base
      : t(tone === 'dark' ? 'kasl.editor.color.dark' : 'kasl.editor.color.light', { name: base });
  return `${named} ${hex}`;
}

function languageName(code: string, languages: readonly EditorLanguage[]): string {
  const found = languages.find((language) => language.code.toLowerCase() === code.toLowerCase());
  return found === undefined ? code : `${found.label}(${code})`;
}

function blockTypeOfNode(node: PMNode): BlockType | null {
  if (node.type.name === 'paragraph') return 'paragraph';
  if (node.type.name !== 'heading') return null;
  const level = Number(node.attrs['level']);
  return isHeadingLevel(level) ? `h${level}` : null;
}

/**
 * 지금 선택의 문단 모양(도구 모음의 "문단 모양" 값). 커서면 커서가 놓인 글 블록, 범위면 범위가 걸친 글 블록이
 * 모두 같을 때 그 모양이고 섞였으면 `mixed`다. 이미지·동영상·가로줄을 골랐으면 `none`이다.
 */
export function blockTypeOf(state: EditorState): BlockTypeValue {
  const { selection } = state;
  if (selection instanceof NodeSelection && !selection.node.isTextblock) return 'none';
  if (selection.empty) return blockTypeOfNode(selection.$from.parent) ?? 'none';
  const found = new Set<BlockType | null>();
  state.doc.nodesBetween(selection.from, selection.to, (node) => {
    if (!node.isTextblock) return true;
    found.add(blockTypeOfNode(node));
    return false;
  });
  if (found.size > 1) return 'mixed';
  const [only] = found;
  return only ?? 'none';
}

/** 커서가 놓인 블록의 종류: "대제목", "번호 목록 항목", "인용 안의 본문 문단" */
export function describeBlock(state: EditorState, t: Translate): string {
  const { selection } = state;
  if (selection instanceof NodeSelection) {
    switch (selection.node.type.name) {
      case 'kaslImage':
        return t('kasl.editor.format.image');
      case 'kaslVideo':
        return t('kasl.editor.format.video');
      case 'kaslMissingImage':
        return t('kasl.editor.format.missingImage');
      case 'horizontalRule':
        return t('kasl.editor.format.rule');
      default:
        break;
    }
  }
  const { $from } = selection;
  const parts: string[] = [];
  let listDepth = 0;
  let listKind: 'bulletList' | 'orderedList' | null = null;
  let inQuote = false;
  for (let depth = $from.depth; depth > 0; depth -= 1) {
    const name = $from.node(depth).type.name;
    if (name === 'bulletList' || name === 'orderedList') {
      listDepth += 1;
      listKind ??= name;
    } else if (name === 'blockquote') {
      inQuote = true;
    }
  }
  if (inQuote) parts.push(t('kasl.editor.format.quote'));
  if (listKind !== null) {
    parts.push(
      t(
        listKind === 'bulletList'
          ? 'kasl.editor.format.bulletItem'
          : 'kasl.editor.format.orderedItem',
      ),
    );
    if (listDepth > 1) parts.push(t('kasl.editor.format.listDepth', { depth: listDepth }));
  } else if ($from.parent.type.name === 'heading') {
    parts.push(headingName(Number($from.parent.attrs['level']), t));
  } else if (!inQuote) {
    parts.push(t('kasl.editor.format.paragraph'));
  }
  return parts.join(' ');
}

function marksAt(state: EditorState): readonly Mark[] {
  const { selection } = state;
  if (selection.empty) return state.storedMarks ?? selection.$from.marks();
  // 범위를 골랐으면 그 범위의 첫 글자를 기준으로 읽는다
  let marks: readonly Mark[] = [];
  let found = false;
  state.doc.nodesBetween(selection.from, selection.to, (node) => {
    if (!found && node.isText) {
      marks = node.marks;
      found = true;
    }
    return !found;
  });
  return marks;
}

/**
 * "현재 서식 읽기": 지금 위치의 문단 종류(제목 단계), 굵게·기울임, 글자 색(이름과 값), 언어, 링크,
 * 표 안이면 표 제목과 행·열 위치, 이미지·동영상이면 그 설명을 한 문장씩 이어 돌려준다.
 */
export function describeFormat(
  state: EditorState,
  t: Translate,
  languages: readonly EditorLanguage[],
): string {
  const parts: string[] = [describeBlock(state, t)];
  const { selection } = state;

  if (selection instanceof NodeSelection) {
    const { node } = selection;
    if (node.type.name === 'kaslImage') parts.push(describeImage(node, t));
    else if (node.type.name === 'kaslVideo') parts.push(describeVideo(node, t));
  } else {
    const marks = marksAt(state);
    const has = (name: string) => marks.some((mark) => mark.type.name === name);
    const style: string[] = [];
    if (has('bold')) style.push(t('kasl.editor.format.bold'));
    if (has('italic')) style.push(t('kasl.editor.format.italic'));
    parts.push(style.length === 0 ? t('kasl.editor.format.plain') : style.join(', '));

    const color = marks.find((mark) => mark.type.name === 'textColor');
    if (color !== undefined) {
      parts.push(
        t('kasl.editor.format.color', {
          color: describeColorValue(String(color.attrs['color']), t),
        }),
      );
    }
    const lang = marks.find((mark) => mark.type.name === 'lang');
    if (lang !== undefined) {
      parts.push(
        t('kasl.editor.format.lang', { name: languageName(String(lang.attrs['lang']), languages) }),
      );
    }
    const blockLang: unknown = selection.$from.parent.attrs['lang'];
    if (typeof blockLang === 'string') {
      parts.push(t('kasl.editor.format.blockLang', { name: languageName(blockLang, languages) }));
    }
    const link = marks.find((mark) => mark.type.name === 'link');
    if (link !== undefined) {
      parts.push(
        t(
          link.attrs['newWindow'] === true
            ? 'kasl.editor.format.linkNewWindow'
            : 'kasl.editor.format.link',
          { href: String(link.attrs['href']) },
        ),
      );
    }
  }

  const cell = cellPosition(state);
  if (cell !== null) {
    parts.push(
      t('kasl.editor.format.table', {
        title: cell.title === '' ? t('kasl.editor.table.untitled') : cell.title,
        position: describeCell(cell, t),
      }),
    );
    if (cell.header) parts.push(t('kasl.editor.format.headerCell'));
  }
  return parts.join('. ');
}
