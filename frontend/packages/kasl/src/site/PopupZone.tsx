import { type ReactNode, createElement, useId, useState } from 'react';
import { useKaslT } from '../i18n/react.tsx';
import { useCarousel } from '../headless/Carousel.tsx';
import { Disclosure } from '../headless/Disclosure.tsx';
import type { PublicImage } from '../headless/Image.tsx';
import { Image } from './Image.tsx';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { TextAlternative, type TextAlternativeClassNames } from './TextAlternative.tsx';

/** 팝업존에 올린 공지 하나. 게시 기간이 지난 것은 서버가 내보내지 않는다. */
export interface PopupZoneItem {
  id: string | number;
  /** 공지의 제목. 카드에 늘 보이고 "전체 보기" 목록에도 쓴다 */
  title: string;
  /**
   * 이미지 카드의 이미지. 글자나 도표가 있는 이미지는 그 내용을 옮긴 글(`longDescription`)이 들어 있고, 카드에는
   * "이미지 내용 글로 보기" 펼침으로 보인다 (WCAG 1.4.5)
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
  link?: string;
  image?: string;
  text?: string;
  /** "이미지 내용 글로 보기" 펼침 */
  textAlternative?: TextAlternativeClassNames;
  all?: string;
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
  classNames?: PopupZoneClassNames;
}

/**
 * 팝업존: 공지 팝업을 대신하는 공지 영역 (`docs/recipes/public-screen.md` "팝업존 자리").
 *
 * - 처음부터 화면 배치 안에 있다. 다른 내용을 덮거나 저절로 미끄러져 나오지 않는다. 위치와 자리(크기)는 사이트가 잡는다.
 * - 제목(헤딩)이 있는 영역이라 화면 낭독기에서 찾을 수 있다.
 * - 여러 장이면 자동으로 넘기되 정지·이전·다음을 두고, 마우스나 초점이 올라가면 멈춘다. 순서("2 / 5")를 글자로 보이고
 *   "전체 보기"로 모든 공지를 제목과 글까지 목록으로 볼 수 있다. 순서 글에만 알림 영역을 두어 자동으로 넘어가는 동안 `aria-live="off"`, 멈추면 `polite`. 카드 본문과 펼친 글은 알림 영역 밖이다.
 * - 카드: [이미지] → [제목, 늘 보임] → [짧은 글] → (링크 밖) 이미지 내용을 옮긴 글이 있으면 "이미지 내용 글로 보기" 펼침.
 *   이미지 내용을 링크 이름에 넣지 않아 링크 이름이 짧고, 접힌 동안 카드 높이가 글 길이에 따라 늘지 않는다.
 *   펼친 동안은 자동 넘김을 멈추고(펼침 버튼에 초점이 있는 동안은 원래 멈춘다), 다른 카드로 넘기면 접힌다 (WCAG 1.4.5·2.2.2).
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
  classNames = {},
}: PopupZoneProps) {
  const t = useKaslT();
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
  // 이전·다음·스와이프로 다른 카드가 보이면 펼친 것을 접는다(렌더 중에 고쳐 바로 다시 그린다)
  if (open !== null && open !== items[carousel.index]?.id) setOpen(null);
  if (items.length === 0) return null;
  const multiple = items.length > 1;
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
  const imageText = (item: PopupZoneItem) => (item.image?.longDescription ?? '').trim();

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
            // 펼침은 버튼이라 링크 안에 두지 않는다. 아래 `textAlternative`가 링크 밖에 그린다
            longDescription={false}
          />
        )}
        <strong>{item.title}</strong>
        {text !== null && <p className={classNames.text}>{text}</p>}
      </>
    );
  };

  /** 링크 밖: 이미지 내용을 옮긴 글의 펼침. 펼친 동안 자동 넘김을 멈춘다 */
  const textAlternative = (item: PopupZoneItem) => {
    const text = imageText(item);
    if (text === '') return null;
    return (
      <TextAlternative
        summary={t('kasl.image.longDescription')}
        text={text}
        open={open === item.id}
        onToggle={(next) => {
          setOpen(next ? item.id : null);
        }}
        {...(classNames.textAlternative === undefined
          ? {}
          : { classNames: classNames.textAlternative })}
      />
    );
  };

  return (
    <section
      aria-labelledby={headingId}
      className={classNames.root}
      data-placement={placement}
      data-rotating={carousel.rotating ? '' : undefined}
      {...carousel.containerProps}
    >
      {createElement(`h${headingLevel}`, { id: headingId, className: classNames.heading }, title)}
      {multiple && (
        <div className={classNames.controls}>
          <button type="button" className={classNames.button} onClick={carousel.toggle}>
            {carousel.stopped ? t('kasl.carousel.start') : t('kasl.carousel.stop')}
          </button>
          <button
            type="button"
            aria-controls={slidesId}
            className={classNames.button}
            onClick={carousel.previous}
          >
            {t('kasl.carousel.previous')}
          </button>
          <button
            type="button"
            aria-controls={slidesId}
            className={classNames.button}
            onClick={carousel.next}
          >
            {t('kasl.carousel.next')}
          </button>
          <p
            className={classNames.position}
            data-kasl-carousel-position=""
            aria-live={carousel.live}
            aria-atomic="true"
          >
            {position(carousel.index)}
          </p>
        </div>
      )}
      <div id={slidesId} className={classNames.slides} {...carousel.swipeProps}>
        {items.map((item, index) => (
          <div
            key={item.id}
            role="group"
            aria-roledescription={t('kasl.carousel.slide')}
            aria-label={position(index)}
            hidden={index !== carousel.index}
            className={classNames.card}
          >
            {link(item, card(item), classNames.link)}
            {textAlternative(item)}
          </div>
        ))}
      </div>
      {multiple && (
        <Disclosure
          summary={t('kasl.popupZone.showAll', { title })}
          {...(classNames.all === undefined ? {} : { className: classNames.all })}
          {...(classNames.allButton === undefined ? {} : { buttonClassName: classNames.allButton })}
        >
          <ul className={classNames.allList}>
            {items.map((item) => (
              <li key={item.id}>
                {link(item, item.title, classNames.link)}
                {/* 목록에서는 펼치지 않고 짧은 글과 이미지 내용을 바로 보인다(카드가 넘어가지 않으므로 높이 문제가 없다) */}
                {[item.text ?? '', imageText(item)]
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
