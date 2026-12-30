import { useT } from '@isaacwell/kasl/headless';
import { DataSection } from '@isaacwell/kasl/site';
import { i18n } from '../../i18n.ts';
import { Loading, PageTitle, SiteForm } from '@isaacwell/kasl/site-ui';

/**
 * 세미나 참가 신청 (`/seminar`, 고정 안내 + 공개 폼). 날짜와 수 항목, 정원 확인의 견본이다.
 * 정원이 찼거나 받지 않는 날짜면 서버의 접수 처리기가 거절하고, 폼이 그 항목 옆에 이유를 보인다. 화면이 할 일은 없다.
 */
export function SeminarPage() {
  const t = useT(i18n);
  return (
    <>
      <PageTitle lead={t('site.seminar.lead')}>{t('site.seminar.title')}</PageTitle>
      {/* 폼이 그려질 때 푸터가 밀려나지 않게 자리를 화면 높이만큼 미리 잡는다 */}
      <div className="min-h-screen">
        <DataSection placeholder={<Loading />}>{() => <SiteForm formKey="seminar" />}</DataSection>
      </div>
    </>
  );
}
