import {
  type AccordionProps as HeadlessAccordionProps,
  Accordion as HeadlessAccordion,
} from '../headless/Accordion.tsx';
import { GROUP_EXPAND_CHEVRON } from './chevron.ts';
import { ChevronRightIcon } from './icons.tsx';

export interface AccordionProps extends Omit<HeadlessAccordionProps, 'classNames' | 'items'> {
  items: HeadlessAccordionProps['items'];
  /** 바깥 상자에 더할 클래스 (여백, 폭) */
  className?: string;
}

/*
 * 모양 (토큰만 쓴다):
 * - 머리는 줄 전체 폭의 버튼이고 높이는 48px이다(24×24px 기준을 넉넉히 넘는다, 2.5.8).
 * - 펼친 상태는 색이 아니라 화살표 방향(아래 → 위)으로 보인다 (KWCAG 5.4.1). 화살표는 글자색(`currentColor`)이라
 *   배경과 3:1 이상이다(1.4.11). Windows 대비 테마에서는 시스템 색을 따른다.
 * - 구역 사이의 선은 장식이다(`--color-line`). 머리의 모양은 글자와 화살표로 알아본다.
 * - 펼친 내용은 고정 높이를 주지 않는다(글자 간격을 늘려도 잘리지 않게, 1.4.12).
 */
const ROOT = 'border-line rounded-card border';
const ITEM = 'kasl-accordion-item border-line border-b last:border-b-0';
const HEADING = 'm-0 text-base';
// 초점 선은 다른 부품과 같이 둥근 모서리다. 마우스 바탕은 줄 전체라 각진 채 두고, 상자의 모서리에 닿는 곳만 `kasl-accordion-item`(base.css)이 둥글게 한다
const BUTTON =
  'text-text hover:not-aria-disabled:kasl-overlay-fill focus-visible:rounded-control flex min-h-12 w-full cursor-pointer items-center justify-between gap-3 px-4 py-2 text-start font-bold group aria-disabled:cursor-default';
const PANEL = 'text-text px-4 pt-1 pb-4';

/**
 * 아코디언 (APG Accordion). 동작은 headless `Accordion`, 모양은 토큰이다(관리자·공개 화면 공용).
 * 자주 묻는 질문, 긴 안내를 주제별로 접어 둘 때 쓴다. 구역 하나만 접고 펼 때는 `Disclosure`를 쓴다.
 */
export function Accordion({ className = '', items, ...props }: AccordionProps) {
  return (
    <HeadlessAccordion
      {...props}
      items={items.map((item) => ({
        ...item,
        title: (
          <>
            <span>{item.title}</span>
            {/* 접고 펴는 것: 닫힘 ›, 열림 ⌄ */}
            <ChevronRightIcon className={`size-5 shrink-0 ${GROUP_EXPAND_CHEVRON}`} />
          </>
        ),
      }))}
      classNames={{
        root: `${ROOT} ${className}`.trim(),
        item: ITEM,
        heading: HEADING,
        button: BUTTON,
        panel: PANEL,
      }}
    />
  );
}
