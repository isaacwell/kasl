import type { EditorState } from '@tiptap/pm/state';
import { selectedRect } from '@tiptap/pm/tables';

/** 커서가 든 표의 위치. 표 밖이면 null */
export function findTablePos(state: EditorState): number | null {
  const { $from } = state.selection;
  for (let depth = $from.depth; depth > 0; depth -= 1) {
    if ($from.node(depth).type.name === 'table') return $from.before(depth);
  }
  return null;
}

export interface CellPosition {
  /** 표 제목 */
  title: string;
  /** 지금 칸(선택)의 첫 행·열 (1부터) */
  row: number;
  column: number;
  /** 병합된 칸이나 여러 칸을 골랐을 때의 끝 행·열. 한 칸이면 row·column과 같다 */
  toRow: number;
  toColumn: number;
  rows: number;
  columns: number;
  /** 제목 칸(th)인지 */
  header: boolean;
}

/** 커서가 있는 칸의 자리. 알림과 "현재 서식 읽기"에 쓴다. 표 밖이면 null */
export function cellPosition(state: EditorState): CellPosition | null {
  const tablePos = findTablePos(state);
  if (tablePos === null) return null;
  try {
    const rect = selectedRect(state);
    const { $from } = state.selection;
    let header = false;
    for (let depth = $from.depth; depth > 0; depth -= 1) {
      if ($from.node(depth).type.name === 'tableHeader') header = true;
    }
    return {
      title: String(state.doc.nodeAt(tablePos)?.attrs['title'] ?? ''),
      row: rect.top + 1,
      column: rect.left + 1,
      toRow: rect.bottom,
      toColumn: rect.right,
      rows: rect.map.height,
      columns: rect.map.width,
      header,
    };
  } catch {
    return null;
  }
}
