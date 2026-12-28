import { useKaslAdminT } from './messages/index.ts';
import { announce } from '../headless/a11y/live-region.tsx';
import type { ThemeChoice } from '../theme/theme.ts';
import { MenuButton } from '../ui/MenuButton.tsx';
import { CheckboxField, RadioGroupField } from './AdminForm.tsx';
import { MonitorIcon, MoonIcon, SunIcon } from './nav-icons.tsx';
import {
  ADMIN_THEME_CHOICES,
  setAdminMoreContrast,
  setAdminThemeChoice,
  useAdminViewChoice,
} from './theme-choice.ts';

function useThemeLabels(): Record<ThemeChoice, string> {
  const t = useKaslAdminT();
  return {
    system: t('kasl.theme.system'),
    light: t('kasl.theme.light'),
    dark: t('kasl.theme.dark'),
  };
}

/** 보기 설정을 바꾸고 알린다. 내 계정 화면과 머리글이 같은 값을 바꾼다 */
function useChoose() {
  const t = useKaslAdminT();
  const labels = useThemeLabels();
  return {
    theme: (value: string) => {
      const next = ADMIN_THEME_CHOICES.find((candidate) => candidate === value) ?? 'system';
      setAdminThemeChoice(next);
      announce(t('kasl.theme.changed', { theme: labels[next] }));
    },
    contrast: (on: boolean) => {
      setAdminMoreContrast(on);
      announce(t(on ? 'kasl.admin.contrast.on' : 'kasl.admin.contrast.off'));
    },
  };
}

/**
 * 관리자 화면 보기 설정: 색 테마(기기 설정 / 밝게 / 어둡게)와 "선명하게"(대비 높이기). "내 정보" 화면에 둔다.
 * 고르면 바로 적용하고 이 브라우저에 저장한다(계정에는 저장하지 않는다). 머리글의 메뉴(`ThemeMenu`)와 같은 값을 본다.
 * Windows 대비 테마가 켜져 있으면 저장만 되고 화면은 그 설정을 따른다.
 */
export function ThemeSelect() {
  const t = useKaslAdminT();
  const view = useAdminViewChoice();
  const labels = useThemeLabels();
  const choose = useChoose();
  return (
    <>
      <RadioGroupField
        label={t('kasl.theme.label')}
        name="kasl-admin-theme"
        value={view.theme}
        options={ADMIN_THEME_CHOICES.map((value) => ({ value, label: labels[value] }))}
        onChange={choose.theme}
      />
      <CheckboxField
        label={t('kasl.admin.contrast.label')}
        help={t('kasl.admin.contrast.help')}
        moreHelp={t('kasl.admin.contrast.help.more')}
        value={view.moreContrast}
        onChange={choose.contrast}
      />
    </>
  );
}

const CHOICE_ICON = { system: MonitorIcon, light: SunIcon, dark: MoonIcon } as const;

/**
 * 머리글의 보기 메뉴. 메뉴 버튼(APG Menu Button) 안에 색 테마 세 가지가 라디오 항목(`menuitemradio`)으로,
 * "선명하게"가 체크 항목(`menuitemcheckbox`)으로 있다. 지금 선택은 `aria-checked`와 체크 표시로 보인다.
 * 버튼은 "화면 모드"라는 보이는 글자와 지금 테마의 아이콘(장식)을 갖는다.
 * 고르면 바로 적용하고 알림 영역으로 알린다. 내 계정 화면의 `ThemeSelect`와 같은 저장 값을 본다.
 */
export function ThemeMenu() {
  const t = useKaslAdminT();
  const view = useAdminViewChoice();
  const labels = useThemeLabels();
  const choose = useChoose();
  const Icon = CHOICE_ICON[view.theme];
  return (
    <MenuButton
      size="sm"
      align="end"
      items={[
        {
          kind: 'radio',
          id: 'theme',
          label: t('kasl.theme.label'),
          value: view.theme,
          onValueChange: choose.theme,
          options: ADMIN_THEME_CHOICES.map((value) => ({ value, label: labels[value] })),
        },
        { kind: 'separator', id: 'contrast-separator' },
        {
          kind: 'checkbox',
          id: 'contrast',
          label: t('kasl.admin.contrast.label'),
          checked: view.moreContrast,
          onCheckedChange: choose.contrast,
        },
      ]}
    >
      <Icon className="size-5 shrink-0" />
      {t('kasl.theme.label')}
    </MenuButton>
  );
}
