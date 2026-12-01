import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { ChatMessage } from '../social.models';
import { ChatMessageComponent } from './chat-message.component';

describe('ChatMessageComponent reply gestures', () => {
  const message: ChatMessage = {
    id: 1, conversationId: 2, senderUsername: 'friend', content: 'Cześć',
    sentAt: '2026-01-01T00:00:00Z', displayedAt: null, reactions: [],
    imageUrl: null, audioUrl: null, readBy: [],
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({ imports: [ChatMessageComponent] }).compileComponents();
  });

  function pointer(target: Element, type: string, x: number, y: number, options?: { pointerType?: string; id?: number }): void {
    const event = new MouseEvent(type, { bubbles: true, cancelable: true, clientX: x, clientY: y });
    Object.defineProperties(event, {
      pointerType: { value: options?.pointerType ?? 'touch' },
      pointerId: { value: options?.id ?? 1 },
      isPrimary: { value: true },
    });
    target.dispatchEvent(event);
  }

  it('replies to an incoming message only after a sufficient right swipe', () => {
    const fixture = TestBed.createComponent(ChatMessageComponent);
    fixture.componentRef.setInput('message', message);
    fixture.componentRef.setInput('senderDisplayName', 'Znajomy');
    fixture.componentRef.setInput('showActions', true);
    const reply = vi.fn();
    const toggle = vi.fn();
    fixture.componentInstance.replyRequested.subscribe(reply);
    fixture.componentInstance.metaToggled.subscribe(toggle);
    fixture.detectChanges();
    const bubble = fixture.nativeElement.querySelector('.message-bubble') as HTMLElement;
    expect(fixture.nativeElement.querySelector('.message-reply-toggle')).toBeNull();

    pointer(bubble, 'pointerdown', 10, 20);
    pointer(bubble, 'pointermove', 80, 22);
    fixture.detectChanges();
    expect(fixture.componentInstance.swipeReady()).toBe(true);
    expect(bubble.style.transform).toBe('translateX(70px)');
    pointer(bubble, 'pointerup', 80, 22);
    bubble.dispatchEvent(new MouseEvent('click', { bubbles: true, detail: 1 }));
    fixture.detectChanges();
    expect(reply).toHaveBeenCalledTimes(1);
    expect(toggle).not.toHaveBeenCalled();
    expect(bubble.style.transform).toBe('translateX(0px)');
  });

  it('requires a left swipe for own messages and ignores vertical, short, cancelled and disabled gestures', () => {
    const fixture = TestBed.createComponent(ChatMessageComponent);
    fixture.componentRef.setInput('message', message);
    fixture.componentRef.setInput('senderDisplayName', 'Ja');
    fixture.componentRef.setInput('mine', true);
    const reply = vi.fn();
    fixture.componentInstance.replyRequested.subscribe(reply);
    fixture.detectChanges();
    const bubble = fixture.nativeElement.querySelector('.message-bubble') as HTMLElement;

    for (const [x, y, end] of [[180, 20, 'pointerup'], [70, 120, 'pointerup'],
      [75, 20, 'pointerup'], [30, 20, 'pointercancel']] as const) {
      pointer(bubble, 'pointerdown', 100, 20);
      pointer(bubble, 'pointermove', x, y);
      pointer(bubble, end, x, y);
    }
    expect(reply).not.toHaveBeenCalled();
    pointer(bubble, 'pointerdown', 100, 20);
    pointer(bubble, 'pointermove', 30, 20);
    expect(fixture.componentInstance.swipeOffset()).toBe(-70);
    pointer(bubble, 'pointerup', 30, 20);
    expect(reply).toHaveBeenCalledTimes(1);
    fixture.componentRef.setInput('replyDisabled', true);
    fixture.detectChanges();
    pointer(bubble, 'pointerdown', 100, 20);
    pointer(bubble, 'pointermove', 20, 20);
    pointer(bubble, 'pointerup', 20, 20);
    expect(reply).toHaveBeenCalledTimes(1);
  });

  it('accepts a 44px inward swipe but not a shorter one', () => {
    const fixture = TestBed.createComponent(ChatMessageComponent);
    fixture.componentRef.setInput('message', message);
    fixture.componentRef.setInput('senderDisplayName', 'Znajomy');
    const reply = vi.fn();
    fixture.componentInstance.replyRequested.subscribe(reply);
    fixture.detectChanges();
    const bubble = fixture.nativeElement.querySelector('.message-bubble') as HTMLElement;

    pointer(bubble, 'pointerdown', 20, 20);
    pointer(bubble, 'pointermove', 63, 24);
    pointer(bubble, 'pointerup', 63, 24);
    expect(reply).not.toHaveBeenCalled();
    pointer(bubble, 'pointerdown', 20, 20);
    pointer(bubble, 'pointermove', 64, 24);
    pointer(bubble, 'pointerup', 64, 24);
    expect(reply).toHaveBeenCalledTimes(1);
  });

  it('keeps an accessible reply action outside the bubble and does not swipe native audio controls', () => {
    const fixture = TestBed.createComponent(ChatMessageComponent);
    fixture.componentRef.setInput('message', { ...message, audioUrl: '/audio' });
    fixture.componentRef.setInput('senderDisplayName', 'Znajomy');
    fixture.componentRef.setInput('expanded', true);
    fixture.componentRef.setInput('showActions', true);
    const reply = vi.fn();
    fixture.componentInstance.replyRequested.subscribe(reply);
    fixture.detectChanges();
    const bubble = fixture.nativeElement.querySelector('.message-bubble') as HTMLElement;
    const audio = bubble.querySelector('audio')!;
    const button = fixture.nativeElement.querySelector('.message-reply-toggle') as HTMLButtonElement;
    expect(bubble.contains(button)).toBe(false);
    pointer(audio, 'pointerdown', 10, 20);
    pointer(audio, 'pointermove', 80, 20);
    pointer(audio, 'pointerup', 80, 20);
    expect(reply).not.toHaveBeenCalled();
    button.click();
    expect(reply).toHaveBeenCalledTimes(1);
    fixture.componentRef.setInput('message', { ...message, scratchCovered: true });
    fixture.componentRef.setInput('expanded', false);
    fixture.componentRef.setInput('showActions', false);
    fixture.detectChanges();
    const canvas = fixture.nativeElement.querySelector('.scratch-canvas') as HTMLCanvasElement;
    canvas.setPointerCapture = vi.fn();
    pointer(canvas, 'pointerdown', 10, 20);
    pointer(canvas, 'pointermove', 80, 20);
    pointer(canvas, 'pointerup', 80, 20);
    expect(reply).toHaveBeenCalledTimes(1);
    (fixture.nativeElement.querySelector('.message-reply-toggle') as HTMLButtonElement).click();
    expect(reply).toHaveBeenCalledTimes(2);
  });
});
