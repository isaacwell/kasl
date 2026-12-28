import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { AdminForm, PageHeader, RadioGroupField } from '../src/admin/index.ts';
import {
  DataSubjectGroupFields,
  type DataSubjectGroupValue,
  EMPTY_DATA_SUBJECT_GROUP,
} from '../src/admin/privacy/DataSubjectGroupFields.tsx';
import { DataSubjectPicker } from '../src/admin/privacy/DataSubjectPicker.tsx';
import { dataSubjectKindsUrl, useDataSubjectsApi } from '../src/admin/privacy/data-subjects-api.ts';
import { apiKey } from '../src/api/query.ts';

/**
 * 정보주체 찾기 부품의 견본 (`/data-subject-picker`). 가짜 서버(`fake-data-subjects.ts`)가 답한다.
 * 제공 대장 자리(`provisions`, 최고관리자 + 재인증)로 여러 명 고르기, 감사 로그 자리(`audit`)로 한 명 고르기,
 * 묶음 조건과 인원 미리 보기를 보인다.
 */
export function DataSubjectGuide() {
  const api = useDataSubjectsApi();
  const [many, setMany] = useState<readonly string[]>(['member:1', 'member:99']);
  const [one, setOne] = useState<readonly string[]>([]);
  const [groupType, setGroupType] = useState('');
  const [group, setGroup] = useState<DataSubjectGroupValue>(EMPTY_DATA_SUBJECT_GROUP);
  const kinds = useQuery({
    queryKey: apiKey(dataSubjectKindsUrl('provisions')),
    queryFn: ({ signal }) => api.kinds('provisions', signal),
    refetchOnWindowFocus: false,
  });
  const groupKinds = (kinds.data?.items ?? []).filter((kind) => kind.canGroup);
  const groupKind = groupKinds.find((kind) => kind.type === groupType);

  return (
    <>
      <PageHeader
        title="정보주체 찾기 부품"
        description="관리자가 내부 번호 대신 이름표로 정보주체를 찾아 고르는 부품의 견본입니다."
      />
      <AdminForm
        onSubmit={(event) => {
          event.preventDefault();
        }}
      >
        <DataSubjectPicker
          context="provisions"
          label="제공한 사람"
          help="제공한 사람을 찾아서 선택합니다. 회원 99번은 파기된 견본입니다."
          value={many}
          onChange={setMany}
        />
        <DataSubjectPicker
          context="audit"
          label="한 사람만 고르기"
          help="감사 로그 필터처럼 한 사람만 선택합니다."
          max={1}
          value={one}
          onChange={setOne}
        />
        <RadioGroupField
          label="묶음으로 고를 종류"
          name="kasl-guide-group-kind"
          value={groupType}
          onChange={(next) => {
            setGroupType(next);
            setGroup(EMPTY_DATA_SUBJECT_GROUP);
          }}
          options={groupKinds.map((kind) => ({ value: kind.type, label: kind.label }))}
        />
        {groupKind !== undefined && (
          <DataSubjectGroupFields
            context="provisions"
            kind={groupKind}
            value={group}
            onChange={setGroup}
          />
        )}
      </AdminForm>
    </>
  );
}
