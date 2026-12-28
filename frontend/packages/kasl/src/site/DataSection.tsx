import type { ReactNode } from 'react';
import { useHydrated } from '../headless/hydrated.ts';

export { useHydrated };

export interface DataSectionProps {
  /** 내용과 같은 크기를 잡는 자리 표시. 레이아웃 이동을 막는다 */
  placeholder: ReactNode;
  /** 캐시 데이터로 내용을 그리는 함수 */
  children: () => ReactNode;
}

/**
 * 섞인 페이지(고정 + DB)의 DB 부분.
 * 빌드할 때와 hydration 직후에는 같은 자리 표시를 그리고 그다음에 내용을 그린다.
 * 미리 만든 HTML과 첫 화면이 달라 생기는 hydration 오류를 막는다.
 */
export function DataSection({ placeholder, children }: DataSectionProps) {
  const hydrated = useHydrated();
  return <>{hydrated ? children() : placeholder}</>;
}
