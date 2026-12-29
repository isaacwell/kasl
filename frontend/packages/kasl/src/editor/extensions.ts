import {
  type Attribute,
  type Editor,
  Extension,
  type JSONContent,
  Mark,
  Node,
  type NodeViewRenderer,
} from '@tiptap/core';
import { Link } from '@tiptap/extension-link';
import { OrderedList } from '@tiptap/extension-list';
import {
  Table,
  TableCell,
  TableHeader,
  type TableOptions,
  TableRow,
} from '@tiptap/extension-table';
import {
  Fragment,
  DOMParser as PMDOMParser,
  type Node as PMNode,
  type Slice,
} from '@tiptap/pm/model';
import {
  type EditorState,
  NodeSelection,
  Plugin,
  PluginKey,
  Selection,
  TextSelection,
  type Transaction,
} from '@tiptap/pm/state';
import { CellSelection, mergeCells, selectedRect } from '@tiptap/pm/tables';
import StarterKit from '@tiptap/starter-kit';
import type { ImageDescription } from './upload/alt.ts';
import {
  FILE_ID_RE,
  HREF_RE,
  LANG_RE,
  TABLE_MAX_COLUMNS,
  TABLE_MAX_ROWS,
  VIDEO_ID_RE,
  VIDEO_PROVIDER_RE,
} from './allowlist.ts';
import { type ContentBackground, HEX_RE, TEXT_CONTRAST, adjustForDark } from './contrast.ts';
import type { Translate } from './i18n.ts';
import { describeVideo } from './describe.ts';
import { createImageView } from './image-view.ts';
import { cleanLabel, cleanTranscript } from './lint.ts';
import { findTablePos } from './table-info.ts';
import {
  cleanVideoTitle,
  descriptionChoices,
  isVideoDescription,
  isVideoSound,
  videoAttrs,
  videoProblems,
} from './video.ts';
import { COPY_FROM_ATTRIBUTE, type PasteReport, cleanPastedHTML, plainToHTML } from './paste.ts';
import type { EditorServices } from './types.ts';

declare module '@tiptap/core' {
  interface Commands<ReturnType> {
    kaslTable: {
      /** 지금 칸을 오른쪽 또는 아래 칸과 합친다. 칸을 여러 개 고르지 않아도 되는 병합이다 */
      mergeWithNeighbor: (direction: 'right' | 'down') => ReturnType;
    };
    blockLang: {
      /** 선택한 문단(제목)의 언어를 정한다. null이면 지운다 */
      setBlockLang: (lang: string | null) => ReturnType;
    };
  }
}

export type EditKind = 'image' | 'table' | 'video';

/** 에디터 확장이 화면(React)과 주고받는 것 */
export interface ExtensionContext {
  t: Translate;
  background: ContentBackground;
  getImageSource: EditorServices['getImageSource'];
  /** 파일 id → 설명. 저장본에는 설명이 없으므로 HTML을 읽을 때 여기서 채운다 */
  descriptions: Map<string, ImageDescription>;
  /** 파일 id → 원래 파일 이름 */
  fileNames: Map<string, string>;
  /** 본문에 이미지를 넣을 수 있는지. 기본 true. false면 붙여넣거나 끌어 놓은 이미지를 뺀다 */
  images?: boolean;
  /** 이 글에서 쓸 수 있다고 확인된 파일 id (처음 불러온 본문과 이 화면에서 올린 것) */
  knownFiles: Set<string>;
  /** 노드에서 Enter를 누르거나 노드의 편집 버튼을 눌렀을 때 */
  onRequestEdit: (kind: EditKind, pos: number) => void;
  /** 이미지 자리 표시에서 Enter: 이미지를 올려 바꾼다. `alt`는 자리 표시에 남은 원본 설명(없으면 빈 문자열) */
  onRequestReplace: (pos: number, alt: string) => void;
  /** 붙여넣기(끌어 놓기)가 본문에 반영된 뒤 한 번 */
  onPaste: (report: PasteReport) => void;
  /** 글자 없이 이미지 파일만 붙여 넣었거나(화면 캡처) 이미지 파일을 끌어 놓았을 때 */
  onImageFiles: (files: File[], from: 'paste' | 'drop') => void;
  /** 이미지가 아닌 파일을 끌어 놓아 넣지 않았을 때. 이미지를 받지 않는 본문이면 함께 놓은 이미지까지 센다 */
  onFilesRefused?: (count: number) => void;
  /** 이미지를 받지 않는 본문에 이미지만 붙여넣거나 끌어 놓아 아무것도 넣지 않았을 때 */
  onImagesRefused?: (count: number) => void;
  /** 표의 마지막 칸에서 Tab으로 새 행이 생겼을 때 */
  onRowAdded: () => void;
  /** 단축키로 굵게·기울임을 바꿨을 때 */
  onMarkToggled: (mark: 'bold' | 'italic') => void;
  /** 표의 칸 안에 올 수 없는 블록(제목, 인용, 구분선, 동영상, 표)을 에디터가 고쳤을 때. 무엇을 고쳤는지 알린다 */
  onCellContentFixed?: (kinds: readonly CellFixKind[]) => void;
}

/** 칸 안에서 고친 블록의 종류 */
export type CellFixKind = 'heading' | 'blockquote' | 'rule' | 'video' | 'table';

const cleanLang = (value: string | null): string | null =>
  value !== null && LANG_RE.test(value) ? value : null;

/* ---------- 표: caption(제목 필수 + 요약 선택), 표 안의 표 금지 ---------- */

// 칸 안에는 문단·목록·이미지만 온다. table이 없으므로 표 안의 표는 문서 구조에서 막힌다
const CELL_CONTENT = '(paragraph | bulletList | orderedList | kaslImage | kaslMissingImage)+';

function spanAttribute(name: 'colspan' | 'rowspan'): Attribute {
  // 표의 상한을 넘는 병합 값은 읽지 않는다(본문 하나로 출력 단계의 메모리를 다 쓰게 할 수 있다)
  const max = name === 'colspan' ? TABLE_MAX_COLUMNS : TABLE_MAX_ROWS;
  return {
    default: 1,
    parseHTML: (element: HTMLElement) => {
      const value = Number(element.getAttribute(name));
      return Number.isInteger(value) && value >= 1 && value <= max ? value : 1;
    },
    renderHTML: (attributes: Record<string, unknown>) =>
      attributes[name] === 1 ? {} : { [name]: attributes[name] },
  };
}

function cellAttributes(): Record<string, Attribute> {
  return {
    colspan: spanAttribute('colspan'),
    rowspan: spanAttribute('rowspan'),
    // 표 라이브러리가 읽는 속성이라 모델에는 두되 저장본에는 내지 않는다
    colwidth: { default: null, rendered: false, parseHTML: () => null },
  };
}

const KaslTableCell = TableCell.extend({ content: CELL_CONTENT, addAttributes: cellAttributes });
const KaslTableHeader = TableHeader.extend({
  content: CELL_CONTENT,
  addAttributes: cellAttributes,
});

interface KaslTableOptions extends TableOptions {
  context: ExtensionContext | null;
}

const KaslTable = Table.extend<KaslTableOptions>({
  addOptions() {
    const parent = this.parent?.();
    return {
      HTMLAttributes: {},
      handleWidth: 5,
      cellMinWidth: 25,
      lastColumnResizable: true,
      allowTableNodeSelection: false,
      renderWrapper: false,
      ...parent,
      View: null,
      resizable: false,
      context: null,
    };
  },
  addAttributes() {
    return {
      title: {
        default: '',
        rendered: false,
        parseHTML: (element: HTMLElement) => {
          const caption = element.querySelector(':scope > caption');
          if (caption === null) return '';
          const title = caption.querySelector('[data-kasl-table-title]');
          if (title !== null) return title.textContent.trim();
          // 붙여 넣은 표: caption에서 요약을 뺀 글자를 제목으로 쓴다
          const clone = caption.cloneNode(true) as HTMLElement;
          clone.querySelector('[data-kasl-table-summary]')?.remove();
          return clone.textContent.replace(/\s+/g, ' ').trim();
        },
      },
      summary: {
        default: '',
        rendered: false,
        parseHTML: (element: HTMLElement) =>
          element.querySelector(':scope > caption [data-kasl-table-summary]')?.textContent.trim() ??
          '',
      },
    };
  },
  parseHTML() {
    // caption은 표의 속성으로만 읽는다. 무시하지 않으면 그 글자가 칸으로 들어온다
    return [{ tag: 'table' }, { tag: 'caption', ignore: true }, { tag: 'colgroup', ignore: true }];
  },
  // 저장본: style·colgroup·id 없이 caption + tbody만
  renderHTML({ node }) {
    // 제목과 요약은 한 줄 글자다: 이어진 빈칸은 한 칸으로, 앞뒤 빈칸은 뗀다
    const title = cleanLabel(String(node.attrs['title'] ?? ''));
    const summary = cleanLabel(String(node.attrs['summary'] ?? ''));
    const caption: unknown[] = ['caption', {}, ['span', { 'data-kasl-table-title': '' }, title]];
    if (summary !== '') caption.push(['span', { 'data-kasl-table-summary': '' }, summary]);
    return ['table', {}, caption, ['tbody', 0]];
  },
  // 편집 화면: 진짜 <table><caption>. caption은 표 제목 대화상자로만 고친다
  addNodeView(): NodeViewRenderer {
    return ({ node }) => {
      const t = this.options.context?.t;
      let current = node;
      const dom = document.createElement('table');
      const caption = document.createElement('caption');
      caption.contentEditable = 'false';
      const tbody = document.createElement('tbody');
      dom.append(caption, tbody);
      const paint = () => {
        const title = String(current.attrs['title'] ?? '');
        const summary = String(current.attrs['summary'] ?? '');
        const titleElement = document.createElement('span');
        titleElement.className = 'kasl-table-title';
        titleElement.textContent =
          title === '' ? (t?.('kasl.editor.table.titleMissing') ?? '') : title;
        caption.replaceChildren(titleElement);
        if (summary !== '') {
          const summaryElement = document.createElement('span');
          summaryElement.className = 'kasl-table-summary';
          summaryElement.textContent = summary;
          caption.append(' ', summaryElement);
        }
        dom.toggleAttribute('data-invalid', title === '');
      };
      paint();
      return {
        dom,
        contentDOM: tbody,
        update: (next: PMNode) => {
          if (next.type !== current.type) return false;
          current = next;
          paint();
          return true;
        },
        ignoreMutation: (mutation) =>
          mutation.type !== 'selection' &&
          (caption.contains(mutation.target) || mutation.target === dom),
      };
    };
  },
  addCommands() {
    return {
      ...this.parent?.(),
      mergeWithNeighbor:
        (direction) =>
        ({ state, tr, dispatch }) => {
          let rect;
          try {
            rect = selectedRect(state);
          } catch {
            return false;
          }
          const { map, tableStart } = rect;
          const right = direction === 'right' ? rect.right + 1 : rect.right;
          const bottom = direction === 'down' ? rect.bottom + 1 : rect.bottom;
          if (right > map.width || bottom > map.height) return false;
          const anchor = map.map[rect.top * map.width + rect.left];
          const head = map.map[(bottom - 1) * map.width + (right - 1)];
          if (anchor === undefined || head === undefined) return false;
          // Tiptap 명령의 state는 공유 트랜잭션(tr)을 비추는 창이고, state.tr을 읽을 때에만
          // 선택과 문서를 tr에서 다시 가져온다. 선택을 tr에 넣은 뒤 state.tr을 한 번 읽어야
          // 이어서 부르는 표 라이브러리의 명령이 새 선택을 본다
          tr.setSelection(CellSelection.create(tr.doc, tableStart + anchor, tableStart + head));
          if (state.tr !== tr) return false;
          return mergeCells(state, dispatch);
        },
    };
  },
  addKeyboardShortcuts() {
    return {
      ...this.parent?.(),
      // Tab은 다음 칸, 마지막 칸에서는 새 행을 만든다. 표 밖으로는 화살표 키, 편집 영역 밖으로는 Esc 뒤 Tab
      Tab: () => {
        if (this.editor.commands.goToNextCell()) return true;
        if (!this.editor.can().addRowAfter()) return false;
        const added = this.editor.chain().addRowAfter().goToNextCell().run();
        if (added) this.options.context?.onRowAdded();
        return added;
      },
      // 표 안에서 Alt+Enter: 표 제목·요약 대화상자
      'Alt-Enter': () => {
        const pos = findTablePos(this.editor.state);
        if (pos === null) return false;
        this.options.context?.onRequestEdit('table', pos);
        return true;
      },
    };
  },
});

/* ---------- 칸 안에는 문단·목록·이미지만 (칸 안 목록의 항목도 칸 안이다) ---------- */

const CELL_NAMES = new Set(['tableCell', 'tableHeader']);
const CELL_FIX: Readonly<Record<string, CellFixKind>> = {
  heading: 'heading',
  blockquote: 'blockquote',
  horizontalRule: 'rule',
  kaslVideo: 'video',
  table: 'table',
};

/** 칸 안에 놓인, 올 수 없는 블록 하나(문서에서 가장 앞의 것). 없으면 null */
function findCellOffender(doc: PMNode): { node: PMNode; pos: number } | null {
  let found: { node: PMNode; pos: number } | null = null;
  const walk = (node: PMNode, pos: number, inCell: boolean) => {
    node.forEach((child, offset) => {
      if (found !== null) return;
      const at = pos + offset;
      if (inCell && CELL_FIX[child.type.name] !== undefined) {
        found = { node: child, pos: at };
        return;
      }
      if (!child.isLeaf) walk(child, at + 1, inCell || CELL_NAMES.has(child.type.name));
    });
  };
  walk(doc, 0, false);
  return found;
}

/**
 * 칸 안에 놓인 올 수 없는 블록을 고친다. 문서 구조(schema)는 칸에 문단·목록·이미지만 받지만, 칸 안 목록의 **항목**은
 * 보통 항목과 같은 노드라 제목·인용·구분선·동영상·표를 받는다. 서버는 이것들을 조용히 문단으로 바꾸거나 빼므로
 * (동영상이 사라진다) 에디터가 먼저, 글자를 잃지 않는 쪽으로 고친다:
 *
 * - 제목 → 문단(`lang`은 지킨다), 인용 → 안의 블록을 그대로 꺼낸다, 구분선 → 뺀다
 * - 표 → 제목과 칸의 내용을 문단들로 푼다(표 안의 표 없음)
 * - 동영상 → 그 표의 바로 뒤로 옮긴다(동영상과 대본을 잃지 않는다)
 *
 * @returns 고친 종류(중복 없이). 고칠 것이 없으면 빈 배열
 */
export function fixCellContent(tr: Transaction): CellFixKind[] {
  const kinds = new Set<CellFixKind>();
  // 고칠 때마다 문서가 바뀌므로 하나씩 다시 찾는다. 상한은 깨진 문서에서 끝없이 도는 것을 막는다
  for (let round = 0; round < 500; round += 1) {
    const offender = findCellOffender(tr.doc);
    if (offender === null) break;
    const { node, pos } = offender;
    const { schema } = tr.doc.type;
    const paragraph = schema.nodes['paragraph'];
    if (paragraph === undefined) break;
    const kind = CELL_FIX[node.type.name];
    if (kind === undefined) break;
    kinds.add(kind);
    const end = pos + node.nodeSize;
    if (kind === 'heading') {
      const lang: unknown = node.attrs['lang'];
      tr.setNodeMarkup(pos, paragraph, { lang: typeof lang === 'string' ? lang : null });
    } else if (kind === 'blockquote') {
      tr.replaceWith(pos, end, node.content);
    } else if (kind === 'rule') {
      tr.delete(pos, end);
    } else if (kind === 'table') {
      const blocks: PMNode[] = [];
      const title = cleanLabel(String(node.attrs['title'] ?? ''));
      if (title !== '') blocks.push(paragraph.create(null, schema.text(title)));
      node.forEach((row) => {
        row.forEach((cell) => {
          cell.forEach((block) => blocks.push(block));
        });
      });
      tr.replaceWith(pos, end, Fragment.from(blocks.length > 0 ? blocks : [paragraph.create()]));
    } else {
      // 동영상: 가장 바깥 표의 뒤로 옮긴다
      const $pos = tr.doc.resolve(pos);
      let tableDepth = -1;
      for (let depth = 1; depth <= $pos.depth; depth += 1) {
        if ($pos.node(depth).type.name === 'table') {
          tableDepth = depth;
          break;
        }
      }
      if (tableDepth < 0) break;
      const after = $pos.after(tableDepth);
      tr.insert(after, node);
      tr.delete(pos, end);
    }
  }
  return [...kinds];
}

const KaslCellRules = Extension.create<{ context: ExtensionContext | null }>({
  name: 'kaslCellRules',
  addOptions() {
    return { context: null };
  },
  addProseMirrorPlugins() {
    const { context } = this.options;
    return [
      new Plugin({
        key: new PluginKey('kaslCellRules'),
        appendTransaction: (transactions, _old, state) => {
          if (!transactions.some((transaction) => transaction.docChanged)) return null;
          if (findCellOffender(state.doc) === null) return null;
          const tr = state.tr;
          const kinds = fixCellContent(tr);
          if (kinds.length === 0 || !tr.docChanged) return null;
          // 화면이 그린 뒤에 알린다
          setTimeout(() => {
            context?.onCellContentFixed?.(kinds);
          }, 0);
          return tr;
        },
      }),
    ];
  },
});

/* ---------- 이미지: 파일 id만 가진 노드 ---------- */

/** 선택된 노드에서 Enter를 눌렀을 때 부를 일을 건다 */
function enterOnSelected(state: EditorState, name: string, run: (pos: number) => void): boolean {
  const { selection } = state;
  if (selection instanceof NodeSelection && selection.node.type.name === name) {
    run(selection.from);
    return true;
  }
  return false;
}

const KaslImage = Node.create<{ context: ExtensionContext | null }>({
  name: 'kaslImage',
  // Enter 단축키가 기본 키맵보다 먼저 돌게 한다
  priority: 1000,
  group: 'block',
  atom: true,
  selectable: true,
  draggable: false,
  addOptions() {
    return { context: null };
  },
  addAttributes() {
    const described = (element: HTMLElement) =>
      this.options.context?.descriptions.get(element.getAttribute('data-kasl-file') ?? '');
    return {
      fileId: {
        default: null,
        parseHTML: (element: HTMLElement) => element.getAttribute('data-kasl-file'),
        renderHTML: (attributes: Record<string, unknown>) => ({
          'data-kasl-file': attributes['fileId'],
        }),
      },
      // 아래 셋은 저장본 HTML에 넣지 않는다. 글 저장 요청에 따로 실어 보낸다(file_link)
      altState: {
        default: null,
        rendered: false,
        parseHTML: (element: HTMLElement) => described(element)?.altState ?? null,
      },
      alt: {
        default: '',
        rendered: false,
        parseHTML: (element: HTMLElement) => described(element)?.alt ?? '',
      },
      longDesc: {
        default: '',
        rendered: false,
        parseHTML: (element: HTMLElement) => described(element)?.longDescription ?? '',
      },
    };
  },
  parseHTML() {
    return [
      {
        tag: 'img[data-kasl-file]',
        getAttrs: (element: HTMLElement) =>
          FILE_ID_RE.test(element.getAttribute('data-kasl-file') ?? '') ? null : false,
      },
    ];
  },
  renderHTML({ HTMLAttributes }) {
    return ['img', HTMLAttributes];
  },
  addNodeView(): NodeViewRenderer {
    return (props) => {
      const { context } = this.options;
      if (context === null) throw new Error('KaslImage: context가 없습니다');
      return createImageView(props.node, props.getPos, context);
    };
  },
  addKeyboardShortcuts() {
    return {
      Enter: () =>
        enterOnSelected(this.editor.state, this.name, (pos) => {
          this.options.context?.onRequestEdit('image', pos);
        }),
    };
  },
});

/* ---------- 붙여 넣지 못한 이미지의 자리 표시 ---------- */

// 한글·워드에서 복사한 이미지는 파일이 오지 않는다(file:/// 주소뿐). 어디에 있었는지 알 수 있게 자리를 남기고
// 저장 전 검사에서 오류로 잡는다. 저장본에는 나갈 수 없다(허용 목록 밖)
const KaslMissingImage = Node.create<{ context: ExtensionContext | null }>({
  name: 'kaslMissingImage',
  priority: 1000,
  group: 'block',
  atom: true,
  selectable: true,
  draggable: false,
  addOptions() {
    return { context: null };
  },
  addAttributes() {
    const copyFrom = (element: HTMLElement) => {
      const value = element.getAttribute(COPY_FROM_ATTRIBUTE);
      return value !== null && FILE_ID_RE.test(value) ? value : null;
    };
    return {
      alt: {
        default: '',
        parseHTML: (element: HTMLElement) => element.getAttribute('alt') ?? '',
        renderHTML: (attributes: Record<string, unknown>) =>
          attributes['alt'] === '' ? {} : { alt: attributes['alt'] },
      },
      // 다른 글에서 복사한 이미지의 원본 파일 id(힌트). 서버에 사본을 요청하는 동안만 둔다
      copyFrom: {
        default: null,
        rendered: false,
        parseHTML: copyFrom,
      },
      // 사본 만들기의 상태: 'pending'(만드는 중), 'failed'(만들지 못함), null(다른 프로그램에서 온 이미지)
      copyState: {
        default: null,
        rendered: false,
        parseHTML: (element: HTMLElement) => (copyFrom(element) === null ? null : 'pending'),
      },
    };
  },
  parseHTML() {
    return [{ tag: 'img[data-kasl-missing-image]' }];
  },
  renderHTML({ HTMLAttributes }) {
    return ['img', { 'data-kasl-missing-image': '', ...HTMLAttributes }];
  },
  addNodeView(): NodeViewRenderer {
    return ({ node }) => {
      const t = this.options.context?.t;
      const dom = document.createElement('div');
      dom.className = 'kasl-missing-image';
      dom.contentEditable = 'false';
      dom.setAttribute('data-invalid', '');
      const alt = String(node.attrs['alt'] ?? '');
      const state: unknown = node.attrs['copyState'];
      // 사본을 만드는 중이면 그 사실을, 만들지 못했으면 왜 못 넣었는지와 할 일을 글로 보인다(색만으로 구분하지 않는다)
      const key =
        state === 'pending'
          ? 'kasl.editor.missingImage.copying'
          : state === 'failed'
            ? 'kasl.editor.missingImage.copyFailed'
            : 'kasl.editor.missingImage.text';
      dom.setAttribute('data-copy-state', typeof state === 'string' ? state : 'none');
      if (key === 'kasl.editor.missingImage.text') {
        dom.textContent =
          alt === ''
            ? (t?.('kasl.editor.missingImage.text') ?? '')
            : (t?.('kasl.editor.missingImage.textWithAlt', { alt }) ?? '');
      } else {
        dom.textContent =
          alt === ''
            ? (t?.(key) ?? '')
            : `${t?.(key) ?? ''} ${t?.('kasl.editor.missingImage.originalAlt', { alt }) ?? ''}`;
      }
      return { dom, ignoreMutation: () => true };
    };
  },
  addKeyboardShortcuts() {
    return {
      // 선택된 채로 이미지 대화상자를 열면 넣는 이미지가 이 자리를 대신한다. 남은 원본 설명은 대화상자에 미리 채운다
      Enter: () =>
        enterOnSelected(this.editor.state, this.name, (pos) => {
          const alt = String(this.editor.state.doc.nodeAt(pos)?.attrs['alt'] ?? '');
          this.options.context?.onRequestReplace(pos, alt);
        }),
    };
  },
});

/* ---------- 고른 블록 옆에서 한글 조합 ---------- */

/** 글자를 넣는 글쇠의 `KeyboardEvent.code`. 한/영 전환, 화살표, Backspace 같은 글쇠는 고른 블록을 풀지 않는다 */
const TEXT_KEY_CODE_RE =
  /^(?:Key|Digit|Numpad\d|Backquote|Backslash|Minus|Equal|Bracket|Semicolon|Quote|Comma|Period|Slash|Intl)/;

/**
 * 이미지 같은 블록을 고른 채 한글 입력기로 치기 시작하면, 조합이 시작되기 전(keydown)에 커서를 글을 쓸 수 있는 자리로 옮긴다.
 *
 * ProseMirror도 같은 자리로 옮기지만 compositionstart 안에서 옮긴다. Chromium 160은 그때 옮긴 선택을 첫 글자를 넣는 순간
 * 이미지 노드 안의 글자(파일 이름)로 알린다. ProseMirror는 조합 중인 글자를 찾지 못해 그 텍스트 노드를 새로 그리고,
 * 브라우저의 조합이 끊겨 첫 낱자가 남는다("ㅎ한글"). 이미지가 이어져 있으면 친 글이 모두 사라진다.
 */
const KaslComposeBesideBlock = Extension.create({
  name: 'kaslComposeBesideBlock',
  addProseMirrorPlugins() {
    return [
      new Plugin({
        key: new PluginKey('kaslComposeBesideBlock'),
        props: {
          handleDOMEvents: {
            keydown: (view, event) => {
              // 229: 입력기가 글쇠를 가져갔다. key는 OS마다 달라('Process'나 낱자) 어느 글쇠인지는 code로 본다
              // eslint-disable-next-line @typescript-eslint/no-deprecated -- 조합이 시작되기 전에 입력기의 글쇠를 아는 다른 값이 없다
              if (event.keyCode !== 229 || !TEXT_KEY_CODE_RE.test(event.code)) return false;
              if (event.ctrlKey || event.altKey || event.metaKey) return false;
              if (!view.editable || view.composing) return false;
              const { selection } = view.state;
              if (!(selection instanceof NodeSelection) || !selection.node.isBlock) return false;
              // 앞쪽 글의 끝, 없으면 뒤쪽 글의 처음. ProseMirror가 고르는 자리와 같다
              const target =
                Selection.findFrom(selection.$from, -1, true) ??
                Selection.findFrom(selection.$to, 1, true);
              if (target !== null) view.dispatch(view.state.tr.setSelection(target));
              return false;
            },
          },
        },
      }),
    ];
  },
});

/* ---------- 붙여넣기: 정리 + 결과 알림 ---------- */

const KaslPaste = Extension.create<{ context: ExtensionContext | null }>({
  name: 'kaslPaste',
  // 표 확장의 handlePaste(칸에 붙여넣기)보다 먼저 돌아야 알림을 놓치지 않는다
  priority: 1000,
  addOptions() {
    return { context: null };
  },
  addProseMirrorPlugins() {
    const { context } = this.options;
    if (context === null) return [];
    const acceptsImages = context.images ?? true;
    // transformPastedHTML·clipboardTextParser는 조각을 만들기 전에, handlePaste는 만든 뒤 넣기 전에 불린다
    let pending: PasteReport | null = null;
    const flush = () => {
      const report = pending;
      pending = null;
      // 트랜잭션이 반영된 뒤에 알린다
      if (report !== null) {
        setTimeout(() => {
          context.onPaste(report);
        }, 0);
      }
    };
    /**
     * 이 에디터에서 복사한 조각이라도 이 글에서 확인되지 않은 파일 id는 본문에 넣지 않는다. 다른 글의 이미지면
     * 그 자리에 자리 표시를 남기고 서버에 이 글의 사본을 요청한다(받은 새 id만 본문에 들어간다)
     */
    const dropUnknownFiles = (html: string, report: PasteReport): string => {
      if (!acceptsImages) {
        const parsed = new DOMParser().parseFromString(html, 'text/html');
        for (const image of parsed.body.querySelectorAll('img')) {
          image.remove();
          report.imagesOmitted++;
        }
        return report.imagesOmitted === 0 ? html : parsed.body.innerHTML;
      }
      if (!html.includes('data-kasl-file')) return html;
      const parsed = new DOMParser().parseFromString(html, 'text/html');
      for (const image of parsed.body.querySelectorAll('img[data-kasl-file]')) {
        const fileId = image.getAttribute('data-kasl-file') ?? '';
        if (context.knownFiles.has(fileId)) continue;
        const holder = parsed.createElement('img');
        holder.setAttribute('data-kasl-missing-image', '');
        if (FILE_ID_RE.test(fileId)) {
          holder.setAttribute(COPY_FROM_ATTRIBUTE, fileId);
          report.imagesToCopy++;
        } else {
          report.imagesDropped++;
        }
        image.replaceWith(holder);
      }
      return parsed.body.innerHTML;
    };
    const imageFiles = (data: DataTransfer | null): File[] =>
      [...(data?.files ?? [])].filter((file) => file.type.startsWith('image/'));
    /** 글자도 표도 없는지. 이미지 파일만 온 것인지 가른다 */
    const noText = () => pending === null || (pending.textLength === 0 && pending.tables === 0);
    /**
     * 이미지를 받지 않는 본문에 이미지만 왔으면 넣지 않고 알린다. true면 처리를 끝낸 것이다(끌어 놓은 파일을 브라우저가
     * 여는 일도 막힌다). 글자와 함께 온 이미지는 앞에서 뺐고 결과에 수를 적는다
     */
    const refuseImages = (files: readonly File[], slice: Slice): boolean => {
      if (acceptsImages) return false;
      const omitted = pending?.imagesOmitted ?? 0;
      let filled = (pending?.tables ?? 0) > 0;
      slice.content.descendants((node) => {
        filled ||= node.isLeaf;
        return !filled;
      });
      if (filled || files.length + omitted === 0) return false;
      pending = null;
      // 웹의 이미지 하나는 HTML과 파일로 함께 온다. 두 번 세지 않는다
      context.onImagesRefused?.(Math.max(files.length, omitted));
      return true;
    };
    return [
      new Plugin({
        key: new PluginKey('kaslPaste'),
        props: {
          transformPastedHTML: (html) => {
            const cleaned = cleanPastedHTML(html, {
              background: context.background.light,
              images: acceptsImages,
            });
            pending = cleaned.report;
            return cleaned.report.source === 'internal'
              ? dropUnknownFiles(cleaned.html, cleaned.report)
              : cleaned.html;
          },
          clipboardTextParser: (text, $context, _plain, view) => {
            const built = plainToHTML(text);
            pending = built.report;
            // 스크립트가 돌지 않는 문서로 읽는다(createElement로 만든 요소는 문서에 붙이지 않아도 <img onerror>가 돈다)
            const holder = new DOMParser().parseFromString(built.html, 'text/html').body;
            return PMDOMParser.fromSchema(view.state.schema).parseSlice(holder, {
              context: $context,
            });
          },
          handlePaste: (_view, event, slice) => {
            const files = imageFiles(event.clipboardData);
            if (refuseImages(files, slice)) return true;
            // 엑셀은 표와 함께 그 범위의 그림 파일도 싣는다. 글자가 있으면 글자가 먼저다.
            // 글자 없이 이미지뿐이면(화면 캡처, "이미지 복사") 올리기 흐름으로 넘긴다
            if (acceptsImages && files.length > 0 && noText()) {
              pending = null;
              context.onImageFiles(files, 'paste');
              return true;
            }
            flush();
            return false;
          },
          handleDrop: (view, event, slice) => {
            const files = imageFiles(event.dataTransfer);
            const all = event.dataTransfer?.files.length ?? 0;
            // 본문 안에서 끄는 것(글자, 이미지 블록)과 다른 편집기에서 끌어 온 조각은 파일이 아니라 내용이다. 브라우저가 끄는
            // 이미지를 파일로도 실을 수 있어 먼저 가른다. 글이 든 HTML과 함께 온 파일은 붙여넣기처럼 글이 먼저다
            const filesOnly =
              all > 0 &&
              view.dragging === null &&
              pending?.source !== 'internal' &&
              (event.dataTransfer?.getData('text/html') === '' || noText());
            // 이미지가 아닌 파일은 넣을 길이 없다. 처리하지 않으면 브라우저가 그 파일을 열어 쓰던 글을 잃을 수 있다
            const others = all - files.length;
            if (filesOnly && others > 0) context.onFilesRefused?.(acceptsImages ? others : all);
            else if (refuseImages(files, slice)) return true;
            if (filesOnly) {
              pending = null;
              if (acceptsImages && files.length > 0) {
                // 놓은 자리에 들어가게 커서를 그 자리로 옮긴다
                const at = view.posAtCoords({ left: event.clientX, top: event.clientY });
                if (at !== null) {
                  const near = Selection.near(view.state.doc.resolve(at.pos));
                  view.dispatch(view.state.tr.setSelection(near));
                }
                context.onImageFiles(files, 'drop');
              }
              return true;
            }
            flush();
            return false;
          },
        },
      }),
    ];
  },
});

/* ---------- 동영상: 제목·소리·자막·화면 해설·대본을 가진 노드 ---------- */

/** 화면 해설판(④)을 고른 동영상인지. 소리가 맞지 않으면 ④도 내지 않는다 */
function separate(attributes: Record<string, unknown>): boolean {
  const sound = attributes['sound'];
  return (
    attributes['description'] === 'separate' &&
    descriptionChoices(isVideoSound(sound) ? sound : null).includes('separate')
  );
}

const KaslVideo = Node.create<{ context: ExtensionContext | null }>({
  name: 'kaslVideo',
  priority: 1000,
  group: 'block',
  atom: true,
  selectable: true,
  draggable: false,
  addOptions() {
    return { context: null };
  },
  addAttributes() {
    return {
      provider: {
        default: '',
        parseHTML: (element: HTMLElement) => element.getAttribute('data-kasl-video'),
        renderHTML: (attributes: Record<string, unknown>) => ({
          'data-kasl-video': attributes['provider'],
        }),
      },
      videoId: {
        default: '',
        parseHTML: (element: HTMLElement) => element.getAttribute('data-video-id'),
        renderHTML: (attributes: Record<string, unknown>) => ({
          'data-video-id': attributes['videoId'],
        }),
      },
      // 제목·소리·자막·화면 해설은 서버(`HtmlCleaner.video`)가 쓰는 차례 그대로 낸다: 저장본이 정화를 거쳐도 같다
      title: {
        default: '',
        parseHTML: (element: HTMLElement) => element.getAttribute('data-title') ?? '',
        renderHTML: (attributes: Record<string, unknown>) => {
          const value = attributes['title'];
          const title = cleanVideoTitle(typeof value === 'string' ? value : '');
          return title === '' ? {} : { 'data-title': title };
        },
      },
      sound: {
        default: null,
        parseHTML: (element: HTMLElement) => {
          const value = element.getAttribute('data-sound');
          return isVideoSound(value) ? value : null;
        },
        renderHTML: (attributes: Record<string, unknown>) =>
          isVideoSound(attributes['sound']) ? { 'data-sound': attributes['sound'] } : {},
      },
      hasCaptions: {
        default: false,
        parseHTML: (element: HTMLElement) => element.getAttribute('data-captions') === 'true',
        renderHTML: (attributes: Record<string, unknown>) => ({
          'data-captions': attributes['hasCaptions'] === true ? 'true' : 'false',
        }),
      },
      description: {
        default: null,
        parseHTML: (element: HTMLElement) => {
          const value = element.getAttribute('data-description');
          return isVideoDescription(value) ? value : null;
        },
        // 그 소리에 맞지 않는 값은 내지 않는다(서버도 쓰지 않는다)
        renderHTML: (attributes: Record<string, unknown>) => {
          const sound = attributes['sound'];
          const value = attributes['description'];
          return isVideoDescription(value) &&
            descriptionChoices(isVideoSound(sound) ? sound : null).includes(value)
            ? { 'data-description': value }
            : {};
        },
      },
      // 화면 해설판(④): 본 동영상과 같은 출처 목록의 출처 + id. ④가 아니면 내지 않는다
      describedProvider: {
        default: '',
        parseHTML: (element: HTMLElement) => element.getAttribute('data-described-video') ?? '',
        renderHTML: (attributes: Record<string, unknown>) =>
          separate(attributes) ? { 'data-described-video': attributes['describedProvider'] } : {},
      },
      describedVideoId: {
        default: '',
        parseHTML: (element: HTMLElement) => element.getAttribute('data-described-id') ?? '',
        renderHTML: (attributes: Record<string, unknown>) =>
          separate(attributes) ? { 'data-described-id': attributes['describedVideoId'] } : {},
      },
      describedCaptions: {
        default: false,
        parseHTML: (element: HTMLElement) =>
          element.getAttribute('data-described-captions') === 'true',
        renderHTML: (attributes: Record<string, unknown>) =>
          separate(attributes)
            ? {
                'data-described-captions':
                  attributes['describedCaptions'] === true ? 'true' : 'false',
              }
            : {},
      },
      // 대본은 요소 안의 글자로 저장한다. 출력 함수가 동영상 아래에 보인다
      transcript: {
        default: '',
        rendered: false,
        parseHTML: (element: HTMLElement) => element.textContent,
      },
    };
  },
  parseHTML() {
    return [
      {
        tag: 'div[data-kasl-video]',
        getAttrs: (element: HTMLElement) =>
          VIDEO_PROVIDER_RE.test(element.getAttribute('data-kasl-video') ?? '') &&
          VIDEO_ID_RE.test(element.getAttribute('data-video-id') ?? '')
            ? null
            : false,
      },
    ];
  },
  renderHTML({ node, HTMLAttributes }) {
    // 대본의 앞뒤 빈칸과 빈 줄은 뗀다. 가운데의 줄 나눔은 대본의 구조라 그대로 둔다
    const transcript = cleanTranscript(String(node.attrs['transcript'] ?? ''));
    return transcript === '' ? ['div', HTMLAttributes] : ['div', HTMLAttributes, transcript];
  },
  addNodeView(): NodeViewRenderer {
    return ({ node, getPos }) => {
      const context = this.options.context;
      let current = node;
      const dom = document.createElement('div');
      dom.className = 'kasl-video';
      dom.contentEditable = 'false';
      const label = document.createElement('p');
      const button = document.createElement('button');
      button.type = 'button';
      // 키보드로는 노드를 선택하고 Enter로 연다. 버튼은 마우스 편의라 Tab 순서에 넣지 않는다
      button.tabIndex = -1;
      button.textContent = context?.t('kasl.editor.video.edit') ?? '';
      button.addEventListener('click', () => {
        const pos = getPos();
        if (pos !== undefined) context?.onRequestEdit('video', pos);
      });
      dom.append(label, button);
      const paint = () => {
        label.textContent = describeVideo(current, context?.t);
        dom.toggleAttribute('data-invalid', videoProblems(videoAttrs(current)).length > 0);
      };
      paint();
      return {
        dom,
        update: (next: PMNode) => {
          if (next.type !== current.type) return false;
          current = next;
          paint();
          return true;
        },
        selectNode: () => {
          dom.classList.add('is-selected');
        },
        deselectNode: () => {
          dom.classList.remove('is-selected');
        },
        ignoreMutation: () => true,
        stopEvent: (event: Event) => event.target === button,
      };
    };
  },
  addKeyboardShortcuts() {
    return {
      Enter: () =>
        enterOnSelected(this.editor.state, this.name, (pos) => {
          this.options.context?.onRequestEdit('video', pos);
        }),
    };
  },
});

/* ---------- 글자 색: data-kasl-color="#rrggbb" ---------- */

const TextColor = Mark.create<{ context: ExtensionContext | null }>({
  name: 'textColor',
  addOptions() {
    return { context: null };
  },
  addAttributes() {
    return {
      color: {
        default: null,
        parseHTML: (element: HTMLElement) => {
          const value = element.getAttribute('data-kasl-color') ?? '';
          return HEX_RE.test(value) ? value.toLowerCase() : null;
        },
        renderHTML: (attributes: Record<string, unknown>) =>
          typeof attributes['color'] === 'string' ? { 'data-kasl-color': attributes['color'] } : {},
      },
    };
  },
  parseHTML() {
    return [
      {
        tag: 'span[data-kasl-color]',
        consuming: false,
        getAttrs: (element: HTMLElement) =>
          HEX_RE.test(element.getAttribute('data-kasl-color') ?? '') ? null : false,
      },
    ];
  },
  renderHTML({ HTMLAttributes }) {
    return ['span', HTMLAttributes, 0];
  },
  // 편집 화면에서만 색을 입힌다(밝은 테마 값과 어두운 테마용 보정 값). 저장본에는 style이 없다
  addMarkView() {
    return ({ mark }) => {
      const color = String(mark.attrs['color']);
      const dom = document.createElement('span');
      dom.setAttribute('data-kasl-color', color);
      dom.style.setProperty('--kasl-text-light', color);
      dom.style.setProperty(
        '--kasl-text-dark',
        adjustForDark(color, TEXT_CONTRAST, this.options.context?.background.dark),
      );
      return { dom, contentDOM: dom };
    };
  },
});

/* ---------- lang: 글자 범위(mark)와 문단(속성) (WCAG 3.1.2) ---------- */

const LangMark = Mark.create({
  name: 'lang',
  addAttributes() {
    return {
      lang: {
        default: null,
        parseHTML: (element: HTMLElement) => cleanLang(element.getAttribute('lang')),
        renderHTML: (attributes: Record<string, unknown>) =>
          typeof attributes['lang'] === 'string' ? { lang: attributes['lang'] } : {},
      },
    };
  },
  parseHTML() {
    return [
      {
        tag: 'span[lang]',
        consuming: false,
        getAttrs: (element: HTMLElement) =>
          cleanLang(element.getAttribute('lang')) === null ? false : null,
      },
    ];
  },
  renderHTML({ HTMLAttributes }) {
    return ['span', HTMLAttributes, 0];
  },
});

const LANG_BLOCKS = ['paragraph', 'heading', 'blockquote', 'bulletList', 'orderedList'];

const BlockLang = Extension.create({
  name: 'blockLang',
  addGlobalAttributes() {
    return [
      {
        types: LANG_BLOCKS,
        attributes: {
          lang: {
            default: null,
            parseHTML: (element: HTMLElement) => cleanLang(element.getAttribute('lang')),
            renderHTML: (attributes: Record<string, unknown>) =>
              typeof attributes['lang'] === 'string' ? { lang: attributes['lang'] } : {},
          },
        },
      },
    ];
  },
  addCommands() {
    return {
      setBlockLang:
        (lang) =>
        ({ state, tr, dispatch }) => {
          const { from, to } = state.selection;
          const targets: { pos: number; attrs: Record<string, unknown> }[] = [];
          state.doc.nodesBetween(from, to, (node, pos) => {
            if (node.isTextblock && LANG_BLOCKS.includes(node.type.name)) {
              targets.push({ pos, attrs: node.attrs });
            }
          });
          if (targets.length === 0) return false;
          if (dispatch !== undefined) {
            for (const target of targets) {
              tr.setNodeMarkup(target.pos, undefined, { ...target.attrs, lang: cleanLang(lang) });
            }
            dispatch(tr);
          }
          return true;
        },
    };
  },
});

/* ---------- 링크: href와 새 창 여부만 ---------- */

const KaslLink = Link.extend({
  inclusive: false,
  // 저장본의 모양을 직접 정한다: href, 새 창이면 target과 rel. 그 밖의 속성은 내지 않는다
  renderHTML({ HTMLAttributes }) {
    return ['a', HTMLAttributes, 0];
  },
  addAttributes() {
    return {
      href: {
        default: null,
        parseHTML: (element: HTMLElement) => element.getAttribute('href'),
      },
      newWindow: {
        default: false,
        parseHTML: (element: HTMLElement) => element.getAttribute('target') === '_blank',
        renderHTML: (attributes: Record<string, unknown>) =>
          attributes['newWindow'] === true ? { target: '_blank', rel: 'noopener noreferrer' } : {},
      },
    };
  },
});

/* ---------- 번호 목록: 시작 번호만 (번호 모양은 저장 형식에 없다) ---------- */

const KaslOrderedList = OrderedList.extend({
  addAttributes() {
    return {
      start: {
        default: 1,
        parseHTML: (element: HTMLElement) => {
          const value = Number.parseInt(element.getAttribute('start') ?? '', 10);
          return value >= 1 && value <= 9999 ? value : 1;
        },
      },
    };
  },
});

/* ---------- 단축키로 바꾼 서식을 알린다 ---------- */

const KaslMarkKeys = Extension.create<{ context: ExtensionContext | null }>({
  name: 'kaslMarkKeys',
  priority: 1000,
  addOptions() {
    return { context: null };
  },
  addKeyboardShortcuts() {
    const toggle = (mark: 'bold' | 'italic') => () => {
      const done =
        mark === 'bold' ? this.editor.commands.toggleBold() : this.editor.commands.toggleItalic();
      if (done) this.options.context?.onMarkToggled(mark);
      return done;
    };
    return {
      'Mod-b': toggle('bold'),
      'Mod-B': toggle('bold'),
      'Mod-i': toggle('italic'),
      'Mod-I': toggle('italic'),
    };
  },
});

/**
 * 이미지나 동영상을 **고른 채로** 있으면 그 뒤에 빈 문단을 만들고 커서를 그리로 옮긴다. 블록을 넣는 명령 앞에 부른다.
 *
 * 블록을 넣는 명령은 고른 노드를 통째로 바꾼다. 방금 넣은 이미지는 고른 채로 남으므로, 그대로 두면 이미지 바로 뒤에
 * 동영상(이나 다른 이미지, 표)을 넣을 때 앞의 이미지가 사라진다. 붙여넣지 못한 이미지의 자리 표시(`kaslMissingImage`)는
 * 그대로 둔다: 넣는 이미지가 그 자리를 대신하는 것이 자리 표시의 쓰임이다.
 */
export function leaveSelectedBlock(tr: Transaction): void {
  const { selection } = tr;
  if (!(selection instanceof NodeSelection)) return;
  const name = selection.node.type.name;
  if (name !== 'kaslImage' && name !== 'kaslVideo') return;
  const paragraph = tr.doc.type.schema.nodes['paragraph'];
  if (paragraph === undefined) return;
  const after = selection.to;
  tr.insert(after, paragraph.create());
  tr.setSelection(TextSelection.create(tr.doc, after + 1));
}

/** 블록 하나(이미지, 동영상)를 지금 자리에 넣는다. 이미지·동영상을 고른 채면 그것을 바꾸지 않고 바로 뒤에 넣는다 */
export function insertBlock(editor: Editor, content: JSONContent): boolean {
  return editor
    .chain()
    .command(({ tr }) => {
      leaveSelectedBlock(tr);
      return true;
    })
    .insertContent(content)
    .run();
}

/** 에디터의 문서 구조와 동작을 이루는 확장들. 저장 형식은 여기서 정해진다 */
export function buildExtensions(context: ExtensionContext) {
  return [
    StarterKit.configure({
      heading: { levels: [2, 3, 4] },
      link: false,
      orderedList: false,
      code: false,
      // 코드 블록은 개발자를 위한 기능이라 제공하지 않는다
      codeBlock: false,
      strike: false,
      // 밑줄은 링크와 헷갈리므로 제공하지 않는다 (KWCAG 5.4.1)
      underline: false,
    }),
    KaslOrderedList,
    KaslLink.configure({
      openOnClick: false,
      autolink: false,
      linkOnPaste: false,
      protocols: ['http', 'https', 'mailto', 'tel'],
      isAllowedUri: (url) => HREF_RE.test(url),
      // 기본값(target=_blank, rel=nofollow, class)을 지운다
      HTMLAttributes: { target: null, rel: null, class: null },
    }),
    KaslTable.configure({ context }),
    TableRow,
    KaslTableHeader,
    KaslTableCell,
    KaslCellRules.configure({ context }),
    KaslImage.configure({ context }),
    KaslMissingImage.configure({ context }),
    KaslComposeBesideBlock,
    KaslPaste.configure({ context }),
    KaslVideo.configure({ context }),
    TextColor.configure({ context }),
    LangMark,
    BlockLang,
    KaslMarkKeys.configure({ context }),
  ];
}
