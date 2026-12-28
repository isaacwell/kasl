import { MultiThumbSlider } from '../../src/ui/index.ts';

/** 범위 슬라이더: 참가비 범위 */
export function MultiThumbSliderDemo() {
  return (
    <MultiThumbSlider
      label="참가비 범위"
      thumbLabels={['최저 참가비', '최고 참가비']}
      min={0}
      max={100000}
      step={1000}
      pageStep={10000}
      defaultValue={[10000, 50000]}
      valueText={(value) => `${value.toLocaleString('ko-KR')}원`}
      help="화살표로 1,000원씩, PageUp·PageDown으로 10,000원씩 바꿉니다."
    />
  );
}
