import {
  AdminForm,
  Button,
  ErrorState,
  LoadingState,
  type MemberDetailSectionProps,
  SelectField,
  useAuth,
  useCan,
  useUnsavedInput,
} from '@isaacwell/kasl/admin';
import { apiKey, isApiError, isLoadFailed } from '@isaacwell/kasl/api';
import { useT } from '@isaacwell/kasl/headless';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import type { components } from '../../../generated/site-api.ts';
import { i18n } from '../../../i18n.ts';

type ClubGradeView = components['schemas']['ClubGradeView'];
type ClubGrade = NonNullable<ClubGradeView['grade']>;

const GRADES: readonly ClubGrade[] = ['ASSOCIATE', 'REGULAR', 'STAFF'];

/** 한 회원의 등급 (`ClubGradeAdminController`) */
const clubGradeUrl = (memberId: number) => `/api/admin/club-grades/${memberId}`;

/**
 * 관리자 회원 상세의 "동호회 등급" 구역의 안쪽. 제목과 저장한 결과를 알리는 줄은 회원 상세가 그린다.
 * 변경할 권한이 없는 관리자에게는 등급만 글로 보인다.
 */
export function ClubGradeSection({ memberId, status }: MemberDetailSectionProps) {
  const t = useT(i18n);
  const { client } = useAuth();
  const queryClient = useQueryClient();
  const canUpdate = useCan('club-grade:UPDATE');
  const [chosen, setChosen] = useState<ClubGrade | '' | null>(null);
  const [saving, setSaving] = useState(false);
  const queryKey = apiKey(clubGradeUrl(memberId));
  const loaded = useQuery({
    queryKey,
    queryFn: ({ signal }) => client.get<ClubGradeView>(clubGradeUrl(memberId), { signal }),
    // 조회할 때마다 열람 기록이 남는다: 창으로 돌아올 때마다 다시 받지 않는다
    staleTime: Infinity,
  });
  const saved = loaded.data?.grade ?? '';
  const grade = chosen ?? saved;
  useUnsavedInput(grade !== saved);

  if (loaded.isPending) return <LoadingState />;
  if (isLoadFailed(loaded)) {
    return <ErrorState error={loaded.error} onRetry={() => void loaded.refetch()} />;
  }
  const nameOf = (each: ClubGrade | '') =>
    t(each === '' ? 'site.club-grade.none' : `site.club-grade.grade.${each}`);
  if (!canUpdate) return <p>{nameOf(saved)}</p>;

  const save = async () => {
    if (saving) return;
    setSaving(true);
    status.start();
    try {
      const view = await client.put<ClubGradeView>(clubGradeUrl(memberId), {
        grade: grade === '' ? null : grade,
        version: loaded.data.version,
      });
      queryClient.setQueryData(queryKey, view);
      setChosen(null);
      status.succeed();
    } catch (error) {
      // 다른 관리자가 먼저 정했으면 그 값을 보이고, 다시 불러왔다고 알린다
      const reloaded = isApiError(error, 'conflict');
      if (reloaded) {
        await loaded.refetch();
        setChosen(null);
      }
      status.fail(error, { reloaded });
    } finally {
      setSaving(false);
    }
  };
  return (
    <AdminForm
      onSubmit={(event) => {
        event.preventDefault();
        void save();
      }}
    >
      <SelectField
        label={t('site.club-grade.field')}
        help={t('site.club-grade.help')}
        value={grade}
        options={(['', ...GRADES] as const).map((each) => ({ value: each, label: nameOf(each) }))}
        onChange={(value) => {
          setChosen(value as ClubGrade | '');
          status.markDirty();
        }}
      />
      <div>
        <Button type="submit" variant="primary" aria-disabled={saving ? true : undefined}>
          {t('site.club-grade.save')}
        </Button>
      </div>
    </AdminForm>
  );
}
