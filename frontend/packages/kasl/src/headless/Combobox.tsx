import {
  type FocusEvent,
  type InputHTMLAttributes,
  type KeyboardEvent,
  type ReactNode,
  useCallback,
  useEffect,
  useId,
  useMemo,
  useRef,
  useState,
} from 'react';
import { useKaslT } from '../i18n/react.tsx';
import { useActiveDescendant } from './a11y/active-descendant.ts';
import { isComposingKey, matchesTypeahead, moveListIndex } from './a11y/keys.ts';
import { announce } from './a11y/live-region.tsx';
import { type ListOption, OptionList } from './a11y/options.tsx';
import { useAnchoredPosition, useDismiss } from './a11y/popup.ts';
import { useControllableState } from './state.ts';

export interface ComboboxClassNames {
  root?: string;
  label?: string;
  /** 입력란과 열기 버튼을 감싸는 상자. 떠 있는 목록은 이 상자 아래에 이 상자의 폭 이상으로 놓인다 */
  control?: string;
  input?: string;
  button?: string;
  listbox?: string;
  option?: string;
  indicator?: string;
}

/** 입력란에 그대로 넘기는 속성 (이름, 자리 표시 글, 필수, 오류·도움말 연결 등) */
export type ComboboxInputProps = Omit<
  InputHTMLAttributes<HTMLInputElement>,
  'id' | 'type' | 'role' | 'value' | 'defaultValue' | 'onChange' | 'onKeyDown' | 'onBlur'
>;

/** 결과 수를 알리기 전에 입력이 멈추기를 기다리는 시간(ms). 한 글자마다 읽히면 입력하는 글자를 듣지 못한다 */
export const COMBOBOX_ANNOUNCE_DELAY = 1000;

/** 기본 필터: 글자가 들어 있거나, 한글 첫소리(ㄱ, ㄴ…)로 시작이 맞는 선택지 */
export function defaultComboboxFilter(option: ListOption, input: string): boolean {
  const typed = input.trim().toLocaleLowerCase();
  if (typed === '') return true;
  return option.label.toLocaleLowerCase().includes(typed) || matchesTypeahead(option.label, typed);
}

export interface ComboboxProps {
  /** 보이는 레이블 (`<label>`로 그린다, KWCAG 7.3.2). 떠 있는 목록의 이름도 이것이다 */
  label: ReactNode;
  options: readonly ListOption[];
  /** 고른 선택지의 값. 글자를 고치면 null이 된다. 주면 밖에서 상태를 쥔다 */
  value?: string | null;
  defaultValue?: string | null;
  onChange?: (value: string | null) => void;
  /** 입력란의 글. 주면 밖에서 쥔다(서버에서 선택지를 찾을 때) */
  inputValue?: string;
  defaultInputValue?: string;
  onInputChange?: (text: string) => void;
  /**
   * 입력한 글로 선택지를 거르는 함수. 기본은 글자가 들어 있는 것(한글 첫소리 포함).
   * 서버가 이미 거른 선택지를 넘길 때는 false.
   */
  filter?: ((option: ListOption, input: string) => boolean) | false;
  /**
   * 목록이 뜨면 첫 선택지를 활성 항목으로 둘지(APG "자동 선택 있음"). 기본 false(자동 선택 없음: 화살표로 골라야 한다).
   * true면 Enter 한 번으로 첫 선택지를 고른다.
   */
  autoSelect?: boolean;
  /** 입력란의 id. 없으면 만든다 */
  id?: string;
  inputProps?: ComboboxInputProps;
  /** 열기 버튼 안에 그릴 것(아이콘). 주면 입력란 옆에 버튼을 둔다(Tab은 멈추지 않는다) */
  buttonContent?: ReactNode;
  /** 고른 선택지에 그릴 표시 (KWCAG 5.4.1) */
  indicator?: ReactNode;
  classNames?: ComboboxClassNames;
}

/**
 * 콤보 상자 (APG Combobox, "list autocomplete"): 글자를 치면 맞는 선택지가 목록으로 뜨고 그중에서 고른다.
 * 고르기만 하는 칸(글자를 치지 않는 칸)은 이것이 아니라 `SelectCombobox`(APG Select-Only Combobox)를 쓴다.
 *
 * - 초점은 늘 입력란에 있다. 목록의 활성 항목은 `aria-activedescendant`로 가리킨다.
 * - 포인터를 올린 선택지가 활성 항목이 된다. 그 상태에서 Enter를 누르면 그 선택지를 고른다.
 * - 키보드: 아래 화살표(목록을 열고 첫 선택지로, 열려 있으면 다음), 위 화살표(열고 마지막으로, 열려 있으면 이전, 끝에서 이어짐),
 *   Alt+아래(활성 항목 없이 열기), Alt+위(활성 항목을 고르고 닫기), Enter(활성 항목을 고르고 닫기. 활성 항목이 없으면 폼 제출 등 기본 동작),
 *   Esc(목록을 닫는다. 닫혀 있으면 입력란을 비운다), 좌·우 화살표·Home·End(활성 항목에서 입력란으로 돌아와 커서를 옮긴다).
 *   한글 입력기가 조합하는 동안의 키는 가로채지 않는다.
 * - 고르는 것은 입력란의 값만 바꾼다. **고르는 것만으로 페이지를 옮기지 않는다**: 옮겨야 하면 [이동]·[검색] 버튼을 따로 둔다 (KWCAG 7.2.1).
 * - 결과 수는 입력이 멈추고 1초 뒤 알림 영역으로 한 번 읽힌다(같은 수면 다시 읽지 않는다).
 * - 목록은 `position: fixed`로 입력란 아래에 놓이고(자리가 없으면 위), 바깥을 누르거나 초점이 떠나면 닫힌다.
 *   밖에서 입력란의 글을 바꾸면(태그를 붙이고 비우는 경우 등) 닫힌다: 친 글자가 없는데 목록이 떠서 아래의 버튼을 가리지 않게 한다.
 *
 * 사람 확인(국내 화면 낭독기): 레이블과 "콤보 상자"·펼침 상태가 읽히는지, 화살표로 옮길 때 선택지 이름이 읽히는지
 * (가상 초점이라 읽지 않는 낭독기가 있다), 결과 수 알림이 입력을 방해하지 않는지, 고른 뒤 입력란 값이 읽히는지.
 */
export function Combobox({
  label,
  options,
  value,
  defaultValue = null,
  onChange,
  inputValue,
  defaultInputValue,
  onInputChange,
  filter = defaultComboboxFilter,
  autoSelect = false,
  id,
  inputProps = {},
  buttonContent,
  indicator,
  classNames = {},
}: ComboboxProps) {
  const t = useKaslT();
  const baseId = useId();
  const inputId = id ?? `${baseId}-input`;
  const labelId = `${baseId}-label`;
  const listId = `${baseId}-listbox`;
  const [selected, setSelected] = useControllableState(value, defaultValue, onChange);
  const [text, setText] = useControllableState(
    inputValue,
    defaultInputValue ?? options.find((option) => option.value === defaultValue)?.label ?? '',
    onInputChange,
  );
  const [open, setOpen] = useState(false);
  const rootRef = useRef<HTMLDivElement>(null);
  const controlRef = useRef<HTMLDivElement>(null);
  const inputRef = useRef<HTMLInputElement>(null);
  const listRef = useRef<HTMLDivElement>(null);

  const selectedLabel = options.find((option) => option.value === selected)?.label;
  const filtered = useMemo(() => {
    // 고른 선택지의 이름이 그대로 있으면 다른 선택지도 보이게 모두 보인다
    if (filter === false || text === '' || text === selectedLabel) return options;
    return options.filter((option) => filter(option, text));
  }, [filter, options, selectedLabel, text]);
  const expanded = open && filtered.length > 0;
  const active = useActiveDescendant({ count: filtered.length, loop: true });
  const { activeIndex, setActiveIndex } = active;
  const position = useAnchoredPosition(controlRef, listRef, { open: expanded, matchWidth: true });

  const close = useCallback(() => {
    setOpen(false);
    setActiveIndex(-1);
  }, [setActiveIndex]);
  const dismissRefs = useMemo(() => [rootRef], []);
  useDismiss(dismissRefs, { enabled: expanded, onDismiss: close });

  // 입력란에서 친 글과 다른 글이 밖에서 들어오면 목록을 닫는다(밖에서 쥔 `inputValue`를 비우거나 바꾼 경우)
  const typedText = useRef(text);
  useEffect(() => {
    if (text === typedText.current) return;
    typedText.current = text;
    close();
  }, [text, close]);

  // 결과 수 알림: 입력이 멈춘 뒤 한 번, 바뀐 경우에만 (WCAG 4.1.3. 매 글자 읽히면 입력을 방해한다)
  const typedRef = useRef(false);
  const lastAnnounced = useRef('');
  useEffect(() => {
    if (!typedRef.current || !open) return undefined;
    const timer = setTimeout(() => {
      typedRef.current = false;
      const message =
        filtered.length === 0
          ? t('kasl.combobox.noResults')
          : t('kasl.combobox.results', { count: filtered.length });
      if (message === lastAnnounced.current) return;
      lastAnnounced.current = message;
      announce(message);
    }, COMBOBOX_ANNOUNCE_DELAY);
    return () => {
      clearTimeout(timer);
    };
  }, [filtered.length, open, t, text]);

  const accept = (index: number) => {
    const option = filtered[index];
    if (option === undefined || option.disabled === true) return;
    setText(option.label);
    if (option.value !== selected) setSelected(option.value);
    lastAnnounced.current = '';
    close();
  };

  const openAt = (index: number) => {
    setOpen(true);
    setActiveIndex(index);
  };

  const onKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
    if (isComposingKey(event)) return;
    const count = filtered.length;
    switch (event.key) {
      case 'ArrowDown':
        event.preventDefault();
        if (event.altKey) openAt(-1);
        else if (!expanded) openAt(count > 0 ? 0 : -1);
        else setActiveIndex(moveListIndex(activeIndex, 'next', { count, loop: true }));
        return;
      case 'ArrowUp':
        event.preventDefault();
        if (event.altKey) {
          if (expanded && activeIndex >= 0) accept(activeIndex);
          else close();
        } else if (!expanded) openAt(count - 1);
        else setActiveIndex(moveListIndex(activeIndex, 'previous', { count, loop: true }));
        return;
      case 'Enter':
        if (expanded && activeIndex >= 0) {
          event.preventDefault();
          accept(activeIndex);
        }
        return;
      case 'Escape':
        // 목록이 열려 있으면 `useDismiss`가 먼저 받아 닫는다. 닫힌 상태에서는 입력란을 비운다(APG)
        if (!expanded && text !== '') {
          event.preventDefault();
          event.stopPropagation();
          setText('');
          if (selected !== null) setSelected(null);
        }
        return;
      case 'ArrowLeft':
      case 'ArrowRight':
      case 'Home':
      case 'End':
        // 가상 초점을 입력란으로 돌린다. 커서 이동은 브라우저에 맡긴다
        if (activeIndex >= 0) setActiveIndex(-1);
        return;
      default:
    }
  };

  const onBlur = (event: FocusEvent<HTMLInputElement>) => {
    if (!(event.relatedTarget instanceof Node && rootRef.current?.contains(event.relatedTarget))) {
      close();
    }
  };

  return (
    <div ref={rootRef} className={classNames.root}>
      <label id={labelId} htmlFor={inputId} className={classNames.label}>
        {label}
      </label>
      <div ref={controlRef} className={classNames.control}>
        <input
          autoComplete="off"
          {...inputProps}
          ref={inputRef}
          id={inputId}
          type="text"
          role="combobox"
          aria-autocomplete="list"
          aria-expanded={expanded}
          aria-controls={listId}
          aria-activedescendant={expanded ? active.activeId : undefined}
          value={text}
          className={classNames.input}
          onChange={(event) => {
            const next = event.target.value;
            typedText.current = next;
            setText(next);
            if (selected !== null && next !== selectedLabel) setSelected(null);
            typedRef.current = true;
            setOpen(next !== '' || filter === false);
            setActiveIndex(autoSelect ? 0 : -1);
          }}
          onKeyDown={onKeyDown}
          onBlur={onBlur}
        />
        {buttonContent !== undefined && (
          <button
            type="button"
            tabIndex={-1}
            aria-label={t('kasl.combobox.showOptions')}
            aria-expanded={expanded}
            aria-controls={listId}
            className={classNames.button}
            onMouseDown={(event) => {
              // 초점을 입력란에 남긴다
              event.preventDefault();
            }}
            onClick={() => {
              if (expanded) close();
              else openAt(-1);
              inputRef.current?.focus();
            }}
          >
            {buttonContent}
          </button>
        )}
      </div>
      <div
        ref={listRef}
        id={listId}
        role="listbox"
        aria-labelledby={labelId}
        hidden={!expanded}
        style={position.style}
        data-side={position.side}
        className={classNames.listbox}
      >
        <OptionList
          options={filtered}
          idOf={active.idOf}
          activeIndex={activeIndex}
          showActive={expanded}
          multiple={false}
          isSelected={(option) => option.value === selected}
          indicator={indicator}
          classNames={{
            ...(classNames.option === undefined ? {} : { option: classNames.option }),
            ...(classNames.indicator === undefined ? {} : { indicator: classNames.indicator }),
          }}
          onPick={(index) => {
            accept(index);
            inputRef.current?.focus();
          }}
          onPoint={(index) => {
            setActiveIndex(index, { scroll: false });
          }}
        />
      </div>
    </div>
  );
}
