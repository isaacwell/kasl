import { Spinbutton } from '../../src/ui/index.ts';

/** 스핀 버튼: 단위를 읽는 것, 오류가 있는 것 */
export function SpinbuttonDemo() {
  return (
    <div className="flex flex-col gap-6">
      <Spinbutton
        label="참가 인원"
        min={1}
        max={10}
        defaultValue={2}
        valueText={(value) => `${String(value)}명`}
        help="1명부터 10명까지 신청할 수 있습니다."
      />
      <Spinbutton
        label="어린이 수"
        min={0}
        max={5}
        defaultValue={0}
        required
        error="어린이 수를 0부터 5 사이로 입력하세요."
      />
    </div>
  );
}
