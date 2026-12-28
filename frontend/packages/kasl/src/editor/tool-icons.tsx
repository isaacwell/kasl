import type { ReactNode } from 'react';
import type { IconProps } from '../ui/icons.tsx';

/*
 * 본문 서식 도구 모음의 아이콘. 기본 UI 아이콘과 같은 규칙(24칸, 선 2, `currentColor`, 장식 `aria-hidden`)의 인라인 SVG다.
 * 뜻은 버튼의 이름(`aria-label`)과 툴팁이 전한다.
 */
function Icon({ className, children }: IconProps & { children: ReactNode }) {
  return (
    <svg
      aria-hidden="true"
      focusable="false"
      viewBox="0 0 24 24"
      className={className ?? 'size-5 shrink-0'}
      fill="none"
      stroke="currentColor"
      strokeWidth="2"
      strokeLinecap="round"
      strokeLinejoin="round"
    >
      {children}
    </svg>
  );
}

export const BoldIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M7 5h6a3.5 3.5 0 0 1 0 7H7zM7 12h7a3.5 3.5 0 0 1 0 7H7z" />
  </Icon>
);

export const ItalicIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M10 5h8M6 19h8M14 5l-4 14" />
  </Icon>
);

export const TextColorIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M7 16l5-12 5 12M9 11.5h6M5 20h14" />
  </Icon>
);

export const LanguageIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M4 6h9M8.5 4v2M6 6c.5 3 2.5 5.5 5.5 7M11 6c-.5 3-2.5 5.5-6 7.5M13 20l3.5-8 3.5 8M14 17.5h5" />
  </Icon>
);

export const ListIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M9 6h11M9 12h11M9 18h11M4.5 6v.01M4.5 12v.01M4.5 18v.01" />
  </Icon>
);

export const OrderedListIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M10 6h10M10 12h10M10 18h10M4 5l1.5-1V9M4 14.5a1.5 1.5 0 0 1 3 0c0 1-3 2-3 3.5h3" />
  </Icon>
);

export const QuoteIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M5 11h4v6H5v-6c0-3 1-5 4-6M14 11h4v6h-4v-6c0-3 1-5 4-6" />
  </Icon>
);

export const LinkIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7L11.5 6.8M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1.5-1.5" />
  </Icon>
);

export const ImageIcon = (props: IconProps) => (
  <Icon {...props}>
    <rect x="3.5" y="4.5" width="17" height="15" rx="2" />
    <circle cx="9" cy="10" r="1.5" />
    <path d="M20.5 16l-5-5-9 8.5" />
  </Icon>
);

export const TableIcon = (props: IconProps) => (
  <Icon {...props}>
    <rect x="3.5" y="4.5" width="17" height="15" rx="2" />
    <path d="M3.5 9.5h17M3.5 14.5h17M9.5 9.5v10" />
  </Icon>
);

export const VideoIcon = (props: IconProps) => (
  <Icon {...props}>
    <rect x="3" y="6" width="13" height="12" rx="2" />
    <path d="M16 10.5l5-3v9l-5-3" />
  </Icon>
);

export const RuleIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M4 12h16M8 7h8M8 17h8" strokeOpacity="0.45" />
    <path d="M4 12h16" />
  </Icon>
);

export const UndoIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M9 14L4 9l5-5M4 9h10.5a5.5 5.5 0 0 1 0 11H11" />
  </Icon>
);

export const RedoIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M15 14l5-5-5-5M20 9H9.5a5.5 5.5 0 0 0 0 11H13" />
  </Icon>
);

export const SpeakerIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M4 9.5h3.5L12 5.5v13l-4.5-4H4zM15.5 9a4 4 0 0 1 0 6M18 6.5a7.5 7.5 0 0 1 0 11" />
  </Icon>
);

export const KeyboardIcon = (props: IconProps) => (
  <Icon {...props}>
    <rect x="2.5" y="6" width="19" height="12" rx="2" />
    <path d="M6 10h.01M10 10h.01M14 10h.01M18 10h.01M7.5 14h9" />
  </Icon>
);

/*
 * 표 도구. 서로 헷갈리지 않게 그림의 규칙을 나눈다:
 * - 행·열 추가/삭제: 표 조각의 놓인 쪽(위 = 행, 왼쪽 = 열)과 그 옆의 + / − 표시
 * - 병합: 상자 안에서 안쪽으로 모이는 화살표(오른쪽 셀과 = 가로, 아래 셀과 = 세로, 선택한 셀 = 네 모서리에서)
 * - 나누기: 가운데 선이 있는 상자에서 바깥으로 벌어지는 화살표
 * - 제목 행·열: 표의 첫 행·첫 열을 채운다. 표 제목: 표 위의 글자 T. 표 삭제: 휴지통
 */
export const TableTitleIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M7.5 3.5h9M12 3.5v4.5" />
    <rect x="3.5" y="11" width="17" height="9.5" rx="2" />
    <path d="M3.5 15.75h17M12 11v9.5" />
  </Icon>
);

export const RowAddIcon = (props: IconProps) => (
  <Icon {...props}>
    <rect x="3.5" y="3" width="17" height="10" rx="2" />
    <path d="M3.5 8h17M12 3v10" />
    <path d="M12 15.5v6.5M8.75 18.75h6.5" />
  </Icon>
);

export const RowDeleteIcon = (props: IconProps) => (
  <Icon {...props}>
    <rect x="3.5" y="3" width="17" height="10" rx="2" />
    <path d="M3.5 8h17M12 3v10" />
    <path d="M8.75 18.75h6.5" />
  </Icon>
);

export const ColumnAddIcon = (props: IconProps) => (
  <Icon {...props}>
    <rect x="3" y="3.5" width="10" height="17" rx="2" />
    <path d="M8 3.5v17M3 12h10" />
    <path d="M15.5 12H22M18.75 8.75v6.5" />
  </Icon>
);

export const ColumnDeleteIcon = (props: IconProps) => (
  <Icon {...props}>
    <rect x="3" y="3.5" width="10" height="17" rx="2" />
    <path d="M8 3.5v17M3 12h10" />
    <path d="M15.5 12H22" />
  </Icon>
);

export const MergeRightIcon = (props: IconProps) => (
  <Icon {...props}>
    <rect x="3" y="5.5" width="18" height="13" rx="2" />
    <path d="M6 12h4.5M8.5 10l2 2-2 2M18 12h-4.5M15.5 10l-2 2 2 2" />
  </Icon>
);

export const MergeDownIcon = (props: IconProps) => (
  <Icon {...props}>
    <rect x="5.5" y="3" width="13" height="18" rx="2" />
    <path d="M12 6v4.5M10 8.5l2 2 2-2M12 18v-4.5M10 15.5l2-2 2 2" />
  </Icon>
);

export const MergeSelectedIcon = (props: IconProps) => (
  <Icon {...props}>
    <rect x="3" y="3" width="18" height="18" rx="2" />
    <path d="M6.5 6.5l4 4M10.5 7.5v3h-3M17.5 6.5l-4 4M13.5 7.5v3h3M6.5 17.5l4-4M10.5 16.5v-3h-3M17.5 17.5l-4-4M13.5 16.5v-3h3" />
  </Icon>
);

export const SplitCellIcon = (props: IconProps) => (
  <Icon {...props}>
    <rect x="3" y="5.5" width="18" height="13" rx="2" />
    <path d="M12 5.5v13M9.5 12H6M8 10l-2 2 2 2M14.5 12H18M16 10l2 2-2 2" />
  </Icon>
);

export const HeaderRowIcon = (props: IconProps) => (
  <Icon {...props}>
    <rect x="3.5" y="4.5" width="17" height="15" rx="2" />
    <path d="M5.5 4.5h13a2 2 0 0 1 2 2v3h-17v-3a2 2 0 0 1 2-2z" fill="currentColor" />
    <path d="M3.5 14.5h17M9.5 9.5v10M14.5 9.5v10" />
  </Icon>
);

export const HeaderColumnIcon = (props: IconProps) => (
  <Icon {...props}>
    <rect x="3.5" y="4.5" width="17" height="15" rx="2" />
    <path d="M5.5 4.5h4v15h-4a2 2 0 0 1-2-2v-11a2 2 0 0 1 2-2z" fill="currentColor" />
    <path d="M9.5 9.5h11M9.5 14.5h11M15 4.5v15" />
  </Icon>
);

export const TableDeleteIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v5.5M14 11v5.5" />
  </Icon>
);

export const MovePrevIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M12 19V7M6.5 12.5 12 7l5.5 5.5M5 4h14" />
  </Icon>
);

export const MoveNextIcon = (props: IconProps) => (
  <Icon {...props}>
    <path d="M12 5v12M6.5 11.5 12 17l5.5-5.5M5 20h14" />
  </Icon>
);

export const FindIcon = (props: IconProps) => (
  <Icon {...props}>
    <circle cx="10.5" cy="10.5" r="6" />
    <path d="M15 15l5 5" />
  </Icon>
);

/** 아이콘으로 보이는 도구(도구 `id` → 아이콘). 도구 모음의 버튼은 모두 아이콘이다 */
export const TOOL_ICONS: Readonly<Record<string, (props: IconProps) => ReactNode>> = {
  bold: BoldIcon,
  italic: ItalicIcon,
  color: TextColorIcon,
  lang: LanguageIcon,
  bulletList: ListIcon,
  orderedList: OrderedListIcon,
  quote: QuoteIcon,
  link: LinkIcon,
  image: ImageIcon,
  table: TableIcon,
  video: VideoIcon,
  rule: RuleIcon,
  tableTitle: TableTitleIcon,
  rowAdd: RowAddIcon,
  rowDelete: RowDeleteIcon,
  columnAdd: ColumnAddIcon,
  columnDelete: ColumnDeleteIcon,
  mergeRight: MergeRightIcon,
  mergeDown: MergeDownIcon,
  mergeSelected: MergeSelectedIcon,
  split: SplitCellIcon,
  headerRow: HeaderRowIcon,
  headerColumn: HeaderColumnIcon,
  tableDelete: TableDeleteIcon,
  undo: UndoIcon,
  redo: RedoIcon,
  readFormat: SpeakerIcon,
  help: KeyboardIcon,
  movePrev: MovePrevIcon,
  moveNext: MoveNextIcon,
  find: FindIcon,
};
