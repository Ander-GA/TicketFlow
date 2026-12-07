import { TestBed } from '@angular/core/testing';
import { Feedback, feedbackSignal } from './feedback';
describe('Feedback', () => {
  it('keeps a local error and makes it visible globally without duplicating the same error', () => {
    const s = TestBed.runInInjectionContext(() => feedbackSignal<string|null>(null,'error'));
    const feedback = TestBed.inject(Feedback);
    s.set('Fecha incorrecta'); s.set('Fecha incorrecta');
    expect(s()).toBe('Fecha incorrecta');
    expect(feedback.notices().map(x=>x.text)).toEqual(['Fecha incorrecta']);
    feedback.dismiss(feedback.notices()[0].id);
    expect(feedback.notices()).toEqual([]);
    expect(s()).toBe('Fecha incorrecta');
  });
});
