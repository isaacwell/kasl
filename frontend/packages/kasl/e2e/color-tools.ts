import type { Locator, Page } from '@playwright/test';

/*
 * 그려진 색을 재는 페이지 안 도우미 (활성 표시 `active-marker.spec.ts`, 입력란·버튼 모양 `control-shape.spec.ts`).
 */

/** 그려진 표시 하나: 세로 막대(::before)의 굵기·색과 그 항목의 바탕 */
export interface Mark {
  name: string;
  barWidth: number;
  /** 막대 색(계산값) */
  barColor: string;
  /** 막대와 맞닿은 바탕(항목 바탕, 투명하면 그 뒤) 사이의 대비 */
  barContrast: number;
}

/**
 * 페이지 안에서 쓰는 도우미를 심는다. 색은 캔버스에 칠해 sRGB로 읽는다(oklch·light-dark()·color-mix()도 같은 방법으로 읽힌다).
 * 투명한 바탕은 조상의 바탕까지 거슬러 올라간다.
 */
export async function installColorTools(page: Page): Promise<void> {
  await page.evaluate(() => {
    const canvas = document.createElement('canvas');
    canvas.width = 1;
    canvas.height = 1;
    const context = canvas.getContext('2d', { willReadFrequently: true });
    if (context === null) throw new Error('canvas');
    const rgba = (color: string): [number, number, number, number] => {
      context.clearRect(0, 0, 1, 1);
      context.fillStyle = '#000';
      context.fillStyle = color;
      context.fillRect(0, 0, 1, 1);
      const [r = 0, g = 0, b = 0, a = 0] = context.getImageData(0, 0, 1, 1).data;
      return [r, g, b, a / 255];
    };
    const background = (element: Element | null): [number, number, number] => {
      for (let node = element; node !== null; node = node.parentElement) {
        const [r, g, b, a] = rgba(getComputedStyle(node).backgroundColor);
        if (a > 0.99) return [r, g, b];
      }
      return [255, 255, 255];
    };
    const luminance = ([r, g, b]: [number, number, number]) => {
      const channel = (value: number) => {
        const c = value / 255;
        return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
      };
      return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b);
    };
    const contrast = (a: [number, number, number], b: [number, number, number]) => {
      const [high, low] = [luminance(a), luminance(b)].sort((x, y) => y - x) as [number, number];
      return (high + 0.05) / (low + 0.05);
    };
    /** ::before가 그려지는지 (규칙이 없는 의사 요소도 display는 inline으로 읽히므로 content를 함께 본다) */
    const drawsBar = (element: Element) => {
      const bar = getComputedStyle(element, '::before');
      return bar.display !== 'none' && bar.content !== 'none' && bar.content !== 'normal';
    };
    const tools = {
      drawsBar,
      /** 막대(::before)가 그려진 항목들 */
      marks(container: Element) {
        return [
          ...container.querySelectorAll(
            '[role="option"], [role^="menuitem"], [role="treeitem"] > div:not([role])',
          ),
        ]
          .filter((element) => drawsBar(element))
          .map((element) => {
            const bar = getComputedStyle(element, '::before');
            const [r, g, b] = rgba(bar.borderInlineStartColor);
            return {
              name: element.textContent.trim(),
              barWidth: Number.parseFloat(bar.borderInlineStartWidth),
              barColor: bar.borderInlineStartColor,
              barContrast: contrast([r, g, b], background(element)),
            };
          });
      },
      /** 선 색과 바탕의 대비 */
      lineContrast(line: string, element: Element) {
        const [r, g, b] = rgba(line);
        return contrast([r, g, b], background(element));
      },
      /** 시스템 색 이름의 계산값 */
      systemColors(names: string[]) {
        return names.map((name) => {
          const probe = document.createElement('i');
          probe.style.color = name;
          document.body.append(probe);
          const value = getComputedStyle(probe).color;
          probe.remove();
          return value;
        });
      },
      /**
       * 반투명할 수 있는 색(체크박스 둘레의 마우스 판 등)을 요소 뒤의 바탕(부모부터 거슬러 올라간 불투명한 바탕) 위에
       * 겹쳐 칠했을 때, 그려진 색과 그 바탕 사이의 대비
       */
      layeredContrast(color: string, element: Element) {
        const base = background(element.parentElement);
        context.clearRect(0, 0, 1, 1);
        context.fillStyle = `rgb(${base.join(' ')})`;
        context.fillRect(0, 0, 1, 1);
        context.fillStyle = color;
        context.fillRect(0, 0, 1, 1);
        const [r = 0, g = 0, b = 0] = context.getImageData(0, 0, 1, 1).data;
        return contrast([r, g, b], base);
      },
      /** 바탕이 칠해졌는지(투명하지 않은지) */
      painted(element: Element) {
        return rgba(getComputedStyle(element).backgroundColor)[3] > 0;
      },
      /**
       * 반투명 겹침 바탕(`kasl-overlay-fill`·`kasl-hover-mark`)까지 더해 그려진 바탕. 겹침 색은 요소의 `--kasl-overlay`를
       * 자식 탐침의 바탕으로 풀어 읽고, 그 아래 불투명한 바탕 위에 캔버스로 겹쳐 칠한다.
       * 돌려주는 값: 겹침이 있는지, 그려진 바탕과 `container`의 바탕 사이의 대비, 글자와 그려진 바탕의 대비
       */
      overlay(element: Element, container: Element) {
        const base = background(element);
        const layered = getComputedStyle(element).backgroundImage !== 'none';
        let drawn = base;
        if (layered) {
          const probe = document.createElement('i');
          probe.style.backgroundColor = 'var(--kasl-overlay)';
          element.append(probe);
          const overlayColor = getComputedStyle(probe).backgroundColor;
          probe.remove();
          context.clearRect(0, 0, 1, 1);
          context.fillStyle = `rgb(${base.join(' ')})`;
          context.fillRect(0, 0, 1, 1);
          context.fillStyle = overlayColor;
          context.fillRect(0, 0, 1, 1);
          const [r = 0, g = 0, b = 0] = context.getImageData(0, 0, 1, 1).data;
          drawn = [r, g, b];
        }
        const [tr, tg, tb] = rgba(getComputedStyle(element).color);
        return {
          layered,
          againstContainer: contrast(drawn, background(container)),
          text: contrast([tr, tg, tb], drawn),
        };
      },
    };
    Object.assign(window, { kaslColorTools: tools });
  });
}

export interface ColorTools {
  drawsBar: (element: Element) => boolean;
  marks: (container: Element) => Mark[];
  lineContrast: (line: string, element: Element) => number;
  systemColors: (names: string[]) => string[];
  layeredContrast: (color: string, element: Element) => number;
  painted: (element: Element) => boolean;
  overlay: (
    element: Element,
    container: Element,
  ) => { layered: boolean; againstContainer: number; text: number };
}

/** 선 색과 그 요소의 바탕(투명하면 조상의 바탕) 사이의 대비 */
export async function lineContrast(locator: Locator, line: string): Promise<number> {
  return locator.evaluate(
    (element, color) =>
      (window as unknown as { kaslColorTools: ColorTools }).kaslColorTools.lineContrast(
        color,
        element,
      ),
    line,
  );
}
