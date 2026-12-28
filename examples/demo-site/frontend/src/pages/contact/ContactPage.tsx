import { useT } from '@isaacwell/kasl/headless';
import { DataSection } from '@isaacwell/kasl/site';
import { i18n } from '../../i18n.ts';
import { Loading, PageTitle, SiteForm } from '@isaacwell/kasl/site-ui';

/**
 * 문의하기 (`/contact`, 섞인 페이지: 고정 안내 + 공개 폼).
 * 안내 글은 빌드할 때 HTML로 만들고, 폼은 서버의 폼 정의로 그린다(항목과 개인정보 안내는 백엔드의 `PublicForm` 빈이 정한다).
 * 폼 정의는 화면이 붙은 뒤에 오므로 `DataSection` 안에 둔다(미리 만든 HTML과 첫 화면이 같아야 한다).
 */
export function ContactPage() {
  const t = useT(i18n);
  return (
    <>
      <PageTitle lead={t('site.contact.lead')}>{t('site.contact.title')}</PageTitle>
      {/*
        폼의 높이는 서버의 폼 정의가 와야 알 수 있다. 자리를 화면 높이만큼 미리 잡아, 폼이 그려질 때
        푸터가 보이는 자리에서 밀려나지 않게 한다
      */}
      <div className="min-h-screen">
        <DataSection placeholder={<Loading />}>{() => <SiteForm formKey="contact" />}</DataSection>
      </div>
    </>
  );
}
