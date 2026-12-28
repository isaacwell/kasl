import { TreeView } from '../../src/ui/index.ts';

/** 트리 보기: 하나만 고르는 것(쓸 수 없는 노드 포함)과 여럿을 고르는 것 */
export function TreeViewDemo() {
  return (
    <div className="flex flex-col gap-4">
      <TreeView
        label="자료실 분류"
        defaultExpanded={['notice']}
        defaultValue={['notice-2026']}
        nodes={[
          {
            id: 'notice',
            label: '공지',
            children: [
              { id: 'notice-2026', label: '2026년' },
              { id: 'notice-2025', label: '2025년' },
            ],
          },
          {
            id: 'forms',
            label: '서식',
            children: [
              { id: 'forms-join', label: '가입 신청서' },
              {
                id: 'forms-report',
                label: '보고서',
                children: [{ id: 'forms-report-month', label: '월간 보고서' }],
              },
            ],
          },
          { id: 'minutes', label: '회의록' },
          { id: 'archive', label: '보관함 (준비 중)', disabled: true },
        ]}
      />
      <TreeView
        label="알림 받을 게시판"
        selectionMode="multiple"
        defaultExpanded={['boards']}
        defaultValue={['boards-notice']}
        nodes={[
          {
            id: 'boards',
            label: '게시판',
            children: [
              { id: 'boards-notice', label: '공지사항' },
              { id: 'boards-free', label: '자유게시판' },
              { id: 'boards-qna', label: '묻고 답하기' },
            ],
          },
          { id: 'gallery', label: '사진첩' },
        ]}
      />
    </div>
  );
}
