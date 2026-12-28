import { type MouseEvent, type ReactNode, useId, useRef } from 'react';
import { useRovingTabIndex } from '../headless/a11y/focus.tsx';
import type { TooltipTriggerProps } from '../headless/Tooltip.tsx';
import { Tooltip } from '../ui/Tooltip.tsx';
import { SelectFace, TOOL_SELECT_CLASS, type ToolSelect, ToolbarSelect } from './ToolbarSelect.tsx';
import { TOOL_ICONS } from './tool-icons.tsx';
import type { ToolGroupId } from './toolbar-layout.ts';

export type { ToolSelect } from './ToolbarSelect.tsx';

export interface ToolItem {
  kind?: 'button';
  id: string;
  /** 접근 가능한 이름. 기호 버튼(B, I)도 기능 이름을 갖는다 (KWCAG 6.5.3) */
  label: string;
  /** 켜고 끄는 버튼의 상태 */
  pressed?: boolean;
  /** 지금 쓸 수 없는 이유. 있으면 버튼이 `aria-disabled`가 되고 누르면 이 글을 알린다 */
  disabledReason?: string | undefined;
  /** 대화상자를 여는 버튼 */
  popup?: boolean;
  /** `aria-keyshortcuts` 값 (예: `Control+B`) */
  shortcut?: string;
  run: () => void;
}

export type Tool = ToolItem | ToolSelect;

export interface ToolGroup {
  id: ToolGroupId;
  /** 묶음의 이름. 묶음 앞에 글자로 보이고 묶음(group)의 이름이 된다 */
  label: string;
  /**
   * 묶음 전체가 지금 쓸 수 없는 이유(표 밖의 표 도구). 버튼마다 되풀이하지 않고 묶음 끝에 한 번만 글로 보이고 묶음의 설명이 된다.
   * `shown`이 false여도 자리는 남겨(보이지 않게) 표에 들어가고 나올 때 도구 모음이 밀리지 않게 한다.
   */
  note?: { text: string; shown: boolean };
  items: Tool[];
}

export interface ToolbarProps {
  label: string;
  /** 도구 모음이 다루는 편집 영역의 id */
  controls: string;
  groups: readonly ToolGroup[];
  /** Esc: 편집 영역으로 돌아간다 */
  onEscape: () => void;
  /** 쓸 수 없는 버튼을 눌렀을 때 */
  onDisabled: (item: ToolItem) => void;
}

/*
 * 모양: 한 단 올린 바탕의 띠 안에 묶음마다 한 줄이다. 줄 머리에 묶음 이름(글자)이 있고 넓은 화면에서는 이름 칸의
 * 폭을 모든 줄이 같이 써서(subgrid) 아이콘이 세로로 줄을 맞춘다. 좁은 도구 모음(36rem 미만)에서는 이름이 아이콘 줄 위로 간다.
 * 아주 넓은 도구 모음(56rem 이상)에서는 짧은 묶음을 둘씩 한 줄에 놓아(서식·삽입 / 표 / 이동·편집) 다섯 줄을 세 줄로 줄인다.
 * 그만큼 편집할 자리가 넓어진다. 묶음의 차례는 그대로이고 두 번째 묶음의 이름과 아이콘도 세로로 줄을 맞춘다.
 * 아이콘이 한 줄에 들지 않으면 묶음 안에서 다음 줄로 넘긴다. 묶음 사이는 옅은 선이다. 위아래 여백은 초점 표시가 잘리지 않을 자리다.
 * - 아이콘 도구: 이름은 `aria-label`, 툴팁은 같은 이름(+ 단축키)을 눈으로만 보인다(같은 말을 두 번 읽지 않게 설명으로 잇지 않는다).
 * - 켜진 서식(`aria-pressed`)은 대표 색의 채움 토큰으로 채운다(바탕과 3:1, 색만이 아니라 채움 자체가 표시다).
 *   Windows 대비 테마에서는 채우지 않고(아이콘·글자는 CanvasText) 2px Highlight 테두리로 보인다. 꺼진 도구는 테두리가 없어
 *   테두리의 있고 없음이 표시다(관리자 메뉴의 지금 위치와 같은 규칙).
 * - 쓸 수 없는 도구(`aria-disabled`, 초점은 받는다)의 아이콘·글자는 입력란 테두리 색(`line-input`)이다: 도구 모음 바탕
 *   (`surface-raised`)과 3:1이라 아이콘(글자가 아닌 그래픽)은 알아볼 수 있고(1.4.11) 쓸 수 있는 도구(본문 글자)와 확실히 다르다
 *   (글자 버튼의 4.5:1 규칙은 그대로다). 테두리 없는 버튼이라 쓸 수 없어도 테두리를 만들지 않는다.
 *   "선명하게"에서는 그 색이 본문 글자와 같아지므로 점선 테두리로 구별한다(`kasl-button-quiet`, controls.css).
 * - 묶음 이름은 버튼이 아니라 글자라서 화살표 이동이 멈추지 않는다.
 */
const TOOL_BASE =
  'rounded-control text-text hover:bg-surface not-forced-colors:aria-pressed:bg-primary-fill not-forced-colors:aria-pressed:text-on-primary-fill not-forced-colors:aria-pressed:hover:bg-primary-fill inline-flex min-h-9 cursor-pointer items-center justify-center kasl-button-quiet border border-transparent text-sm font-medium aria-disabled:text-line-input aria-disabled:cursor-not-allowed aria-disabled:hover:bg-transparent forced-colors:aria-pressed:border-2 forced-colors:aria-pressed:border-primary';
const TOOL_ICON = `${TOOL_BASE} size-9`;

// 편집기 틀(`kasl-editor-frame`, editor.css) 안의 윗단: 틀이 바깥 테두리와 위 모서리를 맡고 도구 모음은 아래 구분선만 둔다
const FRAME = 'border-line bg-surface-raised @container border-b px-1.5 py-0.5';
const GRID = 'grid grid-cols-1 @xl:editor-toolbar-cols @xl:gap-x-3 @4xl:editor-toolbar-cols-wide';
const GROUP =
  'border-line col-span-full grid grid-cols-subgrid items-start gap-y-0.5 border-t py-1 first:border-t-0';
/** 아주 넓을 때(56rem 이상) 묶음의 자리. 왼쪽 두 열, 오른쪽 두 열, 줄 전체 가운데 하나다 */
const GROUP_PLACE: Record<ToolGroupId, string> = {
  format: '@4xl:col-span-2',
  insert: '@4xl:col-span-2 @4xl:border-t-0',
  table: '',
  move: '@4xl:col-span-2',
  edit: '@4xl:col-span-2',
};
const NAME = 'text-text-muted flex items-center px-1 text-sm font-medium @xl:min-h-9';
const ITEMS = 'flex min-w-0 in-data-[group=table]:@4xl:col-span-3 flex-wrap items-center gap-0.5';
const NOTE = 'text-text-muted px-1.5 text-sm';

/** 툴팁에 보일 단축키: `Control+B` → `Ctrl+B` */
function shortcutText(shortcut: string): string {
  return shortcut.replace('Control', 'Ctrl');
}

/** 도구 모음의 버튼을 찾는 표식. 편집 영역에서 Alt+F10으로 올 때 쓴다 */
export const TOOLBAR_ATTRIBUTE = 'data-kasl-toolbar';

/**
 * 본문 서식 도구 모음 (APG toolbar).
 *
 * - Tab은 한 번만 멈추고 안에서는 좌우 화살표·Home·End로 옮긴다. 묶음 이름에는 멈추지 않는다.
 * - 도구가 여러 줄로 보이므로 위·아래 화살표는 화면에 보이는 윗줄·아랫줄에서 가장 가까운 도구로 옮긴다. 첫 줄의 위와
 *   마지막 줄의 아래로는 가지 않는다. 선택 칸("문단 모양")에서도 닫혀 있으면 같다(`ToolbarSelect`).
 * - 묶음은 `role="group"`이고 이름은 보이는 묶음 이름(`aria-labelledby`)이다.
 * - 쓸 수 없는 버튼도 초점을 받는다(`aria-disabled`). 왜 못 쓰는지 들을 수 있어야 한다.
 * - Esc로 편집 영역에 돌아간다. 편집 영역에서는 Alt+F10으로 온다.
 * - 아이콘 도구는 초점을 받거나 포인터를 올리면 툴팁으로 이름을 보인다. 초점이 도구에 있어 뜬 툴팁은 Esc 한 번에 툴팁을
 *   닫으며 편집 영역으로 돌아간다(초점이 떠나 툴팁도 사라진다). 포인터만 올려 뜬 툴팁은 Esc가 툴팁만 닫는다.
 */
export function Toolbar({ label, controls, groups, onEscape, onDisabled }: ToolbarProps) {
  const ref = useRef<HTMLDivElement>(null);
  const items = groups.flatMap((group) => group.items);
  const roving = useRovingTabIndex(ref, { count: items.length, rows: true });

  // 묶음마다 첫 도구가 전체에서 몇 번째인지
  const offsets = groups.map((_, groupIndex) =>
    groups.slice(0, groupIndex).reduce((sum, group) => sum + group.items.length, 0),
  );
  return (
    <div
      ref={ref}
      role="toolbar"
      aria-label={label}
      aria-controls={controls}
      aria-orientation="horizontal"
      className={FRAME}
      onKeyDown={(event) => {
        if (event.key !== 'Escape') return;
        event.preventDefault();
        onEscape();
      }}
      {...{ [TOOLBAR_ATTRIBUTE]: '' }}
    >
      <div className={GRID}>
        {groups.map((group, groupIndex) => (
          <Group key={group.id} group={group}>
            {group.items.map((item, itemIndex) => {
              const itemRoving = roving.itemProps((offsets[groupIndex] ?? 0) + itemIndex);
              return item.kind === 'select' ? (
                <ToolbarSelect key={item.id} tool={item} roving={itemRoving} />
              ) : (
                <ToolButton key={item.id} item={item} roving={itemRoving} onDisabled={onDisabled} />
              );
            })}
          </Group>
        ))}
      </div>
    </div>
  );
}

function Group({ group, children }: { group: ToolGroup; children: ReactNode }) {
  const id = useId();
  const nameId = `${id}-name`;
  const noteId = `${id}-note`;
  const { note } = group;
  return (
    <div
      role="group"
      aria-labelledby={nameId}
      aria-describedby={note?.shown === true ? noteId : undefined}
      data-group={group.id}
      className={`${GROUP} ${GROUP_PLACE[group.id]}`}
    >
      <div id={nameId} className={NAME}>
        {group.label}
      </div>
      <div className={ITEMS}>
        {children}
        {note !== undefined && (
          <span
            id={noteId}
            aria-hidden={note.shown ? undefined : true}
            className={note.shown ? NOTE : `${NOTE} invisible`}
            data-kasl-toolbar-note=""
          >
            {note.text}
          </span>
        )}
      </div>
    </div>
  );
}

function ToolButton({
  item,
  roving,
  onDisabled,
}: {
  item: ToolItem;
  roving: ReturnType<ReturnType<typeof useRovingTabIndex>['itemProps']>;
  onDisabled: (item: ToolItem) => void;
}) {
  const disabled = item.disabledReason !== undefined;
  const Icon = TOOL_ICONS[item.id];
  // 툴팁 글은 이름과 같으므로 설명(aria-describedby)으로 잇지 않는다: 같은 말을 두 번 읽지 않게
  const button = (tip?: Omit<TooltipTriggerProps, 'aria-describedby'>) => (
    <button
      type="button"
      data-tool={item.id}
      {...roving}
      {...tip}
      onFocus={() => {
        roving.onFocus();
        tip?.onFocus();
      }}
      aria-label={item.label}
      aria-pressed={item.pressed}
      aria-disabled={disabled ? true : undefined}
      aria-haspopup={item.popup === true ? 'dialog' : undefined}
      aria-keyshortcuts={item.shortcut}
      className={TOOL_ICON}
      // 마우스로 눌러도 편집 영역의 선택이 풀리지 않게 한다
      onMouseDown={(event: MouseEvent) => {
        event.preventDefault();
      }}
      onClick={() => {
        if (disabled) onDisabled(item);
        else item.run();
      }}
    >
      {Icon === undefined ? item.label : <Icon />}
    </button>
  );
  const tip =
    item.shortcut === undefined ? item.label : `${item.label} (${shortcutText(item.shortcut)})`;
  return (
    <Tooltip content={tip} side="bottom" passEscape>
      {({ 'aria-describedby': _describedBy, ...props }) => button(props)}
    </Tooltip>
  );
}

/** 불러오는 동안의 자리에 그릴 도구 하나 */
export interface PlaceholderTool {
  id: string;
  /** 콤보박스면 보일 수 있는 글(폭을 같게 잡는다). 아이콘 도구면 없다 */
  sizes?: readonly string[];
}

/**
 * 에디터를 불러오는 동안 도구 모음 자리를 잡는 모양 (`RichTextEditor`). 같은 묶음 이름과 같은 크기의 자리(아이콘 도구는 같은 네모,
 * 콤보박스는 같은 폭)로 같은 줄 수를 차지한다. 도구 자리는 보이지 않고 누를 수 없으며 초점도 받지 않고, 전체를 보조기기에 숨긴다:
 * 불러오는 중임은 편집 영역 자리의 상태 글이 알린다.
 *
 * @param groups 에디터의 도구 모음과 같은 묶음·차례(`toolbarLayout`)
 */
export function ToolbarPlaceholder({
  groups,
}: {
  groups: readonly {
    id: ToolGroupId;
    label: string;
    note?: string;
    tools: readonly PlaceholderTool[];
  }[];
}) {
  return (
    <div aria-hidden="true" className={FRAME} data-kasl-toolbar-placeholder="">
      <div className={GRID}>
        {groups.map((group) => (
          <div key={group.id} data-group={group.id} className={`${GROUP} ${GROUP_PLACE[group.id]}`}>
            <div className={NAME}>{group.label}</div>
            <div className={ITEMS}>
              {group.tools.map((tool) =>
                tool.sizes === undefined ? (
                  <span key={tool.id} data-tool={tool.id} className={`${TOOL_ICON} invisible`} />
                ) : (
                  <span
                    key={tool.id}
                    data-tool={tool.id}
                    className={`${TOOL_SELECT_CLASS} invisible`}
                  >
                    <SelectFace text="" sizes={tool.sizes} />
                    <span className="size-4 shrink-0" />
                  </span>
                ),
              )}
              {group.note !== undefined && (
                <span className={`${NOTE} invisible`}>{group.note}</span>
              )}
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}
