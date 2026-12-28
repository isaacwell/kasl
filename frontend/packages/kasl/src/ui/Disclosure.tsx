import {
  type DisclosureProps as HeadlessDisclosureProps,
  Disclosure as HeadlessDisclosure,
} from '../headless/Disclosure.tsx';
import { GROUP_EXPAND_CHEVRON } from './chevron.ts';
import { ChevronRightIcon } from './icons.tsx';

export type DisclosureProps = Omit<HeadlessDisclosureProps, 'buttonClassName' | 'panelClassName'>;

/*
 * 모양 (토큰만 쓴다):
 * - 버튼은 높이 40px 이상이다(2.5.8). 글자와 화살표로 버튼임을 알고, 펼친 상태는 화살표 방향(아래 → 위)으로 보인다 (KWCAG 5.4.1).
 * - 펼친 내용은 옅은 바탕의 둥근 상자로 묶어 버튼에 딸린 것임을 보인다. 고정 높이를 주지 않는다(1.4.12).
 */
const BUTTON =
  'text-text hover:kasl-overlay-fill rounded-control group inline-flex min-h-10 cursor-pointer items-center gap-2 px-2 text-start font-bold';
// 한쪽 굵은 선 대신 옅은 바탕의 둥근 상자로 펼친 내용을 묶는다
const PANEL = 'text-text bg-surface-raised rounded-card mt-2 px-4 py-3';

/**
 * 디스클로저 (APG Disclosure). 동작은 headless `Disclosure`(버튼 + `aria-expanded`), 모양은 토큰이다.
 * "자세히 보기", "더 많은 조건"처럼 구역 하나를 접고 펼 때 쓴다. 여러 구역을 제목으로 묶으면 `Accordion`이다.
 *
 * 사람 확인(국내 화면 낭독기): 버튼이 "펼침"·"접힘" 상태와 함께 읽히는지, 펼친 뒤 가상 커서로 바로 아래 내용에 닿는지.
 */
export function Disclosure({ summary, ...props }: DisclosureProps) {
  return (
    <HeadlessDisclosure
      {...props}
      summary={
        <>
          <span>{summary}</span>
          {/* 접고 펴는 것: 닫힘 ›, 열림 ⌄ */}
          <ChevronRightIcon className={`size-5 shrink-0 ${GROUP_EXPAND_CHEVRON}`} />
        </>
      }
      buttonClassName={BUTTON}
      panelClassName={PANEL}
    />
  );
}
