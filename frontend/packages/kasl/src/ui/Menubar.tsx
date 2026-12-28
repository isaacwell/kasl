import {
  type MenubarItem,
  type MenubarLabelProps,
  Menubar as HeadlessMenubar,
} from '../headless/Menubar.tsx';
import { ChevronDownIcon } from './icons.tsx';
import { MENU_CLASS, MENU_ICONS, MENU_ITEM_CLASS, MENU_PARTS } from './MenuButton.tsx';

export type MenubarProps = MenubarLabelProps & {
  items: readonly MenubarItem[];
  /** 바깥 상자에 더할 클래스 */
  className?: string;
};

/**
 * 메뉴 막대 (APG Menubar). 동작은 headless `Menubar`, 모양은 토큰이다.
 * 웹 응용 화면의 명령 메뉴에만 쓴다. **사이트의 주 메뉴는 `NavMenu`**다(메뉴 역할은 페이지 이동 링크에 맞지 않는다).
 */
export function Menubar({ className = '', ...props }: MenubarProps) {
  return (
    <HeadlessMenubar
      {...props}
      classNames={{
        root: `border-line-strong bg-surface rounded-card m-0 flex list-none flex-wrap gap-1 border p-1 ${className}`.trim(),
        barItem:
          'rounded-control text-text hover:not-aria-expanded:not-aria-disabled:kasl-overlay-fill aria-expanded:bg-selected group inline-flex min-h-10 cursor-pointer items-center gap-1 px-3 aria-disabled:cursor-not-allowed aria-disabled:text-text-muted aria-expanded:font-bold',
        menu: MENU_CLASS,
        item: MENU_ITEM_CLASS,
        ...MENU_PARTS,
      }}
      icons={{
        ...MENU_ICONS,
        // 하위 메뉴가 있다는 표시라 열려도 뒤집지 않는다. 열림은 aria-expanded와 굵은 글자·바탕이 보인다
        barSubmenu: <ChevronDownIcon className="size-5 shrink-0" />,
      }}
    />
  );
}
