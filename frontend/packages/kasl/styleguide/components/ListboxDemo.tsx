import { Listbox } from '../../src/ui/index.ts';

const TOPICS = [
  { value: 'notice', label: '공지' },
  { value: 'event', label: '행사' },
  { value: 'education', label: '교육' },
  { value: 'volunteer', label: '봉사' },
  { value: 'archive', label: '지난 자료 (닫힘)', disabled: true },
  { value: 'news', label: '소식지' },
  { value: 'qna', label: 'Q&A' },
];

/** 목록 상자 (APG Listbox): 하나만 고르는 것(옮기면 골라짐), 여러 개 고르는 것 */
export function ListboxDemo() {
  return (
    <div className="grid gap-6 md:grid-cols-2">
      <Listbox label="게시판 분류" options={TOPICS} defaultValue="event" />
      <Listbox
        label="받을 알림"
        options={TOPICS}
        multiple
        defaultValue={['notice', 'news']}
        help="Space로 고르고 풉니다. Shift와 화살표로 이어서 고릅니다."
      />
    </div>
  );
}
