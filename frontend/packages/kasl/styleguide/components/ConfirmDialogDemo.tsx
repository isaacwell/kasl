import { useState } from 'react';
import { ConfirmDialog } from '../../src/site-ui/ConfirmDialog.tsx';
import { Button } from '../../src/ui/index.ts';

/**
 * 공개 화면의 확인 대화상자 (APG Alert Dialog). 처음 [삭제]를 누르면 처리 중을 거쳐 실패를 안에 보이고, 다시 누르면 닫힌다.
 */
export function ConfirmDialogDemo() {
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState('');
  return (
    <div className="flex flex-wrap items-center gap-3">
      <Button
        onClick={() => {
          setError(null);
          setResult('');
          setOpen(true);
        }}
      >
        내 글 삭제
      </Button>
      <p role="status">{result}</p>
      <ConfirmDialog
        open={open}
        danger
        title="글을 삭제할까요?"
        description="달린 댓글도 함께 지워지고 되돌릴 수 없습니다."
        confirmLabel="삭제"
        busy={busy}
        error={error}
        onConfirm={() => {
          setBusy(true);
          setError(null);
          window.setTimeout(() => {
            setBusy(false);
            if (error === null) {
              setError('글을 삭제하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.');
              return;
            }
            setOpen(false);
            setResult('글을 삭제했습니다.');
          }, 600);
        }}
        onCancel={() => {
          setOpen(false);
        }}
      />
    </div>
  );
}
