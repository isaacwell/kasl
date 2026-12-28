/**
 * 트리 구조 도우미 (APG Tree View·Treegrid). Tree View와 Treegrid가 함께 쓴다.
 * 펼친 노드만 펴서 화면에 보이는 차례대로 늘어놓고, 좌·우 화살표의 펼치기·접기·부모로·자식으로 규칙을 계산한다.
 */

/** 트리 노드. 자식이 있으면(빈 배열 포함) 부모 노드다 */
export interface TreeNodeLike<T> {
  id: string;
  children?: readonly T[];
}

/** 보이는 노드 하나와 그 자리 (`aria-level`, `aria-setsize`, `aria-posinset`) */
export interface VisibleTreeNode<T> {
  node: T;
  /** 1부터 */
  level: number;
  setSize: number;
  /** 1부터 */
  posInSet: number;
  parentId: string | null;
  /** 자식이 있는 노드(부모 노드). `aria-expanded`는 이 노드에만 둔다 */
  parent: boolean;
  expanded: boolean;
}

/** 펼친 노드(`expandedIds`)의 자식까지만 화면 차례대로 늘어놓는다 */
export function visibleTreeNodes<T extends TreeNodeLike<T>>(
  nodes: readonly T[],
  expandedIds: readonly string[],
): VisibleTreeNode<T>[] {
  const expanded = new Set(expandedIds);
  const out: VisibleTreeNode<T>[] = [];
  const walk = (siblings: readonly T[], level: number, parentId: string | null) => {
    siblings.forEach((node, index) => {
      const parent = node.children !== undefined;
      const open = parent && expanded.has(node.id);
      out.push({
        node,
        level,
        setSize: siblings.length,
        posInSet: index + 1,
        parentId,
        parent,
        expanded: open,
      });
      if (open && node.children !== undefined) walk(node.children, level + 1, node.id);
    });
  };
  walk(nodes, 1, null);
  return out;
}

/** 자식이 있는 모든 노드의 id (모두 펼치기) */
export function parentNodeIds<T extends TreeNodeLike<T>>(nodes: readonly T[]): string[] {
  return nodes.flatMap((node) =>
    node.children === undefined ? [] : [node.id, ...parentNodeIds(node.children)],
  );
}

/** 좌·우 화살표가 할 일 */
export type TreeStep =
  | { type: 'expand'; id: string }
  | { type: 'collapse'; id: string }
  /** 보이는 목록의 이 자리로 초점을 옮긴다 (첫 자식 또는 부모) */
  | { type: 'focus'; index: number };

/**
 * APG Tree View의 좌·우 화살표 규칙.
 * - 열기(`open`, 오른쪽 화살표): 닫힌 부모는 펼친다(초점은 그대로). 열린 부모는 첫 자식으로. 끝 노드는 아무 일 없음.
 * - 닫기(`close`, 왼쪽 화살표): 열린 부모는 접는다. 아니면 부모 노드로. 맨 위의 닫힌 노드는 아무 일 없음.
 * 오른쪽에서 왼쪽으로 쓰는 문서는 부르는 쪽이 좌·우를 바꿔 넘긴다.
 */
export function treeStepOf<T extends TreeNodeLike<T>>(
  visible: readonly VisibleTreeNode<T>[],
  index: number,
  direction: 'open' | 'close',
): TreeStep | null {
  const current = visible[index];
  if (current === undefined) return null;
  if (direction === 'open') {
    if (!current.parent) return null;
    if (!current.expanded) return { type: 'expand', id: current.node.id };
    const child = visible[index + 1];
    return child !== undefined && child.parentId === current.node.id
      ? { type: 'focus', index: index + 1 }
      : null;
  }
  if (current.parent && current.expanded) return { type: 'collapse', id: current.node.id };
  if (current.parentId === null) return null;
  const parentIndex = visible.findIndex((item) => item.node.id === current.parentId);
  return parentIndex < 0 ? null : { type: 'focus', index: parentIndex };
}

/** `*` 키: 지금 노드와 같은 단계의 형제 중 부모 노드를 모두 펼친 id 목록 (APG, 선택) */
export function expandSiblings<T extends TreeNodeLike<T>>(
  visible: readonly VisibleTreeNode<T>[],
  index: number,
  expandedIds: readonly string[],
): string[] {
  const current = visible[index];
  if (current === undefined) return [...expandedIds];
  const siblings = visible
    .filter((item) => item.parentId === current.parentId && item.parent)
    .map((item) => item.node.id);
  return [...new Set([...expandedIds, ...siblings])];
}
