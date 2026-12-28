import { useState } from 'react';
import { Button, SelectField } from '../../src/ui/index.ts';

const BOARDS = [
  { value: 'notice', label: '공지사항' },
  { value: 'event', label: '행사' },
  { value: 'education', label: '교육' },
  { value: 'archive', label: '지난 자료 (닫힘)', disabled: true },
  { value: 'news', label: '소식지' },
];

const YEARS = Array.from({ length: 20 }, (_, index) => {
  const year = String(2026 - index);
  return { value: year, label: `${year}년` };
});

/**
 * 선택 칸 (APG Select-Only Combobox): 글자를 치지 않고 목록에서 하나를 고르는 칸. 목록 모양은 콤보 상자와 같다.
 * 고른 값으로 무엇을 하려면 버튼을 따로 둔다(고르는 것만으로 옮기지 않는다, KWCAG 7.2.1).
 */
export function SelectDemo() {
  const [board, setBoard] = useState('event');
  const [year, setYear] = useState('2026');
  const [shown, setShown] = useState('');
  const [category, setCategory] = useState('');
  return (
    <div className="flex flex-col gap-6">
      <form
        className="flex max-w-xl flex-col gap-3"
        onSubmit={(event) => {
          event.preventDefault();
          setShown(BOARDS.find((item) => item.value === board)?.label ?? '');
        }}
      >
        <SelectField
          label="게시판"
          options={BOARDS}
          value={board}
          onChange={setBoard}
          help="↓·Enter·Space로 열고, 글자를 치면 그 글자로 시작하는 게시판으로 갑니다."
        />
        <div>
          <Button type="submit">게시판 보기</Button>
        </div>
        {shown !== '' && <p>{shown} 게시판을 엽니다.</p>}
      </form>
      <div className="max-w-xl">
        <SelectField label="연도" options={YEARS} value={year} onChange={setYear} />
      </div>
      <div className="max-w-xl">
        <SelectField
          label="분류"
          required
          options={[{ value: '', label: '고르세요' }, ...BOARDS]}
          value={category}
          onChange={setCategory}
          error={category === '' ? '분류를 고르세요.' : undefined}
        />
      </div>
    </div>
  );
}
