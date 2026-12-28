import { WindowSplitter } from '../../src/ui/index.ts';

/** 분할 막대: 좌·우로 나눈 것(세로 막대)과 위·아래로 나눈 것(가로 막대) */
export function WindowSplitterDemo() {
  return (
    <div className="flex flex-col gap-4">
      <WindowSplitter
        label="글 목록"
        defaultValue={40}
        primary={
          <ul className="flex flex-col gap-1">
            <li>송년 모임 안내</li>
            <li>12월 회의 결과</li>
          </ul>
        }
        secondary={<p>송년 모임은 12월 13일 오후 2시에 본관 2층에서 열립니다.</p>}
      />
      <WindowSplitter
        label="문서"
        orientation="horizontal"
        defaultValue={60}
        className="h-72"
        primary={<p>회칙 제1조: 이 모임의 이름은 가나다 모임이라 한다.</p>}
        secondary={<p>설명: 회칙은 총회에서 고칠 수 있습니다.</p>}
      />
    </div>
  );
}
