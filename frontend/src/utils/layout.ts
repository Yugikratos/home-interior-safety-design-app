import type { FurnitureItem, Room } from '../types';

/** A rectangle in percent of its container (blueprint image or room). */
export type Rect = { x: number; y: number; width: number; height: number };

export function clamp(value: number, min: number, max: number) {
  return Math.min(max, Math.max(min, value));
}

export function hasMapping(room: Room) {
  return room.mapX != null && room.mapY != null && room.mapWidth != null && room.mapHeight != null;
}

/** Keeps a rectangle at least `minSize` big and fully inside the 0-100 container. */
export function clampRect(rect: Rect, minSize: number): Rect {
  const width = clamp(rect.width, minSize, 100);
  const height = clamp(rect.height, minSize, 100);
  return {
    x: clamp(rect.x, 0, 100 - width),
    y: clamp(rect.y, 0, 100 - height),
    width,
    height
  };
}

/** Rounds every coordinate of a rectangle to the nearest multiple of `step`. */
export function snapRectToGrid(rect: Rect, step: number): Rect {
  return {
    x: Math.round(rect.x / step) * step,
    y: Math.round(rect.y / step) * step,
    width: Math.round(rect.width / step) * step,
    height: Math.round(rect.height / step) * step
  };
}

/** Returns the closest target within `threshold`, or the original value if none is close enough. */
export function snapValue(value: number, targets: number[], threshold: number) {
  let best = value;
  let bestDelta = threshold;
  targets.forEach((target) => {
    const delta = Math.abs(value - target);
    if (delta <= bestDelta) {
      best = target;
      bestDelta = delta;
    }
  });
  return best;
}

/** Fraction of `rect`'s own area that is covered by `other` (0 when they do not touch). */
export function overlapRatio(rect: Rect, other: Rect) {
  const overlapWidth = Math.max(0, Math.min(rect.x + rect.width, other.x + other.width) - Math.max(rect.x, other.x));
  const overlapHeight = Math.max(0, Math.min(rect.y + rect.height, other.y + other.height) - Math.max(rect.y, other.y));
  const rectArea = Math.max(rect.width * rect.height, 1);
  return (overlapWidth * overlapHeight) / rectArea;
}

/** Keeps a furniture item at least `minSize` big and inside its room; defaults rotation to 0. */
export function clampFurniture(item: FurnitureItem, minSize: number): FurnitureItem {
  const widthPercent = clamp(item.widthPercent, minSize, 100);
  const heightPercent = clamp(item.heightPercent, minSize, 100);
  return {
    ...item,
    xPercent: clamp(item.xPercent, 0, 100 - widthPercent),
    yPercent: clamp(item.yPercent, 0, 100 - heightPercent),
    widthPercent,
    heightPercent,
    rotationAngle: item.rotationAngle ?? 0
  };
}
