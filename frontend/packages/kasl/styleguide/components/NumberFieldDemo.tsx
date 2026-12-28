import { useState } from 'react';
import { NumberField } from '../../src/ui/index.ts';

/** 수 입력란: 단위, 음수와 소수, 쉼표를 끈 연도 */
export function NumberFieldDemo() {
  const [people, setPeople] = useState('');
  const [rate, setRate] = useState('-1234.5');
  const [year, setYear] = useState('2026');
  return (
    <div className="flex flex-col gap-6">
      <NumberField
        label="참석한 사람 수"
        unit="명"
        maxDigits={9}
        help="행사에 참석한 사람을 모두 더해 입력합니다."
        value={people}
        onChange={setPeople}
      />
      <NumberField label="증감" unit="원" negative decimals={2} value={rate} onChange={setRate} />
      <NumberField
        label="설립한 해"
        unit="년"
        grouping={false}
        maxDigits={4}
        value={year}
        onChange={setYear}
      />
      <p>
        저장할 값: <output data-testid="number-value">{people}</output>
      </p>
    </div>
  );
}
