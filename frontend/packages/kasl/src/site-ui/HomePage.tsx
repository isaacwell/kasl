import { useSiteUiT } from './messages/index.ts';
import { PageTitle } from './parts.tsx';
import { PopupZoneSlot, popupSlotSize } from './PopupZoneSlot.tsx';

/**
 * KASL의 기본 첫 화면 (`/`). 사이트가 `/` 라우트를 아직 두지 않았을 때 쓰인다(자리 표시).
 * 고정 내용은 빌드할 때 HTML로 만들고, 팝업존의 공지는 관리자가 올린 것을 화면이 받아 온다.
 * 사이트의 첫 화면을 만들면 `defineSite({ routes: [{ path: '/', … }] })`로 이 화면을 대신한다.
 */
export function DefaultHomePage() {
  const t = useSiteUiT();
  return (
    <>
      <PageTitle lead={t('kasl.shell.home.lead')}>{t('kasl.shell.home.title')}</PageTitle>
      <PopupZoneSlot
        placement="CONTENT"
        fallback={
          <div
            className={`border-line bg-selected rounded-card flex flex-col justify-center gap-3 border p-8 md:p-12 ${popupSlotSize}`}
          >
            <p className="text-2xl font-extrabold tracking-tight md:text-3xl">
              {t('kasl.shell.home.welcome.title')}
            </p>
            <p className="text-text-muted max-w-prose text-lg">
              {t('kasl.shell.home.welcome.body')}
            </p>
          </div>
        }
      />
    </>
  );
}
