import { Treegrid } from '../../src/ui/index.ts';

/** 트리 그리드: 답글이 달린 글 목록 (첫 글은 펼쳐 두고, 답글에 다시 답글) */
export function TreegridDemo() {
  return (
    <Treegrid
      label="묻고 답하기"
      defaultExpanded={['q1']}
      columns={[
        { id: 'title', header: '제목' },
        { id: 'author', header: '쓴 사람' },
        { id: 'date', header: '날짜' },
      ]}
      rows={[
        {
          id: 'q1',
          cells: ['모임 장소가 바뀌었나요?', '김민수', '12월 1일'],
          children: [
            {
              id: 'q1-a1',
              cells: ['본관 2층으로 옮겼습니다', '사무국', '12월 1일'],
              children: [{ id: 'q1-a1-r1', cells: ['고맙습니다', '김민수', '12월 2일'] }],
            },
          ],
        },
        {
          id: 'q2',
          cells: ['회비 영수증을 받을 수 있나요?', '이서연', '11월 28일'],
          children: [{ id: 'q2-a1', cells: ['메일로 보내 드렸습니다', '사무국', '11월 29일'] }],
        },
        { id: 'q3', cells: ['주차할 곳이 있나요?', '박지훈', '11월 27일'] },
      ]}
    />
  );
}
