import { Slider } from '../../src/ui/index.ts';

/** 슬라이더: 값을 글자로 함께 보인다 */
export function SliderDemo() {
  return (
    <div className="flex flex-col gap-6">
      <Slider
        label="글자 크기"
        min={80}
        max={200}
        step={10}
        defaultValue={100}
        valueText={(value) => `${String(value)}%`}
      />
      <Slider label="음량" min={0} max={10} defaultValue={7} help="0은 소리 없음입니다." />
    </div>
  );
}
