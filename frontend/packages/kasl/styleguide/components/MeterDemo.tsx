import { Meter } from '../../src/ui/index.ts';

/** 게이지: 백분율과, 단위를 쓴 값 글 */
export function MeterDemo() {
  return (
    <div className="flex flex-col gap-6">
      <Meter label="신청 마감률" value={75} />
      <Meter
        label="첨부 파일 용량"
        value={7.5}
        max={10}
        high={9}
        valueText={(value) => `10MB 중 ${String(value)}MB`}
      />
    </div>
  );
}
