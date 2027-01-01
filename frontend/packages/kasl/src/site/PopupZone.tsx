import { type ReactNode, createElement, useEffect, useId, useState } from 'react';
import { useKaslT } from '../i18n/react.tsx';
import {
  type CarouselButtonContents,
  CarouselControls,
  useCarousel,
} from '../headless/Carousel.tsx';
import { isDevelopment } from '../headless/development.ts';
import { Disclosure } from '../headless/Disclosure.tsx';
import type { PublicImage } from '../headless/Image.tsx';
import { useRenderLink } from '../headless/link.tsx';
import { Image } from './Image.tsx';
import { IMAGE_TEXT_CARD, ImageTextCard, type ImageTextClassNames } from './ImageTextCard.tsx';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { TextAlternative, type TextAlternativeClassNames } from './TextAlternative.tsx';

/** 팝업존에 올린 공지 하나. 게시 기간이 지난 것은 서버가 내보내지 않는다. */
export interface PopupZoneItem {
  id: string | number;
  /** 공지의 제목. 카드에 늘 보이고 "전체 보기" 목록에도 쓴다 */
  title: string;
  /**
   * 이미지 카드의 이미지. 글자나 도표가 있는 이미지는 그 내용을 옮긴 글(`longDescription`)이 들어 있고, 카드에는
   * "글로 보기" 버튼으로 열어 본다 (WCAG 1.4.5)
   */
  image?: PublicImage | null;
  /** 카드에 늘 보이는 짧은 글 */
  text?: string | null;
  /** 누르면 갈 주소. 없으면 누를 수 없는 카드 */
  href?: string | null;
  /** 새 창으로 여는지. 알림 표시가 붙는다 (KWCAG 7.2.1) */
  newWindow?: boolean;
}

export type PopupZonePlacement = 'top' | 'left' | 'right' | 'content';

export interface PopupZoneClassNames {
  root?: string;
  heading?: string;
  controls?: string;
  button?: string;
  position?: string;
  slides?: string;
  card?: string;
  /** 이미지가 없는 카드에 `card` 뒤에 더할 모양 */
  textCard?: string;
  link?: string;
  image?: string;
  /** 카드의 제목 */
  title?: string;
  text?: string;
  /** 링크 안의 `more` */
  more?: string;
  /** `imageText`가 `overlay`일 때의 "글로 보기" 버튼과 카드를 덮는 글 */
  imageText?: ImageTextClassNames;
  /** `imageText`가 `inline`일 때의 "이미지 내용 글로 보기" 펼침 */
  textAlternative?: TextAlternativeClassNames;
  /** "전체 보기" 전체(버튼과 목록, 또는 링크를 감싼 요소) */
  all?: string;
  /** "전체 보기"의 버튼. `allHref`를 주면 링크 */
  allButton?: string;
  allList?: string;
  /** "전체 보기" 목록의 글 */
  allText?: string;
}

export interface PopupZoneProps {
  /** 게시 중인 공지. 서버의 응답이나 사이트가 직접 만든 값을 넣는다 */
  items: readonly PopupZoneItem[];
  /** 영역의 제목 (예: "알림"). 화면 낭독기의 제목 탐색으로 찾는 이름이다 */
  title: string;
  /** 제목의 단계. 기본 2 */
  headingLevel?: 2 | 3 | 4;
  /** 사이트 디자인이 정한 위치. 모양을 입힐 때 쓰도록 `data-placement`로 남긴다 */
  placement?: PopupZonePlacement;
  /** 이미지 슬롯. 기본 `hero` */
  imageSlot?: string;
  sizes?: string;
  autoPlay?: boolean;
  interval?: number;
  /** 사이트 안의 주소를 라우터 링크로 그리려면 넘긴다 */
  renderLink?: (
    props: { href: string; className: string | undefined; children: ReactNode },
    item: PopupZoneItem,
  ) => ReactNode;
  /**
   * 카드의 링크 안, 글 뒤에 둘 내용("자세히 보기" 등). 누를 수 있는 카드에만 보인다. 링크의 이름에 들어가므로 짧은 글을 준다:
   * 화면 낭독기는 제목과 함께 읽어 카드마다 링크를 구분할 수 있다
   */
  more?: ReactNode;
  /** 정지·이전·다음 버튼의 내용(아이콘 등). 이름은 부품이 지정한다 */
  buttons?: CarouselButtonContents;
  /**
   * 이미지 내용을 옮긴 글을 보이는 방식. 기본 `overlay`: 이미지 오른쪽 아래의 "글로 보기" 버튼을 누르면 글이 카드를 덮고, 아래 내용이 밀리지
   * 않는다. `inline`: 카드의 글 아래에 "이미지 내용 글로 보기" 펼침을 두고, 펼치면 카드가 길어진다
   */
  imageText?: 'overlay' | 'inline';
  /**
   * 공지가 여러 장일 때 모든 공지를 목록으로 펼치는 "전체 보기"를 둘지. 기본 참. 끄면 한 장씩 넘겨서만 볼 수 있다.
   * `allHref`를 주면 이 값과 관계없이 링크를 둔다
   */
  showAll?: boolean;
  /**
   * 사이트가 만든 공지 목록 화면의 주소. 주면 "전체 보기"가 펼침이 아니라 그 화면으로 가는 링크가 되고, 공지가 한 장이어도 보인다.
   * 사이트 안의 주소는 언어 접두어까지 적는다(`useLocalePath()`로 만든다)
   */
  allHref?: string;
  classNames?: PopupZoneClassNames;
}

/**
 * 팝업존: 공지 팝업을 대신하는 공지 영역 (`docs/recipes/public-screen.md` "팝업존 자리").
 *
 * - 처음부터 화면 배치 안에 있다. 다른 내용을 덮거나 저절로 미끄러져 나오지 않는다. 위치와 자리(크기)는 사이트가 잡는다.
 * - 제목(헤딩)이 있는 영역이라 화면 낭독기에서 찾을 수 있다.
 * - 여러 장이면 자동으로 넘기되 정지·이전·다음을 두고, 마우스나 초점이 올라가면 멈춘다. 순서("2 / 5")를 글자로 보이고
 *   "전체 보기"로 모든 공지를 제목과 글까지 목록으로 볼 수 있다(`showAll`로 끄거나 `allHref`로 목록 화면의 링크로 바꾼다). 순서 글에만 알림 영역을 두어 자동으로 넘어가는 동안 `aria-live="off"`, 멈추면 `polite`. 카드 본문과 펼친 글은 알림 영역 밖이다.
 * - 카드: [이미지] → [제목, 늘 보임] → [짧은 글] → (링크 밖) 이미지 내용을 옮긴 글이 있으면 "글로 보기" 버튼. 버튼은 이미지 위에 놓이고,
 *   누르면 글이 카드를 덮는다(`imageText`로 카드 안의 펼침으로 바꾼다). 이미지 내용을 링크 이름에 넣지 않아 링크 이름이 짧다.
 *   연 동안은 자동 넘김을 멈추고(버튼에 초점이 있는 동안은 원래 멈춘다), 다른 카드로 넘기면 닫힌다 (WCAG 1.4.5·2.2.2).
 * - 모양을 위한 속성: `data-rotating`(지금 자동으로 넘어가는 동안), `data-stopped`(정지 버튼이 "시작"인 동안. 마우스나 초점 때문에
 *   잠시 멈춘 동안에는 없다).
 * - 공지가 없으면 영역 자체를 그리지 않는다.
 */
export function PopupZone({
  items,
  title,
  headingLevel = 2,
  placement,
  imageSlot = 'hero',
  sizes,
  autoPlay,
  interval,
  renderLink,
  more,
  buttons,
  imageText,
  showAll = true,
  allHref,
  classNames = {},
}: PopupZoneProps) {
  const t = useKaslT();
  const renderAllLink = useRenderLink();
  // 펼친 카드. 지금 보이는 카드의 것만 펼친 것으로 본다(넘기면 접힌다, 숨은 카드의 글이 자리를 차지하지 않게)
  const [open, setOpen] = useState<PopupZoneItem['id'] | null>(null);
  const carousel = useCarousel({
    count: items.length,
    hold: open !== null,
    ...(autoPlay === undefined ? {} : { autoPlay }),
    ...(interval === undefined ? {} : { interval }),
  });
  const headingId = useId();
  const slidesId = useId();
  const misplacedLooks = classNames.textAlternative !== undefined && imageText === undefined;
  useEffect(() => {
    if (misplacedLooks && isDevelopment()) {
      console.error(
        '[kasl] 팝업존의 classNames.textAlternative는 imageText="inline"일 때만 적용됩니다. ' +
          '카드 안에서 펼치려면 imageText="inline"을 지정하고, 카드를 덮는 글의 모양은 classNames.imageText로 지정하세요.',
      );
    }
  }, [misplacedLooks]);
  // 이전·다음·스와이프로 다른 카드가 보이면 펼친 것을 접는다(렌더 중에 고쳐 바로 다시 그린다)
  if (open !== null && open !== items[carousel.index]?.id) setOpen(null);
  if (items.length === 0) return null;
  const multiple = items.length > 1;
  const allLabel = t('kasl.popupZone.showAll', { title });
  const position = (index: number) =>
    t('kasl.carousel.position', { current: index + 1, total: items.length });

  const link = (item: PopupZoneItem, children: ReactNode, className: string | undefined) => {
    // 서버는 없는 값을 null로 낸다. 사이트가 직접 넣는 값은 생략해도 된다
    const href = item.href ?? null;
    if (href === null) return children;
    if (item.newWindow === true) {
      return (
        <NewWindowLink href={href} className={className}>
          {children}
        </NewWindowLink>
      );
    }
    if (renderLink !== undefined) return renderLink({ href: href, className, children }, item);
    return (
      <a href={href} className={className}>
        {children}
      </a>
    );
  };

  /** 이미지 내용을 옮긴 글. 없으면 빈 글 */
  const textOf = (item: PopupZoneItem) => (item.image?.longDescription ?? '').trim();

  /** 링크 안: 이미지, 제목, 짧은 글(늘 보인다) */
  const card = (item: PopupZoneItem) => {
    const image = item.image ?? null;
    const text = item.text ?? null;
    return (
      <>
        {image !== null && (
          <Image
            file={image}
            slot={imageSlot}
            {...(sizes === undefined ? {} : { sizes })}
            // 영역이 처음부터 보이는 자리에 있으므로 늦게 불러오지 않는다
            loading="eager"
            className={classNames.image}
            // 버튼이라 링크 안에 두지 않는다. 아래 `withImageText`가 링크 밖에 그린다
            longDescription={false}
          />
        )}
        <strong className={classNames.title}>{item.title}</strong>
        {text !== null && <p className={classNames.text}>{text}</p>}
        {more !== undefined && (item.href ?? null) !== null && (
          <>
            {/* 링크의 이름에서 앞의 글과 붙지 않게 한다 */}{' '}
            <span className={classNames.more}>{more}</span>
          </>
        )}
      </>
    );
  };

  /** 카드의 링크와, 링크 밖에서 이미지 내용을 옮긴 글을 여는 버튼. 연 동안 자동 넘김을 멈춘다 */
  const withImageText = (item: PopupZoneItem) => {
    const linked = link(item, card(item), classNames.link);
    const text = textOf(item);
    if (text === '') return linked;
    const onOpenChange = (next: boolean) => {
      setOpen(next ? item.id : null);
    };
    if (imageText === 'inline') {
      return (
        <>
          {linked}
          <TextAlternative
            summary={t('kasl.image.longDescription')}
            text={text}
            open={open === item.id}
            onToggle={onOpenChange}
            {...(classNames.textAlternative === undefined
              ? {}
              : { classNames: classNames.textAlternative })}
          />
        </>
      );
    }
    return (
      <ImageTextCard
        text={text}
        open={open === item.id}
        onOpenChange={onOpenChange}
        classNames={classNames.imageText}
      >
        {linked}
      </ImageTextCard>
    );
  };

  return (
    <section
      aria-labelledby={headingId}
      className={classNames.root}
      data-placement={placement}
      data-rotating={carousel.rotating ? '' : undefined}
      data-stopped={carousel.stopped ? '' : undefined}
      {...carousel.containerProps}
    >
      {createElement(`h${headingLevel}`, { id: headingId, className: classNames.heading }, title)}
      {multiple && (
        <CarouselControls
          carousel={carousel}
          slidesId={slidesId}
          position={position(carousel.index)}
          buttons={buttons}
          classNames={classNames}
        />
      )}
      <div id={slidesId} className={classNames.slides} {...carousel.swipeProps}>
        {items.map((item, index) => (
          <div
            key={item.id}
            role="group"
            aria-roledescription={t('kasl.carousel.slide')}
            aria-label={position(index)}
            hidden={index !== carousel.index}
            className={
              (item.image ?? null) === null && classNames.textCard !== undefined
                ? `${classNames.card ?? ''} ${classNames.textCard}`.trim()
                : classNames.card
            }
            {...(textOf(item) !== '' && imageText !== 'inline' ? IMAGE_TEXT_CARD : {})}
          >
            {withImageText(item)}
          </div>
        ))}
      </div>
      {allHref !== undefined && (
        <div className={classNames.all}>
          {allHref.startsWith('/') ? (
            renderAllLink({ to: allHref, className: classNames.allButton, children: allLabel })
          ) : (
            <a href={allHref} className={classNames.allButton}>
              {allLabel}
            </a>
          )}
        </div>
      )}
      {multiple && showAll && allHref === undefined && (
        <Disclosure
          summary={allLabel}
          {...(classNames.all === undefined ? {} : { className: classNames.all })}
          {...(classNames.allButton === undefined ? {} : { buttonClassName: classNames.allButton })}
        >
          <ul className={classNames.allList}>
            {items.map((item) => (
              <li key={item.id}>
                {link(item, item.title, classNames.link)}
                {/* 목록에서는 펼치지 않고 짧은 글과 이미지 내용을 바로 보인다(카드가 넘어가지 않으므로 높이 문제가 없다) */}
                {[item.text ?? '', textOf(item)]
                  .filter((text) => text !== '')
                  .map((text, index) => (
                    <p
                      key={index}
                      className={classNames.allText}
                      style={{ whiteSpace: 'pre-wrap' }}
                    >
                      {text}
                    </p>
                  ))}
              </li>
            ))}
          </ul>
        </Disclosure>
      )}
    </section>
  );
}
