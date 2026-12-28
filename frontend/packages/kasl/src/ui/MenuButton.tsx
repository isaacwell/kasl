import {
  type MenuButtonProps as HeadlessMenuButtonProps,
  MenuButton as HeadlessMenuButton,
} from '../headless/MenuButton.tsx';
import { ACTIVE_BAR_CLASS } from './active.ts';
import { type ButtonSize, type ButtonVariant, buttonClass } from './Button.tsx';
import { CheckIcon, ChevronDownIcon, ChevronRightIcon } from './icons.tsx';

/*
 * 메뉴의 모양 (토큰만 쓴다). 메뉴 버튼과 메뉴 막대가 같은 메뉴를 쓴다.
 * - 항목은 40px 높이다 (2.5.8). 초점을 받은 항목은 한 단 올린 바탕으로, 키보드 초점이거나 포인터가 메뉴 위에 있으면
 *   시작 쪽 세로 막대(초점 색)를 더해 보인다(`ACTIVE_BAR_CLASS`). 포인터를 올린 항목이 초점을 받으므로 마우스 올림 바탕을
 *   따로 그리지 않는다(표시는 늘 하나). 둘레의 초점 선은 막대가 대신하므로 투명하게 두고, Windows 대비 테마에서만 보인다.
 * - 켠 체크 항목과 고른 라디오 항목은 체크 표시로 보인다(색만으로 보이지 않는다, KWCAG 5.4.1).
 * - 하위 메뉴가 있는 항목은 오른쪽 화살표, 펼친 상태는 바탕과 화살표로 보인다.
 * - 메뉴 상자의 테두리는 `line-strong`(떠 있는 상자를 알아봐야 한다), 구분선은 장식이라 `line`이다.
 * - 폭은 20rem까지이고 글이 줄바꿈된다. 화면 가장자리에서는 자리 계산이 화면 안으로 당긴다 (1.4.10).
 */
export const MENU_CLASS =
  'group/menu rounded-card border-line-strong bg-surface text-text z-20 flex max-w-xs min-w-48 flex-col overflow-auto border p-1 shadow-lg';
export const MENU_ITEM_CLASS = `${ACTIVE_BAR_CLASS} rounded-control text-text focus:bg-surface-raised aria-expanded:bg-surface-raised focus-visible:not-forced-colors:outline-transparent focus-visible:before:block group-data-pointer/menu:focus:before:block flex min-h-10 w-full cursor-pointer items-center gap-2 py-1 text-start aria-disabled:cursor-not-allowed aria-disabled:kasl-text-disabled`;
export const MENU_PARTS = {
  group: 'flex flex-col',
  separator: 'border-line my-1 border-t',
  indicator: 'flex size-5 shrink-0 items-center justify-center',
  submenuIcon: 'ms-auto flex shrink-0',
};
export const MENU_ICONS = {
  check: <CheckIcon />,
  submenu: <ChevronRightIcon className="size-5 shrink-0 rtl:rotate-180" />,
};

export interface MenuButtonProps extends Omit<
  HeadlessMenuButtonProps,
  'className' | 'buttonClassName' | 'menuClassName' | 'itemClassName' | 'menuClassNames' | 'icons'
> {
  /** 버튼 모양. 기본 `secondary` */
  variant?: ButtonVariant;
  size?: ButtonSize;
  /** 버튼 글 옆에 아래 화살표를 그릴지. 기본 true. 아이콘만 있는 버튼은 false */
  chevron?: boolean;
  /** 바깥 상자에 더할 클래스 */
  className?: string;
}

/**
 * 메뉴 버튼 (APG Menu Button). 동작은 headless `MenuButton`, 모양은 토큰이다(관리자·공개 화면 공용).
 * 명령(복사, 삭제, 내려받기)을 고르는 데 쓴다. 페이지 이동 메뉴에는 쓰지 않는다(`NavMenu`).
 */
export function MenuButton({
  variant = 'secondary',
  size = 'md',
  chevron = true,
  className = '',
  children,
  ...props
}: MenuButtonProps) {
  return (
    <HeadlessMenuButton
      {...props}
      className={`inline-block ${className}`.trim()}
      buttonClassName={buttonClass(variant, size, 'group')}
      menuClassName={MENU_CLASS}
      itemClassName={MENU_ITEM_CLASS}
      menuClassNames={MENU_PARTS}
      icons={MENU_ICONS}
    >
      {children}
      {chevron && (
        // 펼쳐지는 목록이 있다는 표시라 열려도 뒤집지 않는다
        <ChevronDownIcon className="size-5 shrink-0" />
      )}
    </HeadlessMenuButton>
  );
}
