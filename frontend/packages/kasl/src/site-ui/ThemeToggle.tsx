import { type ThemeChoice, announce, useKaslT } from '../headless/index.ts';
import {
  THEME_CHOICES,
  setViewMoreContrast,
  setViewTheme,
  useViewChoice,
} from '../theme/view-choice.ts';
import { MenuButton } from '../ui/MenuButton.tsx';
import { ToggleButton } from '../ui/ToggleButton.tsx';
import { useSiteUiT } from './messages/index.ts';

/** "선명하게"를 켜고 끄고 알린다 */
function useSetMoreContrast(): (on: boolean) => void {
  const t = useSiteUiT();
  return (on) => {
    setViewMoreContrast('public', on);
    announce(t(on ? 'kasl.shell.contrast.on' : 'kasl.shell.contrast.off'));
  };
}

/**
 * 화면 모드 메뉴: 메뉴 버튼(APG Menu Button, 기본 UI의 `MenuButton`) 안에 기기 설정·밝게·어둡게가 라디오 항목으로,
 * "선명하게"(대비 높이기)가 체크 항목으로 있다. 관리자 머리글의 메뉴와 같은 모양이고 저장 값은 공개 화면 전용이다.
 * 공개 다크 모드를 `system-with-toggle`로 켠 사이트만 그린다. 다크 모드를 끈 사이트는 `ContrastToggle`을 쓴다.
 *
 * 고르면 바로 적용하고 이 브라우저에 저장한다. 다음 방문에서는 `<head>`의 인라인 스크립트가 같은 값을 읽어 적용한다.
 * 상태는 관리자 화면과 같은 방식의 한 곳(`theme/view-choice.ts`)이라 "선명하게" 토글과 메뉴가 같은 값을 보고,
 * 다른 탭에서 바꾼 값도 따른다. 미리 만든 HTML(프리렌더)에는 저장된 선택이 없으므로 처음에는 "기기 설정"으로 그리고,
 * 화면이 붙은 뒤에 저장된 값을 보인다.
 */
export function ThemeToggle() {
  const t = useKaslT();
  const siteT = useSiteUiT();
  const view = useViewChoice('public');
  const setMoreContrast = useSetMoreContrast();
  const labels: Record<ThemeChoice, string> = {
    system: t('kasl.theme.system'),
    light: t('kasl.theme.light'),
    dark: t('kasl.theme.dark'),
  };
  return (
    <MenuButton
      align="end"
      items={[
        {
          kind: 'radio',
          id: 'theme',
          label: t('kasl.theme.label'),
          value: view.theme,
          onValueChange: (value) => {
            const next = THEME_CHOICES.find((candidate) => candidate === value) ?? 'system';
            setViewTheme('public', next);
            announce(t('kasl.theme.changed', { theme: labels[next] }));
          },
          options: THEME_CHOICES.map((value) => ({ value, label: labels[value] })),
        },
        { kind: 'separator', id: 'contrast-separator' },
        {
          kind: 'checkbox',
          id: 'contrast',
          label: siteT('kasl.shell.contrast.label'),
          checked: view.moreContrast,
          onCheckedChange: setMoreContrast,
        },
      ]}
    >
      {t('kasl.theme.label')}
    </MenuButton>
  );
}

/**
 * "선명하게"(대비 높이기) 토글 버튼 (APG Button toggle). 공개 다크 모드의 전환 메뉴가 없는 사이트(`off`, `system`)의
 * 머리글에 둔다: 공용 PC나 설정이 잠긴 기기, 기기 설정을 모르는 방문자도 보조 글자와 테두리를 진하게 볼 수 있다.
 * 눌린 상태는 `aria-pressed`와 체크 표시로 보인다. 끄면 기기의 "대비 증가" 설정을 따른다.
 */
export function ContrastToggle() {
  const t = useSiteUiT();
  const view = useViewChoice('public');
  const setMoreContrast = useSetMoreContrast();
  return (
    <ToggleButton pressed={view.moreContrast} onChange={setMoreContrast}>
      {t('kasl.shell.contrast.label')}
    </ToggleButton>
  );
}
