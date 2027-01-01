import { useUnavailableLocaleNotice } from '../routing/RouterShell.tsx';
import { ModuleNotices } from '../site/context.tsx';
import { MaintenanceNoticeSlot } from '../site/MaintenanceNotice.tsx';
import { useNavigationNotice } from '../site/navigation-notice.tsx';
import { ToneIcon } from '../ui/Alert.tsx';
import { useSiteUiT } from './messages/index.ts';

/**
 * KASL이 화면 위쪽에 알리는 것의 자리: 머리글 아래, 내용을 덮지 않는다(저절로 뜨는 레이어를 쓰지 않는다).
 * - 시스템 점검 예정 안내: 관리자가 적은 점검 일정을 시작 전 일정 시간부터 끝 예정까지 보인다. 첫 HTML에 실려 온 응답만 쓴다.
 * - 지금은 제공하지 않는 언어의 주소로 왔다가 옮겨 온 화면의 안내. 안내는 요청한 언어로 적혀 있어
 *   `lang`을 붙인다 (WCAG 3.1.2).
 * - 일을 마치고 옮겨 온 화면의 결과 안내: 탈퇴·로그아웃·이메일 변경 뒤 "탈퇴 처리가 끝났습니다" 등. 보내는 쪽이
 *   `useNavigateWithNotice`로 보내고 알림 영역으로도 읽힌다. 이 화면에 있는 동안 한 번만 보인다(새로 고침·뒤로 가기로는 다시 보이지 않는다).
 * - 선택 모듈의 알림(`SiteLayoutParts.notices`): 바뀐 이용약관에 동의할 때까지 회원 기능을 쓸 수 없다는 안내 등.
 * 본문(`<main>`) 밖이라 안내마다 이름 있는 영역(`section`)으로 둔다: 화면 낭독기의 랜드마크 탐색으로 찾는다.
 * 알릴 것이 없으면 아무것도 그리지 않는다.
 * 사이트가 배치를 통째로 복사해도(--copy) 이 부품은 그대로 둔다: 알릴 것이 늘면 KASL이 여기에 더한다.
 */
export function KaslNotices() {
  const t = useSiteUiT();
  const localeNotice = useUnavailableLocaleNotice();
  const navigationNotice = useNavigationNotice();
  return (
    <>
      <MaintenanceNoticeSlot innerClassName="max-w-page mx-auto px-4 py-2 md:px-6" />
      <ModuleNotices />
      {navigationNotice !== null && (
        <section
          aria-label={t('kasl.shell.notice.result')}
          className="border-line bg-surface-raised border-b"
          data-kasl-navigation-notice=""
        >
          <p className="max-w-page mx-auto flex items-start gap-3 px-4 py-3 font-bold md:px-6">
            <ToneIcon tone="success" />
            {navigationNotice}
          </p>
        </section>
      )}
      {localeNotice !== null && (
        <section
          aria-label={t('kasl.shell.notice.language')}
          className="border-line bg-surface-raised border-b"
          data-site-locale-notice=""
        >
          <p lang={localeNotice.lang} className="max-w-page mx-auto px-4 py-2 font-bold md:px-6">
            {localeNotice.text}
          </p>
        </section>
      )}
    </>
  );
}
