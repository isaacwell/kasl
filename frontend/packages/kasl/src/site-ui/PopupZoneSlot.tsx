import { apiQuery } from '../api/query.ts';
import type { PopupZonePlacementValue } from '../api/types.ts';
import type { CarouselButtonContents } from '../headless/Carousel.tsx';
import { isDevelopment } from '../headless/development.ts';
import { DataSection } from '../site/DataSection.tsx';
import {
  type PopupZoneClassNames,
  type PopupZoneItem,
  type PopupZonePlacement,
  PopupZone,
} from '../site/PopupZone.tsx';
import { useApiUrl } from '../routing/RouterShell.tsx';
import { useQuery } from '@tanstack/react-query';
import { type ReactNode, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { Link } from 'react-router';
import { useSiteUiT } from './messages/index.ts';
import { linkClass, subtleButtonClass } from './parts.tsx';

export type { PopupZonePlacementValue } from '../api/types.ts';

/** 팝업존의 공개 API 주소. 서버가 첫 HTML에 넣는 초기 데이터의 주소와 같아야 다시 부르지 않는다 */
export const popupZoneUrl = (placement: PopupZonePlacementValue) =>
  `/api/public/popup-zone?placement=${placement}`;

const PLACEMENT = {
  TOP: 'top',
  LEFT: 'left',
  RIGHT: 'right',
  CONTENT: 'content',
} as const satisfies Record<PopupZonePlacementValue, PopupZonePlacement>;

/**
 * 팝업존 자리의 최소 높이. 공지가 여러 장일 때의 높이(제목 + 정지·이전·다음 + 카드 + 전체 보기)에 맞춘 값이다.
 * 카드는 이미지 카드의 가장 큰 기본 모양(이미지 + 한 줄 제목 + 한 줄 글)으로 잡고,
 * 한 줄을 더 남긴다: 카드 안의 펼침(`imageText="inline"`)이나 두 줄 제목이 들어간다. 글뿐인 공지일 때는 남은 자리에 `fallback`이 들어간다.
 * 좁은 화면에서는 버튼이 여러 줄이 되어 더 높다(320px 폭에서 세 줄). `fallback`도 같은 높이로 그려야 바뀔 때 아래 내용이
 * 밀리지 않는다. 카드끼리는 `site-popup-slides`가 가장 큰 카드의 높이를 잡는다.
 */
export const popupSlotSize = 'min-h-132 sm:min-h-122';

/**
 * 사진이 여러 장일 때와 한 장일 때의 이미지 높이. 한 장이면 넘김 버튼과 [전체 보기]가 없어 그만큼 크게 보인다. 목록 화면의 링크는
 * 한 장일 때도 있으므로 그 높이를 뺀다
 */
const IMAGE_HEIGHT = { one: 'h-48 sm:h-74', oneWithLink: 'h-48 sm:h-60', many: 'h-48' };

/**
 * 팝업존의 기본 모양. 일부만 바꾸려면 `PopupZoneSlot`의 `classNames`에 그 자리만 준다. 원래 모양에 더하려면 이 값을 앞에 적는다:
 * `` classNames={{ root: `${popupZoneClassNames.root} border-primary` }} ``
 */
export const popupZoneClassNames = {
  root: 'border-line bg-surface rounded-card shadow-card flex grow flex-col gap-3 border p-4 md:p-5',
  heading: 'text-xl font-bold',
  controls: 'flex flex-wrap items-center gap-2',
  button: subtleButtonClass,
  position: 'text-text-muted ms-auto',
  slides: 'grow',
  // 숨긴 카드는 `styles/public.css`의 `.site-popup-slides > [hidden]`이 `display: flex`로 자리를 잡는다.
  // 여기의 배치(flex)를 바꾸면 그 규칙도 함께 바꾼다(데모 E2E "숨긴 카드도 같은 자리를 차지한다"가 어긋남을 잡는다)
  card: 'flex flex-col gap-2',
  // 글뿐인 카드: 큰 글자로 옅은 바탕의 상자 가운데에 놓아, 넓은 자리의 왼쪽 위에 작은 글 두 줄만 남지 않게 한다
  textCard:
    'bg-surface-raised rounded-control justify-center p-6 md:p-10 [&_strong]:text-2xl [&_strong]:leading-snug [&_strong]:text-balance md:[&_strong]:text-3xl [&_p]:max-w-prose [&_p]:text-lg',
  link: `${linkClass} flex flex-col gap-2`,
  // 카드 이미지의 높이를 고정해 이미지의 비율과 관계없이 자리가 같게 한다. 자르지 않고 통째로 보인다
  image: 'rounded-control w-full object-contain',
  text: 'text-text',
  more: 'font-bold',
  allButton: `${subtleButtonClass} mb-2`,
  allList: 'flex list-disc flex-col gap-2 ps-6',
  allText: 'text-text',
} as const satisfies PopupZoneClassNames;

export interface PopupZoneSlotProps {
  placement: PopupZonePlacementValue;
  /**
   * 공지 영역의 제목이자 화면 낭독기가 읽는 영역의 이름 (기본 "알림"). 한 화면에 자리가 둘 이상이면 자리마다 다르게 준다:
   * 이름이 같으면 화면 낭독기 사용자가 두 영역을 구분하지 못한다. 같으면 개발 서버의 콘솔에 오류로 알린다
   */
  title?: string;
  /**
   * 게시 중인 공지가 없을 때(와 불러오는 동안) 같은 자리에 보일 내용. 공지가 짧아 자리가 남으면 공지 아래의 남은 자리에도 보인다.
   * 그래서 "공지가 없습니다"라고 쓰지 않는다: 공지와 함께 보이면 사실과 다르다
   */
  fallback: ReactNode;
  /**
   * 자리의 최소 높이를 정하는 클래스. 기본 `popupSlotSize`(이미지가 있는 공지가 여러 장일 때의 높이). 글뿐인 공지만 올리는 사이트는
   * 낮춘다(예: `min-h-64`). `fallback`도 같은 높이로 그린다. 공지가 이보다 높으면 공지를 받은 뒤에 아래 내용이 밀린다
   */
  slotSize?: string;
  /** 바꿀 모양. 준 자리만 기본 모양(`popupZoneClassNames`)을 대신한다. `image`에는 높이도 적는다 */
  classNames?: PopupZoneClassNames;
  /** 누를 수 있는 카드의 링크 안, 글 뒤에 둘 내용("자세히 보기" 등). 기본은 없다 */
  more?: ReactNode;
  /** 정지·이전·다음 버튼의 내용(아이콘 등). 이름은 부품이 지정한다. 기본은 글 */
  buttons?: CarouselButtonContents;
  /**
   * 이미지 내용을 옮긴 글을 보이는 방식. 기본 `overlay`(이미지 위의 "글로 보기" 버튼, 글이 카드를 덮는다). `inline`은 카드 안의 펼침이라
   * 펼치면 아래 내용이 밀린다
   */
  imageText?: 'overlay' | 'inline';
  /** 공지가 여러 장일 때 모든 공지를 펼치는 "전체 보기"를 둘지. 기본 참 */
  showAll?: boolean;
  /** 사이트가 만든 공지 목록 화면의 주소(언어 접두어 포함). 주면 "전체 보기"가 그 화면으로 가는 링크가 된다 */
  allHref?: string;
}

/**
 * 팝업존의 자리 (`docs/recipes/public-screen.md` "팝업존 자리"). 공지 팝업 대신 쓰는, **처음부터 화면 배치 안에 있는** 공지 영역이다.
 *
 * - 자리의 크기(최소 높이)를 미리 잡는다. 공지가 늦게 오거나 없어도 아래 내용이 밀리지 않게, 공지가 없으면 같은 자리에
 *   `fallback`을 보인다(팝업존 영역 자체는 그리지 않는다).
 * - 잡아 둔 자리는 공지가 온 뒤에도 줄이지 않는다(줄이면 아래 내용이 올라온다). 대신 비워 두지 않는다: 공지 아래의 남은 자리에
 *   `fallback`이 들어가면 그것을 보이고, 들어가지 않으면 공지의 상자가 자리를 채운다.
 * - 고정 페이지(프리렌더)에 놓이므로 미리 만든 HTML과 첫 화면이 같도록 `DataSection` 안에서 그린다.
 * - 사이트 안의 주소는 라우터 링크로, 밖의 주소와 새 창은 코어가 알림과 함께 그린다.
 */
export function PopupZoneSlot({ title, slotSize = popupSlotSize, ...content }: PopupZoneSlotProps) {
  const t = useSiteUiT();
  const shownTitle = title ?? t('kasl.shell.popupZone.title');
  useDistinctTitle(shownTitle);
  return (
    <div className={`${slotSize} flex flex-col gap-4`} data-site-popup-slot="">
      <DataSection placeholder={content.fallback}>
        {() => <PopupZoneContent {...content} title={shownTitle} />}
      </DataSection>
    </div>
  );
}

/** 지금 화면에 놓인 자리의 수. 제목마다 센다 */
const shownTitles = new Map<string, number>();

/**
 * 한 화면에 제목이 같은 자리가 둘이 되면 개발할 때 콘솔에 알린다. 공지가 있는지는 보지 않는다: 개발 환경에는 공지가 없어도
 * 운영하는 사이트에는 자리마다 올라올 수 있다.
 */
function useDistinctTitle(title: string) {
  useEffect(() => {
    if (!isDevelopment()) return undefined;
    const count = (shownTitles.get(title) ?? 0) + 1;
    shownTitles.set(title, count);
    if (count === 2) {
      console.error(
        `[kasl] 한 화면에 제목이 "${title}"인 팝업존 자리(PopupZoneSlot)가 둘 이상 있습니다. ` +
          '영역의 이름이 같으면 화면 낭독기 사용자가 구분하지 못합니다. ' +
          '자리마다 title 속성에 서로 다른 제목을 주세요.',
      );
    }
    return () => {
      const rest = (shownTitles.get(title) ?? 1) - 1;
      if (rest === 0) shownTitles.delete(title);
      else shownTitles.set(title, rest);
    };
  }, [title]);
}

function PopupZoneContent({
  placement,
  title,
  fallback,
  classNames,
  more,
  buttons,
  imageText,
  showAll,
  allHref,
}: Omit<PopupZoneSlotProps, 'slotSize'> & { title: string }) {
  const apiUrl = useApiUrl();
  const { data } = useQuery(apiQuery<PopupZoneItem[]>(apiUrl(popupZoneUrl(placement))));
  if (data === undefined || data.length === 0) return <>{fallback}</>;
  const looks: PopupZoneClassNames = { ...popupZoneClassNames, ...classNames };
  if (classNames?.image === undefined) {
    const height = data.length > 1 ? 'many' : allHref === undefined ? 'one' : 'oneWithLink';
    looks.image = `${popupZoneClassNames.image} ${IMAGE_HEIGHT[height]}`;
  }
  // 카드를 같은 칸에 겹쳐 가장 큰 카드의 높이를 잡는 규칙이다. 모양을 바꿔도 남긴다: 빠지면 카드가 넘어갈 때마다 아래 내용이 밀린다
  looks.slides = `site-popup-slides ${looks.slides ?? ''}`.trim();
  const zone = (
    <PopupZone
      items={data}
      title={title}
      placement={PLACEMENT[placement]}
      imageSlot="hero"
      renderLink={(props) =>
        // 사이트 안의 주소만 라우터로 보낸다. 공지의 주소는 주소창에 보이는 그대로라(다른 언어판이면 접두어 포함)
        // 언어 접두어를 붙이거나 떼지 않는다
        props.href.startsWith('/') ? (
          <Link to={props.href} className={props.className}>
            {props.children}
          </Link>
        ) : (
          <a href={props.href} className={props.className}>
            {props.children}
          </a>
        )
      }
      more={more}
      {...(buttons === undefined ? {} : { buttons })}
      {...(imageText === undefined ? {} : { imageText })}
      {...(showAll === undefined ? {} : { showAll })}
      {...(allHref === undefined ? {} : { allHref })}
      classNames={looks}
    />
  );
  return (
    <>
      {zone}
      <Remaining key={data.map((item) => item.id).join()}>{fallback}</Remaining>
    </>
  );
}

/**
 * 공지 아래에 남은 자리. 내용이 잡아 둔 자리 안에 들어갈 때만 보인다: 넘치면 아래 내용을 밀어낸다. 처음과 폭이 바뀔 때만 잰다
 * (방문자가 [전체 보기]를 펼쳐 자리가 늘어난 것은 넘친 것으로 보지 않는다).
 */
function Remaining({ children }: { children: ReactNode }) {
  const ref = useRef<HTMLDivElement>(null);
  const [fits, setFits] = useState(true);
  useLayoutEffect(() => {
    const element = ref.current;
    const slot = element?.parentElement ?? null;
    if (element === null || slot === null) return undefined;
    let width = -1;
    const measure = () => {
      if (slot.clientWidth === width) return;
      width = slot.clientWidth;
      element.hidden = false;
      const reserved = Number.parseFloat(getComputedStyle(slot).minHeight);
      const next = !(slot.getBoundingClientRect().height > reserved + 1);
      element.hidden = !next;
      setFits(next);
    };
    measure();
    if (typeof ResizeObserver === 'undefined') return undefined;
    const observer = new ResizeObserver(measure);
    observer.observe(slot);
    return () => {
      observer.disconnect();
    };
  }, []);
  // 대신할 내용은 자리 전체의 높이로 그려져 있다(`popupSlotSize`). 여기서는 남은 높이만 쓴다.
  // 공지의 상자도 늘 수 있지만(`grow`) 이 자리가 보이는 동안에는 남은 높이를 이 자리가 가져온다
  return (
    <div ref={ref} hidden={!fits} className="flex grow-9999 flex-col *:min-h-0! *:grow">
      {children}
    </div>
  );
}
