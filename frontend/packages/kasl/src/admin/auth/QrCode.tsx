import { useMemo } from 'react';
import { encodeQr, qrPath } from './qr.ts';

/** QR 코드 둘레의 여백(칸). 규격이 4칸을 요구한다 */
const MARGIN = 4;

export interface QrCodeProps {
  /** 담을 주소 */
  value: string;
  /** 그림의 이름(무엇의 QR 코드인지). 같은 주소를 글자 링크로도 옆에 보여야 한다 (KWCAG 5.1.1, 심사 기준 1-5) */
  label: string;
}

/**
 * QR 코드를 `<svg>`로 그린다. 밖으로 보내지 않고 화면에서 만든다(주소에 일회용 토큰이 들어 있다).
 * 카메라가 읽을 수 있게 테마와 관계없이 흰 바탕에 검은 칸으로 그린다.
 */
export function QrCode({ value, label }: QrCodeProps) {
  const matrix = useMemo(() => encodeQr(value), [value]);
  const size = matrix.length + MARGIN * 2;
  return (
    <svg
      role="img"
      aria-label={label}
      viewBox={`0 0 ${size} ${size}`}
      shapeRendering="crispEdges"
      className="bg-code-paper fill-code-ink size-56 max-w-full shrink-0"
    >
      <path d={qrPath(matrix, MARGIN)} />
    </svg>
  );
}
