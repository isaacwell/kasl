import { type KeyboardEvent, type ReactNode, createElement, useId, useRef } from 'react';
import { EARLY_PRESS } from './early-press.ts';
import { listMoveOf, moveListIndex } from './a11y/keys.ts';
import { useControllableState } from './state.ts';

export interface AccordionItem {
  id: string;
  /** 머리(제목 안의 버튼)에 보이는 글 */
  title: ReactNode;
  content: ReactNode;
}

export interface AccordionClassNames {
  root?: string;
  item?: string;
  heading?: string;
  button?: string;
  panel?: string;
}

/** 펼친 구역을 `region` 랜드마크로 만드는 기준. 이보다 많으면 랜드마크가 너무 늘어 오히려 찾기 어렵다 (APG) */
export const ACCORDION_REGION_LIMIT = 6;

export interface AccordionProps {
  items: readonly AccordionItem[];
  /** 제목의 단계(2~6). 페이지의 제목 구조에 맞춘다 */
  headingLevel: 2 | 3 | 4 | 5 | 6;
  /** 여러 개를 함께 펼칠 수 있는지. 기본 true */
  multiple?: boolean;
  /**
   * 하나만 펼치는 아코디언(`multiple={false}`)에서 펼친 것을 다시 눌러 모두 접을 수 있는지. 기본 true.
   * false면 펼친 머리는 `aria-disabled`가 되어 누를 수 없다고 읽힌다 (APG).
   */
  collapsible?: boolean;
  /** 펼친 구역의 id들. 주면 밖에서 상태를 쥔다 */
  value?: readonly string[];
  defaultOpenIds?: readonly string[];
  onChange?: (openIds: readonly string[]) => void;
  /** 펼친 구역을 `region`으로 둘지. 기본은 구역이 6개 이하일 때만 */
  region?: boolean;
  classNames?: AccordionClassNames;
}

/**
 * 아코디언 (APG Accordion): 제목 안의 버튼이 각 구역을 펼친다. 구역 하나는 디스클로저(`Disclosure`)와 같은 동작이고,
 * 아코디언은 그것을 제목 요소로 묶어 화면 낭독기의 제목 탐색으로 찾게 한 것이다.
 *
 * - 각 머리는 실제 제목 요소(`<h2>`~`<h6>`) 안의 `<button>`이다. `aria-expanded`, `aria-controls`를 갖는다.
 * - 키보드: Enter·Space로 펼치고 접는다. Tab 순서는 그대로이고, 머리 사이는 위·아래 화살표(끝에서 이어짐)와 Home·End로도 옮긴다.
 * - 펼친 구역은 머리와 연결된 `region`이다(구역이 많으면 빼서 랜드마크가 넘치지 않게 한다). 접힌 구역은 `hidden`이라 초점이 가지 않는다.
 * - 펼친 상태는 `aria-expanded`와 `data-open`으로 모양을 입힌다. 색만으로 보이지 않게 아이콘 방향 등을 함께 바꾼다 (KWCAG 5.4.1).
 */
export function Accordion({
  items,
  headingLevel,
  multiple = true,
  collapsible = true,
  value,
  defaultOpenIds = [],
  onChange,
  region = items.length <= ACCORDION_REGION_LIMIT,
  classNames = {},
}: AccordionProps) {
  const [openIds, setOpenIds] = useControllableState(value, defaultOpenIds, onChange);
  const rootRef = useRef<HTMLDivElement>(null);
  const baseId = useId();

  const toggle = (id: string) => {
    if (openIds.includes(id)) {
      if (!multiple && !collapsible) return;
      setOpenIds(openIds.filter((openId) => openId !== id));
    } else {
      setOpenIds(multiple ? [...openIds, id] : [id]);
    }
  };

  const onKeyDown = (event: KeyboardEvent<HTMLButtonElement>) => {
    const move = listMoveOf(event.key, 'vertical');
    if (move === null) return;
    const buttons = [
      ...(rootRef.current?.querySelectorAll<HTMLElement>('[data-kasl-accordion-button]') ?? []),
    ];
    const index = moveListIndex(buttons.indexOf(event.currentTarget), move, {
      count: buttons.length,
      loop: true,
    });
    event.preventDefault();
    buttons[index]?.focus();
  };

  return (
    <div ref={rootRef} className={classNames.root}>
      {items.map((item) => {
        const open = openIds.includes(item.id);
        const locked = open && !multiple && !collapsible;
        const buttonId = `${baseId}-button-${item.id}`;
        const panelId = `${baseId}-panel-${item.id}`;
        return (
          <div key={item.id} className={classNames.item} data-open={open ? '' : undefined}>
            {createElement(
              `h${String(headingLevel)}`,
              { className: classNames.heading },
              <button
                type="button"
                id={buttonId}
                aria-expanded={open}
                aria-controls={panelId}
                aria-disabled={locked ? true : undefined}
                className={classNames.button}
                data-kasl-accordion-button=""
                {...EARLY_PRESS}
                onClick={() => {
                  toggle(item.id);
                }}
                onKeyDown={onKeyDown}
              >
                {item.title}
              </button>,
            )}
            <div
              id={panelId}
              role={region ? 'region' : undefined}
              aria-labelledby={region ? buttonId : undefined}
              hidden={!open}
              className={classNames.panel}
            >
              {item.content}
            </div>
          </div>
        );
      })}
    </div>
  );
}
