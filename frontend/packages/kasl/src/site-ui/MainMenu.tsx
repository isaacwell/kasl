import { Link } from 'react-router';
import { NavMenu, type NavMenuClassNames } from '../headless/index.ts';
import { useSiteMenu } from '../site/context.tsx';
import { GROUP_EXPAND_CHEVRON } from '../ui/chevron.ts';
import { ChevronRightIcon } from '../ui/icons.tsx';
import { useSiteUiT } from './messages/index.ts';

/*
 * 좁은 화면에서 접은 메뉴(`CollapsibleMenu`) 안에서는 세로 목록이다: 항목이 한 줄을 다 쓰고, 펼친 묶음은 떠 있지 않고 그 묶음 아래에 놓인다.
 * 사이트의 빌드가 클래스를 글자 그대로 찾으므로 조립하지 않고 적는다.
 */
/** 1단계의 링크와 묶음 버튼이 함께 쓰는 모양: 한 줄에 나란히 선다 */
const ITEM =
  'rounded-control hover:kasl-overlay-fill hover:text-link inline-flex min-h-11 cursor-pointer items-center px-3 font-medium in-[.site-menu-panel]:max-md:w-full decoration-2 underline-offset-8 transition-colors';
// 지금 위치는 색만이 아니라 굵기와 밑줄로도 알린다 (KWCAG 5.4.1)
const LINK = `${ITEM} aria-[current=page]:text-link aria-[current=page]:font-bold aria-[current=page]:underline`;

/** 주 메뉴의 기본 모양. 일부만 바꾸려면 이것을 펼쳐 넣는다 */
export const mainMenuClassNames = {
  nav: 'relative',
  list: 'flex flex-wrap gap-x-1 gap-y-1 in-[.site-menu-panel]:max-md:flex-col',
  link: LINK,
  // 묶음 안에 지금 위치가 있으면 묶음의 이름도 같은 모양이다
  button: `${ITEM} group gap-1 data-current:text-link data-current:font-bold data-current:underline aria-expanded:kasl-overlay-fill`,
  // 펼친 목록은 본문 위에 뜬다(머리글을 늘려 본문을 밀지 않는다). 메뉴 전체의 폭에 맞춰, 끝에 있는 묶음도 화면 밖으로 나가지 않는다
  submenu:
    'border-line-strong bg-surface rounded-card shadow-raised absolute inset-x-0 top-full z-10 mt-1 flex flex-wrap gap-1 border p-2 in-[.site-menu-panel]:max-md:static in-[.site-menu-panel]:max-md:ms-3 in-[.site-menu-panel]:max-md:flex-col in-[.site-menu-panel]:max-md:shadow-none',
} as const satisfies NavMenuClassNames;

export interface MainMenuProps {
  /** 바꿀 모양. 준 자리만 기본 모양을 대신한다 */
  classNames?: NavMenuClassNames;
}

/** 기본 배치의 주 메뉴 (`defineSite({ menu })`나 라우트의 `menu`). 메뉴가 없으면 아무것도 그리지 않는다 */
export function MainMenu({ classNames }: MainMenuProps) {
  const t = useSiteUiT();
  const items = useSiteMenu();
  if (items.length === 0) return null;
  const grouped = items.some((item) => item.children !== undefined);
  const looks = { ...mainMenuClassNames, ...classNames };
  return (
    <NavMenu
      label={t('kasl.shell.nav.label')}
      items={items}
      renderLink={(props) => (
        <Link
          to={props.href}
          aria-current={props['aria-current']}
          className={props.className}
          data-kasl-nav-item=""
        >
          {props.children}
        </Link>
      )}
      buttonIcon={<ChevronRightIcon className={`size-4 shrink-0 ${GROUP_EXPAND_CHEVRON}`} />}
      classNames={{
        ...looks,
        // 펼친 목록이 들어갈 폭을 메뉴가 확보한다. 좁은 화면에서는 한 줄을 다 쓴다
        nav: `${looks.nav} ${grouped ? 'min-w-64 max-md:basis-full' : ''}`.trim(),
      }}
    />
  );
}
