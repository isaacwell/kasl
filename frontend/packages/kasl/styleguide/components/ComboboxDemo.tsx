import { useState } from 'react';
import { Button, Combobox } from '../../src/ui/index.ts';

const REGIONS = [
  { value: 'seoul', label: '서울특별시' },
  { value: 'busan', label: '부산광역시' },
  { value: 'daegu', label: '대구광역시' },
  { value: 'incheon', label: '인천광역시' },
  { value: 'gwangju', label: '광주광역시' },
  { value: 'sejong', label: '세종특별자치시' },
  { value: 'jeju', label: '제주특별자치도 (준비 중)', disabled: true },
];

const DEPARTMENTS = [
  { value: 'general', label: '총무부' },
  { value: 'education', label: '교육부' },
  { value: 'mission', label: '선교부' },
  { value: 'finance', label: '재정부' },
];

/**
 * 콤보 상자 (APG Combobox): 자동 선택 없음(기본)·있음, 필수와 오류 상태.
 * 고른 값으로 무엇을 하려면 버튼을 따로 둔다(고르는 것만으로 옮기지 않는다, KWCAG 7.2.1).
 */
export function ComboboxDemo() {
  const [region, setRegion] = useState<string | null>(null);
  const [searched, setSearched] = useState('');
  return (
    <div className="flex flex-col gap-6">
      <form
        className="flex flex-col gap-3"
        onSubmit={(event) => {
          event.preventDefault();
          setSearched(REGIONS.find((item) => item.value === region)?.label ?? '');
        }}
      >
        <Combobox
          label="지역"
          options={REGIONS}
          value={region}
          onChange={setRegion}
          help="시·도 이름의 일부나 첫소리(ㅅ, ㅂ)를 치세요."
          inputProps={{ name: 'region' }}
        />
        <div>
          <Button type="submit">지역 모임 찾기</Button>
        </div>
        {searched !== '' && <p>{searched} 모임을 찾았습니다.</p>}
      </form>
      <Combobox
        label="담당 부서"
        options={DEPARTMENTS}
        autoSelect
        help="첫 선택지가 미리 골라져 Enter 한 번으로 넣습니다."
      />
      <Combobox label="교구" options={DEPARTMENTS} required error="교구를 목록에서 고르세요." />
    </div>
  );
}
