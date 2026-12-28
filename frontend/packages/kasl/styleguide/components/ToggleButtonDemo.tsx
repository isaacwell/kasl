import { ToggleButton } from '../../src/ui/index.ts';

/** 토글 버튼: 눌리지 않은 것, 눌린 것, 쓸 수 없는 것 */
export function ToggleButtonDemo() {
  return (
    <div className="flex flex-wrap items-center gap-3">
      <ToggleButton>음소거</ToggleButton>
      <ToggleButton defaultPressed>자막</ToggleButton>
      <ToggleButton disabled>해설</ToggleButton>
    </div>
  );
}
