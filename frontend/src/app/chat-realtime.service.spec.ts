import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { of } from 'rxjs';
import { AuthService } from './auth.service';
import { ChatRealtimeService } from './chat-realtime.service';

const stomp = vi.hoisted(() => ({
  subscriptions: new Map<string, (frame: { body: string }) => void>(),
  beforeConnect: undefined as (() => Promise<void>) | undefined,
}));

vi.mock('@stomp/stompjs', () => ({
  Client: class {
    connected = true;
    constructor(private readonly config: { onConnect: () => void; beforeConnect: () => Promise<void> }) {
      stomp.beforeConnect = config.beforeConnect;
    }
    activate(): void { void this.config.beforeConnect().then(() => this.config.onConnect()); }
    subscribe(destination: string, handler: (frame: { body: string }) => void): void {
      stomp.subscriptions.set(destination, handler);
    }
    publish(): void {}
  },
}));

describe('ChatRealtimeService', () => {
  it('accepts live post and comment like notifications', async () => {
    const initialize = vi.fn(() => of({}));
    TestBed.configureTestingModule({
      providers: [{ provide: AuthService, useValue: { initialize } }],
    });
    stomp.subscriptions.clear();
    const service = TestBed.inject(ChatRealtimeService);
    const received = vi.fn();
    const onError = vi.fn();
    service.connect(onError, received, vi.fn(), vi.fn(), vi.fn(), vi.fn());
    await vi.waitFor(() => expect(stomp.subscriptions.has('/user/queue/notifications')).toBe(true));
    expect(initialize).toHaveBeenCalledOnce();
    await stomp.beforeConnect?.();
    expect(initialize).toHaveBeenCalledTimes(2);
    const deliver = stomp.subscriptions.get('/user/queue/notifications');
    expect(deliver).toBeDefined();
    for (const type of ['POST_LIKED', 'COMMENT_LIKED']) {
      const notification = {
        id: 1, type, user: { displayName: 'Bea' }, createdAt: '2026-01-01T00:00:00Z',
        read: false, friendRequestId: null, conversationId: null, messagePreview: null, postId: 42,
      };
      deliver?.({ body: JSON.stringify(notification) });
      expect(received).toHaveBeenCalledWith(notification);
    }
    expect(onError).not.toHaveBeenCalled();
  });
});
