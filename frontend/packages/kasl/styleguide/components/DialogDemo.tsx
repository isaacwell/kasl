import { useState } from 'react';
import { Button, Dialog } from '../../src/ui/index.ts';

/** 대화상자 (APG Dialog (Modal)): 버튼을 눌러 연다 */
export function DialogDemo() {
  const [open, setOpen] = useState(false);
  return (
    <div>
      <Button
        onClick={() => {
          setOpen(true);
        }}
      >
        참가 안내 열기
      </Button>
      <Dialog
        open={open}
        onClose={() => {
          setOpen(false);
        }}
        title="참가 안내"
        description="모임 전날까지 신청해 주세요."
        footer={
          <Button
            variant="primary"
            onClick={() => {
              setOpen(false);
            }}
          >
            확인
          </Button>
        }
      />
    </div>
  );
}
