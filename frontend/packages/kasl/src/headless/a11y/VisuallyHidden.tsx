import type { CSSProperties, ReactNode } from 'react';

/**
 * 화면에는 보이지 않고 화면 낭독기에는 읽히는 글의 스타일.
 * `display: none`과 달리 접근성 트리에 남는다. headless 부품은 스타일 파일이 없어 `style` 속성으로 준다(CSP가 `style` 속성은 허용한다).
 */
export const visuallyHiddenStyle: CSSProperties = {
  position: 'absolute',
  width: 1,
  height: 1,
  margin: -1,
  padding: 0,
  overflow: 'hidden',
  clipPath: 'inset(50%)',
  whiteSpace: 'nowrap',
  border: 0,
};

/** 화면 낭독기에만 읽히는 글 (예: 새 창 알림, 아이콘 버튼의 보조 설명). */
export function VisuallyHidden({ children }: { children: ReactNode }) {
  return <span style={visuallyHiddenStyle}>{children}</span>;
}
