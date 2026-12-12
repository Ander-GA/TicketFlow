import { signal } from '@angular/core';
import { ListPage } from './list-page';

describe('ListPage', () => {
  it('limits visible rows and preserves every item through pagination', () => {
    const source = signal(Array.from({length:23},(_,i)=>i+1));
    const page = new ListPage(source);
    expect(page.visible()).toEqual([1,2,3,4,5,6,7,8,9,10]);
    page.go(2); expect(page.visible()[0]).toBe(11);
    page.go(3); expect(page.visible()).toEqual([21,22,23]);
    expect(page.pages()).toBe(3);
  });
  it('clamps the page when a state change removes records and resets on filter changes', () => {
    const source = signal([1,2,3,4,5]);
    const page = new ListPage(source,2);
    page.go(3); source.set([1,2,3]);
    expect(page.page()).toBe(2); expect(page.visible()).toEqual([3]);
    page.reset(); expect(page.visible()).toEqual([1,2]);
    source.set([]); expect(page.page()).toBe(1); expect(page.visible()).toEqual([]);
  });
});
