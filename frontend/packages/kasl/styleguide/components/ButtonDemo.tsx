import { useState } from 'react';
import { Button, IconButton, icons } from '../../src/ui/index.ts';

/** 버튼 (APG Button은 기본 `<button>`): 모양마다 하나씩. 테두리 없는 아이콘 버튼은 누름 상태(`aria-pressed`)도 보인다 */
export function ButtonDemo() {
  const [locked, setLocked] = useState(true);
  return (
    <div className="flex flex-wrap items-center gap-3">
      <Button variant="primary">신청</Button>
      <Button>취소</Button>
      <Button variant="danger">신청 취소</Button>
      <Button aria-disabled="true">마감</Button>
      <IconButton label="안내 닫기">
        <icons.CloseIcon />
      </IconButton>
      <IconButton
        label="편집 잠금"
        aria-pressed={locked}
        onClick={() => {
          setLocked(!locked);
        }}
      >
        <icons.LockIcon />
      </IconButton>
    </div>
  );
}
