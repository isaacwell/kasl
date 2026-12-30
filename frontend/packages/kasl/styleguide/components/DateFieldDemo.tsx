import { useState } from 'react';
import { dateErrorText, dateRangeText } from '../../src/headless/index.ts';
import { DateField } from '../../src/ui/index.ts';

const RANGE = { min: '2026-01-01', max: '2026-12-31' };

/** 날짜 입력란: 범위와 도움말, 처음부터 값이 있는 칸 */
export function DateFieldDemo() {
  const [visit, setVisit] = useState('');
  const [error, setError] = useState<string>();
  const [founded, setFounded] = useState('2001-02-03');
  return (
    <form
      noValidate
      className="flex flex-col gap-6"
      onSubmit={(event) => {
        event.preventDefault();
        setError(dateErrorText(visit, RANGE, 'ko'));
      }}
    >
      <DateField
        label="방문할 날짜"
        {...RANGE}
        help={dateRangeText(RANGE, 'ko')}
        error={error}
        value={visit}
        onChange={(value) => {
          setVisit(value);
          setError(undefined);
        }}
      />
      <DateField label="설립한 날짜" value={founded} onChange={setFounded} />
      <p>
        저장할 값: <output data-testid="date-value">{visit}</output>
      </p>
      <button
        type="button"
        onClick={() => {
          setVisit('');
        }}
      >
        날짜 비우기
      </button>
    </form>
  );
}
