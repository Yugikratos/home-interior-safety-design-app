import { describe, expect, it } from 'vitest';
import type { FurnitureItem, Room } from '../types';
import { clamp, clampFurniture, clampRect, hasMapping, overlapRatio, snapRectToGrid, snapValue } from '../utils/layout';

const room = (overrides: Partial<Room> = {}): Room => ({
  id: 1,
  name: 'Bedroom',
  type: 'Bedroom',
  length: 12,
  width: 10,
  furniture: [],
  ...overrides
}) as Room;

describe('clamp', () => {
  it('bounds values to the range', () => {
    expect(clamp(-5, 0, 100)).toBe(0);
    expect(clamp(150, 0, 100)).toBe(100);
    expect(clamp(42, 0, 100)).toBe(42);
  });
});

describe('hasMapping', () => {
  it('is true only when all four blueprint coordinates are set', () => {
    expect(hasMapping(room({ mapX: 0, mapY: 0, mapWidth: 20, mapHeight: 20 }))).toBe(true);
    expect(hasMapping(room({ mapX: 0, mapY: 0, mapWidth: 20 }))).toBe(false);
    expect(hasMapping(room())).toBe(false);
  });
});

describe('clampRect', () => {
  it('keeps a rectangle inside the container', () => {
    expect(clampRect({ x: 90, y: -10, width: 30, height: 20 }, 2)).toEqual({ x: 70, y: 0, width: 30, height: 20 });
  });

  it('enforces the minimum size', () => {
    expect(clampRect({ x: 10, y: 10, width: 0.5, height: 0 }, 2)).toEqual({ x: 10, y: 10, width: 2, height: 2 });
  });
});

describe('snapRectToGrid', () => {
  it('rounds every edge to the grid step', () => {
    expect(snapRectToGrid({ x: 11.2, y: 3.9, width: 21.3, height: 9.9 }, 2.5)).toEqual({ x: 10, y: 5, width: 22.5, height: 10 });
  });
});

describe('snapValue', () => {
  it('snaps to the closest target within the threshold', () => {
    expect(snapValue(49.2, [0, 50, 100], 1)).toBe(50);
    expect(snapValue(48.6, [48, 49], 1)).toBe(49);
  });

  it('leaves the value alone when no target is close enough', () => {
    expect(snapValue(45, [0, 50, 100], 1)).toBe(45);
  });
});

describe('overlapRatio', () => {
  const base = { x: 0, y: 0, width: 10, height: 10 };

  it('is 0 for separate rectangles', () => {
    expect(overlapRatio(base, { x: 20, y: 20, width: 10, height: 10 })).toBe(0);
  });

  it('measures the covered share of the first rectangle', () => {
    expect(overlapRatio(base, { x: 5, y: 0, width: 10, height: 10 })).toBeCloseTo(0.5);
    expect(overlapRatio(base, { x: -5, y: -5, width: 30, height: 30 })).toBe(1);
  });
});

describe('clampFurniture', () => {
  it('keeps furniture inside the room, enforces a minimum size and defaults rotation', () => {
    const item = { id: 7, type: 'Sofa', xPercent: 95, yPercent: 50, widthPercent: 2, heightPercent: 20 } as FurnitureItem;
    expect(clampFurniture(item, 6)).toEqual({
      id: 7,
      type: 'Sofa',
      xPercent: 94,
      yPercent: 50,
      widthPercent: 6,
      heightPercent: 20,
      rotationAngle: 0
    });
  });
});
