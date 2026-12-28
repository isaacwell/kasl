import { Tabs } from '../../src/ui/index.ts';

/** 탭: 고르면 바로 열리는 것(기본) */
export function TabsDemo() {
  return (
    <Tabs
      label="모임 안내"
      items={[
        { id: 'intro', label: '소개', panel: <p>매달 둘째 토요일에 모입니다.</p> },
        { id: 'schedule', label: '일정', panel: <p>12월 13일 오후 2시 송년 모임</p> },
        { id: 'contact', label: '문의', panel: <p>사무국 02-000-0000</p> },
      ]}
    />
  );
}
