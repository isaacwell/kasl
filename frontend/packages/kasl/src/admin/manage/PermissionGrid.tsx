import { useKaslAdminT } from '../messages/index.ts';
import { type KeyboardEvent, useEffect, useId, useRef } from 'react';
import type { PermissionAction, RoleMenu } from '../../api/types.ts';
import { VisuallyHidden } from '../../headless/a11y/VisuallyHidden.tsx';
import { ShieldIcon } from '../icons.tsx';
import { ADMIN_NAV_GROUP_LABEL } from '../menu-groups.ts';
import { useHorizontalOverflow } from '../overflow.ts';
import { StatusBadge } from '../StatusBadge.tsx';
import {
  GRID_ACTIONS,
  type GroupState,
  type PermissionSelection,
  columnState,
  groupMenus,
  permissionOf,
  rowState,
  setCell,
  setColumn,
  setRow,
  viewLocked,
} from './permission-grid.ts';

export const ACTION_LABEL = {
  VIEW: 'kasl.roles.action.view',
  CREATE: 'kasl.roles.action.create',
  UPDATE: 'kasl.roles.action.update',
  DELETE: 'kasl.roles.action.delete',
  EXPORT: 'kasl.roles.action.export',
} as const satisfies Record<PermissionAction, string>;

/*
 * 모양: 표는 둥근 카드 안에 있고 머리 행은 한 단 올린 바탕이다. 열 제목은 가운데, 체크박스(읽기 전용이면 허용·없음 글자)가
 * 든 칸도 가운데에 맞춘다. 마지막 행의 아래 선은 카드 테두리와 겹치지 않게 없앤다.
 */
const CHECK =
  'kasl-check size-5 shrink-0 cursor-pointer align-middle aria-disabled:cursor-not-allowed aria-disabled:opacity-60';
const HEAD =
  'border-line bg-surface-raised text-text-muted border-b px-4 py-2.5 align-bottom text-sm font-semibold';
const CELL = 'border-line relative border-b px-4 py-2.5 align-middle';
/** 메뉴 이름 열의 머리글. 본문의 메뉴 이름과 같이 앞줄에 맞춘다 */
const MENU_HEAD = `${HEAD} text-start`;
const CHECK_HEAD = `${HEAD} text-center`;
const CHECK_CELL = `${CELL} text-center`;
const TABLE =
  'text-control w-full min-w-xl border-collapse [&>tbody:last-child>tr:last-child>*]:border-b-0';

/** 전체 선택 칸: 일부만 골랐으면 중간 상태로 보인다 */
function GroupCheckbox({
  state,
  label,
  onChange,
}: {
  state: GroupState;
  label: string;
  onChange: (checked: boolean) => void;
}) {
  const ref = useRef<HTMLInputElement>(null);
  useEffect(() => {
    if (ref.current !== null) ref.current.indeterminate = state === 'some';
  }, [state]);
  return (
    <input
      ref={ref}
      type="checkbox"
      className={CHECK}
      aria-label={label}
      checked={state === 'all'}
      onChange={(event) => {
        onChange(event.target.checked);
      }}
    />
  );
}

/** 표 안에서 화살표 키로 옮길 수 있는 칸(체크박스)들을 행·열로 읽는다 */
function checkboxRows(table: HTMLTableElement): (HTMLInputElement | null)[][] {
  return Array.from(table.rows)
    .map((row) =>
      Array.from(row.cells).map((cell) => cell.querySelector<HTMLInputElement>('input')),
    )
    .filter((cells) => cells.some((cell) => cell !== null));
}

export interface PermissionGridProps {
  /** 표 제목 */
  caption: string;
  menus: readonly RoleMenu[];
  selection: PermissionSelection;
  /** 칸을 켜고 끌 때. 읽기 전용이면 부르지 않는다 */
  onChange?: (selection: Set<string>) => void;
  /**
   * 읽기 전용: 체크박스 대신 칸마다 "허용"이나 "없음"을 글자로 적는다. 전체 선택 칸과 화살표 키 이동은 없다.
   * 정기 권한 점검처럼 역할의 권한을 보기만 하는 화면이 쓴다.
   */
  readOnly?: boolean;
}

/**
 * 메뉴 × 동작 권한 표.
 *
 * - 실제 표다: 행 제목은 메뉴, 열 제목은 동작이고 칸마다 체크박스가 있다. 체크박스의 이름은 "공지 관리, 수정"처럼
 *   메뉴와 동작을 함께 읽는다(표 탐색 없이 Tab으로 옮겨도 어느 칸인지 안다).
 * - 행은 왼쪽 메뉴와 같은 묶음(콘텐츠·소통·접수·개인정보·보안·점검·설정), 같은 순서다(`groupMenus`). 묶음 이름은 행 묶음 제목
 *   (`scope="rowgroup"`)이고, 개인정보 처리 메뉴는 글자로 적는다. 사이트 기능의 메뉴도 자기 묶음의 코어 메뉴 뒤에 온다.
 * - 메뉴가 쓰지 않는 동작의 칸은 비운다(화면 낭독기에는 "쓰지 않음"으로 읽힌다).
 * - "모든 동작" 칸(메뉴 이름 바로 다음 열, "공지 관리의 모든 동작")과 "모든 메뉴" 칸(첫 행, "모든 메뉴의 조회")으로
 *   한 번에 켜고 끈다. 일부만 켜져 있으면 중간 상태로 보인다. "모든 동작" 열을 조회 앞에 두어 읽는 순서와 키보드 이동에서
 *   먼저 만나고, 좁은 화면의 가로 스크롤에서 밀려나지 않는다.
 *   전체 칸을 열 제목 안에 두지 않는다(제목이 칸마다 함께 읽혀 시끄럽다).
 * - 다른 동작을 켜면 조회도 함께 켜진다. 다른 동작이 켜져 있는 동안 조회 칸은 꺼지지 않고(`aria-disabled`, 초점은 받는다)
 *   표 아래의 글을 그 칸의 설명으로 읽는다.
 * - 키보드: Tab으로 칸을 차례로 옮기고, 화살표 키로 위·아래·옆 칸으로, Home·End로 행의 처음·끝으로 간다. Space로 켜고 끈다.
 * - 읽기 전용(`readOnly`)이면 같은 표에 칸의 값만 글자로 적는다(색이나 기호만으로 알리지 않는다, KWCAG 5.4.1).
 */
export function PermissionGrid({
  caption,
  menus,
  selection,
  onChange = () => undefined,
  readOnly = false,
}: PermissionGridProps) {
  const t = useKaslAdminT();
  const groups = groupMenus(menus);
  const captionId = useId();
  const viewNoteId = useId();
  const exposureNoteId = useId();
  // 목록을 넘어 글의 내용까지 여는 조회 권한: 무엇을 보게 되는지 권한을 주는 자리에서 알린다
  const exposureMenu = menus.find((menu) => menu.key === 'exposure');
  const viewDescription = (menu: PermissionGridProps['menus'][number], locked: boolean) =>
    [...(locked ? [viewNoteId] : []), ...(menu === exposureMenu ? [exposureNoteId] : [])].join(' ');
  const scrollRef = useRef<HTMLDivElement>(null);
  const scrollable = useHorizontalOverflow(scrollRef);

  const move = (event: KeyboardEvent<HTMLTableElement>) => {
    if (!(event.target instanceof HTMLInputElement)) return;
    const rows = checkboxRows(event.currentTarget);
    const rowIndex = rows.findIndex((cells) => cells.includes(event.target as HTMLInputElement));
    const row = rows[rowIndex];
    if (row === undefined) return;
    const column = row.indexOf(event.target);
    let target: HTMLInputElement | null | undefined;
    if (event.key === 'ArrowUp' || event.key === 'ArrowDown') {
      const step = event.key === 'ArrowUp' ? -1 : 1;
      for (let at = rowIndex + step; at >= 0 && at < rows.length; at += step) {
        target = rows[at]?.[column];
        if (target !== null && target !== undefined) break;
      }
    } else if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') {
      const step = event.key === 'ArrowLeft' ? -1 : 1;
      for (let at = column + step; at >= 0 && at < row.length; at += step) {
        target = row[at];
        if (target !== null && target !== undefined) break;
      }
    } else if (event.key === 'Home') {
      target = row.find((cell) => cell !== null);
    } else if (event.key === 'End') {
      target = row.findLast((cell) => cell !== null);
    } else {
      return;
    }
    // 화살표 키가 화면을 굴리지 않게 한다
    event.preventDefault();
    target?.focus();
  };

  return (
    <>
      {/* 넓은 표의 가로 스크롤 상자: 넘칠 때만 초점을 받고 표 제목을 이름으로 갖는다 (WCAG 2.1.1) */}
      <div
        ref={scrollRef}
        // eslint-disable-next-line jsx-a11y/no-noninteractive-tabindex
        tabIndex={scrollable ? 0 : undefined}
        role={scrollable ? 'region' : undefined}
        aria-labelledby={scrollable ? captionId : undefined}
        className="border-line rounded-card shadow-card relative overflow-x-auto border"
      >
        {/* 체크박스의 표라 표 자체가 화살표 키를 받는다(칸 사이 이동). 읽기 전용 표에는 붙이지 않는다 */}
        <table className={TABLE} {...(readOnly ? {} : { onKeyDown: move })}>
          <caption id={captionId} className="text-text px-4 pt-3 pb-2 text-start text-lg font-bold">
            {caption}
            <span className="text-text-muted block text-base font-normal">
              {t(readOnly ? 'kasl.roles.grid.summary.readOnly' : 'kasl.roles.grid.summary')}
            </span>
          </caption>
          <thead>
            <tr>
              <th scope="col" className={MENU_HEAD}>
                {t('kasl.roles.grid.menu')}
              </th>
              {!readOnly && (
                <th scope="col" className={CHECK_HEAD}>
                  {t('kasl.roles.grid.rowAll')}
                </th>
              )}
              {GRID_ACTIONS.map((action) => (
                <th key={action} scope="col" className={CHECK_HEAD}>
                  {t(ACTION_LABEL[action])}
                </th>
              ))}
            </tr>
          </thead>
          {!readOnly && (
            <tbody>
              <tr>
                <th scope="row" className={`${CELL} text-start font-medium`}>
                  {t('kasl.roles.grid.columnAllRow')}
                </th>
                <td className={CELL} />
                {GRID_ACTIONS.map((action) => {
                  const state = columnState(selection, menus, action);
                  return (
                    <td key={action} className={CHECK_CELL}>
                      {state === null ? (
                        <VisuallyHidden>{t('kasl.roles.grid.unused')}</VisuallyHidden>
                      ) : (
                        <GroupCheckbox
                          state={state}
                          label={t('kasl.roles.grid.columnAll', {
                            action: t(ACTION_LABEL[action]),
                          })}
                          onChange={(checked) => {
                            onChange(setColumn(selection, menus, action, checked));
                          }}
                        />
                      )}
                    </td>
                  );
                })}
              </tr>
            </tbody>
          )}
          {groups.map((group) => (
            <tbody key={group.group}>
              <tr>
                <th
                  scope="rowgroup"
                  colSpan={GRID_ACTIONS.length + (readOnly ? 1 : 2)}
                  className="border-line text-text-muted border-b px-4 py-2 text-start text-sm font-semibold"
                >
                  {t(ADMIN_NAV_GROUP_LABEL[group.group])}
                </th>
              </tr>
              {group.menus.map((menu) => (
                <tr key={menu.key}>
                  <th scope="row" className={`${CELL} text-start font-medium`}>
                    <span className="flex flex-col items-start gap-1">
                      {menu.label}
                      {menu.personalData && (
                        <StatusBadge tone="warning" icon={ShieldIcon}>
                          {t('kasl.roles.grid.personalData')}
                        </StatusBadge>
                      )}
                    </span>
                  </th>
                  {!readOnly && (
                    <td className={CHECK_CELL}>
                      <GroupCheckbox
                        state={rowState(selection, menu)}
                        label={t('kasl.roles.grid.rowAllOf', { menu: menu.label })}
                        onChange={(checked) => {
                          onChange(setRow(selection, menu, checked));
                        }}
                      />
                    </td>
                  )}
                  {GRID_ACTIONS.map((action) => (
                    <td key={action} className={CHECK_CELL}>
                      {!menu.actions.includes(action) ? (
                        <VisuallyHidden>{t('kasl.roles.grid.unused')}</VisuallyHidden>
                      ) : readOnly ? (
                        selection.has(permissionOf(menu.key, action)) ? (
                          <span className="font-bold">{t('kasl.roles.grid.granted')}</span>
                        ) : (
                          <span className="text-text-muted">{t('kasl.roles.grid.denied')}</span>
                        )
                      ) : (
                        <input
                          type="checkbox"
                          className={CHECK}
                          aria-label={t('kasl.roles.grid.cell', {
                            menu: menu.label,
                            action: t(ACTION_LABEL[action]),
                          })}
                          checked={selection.has(permissionOf(menu.key, action))}
                          {...(action === 'VIEW'
                            ? {
                                'aria-disabled': viewLocked(selection, menu) || undefined,
                                'aria-describedby':
                                  viewDescription(menu, viewLocked(selection, menu)) || undefined,
                              }
                            : {})}
                          onChange={(event) => {
                            onChange(setCell(selection, menu, action, event.target.checked));
                          }}
                        />
                      )}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          ))}
        </table>
      </div>
      {!readOnly && <p id={viewNoteId}>{t('kasl.roles.grid.viewRequired')}</p>}
      {exposureMenu !== undefined && (
        <p id={exposureNoteId}>{t('kasl.roles.grid.exposureView', { menu: exposureMenu.label })}</p>
      )}
    </>
  );
}
