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
import { isDevelopment } from './development.ts';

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
   * (예: 팝업존의 이미지 내용의 글을 연 동안). 정지 버튼의 상태(`stopped`)는 바꾸지 않는다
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

/**
 * 넘김 버튼에 보일 내용. 준 버튼만 글 대신 이것을 보인다. 버튼의 이름("자동 넘김 정지", "이전")은 부품이 지정하므로 아이콘에는
 * `aria-hidden="true"`를 준다. 글을 넣으면 그 글이 이름에 들어 있어야 한다(아니면 개발 서버의 콘솔에 오류로 알린다)
 */
export interface CarouselButtonContents {
  /** 자동으로 넘기는 동안: 누르면 정지한다 */
  stop?: ReactNode;
  /** 정지한 동안: 누르면 다시 넘긴다 */
  start?: ReactNode;
  previous?: ReactNode;
  next?: ReactNode;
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
  /** 정지·이전·다음 버튼의 내용(아이콘 등). 이름은 부품이 지정한다 */
  buttons?: CarouselButtonContents;
  classNames?: CarouselClassNames;
}

/** 버튼의 보이는 글이 이름에 들어 있는지 볼 때, 빈칸의 차이는 보지 않는다 */
const plain = (text: string) => text.replace(/\s+/g, ' ').trim();

/** 넘김 버튼 하나. 내용을 받으면 그것을 보이고, 이름은 그대로 `name`이다 */
function ControlButton({
  name,
  children,
  ...rest
}: {
  name: string;
  children: ReactNode;
  className: string | undefined;
  onClick: () => void;
  'aria-controls'?: string;
}) {
  const ref = useRef<HTMLButtonElement>(null);
  const custom = children !== undefined && children !== null;
  useEffect(() => {
    const button = ref.current;
    if (!custom || button === null || !isDevelopment()) return;
    // 보이는 글이 이름에 없으면 음성으로 조작하는 사람이 보이는 대로 불러도 버튼을 찾지 못한다 (KWCAG 6.5.3)
    const shown = button.cloneNode(true) as HTMLElement;
    for (const hidden of shown.querySelectorAll('[aria-hidden="true"], svg')) hidden.remove();
    const text = plain(shown.textContent);
    if (text === '' || plain(name).includes(text)) return;
    console.error(
      `[kasl] 넘김 버튼에 보이는 글 "${text}"이(가) 버튼의 이름 "${name}"에 들어 있지 않습니다. ` +
        '보이는 글로 버튼을 찾는 사용자가 누를 수 없습니다. 아이콘만 넣거나 이름에 들어 있는 글을 사용하세요.',
    );
  }, [custom, name]);
  return (
    <button ref={ref} type="button" aria-label={custom ? name : undefined} {...rest}>
      {custom ? children : name}
    </button>
  );
}

/** 정지(재생)·이전·다음 버튼과 순서 글. 캐러셀과 팝업존이 함께 쓴다 */
export function CarouselControls({
  carousel,
  slidesId,
  position,
  buttons = {},
  classNames,
}: {
  carousel: CarouselState;
  slidesId: string;
  position: string;
  buttons: CarouselButtonContents | undefined;
  classNames: Pick<CarouselClassNames, 'controls' | 'button' | 'position'>;
}) {
  const t = useKaslT();
  return (
    <div className={classNames.controls}>
      <ControlButton
        name={carousel.stopped ? t('kasl.carousel.start') : t('kasl.carousel.stop')}
        className={classNames.button}
        onClick={carousel.toggle}
      >
        {carousel.stopped ? buttons.start : buttons.stop}
      </ControlButton>
      <ControlButton
        name={t('kasl.carousel.previous')}
        aria-controls={slidesId}
        className={classNames.button}
        onClick={carousel.previous}
      >
        {buttons.previous}
      </ControlButton>
      <ControlButton
        name={t('kasl.carousel.next')}
        aria-controls={slidesId}
        className={classNames.button}
        onClick={carousel.next}
      >
        {buttons.next}
      </ControlButton>
      <p
        className={classNames.position}
        data-kasl-carousel-position=""
        aria-live={carousel.live}
        aria-atomic="true"
      >
        {position}
      </p>
    </div>
  );
}

/**
 * 캐러셀·슬라이드 (APG Carousel, 기본형).
 *
 * - 정지(재생)·이전·다음 버튼을 항상 그린다. 정지 버튼이 슬라이드보다 앞에 있어 Tab이 먼저 닿는다.
 * - 지금 슬라이드만 보이고 나머지는 `hidden`이라 초점이 가지 않는다. 순서는 "2 / 5" 글자로도 보인다.
 * - 스와이프도 되지만 같은 일을 버튼으로 할 수 있다 (KWCAG 6.5.1).
 * - 슬라이드가 하나뿐이면 버튼과 순서 표시를 그리지 않는다(넘길 것이 없다).
 * - 감싼 요소의 `data-rotating`은 지금 자동으로 넘어가는 동안, `data-stopped`는 정지 버튼이 "시작"인 동안(사용자가 정지했거나 자동
 *   넘김을 쓰지 않을 때) 있다. 마우스나 초점 때문에 잠시 멈춘 동안에는 둘 다 없다.
 */
export function Carousel<Item>({
  label,
  items,
  getKey,
  renderItem,
  autoPlay,
  interval,
  buttons,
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
      data-stopped={carousel.stopped ? '' : undefined}
      {...carousel.containerProps}
    >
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
