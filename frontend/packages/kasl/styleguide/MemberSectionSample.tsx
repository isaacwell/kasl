import { useState } from 'react';
import {
  AdminForm,
  Button,
  type MemberDetailSection,
  type MemberDetailSectionProps,
  SelectField,
} from '../src/admin/index.ts';

/** 사이트의 기능이 회원 상세에 더하는 구역의 견본. 서버 없이 값만 바꾼다 */
function MembershipSample({ status }: MemberDetailSectionProps) {
  const [saved, setSaved] = useState('regular');
  const [level, setLevel] = useState(saved);
  return (
    <AdminForm
      onSubmit={(event) => {
        event.preventDefault();
        setSaved(level);
        status.succeed();
      }}
    >
      <SelectField
        label="후원 등급"
        help="관리자가 정하는 값입니다."
        value={level}
        options={[
          { value: 'regular', label: '일반' },
          { value: 'patron', label: '후원' },
        ]}
        onChange={(value) => {
          setLevel(value);
          status.markDirty();
        }}
      />
      <div>
        <Button type="submit" variant="primary">
          등급 저장
        </Button>
      </div>
    </AdminForm>
  );
}

/** 메뉴는 가짜 서버가 개인정보를 다루는 메뉴로 내주는 것을 쓴다 */
export const memberSectionSample: MemberDetailSection = {
  id: 'membership',
  title: '후원 등급',
  menu: 'event',
  component: MembershipSample,
};
