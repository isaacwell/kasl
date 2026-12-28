import { useKaslAdminT } from './messages/index.ts';
import {
  type DragEvent,
  type ReactNode,
  type RefObject,
  useId,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { ChevronDownIcon, ChevronUpIcon, GripIcon } from './icons.tsx';

export interface ReorderMove {
  id: string;
  /** 옮기기 전과 뒤의 자리 (0부터) */
  from: number;
  to: number;
}

export interface ReorderListProps<Item> {
  /** 목록의 이름 (예: "메뉴 순서") */
  label: string;
  items: readonly Item[];
  getId: (item: Item) => string;
  /** 항목의 이름. 버튼 이름("<이름> 위로")과 알림에 쓴다 */
  getName: (item: Item) => string;
  /** 항목 안에 보일 것. 기본은 이름 */
  renderItem?: (item: Item) => ReactNode;
  /** 새 순서를 받는다. 서버 저장(`Reorder.apply(ids)`)은 화면이 한다 */
  onReorder: (items: Item[], move: ReorderMove) => void;
  /** 자리("2 / 5") 앞에 보일 보조 글(예: "글 3건 ·"). 자리와 같은 작은 보조 글자로 그린다 */
  renderMeta?: (item: Item) => ReactNode;
  /** [아래로] 뒤에 놓을 동작(예: 삭제 버튼). 버튼의 이름에는 항목 이름을 넣는다 */
  renderActions?: (item: Item, index: number) => ReactNode;
  /**
   * 손잡이(≡)를 눌렀을 때만 끌기를 시작한다. 항목 안에 입력란이 있으면 켠다: 줄 전체를 끌 수 있으면 입력란에서 마우스로
   * 글자를 고르려 할 때 줄이 끌린다. 기본은 줄 어디서나 끈다
   */
  dragHandleOnly?: boolean;
  /** 목록 요소의 ref. 항목이 사라진 뒤 초점을 옮길 자리다(`useRemovedRowFocus`) */
  listRef?: RefObject<HTMLOListElement | null>;
}

/*
 * 모양: 항목마다 카드가 아니라 테두리 상자 하나 안의 줄 목록(항목 사이 구분선). 항목에 마우스를 올리면 바탕 한 단.
 * 위·아래 버튼은 테두리 없는 32px 아이콘 버튼(마우스면 글자색을 옅게 겹친 바탕). 쓸 수 없는 버튼은 흐리게(불투명도)가 아니라
 * 보조 글자 색이다. 끌어 놓을 자리는 안쪽 점선.
 * 좁은 화면이나 글자 간격을 늘린 화면(WCAG 1.4.12)에서 한 줄에 다 들어가지 않으면 자리·버튼이 다음 줄로 내려간다(상자는 모서리 때문에
 * 넘친 것을 잘라 내므로 줄을 넘기지 않으면 버튼이 잘린다). 이름 칸은 8rem 아래로 줄지 않는다.
 */
const LIST = 'border-line-strong rounded-card bg-surface flex flex-col overflow-hidden border';
const ROW =
  'border-line bg-surface hover:bg-surface-raised data-over:outline-primary flex min-h-12 items-center gap-3 border-b py-1 ps-3 pe-2 last:border-b-0 data-dragging:opacity-60 data-over:outline-2 data-over:-outline-offset-3 data-over:outline-dashed flex-wrap';
const MOVE_BUTTON =
  'rounded-control text-text hover:bg-text/7 inline-flex size-8 cursor-pointer items-center justify-center aria-disabled:cursor-not-allowed aria-disabled:text-text-muted aria-disabled:hover:bg-transparent';

/**
 * 순서 바꾸기.
 *
 * - 끌어 놓기에는 반드시 키보드 대안이 있다: 항목마다 "<이름> 위로", "<이름> 아래로" 버튼 (KWCAG 6.1.1, 6.5.1).
 * - 옮기면 "<이름>: 5개 중 2번째로 옮겼습니다"를 `aria-live`로 알리고, 초점은 옮긴 항목의 같은 버튼에 남는다.
 *   계속 눌러 여러 칸을 옮길 수 있다.
 * - 맨 위의 "위로"와 맨 아래의 "아래로"는 없애거나 `disabled`로 만들지 않고 `aria-disabled`로 둔다.
 *   끝에 닿는 순간 초점이 사라지지 않게 하고, 눌렀을 때 이미 끝이라고 알린다.
 * - 끌기는 놓을 때 적용된다. 목록 밖에 놓으면 취소된다 (6.5.2).
 * - 자리는 "2 / 5" 글자로도 보인다.
 */
export function ReorderList<Item>({
  label,
  items,
  getId,
  getName,
  renderItem,
  onReorder,
  renderMeta,
  renderActions,
  dragHandleOnly = false,
  listRef: givenRef,
}: ReorderListProps<Item>) {
  const t = useKaslAdminT();
  const ownRef = useRef<HTMLOListElement>(null);
  const listRef = givenRef ?? ownRef;
  const helpId = useId();
  const [dragId, setDragId] = useState<string | null>(null);
  const [overId, setOverId] = useState<string | null>(null);
  /** 손잡이를 누른 항목(`dragHandleOnly`일 때 이 항목만 끌 수 있다) */
  const [armedId, setArmedId] = useState<string | null>(null);
  // 옮긴 뒤 초점을 돌려놓을 버튼. 순서가 바뀌면 React가 요소를 옮기면서 초점이 풀릴 수 있다
  const [refocus, setRefocus] = useState<{ id: string; direction: 'up' | 'down' } | null>(null);
  const total = items.length;

  useLayoutEffect(() => {
    if (refocus === null) return;
    const row = [
      ...(listRef.current?.querySelectorAll<HTMLElement>('[data-reorder-id]') ?? []),
    ].find((element) => element.dataset['reorderId'] === refocus.id);
    const button = row?.querySelector<HTMLElement>(`[data-reorder-move="${refocus.direction}"]`);
    if (button instanceof HTMLElement && document.activeElement !== button) focusByCode(button);
  }, [refocus, items, listRef]);

  const move = (from: number, to: number) => {
    const item = items[from];
    if (item === undefined || to < 0 || to >= total || from === to) return false;
    const next = [...items];
    next.splice(from, 1);
    next.splice(to, 0, item);
    onReorder(next, { id: getId(item), from, to });
    announce(t('kasl.reorder.moved', { name: getName(item), position: to + 1, total }));
    return true;
  };

  const moveByButton = (index: number, direction: 'up' | 'down') => {
    const item = items[index];
    if (item === undefined) return;
    const to = direction === 'up' ? index - 1 : index + 1;
    if (move(index, to)) {
      setRefocus({ id: getId(item), direction });
    } else {
      announce(
        t(direction === 'up' ? 'kasl.reorder.atTop' : 'kasl.reorder.atBottom', {
          name: getName(item),
        }),
      );
    }
  };

  const onDrop = (event: DragEvent, targetId: string) => {
    event.preventDefault();
    const from = items.findIndex((item) => getId(item) === dragId);
    const to = items.findIndex((item) => getId(item) === targetId);
    setDragId(null);
    setOverId(null);
    if (from !== -1 && to !== -1) move(from, to);
  };

  return (
    <div className="flex flex-col gap-2">
      <p id={helpId} className="text-text-muted">
        {t('kasl.reorder.help')}
      </p>
      <ol ref={listRef} aria-label={label} aria-describedby={helpId} className={LIST}>
        {items.map((item, index) => {
          const id = getId(item);
          const name = getName(item);
          return (
            // 끌기는 마우스 편의다. 같은 일을 항목 안의 위로·아래로 버튼으로 할 수 있다
            // eslint-disable-next-line jsx-a11y/no-noninteractive-element-interactions
            <li
              key={id}
              data-reorder-id={id}
              data-dragging={dragId === id ? '' : undefined}
              data-over={overId === id && dragId !== id ? '' : undefined}
              draggable={!dragHandleOnly || armedId === id}
              className={ROW}
              onDragStart={(event) => {
                event.dataTransfer.effectAllowed = 'move';
                event.dataTransfer.setData('text/plain', id);
                setDragId(id);
              }}
              onDragOver={(event) => {
                if (dragId === null) return;
                event.preventDefault();
                event.dataTransfer.dropEffect = 'move';
                if (overId !== id) setOverId(id);
              }}
              onDrop={(event) => {
                onDrop(event, id);
              }}
              onDragEnd={() => {
                // 목록 밖에 놓았다: 취소
                setDragId(null);
                setOverId(null);
                setArmedId(null);
              }}
            >
              <span
                className="text-text-muted flex size-6 shrink-0 cursor-grab items-center justify-center"
                onPointerDown={() => {
                  if (dragHandleOnly) setArmedId(id);
                }}
                onPointerUp={() => {
                  if (dragHandleOnly) setArmedId(null);
                }}
              >
                <GripIcon />
              </span>
              <span className="min-w-32 flex-1">{renderItem?.(item) ?? name}</span>
              {/* 순서·버튼 묶음: 줄이 넘어가도 오른쪽 끝에 붙는다 */}
              <span className="ms-auto flex max-w-full flex-wrap items-center justify-end gap-3">
                <span className="text-text-muted shrink-0 text-sm tabular-nums">
                  {renderMeta?.(item)}
                  {t('kasl.reorder.position', { position: index + 1, total })}
                </span>
                <button
                  type="button"
                  data-reorder-move="up"
                  aria-label={t('kasl.reorder.moveUp', { name })}
                  aria-disabled={index === 0 ? true : undefined}
                  className={MOVE_BUTTON}
                  onClick={() => {
                    moveByButton(index, 'up');
                  }}
                >
                  <ChevronUpIcon />
                </button>
                <button
                  type="button"
                  data-reorder-move="down"
                  aria-label={t('kasl.reorder.moveDown', { name })}
                  aria-disabled={index === total - 1 ? true : undefined}
                  className={MOVE_BUTTON}
                  onClick={() => {
                    moveByButton(index, 'down');
                  }}
                >
                  <ChevronDownIcon />
                </button>
                {renderActions?.(item, index)}
              </span>
            </li>
          );
        })}
      </ol>
    </div>
  );
}
