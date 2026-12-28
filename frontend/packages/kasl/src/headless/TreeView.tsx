import {
  type FocusEvent,
  type KeyboardEvent,
  type MouseEvent,
  type ReactNode,
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { useActiveDescendant } from './a11y/active-descendant.ts';
import { moveListIndex, useTypeahead } from './a11y/keys.ts';
import { usePointerHover } from './a11y/pointer.ts';
import { type VisibleTreeNode, expandSiblings, treeStepOf, visibleTreeNodes } from './a11y/tree.ts';
import { useControllableState } from './state.ts';

export interface TreeViewNode {
  id: string;
  /** 보이는 글. 글자를 쳐서 찾기(type-ahead)에도 쓴다 */
  label: string;
  /** 자식 노드. 있으면(빈 배열 포함) 펼치고 접는 부모 노드다 */
  children?: readonly TreeViewNode[];
  /** 고를 수 없는 노드. 초점은 받고(`aria-disabled`로 읽힌다) 고르기·실행만 안 된다 */
  disabled?: boolean;
}

export interface TreeViewItemState {
  level: number;
  /** 부모 노드인지 */
  parent: boolean;
  expanded: boolean;
  selected: boolean;
  /** 화살표로 옮겨 간 활성 노드인지 */
  active: boolean;
  disabled: boolean;
}

export interface TreeViewClassNames {
  root?: string;
  /** `treeitem`. 자식 묶음을 품는다 */
  item?: string;
  /**
   * 노드 한 줄 (`treeitem` 안에서 자식 묶음 앞의 글 줄). 상태는 `data-active`(활성 노드를 보일 때), `data-hover`(마우스를 올린
   * 노드), `data-selected`, `data-expanded`, `data-disabled`
   */
  row?: string;
  /** 자식 묶음 (`role="group"`) */
  group?: string;
}

/** 트리 이름: 보이는 제목이 있으면 그 `id`(`labelledBy`), 없으면 `label` */
export type TreeViewName =
  { label: string; labelledBy?: never } | { labelledBy: string; label?: never };

export type TreeViewProps = TreeViewName & {
  nodes: readonly TreeViewNode[];
  /**
   * 고르기 방식. `none`: 고르지 않고 실행(`onActivate`)만, `single`: 하나, `multiple`: 여럿(`aria-multiselectable`).
   * 기본 `single`
   */
  selectionMode?: 'none' | 'single' | 'multiple';
  /** 고른 노드의 id들. 주면 밖에서 상태를 쥔다 */
  value?: readonly string[];
  defaultValue?: readonly string[];
  onChange?: (selectedIds: readonly string[]) => void;
  /** 펼친 노드의 id들. 주면 밖에서 상태를 쥔다 */
  expanded?: readonly string[];
  defaultExpanded?: readonly string[];
  onExpandedChange?: (expandedIds: readonly string[]) => void;
  /** Enter나 누름으로 노드를 실행했을 때 */
  onActivate?: (id: string) => void;
  /** 노드 한 줄의 내용. 기본은 `label`. 펼침 표시·고름 표시 같은 장식은 `aria-hidden`으로 그린다 */
  renderLabel?: (node: TreeViewNode, state: TreeViewItemState) => ReactNode;
  classNames?: TreeViewClassNames;
};

const NO_IDS: readonly string[] = [];

/** 포인터 아래의 노드 요소 `id`. 펼친 부모 안에서는 가장 안쪽 노드다. 쓸 수 없는 노드는 마우스에 반응하지 않는다 */
function treeItemIdOf(target: Element): string | null {
  const item = target.closest('[role="treeitem"]');
  return item === null || item.getAttribute('aria-disabled') === 'true' ? null : item.id;
}

/** 고를 수 있는 모든 노드의 id (접힌 것 포함) */
function selectableIds(nodes: readonly TreeViewNode[]): string[] {
  return nodes.flatMap((node) => [
    ...(node.disabled === true ? [] : [node.id]),
    ...selectableIds(node.children ?? []),
  ]);
}

/**
 * 트리 보기 (APG Tree View): 폴더·분류처럼 단계가 있는 목록을 펼치고 접으며 고른다.
 * 페이지를 옮기는 사이트 메뉴에는 쓰지 않는다(디스클로저 내비게이션 `NavMenu`를 쓴다).
 *
 * - **초점 방식: `aria-activedescendant`**. 초점은 트리(`role="tree"`)에 남고 활성 노드만 옮긴다.
 *   APG 구조에서 부모 노드(`treeitem`)는 자식 묶음(`group`)을 품으므로, 노드마다 초점을 주면(roving tabindex)
 *   초점 테두리가 자식 묶음 전체를 둘러 어느 노드인지 알아보기 어렵다. 활성 노드는 그 줄에만 `data-active`로 표시한다.
 * - 마우스는 올린 노드 줄에 마우스 표시(`data-hover`, 쓸 수 없는 노드는 없음)만 그린다. 활성 노드는 누름과 키보드로만
 *   바뀐다(늘 떠 있는 부품). 노드를 누르면 그 노드가 활성이 되고 마우스 표시를 지운다(포인터가 다시 움직이면 다시 그린다).
 *   마우스로 쓰는 동안 트리에 `data-pointer`가 붙고(트리 안에서 키를 누르거나, 누르거나, Tab으로 들어오면 떨어진다. 마우스가
 *   떠나도 남는다), 활성 노드 줄의 `data-active`는 트리에 초점이 있으면 붙고 마우스가 다른 노드 위에 있는 동안만 떨어진다
 *   (표시는 늘 하나).
 * - 키보드: 위·아래 화살표(이어지지 않음), Home·End, 오른쪽(닫힌 부모는 펼침, 열린 부모는 첫 자식으로),
 *   왼쪽(열린 부모는 접음, 아니면 부모로), `*`(같은 단계의 형제를 모두 펼침), 글자 입력(type-ahead, 한글 첫소리 포함),
 *   Enter(실행, 부모 노드는 펼치고 접기도). 단일 선택은 Space·Enter로 고르고(초점을 따라 고르지 않는다),
 *   다중 선택은 APG 권장 방식(보조 키 없이 Space로 고름 바꾸기, Shift+위·아래로 옮기며 고르기, Shift+Space로 이어서 고르기,
 *   Ctrl+Shift+Home·End로 처음·끝까지 고르기, Ctrl+A로 모두 고르기).
 * - 노드마다 `aria-level`, `aria-setsize`, `aria-posinset`을 둔다(접힌 자식은 DOM에 없으므로). 부모 노드만 `aria-expanded`를 갖는다.
 * - 노드의 이름은 내용에서 짓는다(APG 예제와 같은 구조). 브라우저는 부모 노드의 이름에 자식 묶음(`group`)의 글을 넣지 않는다
 *   (Chromium에서 확인). `aria-labelledby`로 줄만 가리키면 보이는 글과 이름이 달라져(axe `label-content-name-mismatch`) 쓰지 않는다.
 *
 * 사람 확인(국내 화면 낭독기): 트리 이름과 "트리 보기", 노드 이름·단계·몇 번째 중 몇·펼침/접힘·선택됨이 읽히는지,
 * 화살표로 옮길 때 새 활성 노드가 읽히는지(`aria-activedescendant` 지원), 펼치거나 접을 때 바뀐 상태가 읽히는지,
 * 가상 커서로 접힌 자식에 닿지 않는지.
 */
export function TreeView(props: TreeViewProps) {
  const {
    nodes,
    selectionMode = 'single',
    value,
    defaultValue = NO_IDS,
    onChange,
    expanded: expandedValue,
    defaultExpanded = NO_IDS,
    onExpandedChange,
    onActivate,
    renderLabel,
    classNames = {},
  } = props;
  const [selected, setSelected] = useControllableState(value, defaultValue, onChange);
  const [expanded, setExpanded] = useControllableState(
    expandedValue,
    defaultExpanded,
    onExpandedChange,
  );
  const visible = useMemo(() => visibleTreeNodes(nodes, expanded), [nodes, expanded]);
  const selectable = selectionMode !== 'none';
  const multiple = selectionMode === 'multiple';

  const active = useActiveDescendant({ count: visible.length, orientation: 'vertical' });
  const { activeIndex, setActiveIndex } = active;
  const hover = usePointerHover(treeItemIdOf);
  const [focused, setFocused] = useState(false);
  /** 활성 노드의 표시(`data-active`)를 그릴지: 트리에 초점이 있고 마우스가 다른 노드 위에 있지 않을 때 */
  const showActive = focused && !hover.hidesActive(active.activeId);
  // 보이는 목록이 바뀌면(밖에서 펼침을 바꾸는 등) 활성 노드가 같은 노드에 남게 자리를 다시 찾는다
  const previousVisible = useRef(visible);
  useEffect(() => {
    const before = previousVisible.current;
    previousVisible.current = visible;
    if (before === visible) return;
    const id = before[activeIndex]?.node.id;
    const index = visible.findIndex((item) => item.node.id === id);
    if (index >= 0 && index !== activeIndex) setActiveIndex(index);
  }, [visible, activeIndex, setActiveIndex]);

  // Shift+Space로 이어서 고를 때의 기준 노드 (마지막으로 고름을 바꾼 노드)
  const anchorId = useRef<string | null>(null);

  const labels = useCallback(() => visible.map((item) => item.node.label), [visible]);
  const typeahead = useTypeahead(labels);

  const usable = (item: VisibleTreeNode<TreeViewNode> | undefined) =>
    item !== undefined && item.node.disabled !== true;

  const toggleExpanded = (id: string) => {
    setExpanded(expanded.includes(id) ? expanded.filter((open) => open !== id) : [...expanded, id]);
  };

  const select = (index: number, mode: 'set' | 'toggle') => {
    const item = visible[index];
    if (!selectable || !usable(item) || item === undefined) return;
    const id = item.node.id;
    anchorId.current = id;
    if (!multiple) {
      if (!selected.includes(id) || selected.length !== 1) setSelected([id]);
    } else if (mode === 'toggle') {
      setSelected(selected.includes(id) ? selected.filter((one) => one !== id) : [...selected, id]);
    } else if (!selected.includes(id)) {
      setSelected([...selected, id]);
    }
  };

  /** 보이는 목록의 `from`~`to`(양 끝 포함)를 고른 것에 더한다 */
  const selectRange = (from: number, to: number) => {
    const [start, end] = from <= to ? [from, to] : [to, from];
    const ids = visible
      .slice(start, end + 1)
      .filter((item) => usable(item))
      .map((item) => item.node.id);
    setSelected([...new Set([...selected, ...ids])]);
  };

  const activate = (index: number) => {
    const item = visible[index];
    if (item === undefined) return;
    if (item.parent) toggleExpanded(item.node.id);
    if (!usable(item)) return;
    if (selectionMode === 'single') select(index, 'set');
    onActivate?.(item.node.id);
  };

  const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.nativeEvent.isComposing) return;
    const ctrl = event.ctrlKey || event.metaKey;
    const current = activeIndex;
    const handled = (() => {
      if (multiple && event.shiftKey && (event.key === 'ArrowDown' || event.key === 'ArrowUp')) {
        const next = moveListIndex(current, event.key === 'ArrowDown' ? 'next' : 'previous', {
          count: visible.length,
        });
        if (next !== current) {
          setActiveIndex(next);
          select(next, 'toggle');
        }
        return true;
      }
      if (multiple && ctrl && event.shiftKey && (event.key === 'Home' || event.key === 'End')) {
        const target = event.key === 'Home' ? 0 : visible.length - 1;
        selectRange(current, target);
        setActiveIndex(target);
        return true;
      }
      if (multiple && ctrl && (event.key === 'a' || event.key === 'A')) {
        setSelected(selectableIds(nodes));
        return true;
      }
      if (event.altKey || ctrl) return false;
      if (active.onKeyDown(event)) return true;
      const rtl = getComputedStyle(event.currentTarget).direction === 'rtl';
      if (event.key === 'ArrowRight' || event.key === 'ArrowLeft') {
        const opens = (event.key === 'ArrowRight') !== rtl;
        const step = treeStepOf(visible, current, opens ? 'open' : 'close');
        if (step?.type === 'expand') setExpanded([...expanded, step.id]);
        else if (step?.type === 'collapse') setExpanded(expanded.filter((id) => id !== step.id));
        else if (step?.type === 'focus') setActiveIndex(step.index);
        return true;
      }
      if (event.key === 'Enter') {
        activate(current);
        return true;
      }
      if (event.key === ' ' && multiple && event.shiftKey) {
        const anchor = visible.findIndex((item) => item.node.id === anchorId.current);
        selectRange(anchor < 0 ? current : anchor, current);
        return true;
      }
      if (event.key === '*') {
        setExpanded(expandSiblings(visible, current, expanded));
        return true;
      }
      const found = typeahead(event, current);
      if (found !== null) {
        if (found !== current) setActiveIndex(found);
        return true;
      }
      if (event.key === ' ') {
        select(current, multiple ? 'toggle' : 'set');
        return true;
      }
      return false;
    })();
    if (handled) event.preventDefault();
  };

  const onFocus = (event: FocusEvent<HTMLDivElement>) => {
    hover.onFocus(event);
    setFocused(true);
    if (activeIndex >= 0 || visible.length === 0) return;
    // 처음 들어올 때: 고른 노드가 있으면 그 첫 노드, 없으면 첫 노드 (APG)
    const first = visible.findIndex((item) => selected.includes(item.node.id));
    setActiveIndex(Math.max(first, 0));
  };

  // 자식 묶음은 펼친 부모 안에만 그린다
  const renderLevel = (parentId: string | null): ReactNode[] =>
    visible.flatMap((item, index) => {
      if (item.parentId !== parentId) return [];
      const { node } = item;
      const isSelected = selectable && selected.includes(node.id);
      const isActive = index === activeIndex;
      const disabled = node.disabled === true;
      const itemId = active.idOf(index);
      const state: TreeViewItemState = {
        level: item.level,
        parent: item.parent,
        expanded: item.expanded,
        selected: isSelected,
        active: isActive,
        disabled,
      };
      const flag = (on: boolean) => (on ? '' : undefined);
      return [
        // 키보드는 트리(tree)가 aria-activedescendant로 처리한다
        // eslint-disable-next-line jsx-a11y/click-events-have-key-events, jsx-a11y/interactive-supports-focus
        <div
          key={node.id}
          id={itemId}
          role="treeitem"
          aria-level={item.level}
          aria-setsize={item.setSize}
          aria-posinset={item.posInSet}
          aria-expanded={item.parent ? item.expanded : undefined}
          aria-selected={selectable ? isSelected : undefined}
          aria-disabled={disabled ? true : undefined}
          className={classNames.item}
          onClick={(event: MouseEvent) => {
            event.stopPropagation();
            hover.pressed();
            setActiveIndex(index);
            if (multiple) {
              select(index, 'toggle');
              if (item.parent) toggleExpanded(node.id);
            } else {
              activate(index);
            }
          }}
        >
          <div
            className={classNames.row}
            data-active={flag(isActive && showActive)}
            data-hover={flag(hover.hovered === itemId)}
            data-selected={flag(isSelected)}
            data-expanded={flag(item.expanded)}
            data-disabled={flag(disabled)}
          >
            {renderLabel === undefined ? node.label : renderLabel(node, state)}
          </div>
          {item.expanded && (
            <div role="group" className={classNames.group}>
              {renderLevel(node.id)}
            </div>
          )}
        </div>,
      ];
    });

  return (
    <div
      role="tree"
      aria-label={props.label}
      aria-labelledby={props.labelledBy}
      aria-multiselectable={multiple ? true : undefined}
      aria-activedescendant={active.activeId}
      tabIndex={0}
      className={classNames.root}
      {...hover.props}
      onKeyDown={onKeyDown}
      onFocus={onFocus}
      onBlur={() => {
        setFocused(false);
      }}
    >
      {renderLevel(null)}
    </div>
  );
}
