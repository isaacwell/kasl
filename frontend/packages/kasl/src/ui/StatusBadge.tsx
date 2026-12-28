import type { ComponentType, ReactNode } from 'react';
import type { IconProps } from './icons.tsx';
import { type Tone, TONE_CLASS, TONE_ICON } from './tone.ts';

/** 상태 표시의 색조. 회색만 알림 상자의 정해진 회색 대신 반투명 겹침이다 */
const BADGE_TONE_CLASS: Record<Tone, string> = {
  ...TONE_CLASS,
  neutral: 'kasl-badge-neutral text-text',
};

export interface StatusBadgeProps {
  tone?: Tone;
  /** 기본은 색조의 아이콘 */
  icon?: ComponentType<IconProps>;
  /**
   * 폭이 모자라면 낱말 사이에서 줄을 바꾼다. 표의 칸에서는 끄고(기본, 한 줄로 두어 열 폭을 지킨다. 표가 카드로 바뀌는 좁은
   * 화면에서는 담은 상자보다 긴 이름만 줄을 바꾼다: 그대로 두면 화면 전체가 옆으로 밀린다),
   * 좁은 줄 안에 놓이는 곳(올린 파일 목록 등)에서 켠다: 좁은 화면에서 글자 간격을 늘리면(WCAG 1.4.12) 한 줄로는 넘친다
   */
  wrap?: boolean;
  /** 상태의 이름. 글자가 반드시 있어야 한다 */
  children: ReactNode;
}

/**
 * 상태 표시: 글자 + 아이콘(색은 보조). 표의 칸, 제목 옆, 이미지 옆에 쓴다.
 * 색을 구별하지 못해도, 화면을 보지 못해도 글자로 상태를 안다.
 * 테두리 없이 옅은 바탕 + 아이콘 + 글자다(누르는 것으로 보이지 않게 테두리를 두지 않는다).
 * 버튼(모서리 6px)과 모양이 갈리게 알약 모양(끝을 완전히 둥글게)이고 좌우 여백은 10px다.
 * 회색 상태의 바탕은 반투명 겹침(`kasl-badge-neutral`)이라 마우스를 올린 표 행 위에서도 보인다.
 */
export function StatusBadge({ tone = 'neutral', icon, wrap = false, children }: StatusBadgeProps) {
  const Icon = icon ?? TONE_ICON[tone];
  return (
    <span
      className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.75 font-medium ${wrap ? 'max-w-full break-keep' : 'break-keep max-md:max-w-full max-md:shrink-0 md:whitespace-nowrap'} ${BADGE_TONE_CLASS[tone]}`}
    >
      <Icon className="size-4 shrink-0" />
      {children}
    </span>
  );
}
