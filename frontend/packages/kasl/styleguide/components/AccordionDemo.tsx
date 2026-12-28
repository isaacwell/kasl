import { Accordion } from '../../src/ui/index.ts';

/** 아코디언: 여러 개를 펼칠 수 있는 것(기본)과, 하나만 펼치고 모두 접을 수는 없는 것 */
export function AccordionDemo() {
  return (
    <>
      <Accordion
        headingLevel={3}
        defaultOpenIds={['join']}
        items={[
          {
            id: 'join',
            title: '회원 가입은 어떻게 하나요?',
            content: <p>가입 신청서를 내면 담당자가 확인한 뒤 알려 드립니다.</p>,
          },
          { id: 'fee', title: '회비는 얼마인가요?', content: <p>연 3만 원입니다.</p> },
          {
            id: 'place',
            title: '모임 장소는 어디인가요?',
            content: <p>본관 2층 회의실입니다. 승강기를 쓸 수 있습니다.</p>,
          },
        ]}
      />
      <Accordion
        headingLevel={3}
        multiple={false}
        collapsible={false}
        defaultOpenIds={['bus']}
        items={[
          { id: 'bus', title: '버스로 오는 길', content: <p>시청 앞에서 내려 5분 걷습니다.</p> },
          {
            id: 'subway',
            title: '지하철로 오는 길',
            content: <p>2호선 시청역 4번 출구로 나옵니다.</p>,
          },
        ]}
      />
    </>
  );
}
