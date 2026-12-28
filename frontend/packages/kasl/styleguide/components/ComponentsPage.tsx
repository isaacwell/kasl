import { PageHeader } from '../../src/admin/index.ts';
import { Catalogue } from './Catalogue.tsx';

/** 관리자 화면의 기본 UI 부품 목록 (`/components`): 관리자 토큰으로 그린다 */
export function ComponentsPage() {
  return (
    <>
      <PageHeader
        title="기본 UI 부품"
        description="APG 패턴 부품을 관리자 토큰으로 보여 줍니다. 같은 부품을 공개 토큰으로 본 화면은 /public.html입니다."
      />
      <Catalogue />
    </>
  );
}
