import {
  type CarouselProps as HeadlessCarouselProps,
  Carousel as HeadlessCarousel,
} from '../headless/Carousel.tsx';
import { buttonClass } from './Button.tsx';

export interface CarouselProps<Item> extends Omit<HeadlessCarouselProps<Item>, 'classNames'> {
  /** 바깥 상자에 더할 클래스 (여백, 폭) */
  className?: string;
}

/*
 * 모양 (토큰만 쓴다):
 * - 정지·이전·다음은 글자가 있는 버튼이다(아이콘만으로 두지 않는다). 높이 40px (2.5.8).
 * - 버튼 줄이 슬라이드 위에 있어 Tab이 정지 버튼에 먼저 닿는다 (KWCAG 6.2.2).
 * - 슬라이드 상자의 높이를 고정하지 않는다(글자 간격을 늘려도 잘리지 않게, 1.4.12). 테두리는 장식이다.
 */
const CLASSES = {
  root: 'flex flex-col gap-3',
  controls: 'flex flex-wrap items-center gap-2',
  button: buttonClass('secondary', 'md'),
  position: 'text-text-muted m-0 ml-1 font-medium tabular-nums',
  slides: 'border-line rounded-card border p-4',
  slide: 'text-text',
};

/**
 * 캐러셀 (APG Carousel, 기본형). 동작은 headless `Carousel`(자동 넘김 정지 규칙, `aria-live` 전환), 모양은 토큰이다.
 * 첫 화면의 주요 소식처럼 몇 개의 슬라이드를 차례로 보일 때 쓴다. 자동 넘김을 쓰지 않으면(`autoPlay={false}`) 이전·다음만으로 넘긴다.
 *
 * 사람 확인(국내 화면 낭독기): "주요 소식 슬라이드 쇼" 구역으로 읽히는지, 정지 버튼이 슬라이드보다 먼저 닿는지,
 * 다음을 누르면 새 슬라이드("2 / 3 슬라이드")가 읽히는지, 자동으로 넘어가는 동안에는 읽히지 않는지.
 */
export function Carousel<Item>({ className = '', ...props }: CarouselProps<Item>) {
  return (
    <HeadlessCarousel
      {...props}
      classNames={{ ...CLASSES, root: `${CLASSES.root} ${className}`.trim() }}
    />
  );
}
