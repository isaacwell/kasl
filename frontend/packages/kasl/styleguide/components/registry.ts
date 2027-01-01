import type { ComponentType } from 'react';
import { AccordionDemo } from './AccordionDemo.tsx';
import { ButtonDemo } from './ButtonDemo.tsx';
import { ComboboxDemo } from './ComboboxDemo.tsx';
import { DialogDemo } from './DialogDemo.tsx';
import { ConfirmDialogDemo } from './ConfirmDialogDemo.tsx';
import { GridDemo } from './GridDemo.tsx';
import { TabsDemo } from './TabsDemo.tsx';
import { BreadcrumbDemo } from './BreadcrumbDemo.tsx';
import { AlertDemo } from './AlertDemo.tsx';
import { DisclosureDemo } from './DisclosureDemo.tsx';
import { TableDemo } from './TableDemo.tsx';
import { CheckboxGroupDemo } from './CheckboxGroupDemo.tsx';
import { ToggleButtonDemo } from './ToggleButtonDemo.tsx';
import { CarouselDemo } from './CarouselDemo.tsx';
import { ChatBubbleDemo } from './ChatBubbleDemo.tsx';
import { SpinbuttonDemo } from './SpinbuttonDemo.tsx';
import { DateFieldDemo } from './DateFieldDemo.tsx';
import { NumberFieldDemo } from './NumberFieldDemo.tsx';
import { SliderDemo } from './SliderDemo.tsx';
import { MeterDemo } from './MeterDemo.tsx';
import { MultiThumbSliderDemo } from './MultiThumbSliderDemo.tsx';
import { FeedDemo } from './FeedDemo.tsx';
import { ToolbarDemo } from './ToolbarDemo.tsx';
import { TreeViewDemo } from './TreeViewDemo.tsx';
import { TreegridDemo } from './TreegridDemo.tsx';
import { WindowSplitterDemo } from './WindowSplitterDemo.tsx';
import { ListboxDemo } from './ListboxDemo.tsx';
import { SelectDemo } from './SelectDemo.tsx';
import { MenuButtonDemo } from './MenuButtonDemo.tsx';
import { MenubarDemo } from './MenubarDemo.tsx';
import { TooltipDemo } from './TooltipDemo.tsx';
import { CharacterCountDemo } from './CharacterCountDemo.tsx';
import { ImageFilePreviewDemo } from './ImageFilePreviewDemo.tsx';
import { ReorderListDemo } from './ReorderListDemo.tsx';
import { SearchPickerDemo } from './SearchPickerDemo.tsx';
import { FieldHelpDemo } from './FieldHelpDemo.tsx';

export interface ComponentDemo {
  /** APG 패턴의 영어 이름을 줄인 id. E2E가 `[data-pattern="<id>"]`로 찾는다 */
  id: string;
  /** 구역 제목 (`<h2>`). 패턴의 한국어 이름 */
  title: string;
  Demo: ComponentType;
}

/*
 * 기본 UI 부품 목록 화면(관리자 `/components`, 공개 `/public.html`)에 보일 견본. 부품 하나에 항목 하나.
 * 새 견본은 그 부품이 속한 묶음의 줄 아래에 더한다 (`docs/adding-components.md` "견본").
 */
export const COMPONENT_DEMOS: readonly ComponentDemo[] = [
  // 바탕
  { id: 'button', title: '버튼', Demo: ButtonDemo },
  { id: 'accordion', title: '아코디언', Demo: AccordionDemo },
  { id: 'tabs', title: '탭', Demo: TabsDemo },
  { id: 'dialog', title: '대화상자', Demo: DialogDemo },
  { id: 'confirm-dialog', title: '확인 대화상자', Demo: ConfirmDialogDemo },
  // 선택과 떠 있는 요소
  { id: 'combobox', title: '콤보 상자', Demo: ComboboxDemo },
  { id: 'select', title: '선택 칸', Demo: SelectDemo },
  { id: 'listbox', title: '목록 상자', Demo: ListboxDemo },
  { id: 'search-picker', title: '찾아서 선택하는 칸', Demo: SearchPickerDemo },
  { id: 'reorder-list', title: '순서 변경', Demo: ReorderListDemo },
  { id: 'menu-button', title: '메뉴 버튼', Demo: MenuButtonDemo },
  { id: 'tooltip', title: '툴팁', Demo: TooltipDemo },
  { id: 'menubar', title: '메뉴 막대', Demo: MenubarDemo },

  // 입력과 표시
  { id: 'breadcrumb', title: '브레드크럼', Demo: BreadcrumbDemo },
  { id: 'alert', title: '알림', Demo: AlertDemo },
  { id: 'disclosure', title: '디스클로저', Demo: DisclosureDemo },
  { id: 'table', title: '표', Demo: TableDemo },
  { id: 'checkbox-group', title: '체크박스 묶음', Demo: CheckboxGroupDemo },
  { id: 'image-file-preview', title: '이미지 파일 미리보기', Demo: ImageFilePreviewDemo },
  { id: 'toggle-button', title: '토글 버튼', Demo: ToggleButtonDemo },
  { id: 'carousel', title: '캐러셀', Demo: CarouselDemo },
  { id: 'spinbutton', title: '스핀 버튼', Demo: SpinbuttonDemo },
  { id: 'slider', title: '슬라이더', Demo: SliderDemo },
  { id: 'meter', title: '게이지', Demo: MeterDemo },
  { id: 'slider-multi', title: '범위 슬라이더', Demo: MultiThumbSliderDemo },
  { id: 'feed', title: '피드', Demo: FeedDemo },

  // 구조와 탐색
  { id: 'toolbar', title: '도구 모음', Demo: ToolbarDemo },
  { id: 'tree-view', title: '트리 보기', Demo: TreeViewDemo },
  { id: 'grid', title: '그리드', Demo: GridDemo },
  { id: 'treegrid', title: '트리 그리드', Demo: TreegridDemo },
  { id: 'window-splitter', title: '분할 막대', Demo: WindowSplitterDemo },

  // 대화: APG 패턴은 아니고 목록에 모양을 입힌 것
  { id: 'chat-bubble', title: '대화 말풍선', Demo: ChatBubbleDemo },

  // 폼 부품: APG 패턴은 아니고 GOV.UK Design System의 Character count를 따른 입력 칸의 글자 수
  { id: 'character-count', title: '글자 수', Demo: CharacterCountDemo },
  // 폼 부품: 숫자만 받고 천 단위 쉼표를 넣는 칸
  { id: 'number-field', title: '수 입력란', Demo: NumberFieldDemo },
  // 폼 부품: 브라우저의 날짜 입력에 다 입력하지 않은 칸의 알림을 더한 칸
  { id: 'date-field', title: '날짜 입력란', Demo: DateFieldDemo },
  // 폼 부품: 레이블 옆 (?)와 [관련 법령]을 펼치는 자리
  { id: 'field-help', title: '칸의 도움말', Demo: FieldHelpDemo },
];
