import type { SettingItem } from '../../api/types.ts';
import { HelpParagraph, type LegalBasisInfo } from '../../ui/form.tsx';

/** 칸에 넘길 설정 도움말: 늘 보이는 것, (?)로 펼치는 것, 법 근거 */
export interface SettingHelpProps {
  help?: string;
  moreHelp?: string;
  basis?: LegalBasisInfo;
}

/**
 * 서버가 준 설정 도움말(`help`·`moreHelp`·`basis`)을 칸의 속성으로 바꾼다. 없는 것은 빠진다.
 * `help`를 넘기면 서버의 늘 보이는 도움말 대신 그것을 쓴다(형식 안내를 덧붙인 것 등).
 */
export function settingHelpProps(item: SettingItem, help?: string | null): SettingHelpProps {
  const shown = help === undefined ? item.help : help;
  return {
    ...(shown === null ? {} : { help: shown }),
    ...(item.moreHelp === null ? {} : { moreHelp: item.moreHelp }),
    // 근거는 늘 보이는 도움말 끝에 붙으므로 도움말이 있을 때만 넘긴다
    ...(item.basis === null || shown === null ? {} : { basis: item.basis }),
  };
}

/** 고치는 칸이 없는 설정(전용 화면에서 바꾸는 것)의 설명 문단: 도움말, (?), 근거 */
export function SettingHelpText({ item }: { item: SettingItem }) {
  if (item.help === null) return null;
  return (
    <HelpParagraph
      className="text-text-muted"
      subject={item.label}
      basis={item.basis ?? undefined}
      moreHelp={item.moreHelp ?? undefined}
    >
      {item.help}
    </HelpParagraph>
  );
}
