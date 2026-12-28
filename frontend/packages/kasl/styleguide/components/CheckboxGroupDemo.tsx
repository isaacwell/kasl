import { CheckboxGroup } from '../../src/ui/index.ts';

const MEALS = [
  { value: 'lunch', label: '점심' },
  { value: 'snack', label: '간식' },
  { value: 'dinner', label: '저녁' },
];

/** 일부 선택 체크박스 묶음: 일부만 고른 것, 오류와 쓸 수 없는 항목이 있는 것 */
export function CheckboxGroupDemo() {
  return (
    <div className="flex flex-col gap-6">
      <CheckboxGroup
        label="식사 신청"
        allLabel="모든 식사"
        options={MEALS}
        defaultValue={['lunch']}
        help="필요한 식사만 고르세요."
      />
      <CheckboxGroup
        label="받을 소식"
        allLabel="모든 소식"
        required
        error="받을 소식을 하나 이상 고르세요."
        options={[
          { value: 'email', label: '이메일' },
          { value: 'sms', label: '문자' },
          { value: 'post', label: '우편 (준비 중)', disabled: true },
        ]}
      />
    </div>
  );
}
