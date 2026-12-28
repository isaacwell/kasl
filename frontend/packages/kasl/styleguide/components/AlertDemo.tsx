import { useState } from 'react';
import { Alert, Button, Notice } from '../../src/ui/index.ts';

/**
 * 알림: 처음부터 있는 알림 상자(`Notice`, 색조 넷)와, 누르면 나타나 읽히는 알림(`Alert`).
 * 알림은 저절로 사라지지 않고 닫기 버튼으로만 사라진다.
 */
export function AlertDemo() {
  const [result, setResult] = useState<'success' | 'danger' | null>(null);
  return (
    <div className="flex flex-col gap-3">
      <Notice tone="info">신청은 12월 20일까지 받습니다.</Notice>
      <Notice tone="success" title="신청을 마쳤습니다">
        확인 메일을 보냈습니다.
      </Notice>
      <Notice tone="warning">주차 공간이 좁습니다. 대중교통을 이용해 주세요.</Notice>
      <Notice tone="danger">지금은 신청을 받지 않습니다.</Notice>
      <div className="flex flex-wrap gap-2">
        <Button
          onClick={() => {
            setResult('success');
          }}
        >
          신청 보내기
        </Button>
        <Button
          onClick={() => {
            setResult('danger');
          }}
        >
          빈 칸으로 보내기
        </Button>
      </div>
      {result === 'success' && (
        <Alert
          tone="success"
          onDismiss={() => {
            setResult(null);
          }}
        >
          신청을 받았습니다. 접수 번호는 2026-0042입니다.
        </Alert>
      )}
      {result === 'danger' && (
        <Alert
          tone="danger"
          title="신청을 보내지 못했습니다"
          onDismiss={() => {
            setResult(null);
          }}
        >
          이름을 입력해 주세요.
        </Alert>
      )}
    </div>
  );
}
