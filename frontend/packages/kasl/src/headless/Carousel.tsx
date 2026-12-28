import {
  type FocusEvent,
  type PointerEvent,
  type ReactNode,
  useCallback,
  useEffect,
  useId,
  useRef,
  useState,
} from 'react';
import { useKaslT } from '../i18n/react.tsx';
import { usePrefersReducedMotion } from './a11y/motion.ts';

/** 스와이프로 보는 최소 거리(px) */
const SWIPE_DISTANCE = 40;

export interface UseCarouselOptions {
  /** 슬라이드 수 */
  count: number;
  /** 자동으로 넘길지. 기본 true. "움직임 줄이기" 설정이면 넘기지 않는다 */
  autoPlay?: boolean;
  /** 넘어가는 간격(ms). 기본 5000 */
  interval?: number;
  /**
   * 지금 잠시 멈춰 둘지. 슬라이드 안에서 펼친 내용을 읽는 동안처럼, 마우스·초점과 관계없이 멈춰야 할 때 준다
   * (예: 팝업존의 "이미지 내용 글로 보기"를 펼친 동안). 정지 버튼의 상태(`stopped`)는 바꾸지 않는다
   */
  hold?: boolean;
}

export interface CarouselState {
  /** 지금 슬라이드 (0부터) */
  index: number;
  /** 지금 실제로 자동으로 넘어가고 있는지 */
  rotating: boolean;
  /** 사용자가 정지를 눌렀는지 (또는 자동 넘김을 쓰지 않는지). 정지·재생 버튼의 상태다 */
  stopped: boolean;
  /** 순서 글("2 / 5")의 `aria-live` 값. 슬라이드 본문에는 두지 않는다(펼친 긴 글까지 저절로 읽히지 않게) */
  live: 'off' | 'polite';
  next: () => void;
  previous: () => void;
  goTo: (index: number) => void;
  /** 정지 ↔ 재생 */
  toggle: () => void;
  /** 마우스가 올라가거나 초점을 받으면 멈추도록 캐러셀 전체를 감싼 요소에 준다 */
  containerProps: {
    onMouseEnter: () => void;
    onMouseLeave: () => void;
    onFocus: () => void;
    onBlur: (event: FocusEvent) => void;
  };
  /** 스와이프(손가락·펜만): 슬라이드 영역에 준다. 같은 동작을 이전·다음 버튼으로도 할 수 있어야 한다 (KWCAG 6.5.1) */
  swipeProps: {
    onPointerDown: (event: PointerEvent) => void;
    onPointerUp: (event: PointerEvent) => void;
    onPointerCancel: () => void;
  };
}

/**
 * 자동으로 넘어가는 콘텐츠의 동작 (APG Carousel). 슬라이드, 팝업존, 흐르는 배너가 함께 쓴다.
 *
 * - 정지 규칙(KWCAG 6.2.2): 마우스가 올라가 있거나 안에 초점이 있는 동안 멈춘다. 사용자가 정지를 누르면
 *   다시 재생을 누를 때까지 멈춘다. "움직임 줄이기" 설정이면 처음부터 넘기지 않는다(사용자가 재생을 누르면 넘긴다).
 * - 화면 낭독기: 알림 영역은 순서 글("2 / 5")에만 둔다. 슬라이드 본문을 알림 영역에 넣으면 멈춘 동안 안에서 펼친 글(팝업존의 이미지 내용,
 *   최대 4000자)까지 저절로 읽힌다. 자동으로 넘어가는 동안은 `aria-live="off"`(몇 초마다 읽어 방해하지 않게),
 *   멈춰 있으면 `polite`(이전·다음을 누른 결과를 읽게).
 * - 이 훅을 쓰는 부품은 정지·이전·다음 버튼을 예외 없이 그려야 한다(전체 목록 보기로 대신하지 않는다).
 */
export function useCarousel({
  count,
  autoPlay = true,
  interval = 5000,
  hold = false,
}: UseCarouselOptions): CarouselState {
  const reducedMotion = usePrefersReducedMotion();
  const [index, setIndex] = useState(0);
  // 사용자가 정지·재생을 눌러 정한 값. 누르기 전에는 null이고 설정(autoPlay, 움직임 줄이기)을 따른다
  const [userChoice, setUserChoice] = useState<boolean | null>(null);
  const [hovered, setHovered] = useState(false);
  const [focused, setFocused] = useState(false);
  const swipeStart = useRef<number | null>(null);

  const current = count === 0 ? 0 : Math.min(index, count - 1);
  const stopped = !(userChoice ?? (autoPlay && !reducedMotion));
  const rotating = !stopped && !hovered && !focused && !hold && count > 1;

  const goTo = useCallback(
    (target: number) => {
      if (count > 0) setIndex(((target % count) + count) % count);
    },
    [count],
  );
  const next = useCallback(() => {
    goTo(current + 1);
  }, [current, goTo]);
  const previous = useCallback(() => {
    goTo(current - 1);
  }, [current, goTo]);

  useEffect(() => {
    if (!rotating) return undefined;
    const timer = setTimeout(() => {
      setIndex((value) => (value + 1) % count);
    }, interval);
    return () => {
      clearTimeout(timer);
    };
    // 슬라이드가 바뀔 때마다 간격을 새로 잰다
  }, [rotating, interval, count, current]);

  return {
    index: current,
    rotating,
    stopped,
    live: rotating ? 'off' : 'polite',
    next,
    previous,
    goTo,
    toggle: useCallback(() => {
      setUserChoice(stopped);
    }, [stopped]),
    containerProps: {
      onMouseEnter: () => {
        setHovered(true);
      },
      onMouseLeave: () => {
        setHovered(false);
      },
      onFocus: () => {
        setFocused(true);
      },
      onBlur: (event) => {
        if (
          !(event.relatedTarget instanceof Node) ||
          !event.currentTarget.contains(event.relatedTarget)
        ) {
          setFocused(false);
        }
      },
    },
    swipeProps: {
      onPointerDown: (event) => {
        // 손가락·펜만 스와이프로 본다. 마우스로 끌면 글을 고르는 것이므로 넘기지 않는다(마우스는 이전·다음 버튼)
        swipeStart.current = event.pointerType === 'mouse' ? null : event.clientX;
      },
      onPointerUp: (event) => {
        const start = swipeStart.current;
        swipeStart.current = null;
        if (start === null) return;
        const distance = event.clientX - start;
        if (distance <= -SWIPE_DISTANCE) next();
        else if (distance >= SWIPE_DISTANCE) previous();
      },
      onPointerCancel: () => {
        swipeStart.current = null;
      },
    },
  };
}

export interface CarouselClassNames {
  root?: string;
  controls?: string;
  /** 정지·이전·다음 버튼 */
  button?: string;
  position?: string;
  slides?: string;
  slide?: string;
}

export interface CarouselProps<Item> {
  /** 캐러셀의 이름 (예: "주요 소식") */
  label: string;
  items: readonly Item[];
  getKey: (item: Item, index: number) => string | number;
  renderItem: (item: Item, index: number) => ReactNode;
  autoPlay?: boolean;
  interval?: number;
  classNames?: CarouselClassNames;
}

/**
 * 캐러셀·슬라이드 (APG Carousel, 기본형).
 *
 * - 정지(재생)·이전·다음 버튼을 항상 그린다. 정지 버튼이 슬라이드보다 앞에 있어 Tab이 먼저 닿는다.
 * - 지금 슬라이드만 보이고 나머지는 `hidden`이라 초점이 가지 않는다. 순서는 "2 / 5" 글자로도 보인다.
 * - 스와이프도 되지만 같은 일을 버튼으로 할 수 있다 (KWCAG 6.5.1).
 * - 슬라이드가 하나뿐이면 버튼과 순서 표시를 그리지 않는다(넘길 것이 없다).
 */
export function Carousel<Item>({
  label,
  items,
  getKey,
  renderItem,
  autoPlay,
  interval,
  classNames = {},
}: CarouselProps<Item>) {
  const t = useKaslT();
  const carousel = useCarousel({
    count: items.length,
    ...(autoPlay === undefined ? {} : { autoPlay }),
    ...(interval === undefined ? {} : { interval }),
  });
  const slidesId = useId();
  if (items.length === 0) return null;
  const multiple = items.length > 1;
  const position = (index: number) =>
    t('kasl.carousel.position', { current: index + 1, total: items.length });

  return (
    <section
      aria-roledescription={t('kasl.carousel.roledescription')}
      aria-label={label}
      className={classNames.root}
      data-rotating={carousel.rotating ? '' : undefined}
      {...carousel.containerProps}
    >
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
            key={getKey(item, index)}
            role="group"
            aria-roledescription={t('kasl.carousel.slide')}
            aria-label={position(index)}
            hidden={index !== carousel.index}
            className={classNames.slide}
          >
            {renderItem(item, index)}
          </div>
        ))}
      </div>
    </section>
  );
}
