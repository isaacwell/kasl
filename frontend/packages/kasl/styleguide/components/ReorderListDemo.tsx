import { useState } from 'react';
import { ReorderList } from '../../src/ui/index.ts';

const STEPS = [
  { id: 'gather', name: '모이기' },
  { id: 'stretch', name: '준비 운동' },
  { id: 'walk', name: '강가 걷기' },
];

/** 순서 변경: 위로·아래로 버튼과 마우스 끌기 */
export function ReorderListDemo() {
  const [items, setItems] = useState(STEPS);
  return (
    <ReorderList
      label="진행 순서"
      items={items}
      getId={(item) => item.id}
      getName={(item) => item.name}
      onReorder={setItems}
    />
  );
}
