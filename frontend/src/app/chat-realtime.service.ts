import { inject, Injectable, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AuthService } from './auth.service';
import type { Client, IMessage } from '@stomp/stompjs';
import {
  AppNotification,
  ChatMessage,
  ChatTypingStatus,
  MessageReader,
  MessageReaction,
  PresenceUpdate,
  GroupChangeEvent,
  GroupCardEvent,
} from './social.models';

function readGroupChangeEvent(frame: IMessage): GroupChangeEvent | null {
  try {
    const parsed: unknown = JSON.parse(frame.body);
    if (!parsed || typeof parsed !== 'object') {
      return null;
    }
    const event = parsed as Record<string, unknown>;
    const proposal = event['proposal'];
    return proposal &&
      typeof proposal === 'object' &&
      typeof event['conversationId'] === 'number' &&
      typeof (proposal as Record<string, unknown>)['id'] === 'number'
      ? (parsed as GroupChangeEvent)
      : null;
  } catch {
    return null;
  }
}

function isMessageReaction(value: unknown): value is MessageReaction {
  if (!value || typeof value !== 'object') {
    return false;
  }
  const reaction = value as Record<string, unknown>;
  return (
    typeof reaction['emoji'] === 'string' &&
    Array.isArray(reaction['usernames']) &&
    reaction['usernames'].every((username) => typeof username === 'string')
  );
}

function isMessageReader(value: unknown): value is MessageReader {
  if (!value || typeof value !== 'object') {
    return false;
  }
  const reader = value as Record<string, unknown>;
  return (
    typeof reader['username'] === 'string' &&
    typeof reader['displayName'] === 'string' &&
    typeof reader['readAt'] === 'string'
  );
}

function isChatMessage(value: unknown): value is ChatMessage {
  if (!value || typeof value !== 'object') {
    return false;
  }
  const message = value as Record<string, unknown>;
  const reply = message['replyTo'];
  return (
    typeof message['id'] === 'number' &&
    typeof message['conversationId'] === 'number' &&
    (message['senderUsername'] === null || typeof message['senderUsername'] === 'string') &&
    typeof message['content'] === 'string' &&
    typeof message['sentAt'] === 'string' &&
    (message['displayedAt'] === null || typeof message['displayedAt'] === 'string') &&
    (message['imageUrl'] === undefined ||
      message['imageUrl'] === null ||
      typeof message['imageUrl'] === 'string') &&
    (message['audioUrl'] === undefined ||
      message['audioUrl'] === null ||
      typeof message['audioUrl'] === 'string') &&
    (reply === undefined || reply === null ||
      (typeof reply === 'object' &&
        typeof (reply as Record<string, unknown>)['id'] === 'number' &&
        (typeof (reply as Record<string, unknown>)['senderUsername'] === 'string' ||
          (reply as Record<string, unknown>)['senderUsername'] === null) &&
        typeof (reply as Record<string, unknown>)['preview'] === 'string')) &&
    Array.isArray(message['reactions']) &&
    message['reactions'].every(isMessageReaction) &&
    Array.isArray(message['readBy']) &&
    message['readBy'].every(isMessageReader)
  );
}

function readMessage(frame: IMessage): ChatMessage | null {
  try {
    const parsed: unknown = JSON.parse(frame.body);
    return isChatMessage(parsed) ? parsed : null;
  } catch {
    return null;
  }
}

function readTypingStatus(frame: IMessage): ChatTypingStatus | null {
  try {
    const parsed: unknown = JSON.parse(frame.body);
    if (!parsed || typeof parsed !== 'object') {
      return null;
    }
    const status = parsed as Record<string, unknown>;
    return typeof status['conversationId'] === 'number' &&
      typeof status['username'] === 'string' &&
      typeof status['typing'] === 'boolean'
      ? {
          conversationId: status['conversationId'],
          username: status['username'],
          typing: status['typing'],
        }
      : null;
  } catch {
    return null;
  }
}

function readPresenceUpdate(frame: IMessage): PresenceUpdate | null {
  try {
    const parsed: unknown = JSON.parse(frame.body);
    if (!parsed || typeof parsed !== 'object') {
      return null;
    }
    const update = parsed as Record<string, unknown>;
    return typeof update['username'] === 'string' && typeof update['online'] === 'boolean'
      ? { username: update['username'], online: update['online'] }
      : null;
  } catch {
    return null;
  }
}

function isAppNotification(value: unknown): value is AppNotification {
  if (!value || typeof value !== 'object') {
    return false;
  }
  const notification = value as Record<string, unknown>;
  const user = notification['user'];
  return (
    typeof notification['id'] === 'number' &&
    (notification['type'] === 'NEW_USER_JOINED' ||
      notification['type'] === 'FRIEND_REQUEST' ||
      notification['type'] === 'NEW_MESSAGE' ||
      notification['type'] === 'NEW_POST' ||
      notification['type'] === 'NEW_COMMENT' ||
      notification['type'] === 'POST_LIKED' ||
      notification['type'] === 'COMMENT_LIKED' ||
      notification['type'] === 'CROWN_TRANSFERRED' ||
      notification['type'] === 'EVENT_INVITATION') &&
    typeof notification['createdAt'] === 'string' &&
    typeof notification['read'] === 'boolean' &&
    !!user &&
    typeof user === 'object' &&
    typeof (user as Record<string, unknown>)['displayName'] === 'string' &&
    (notification['friendRequestId'] === null ||
      typeof notification['friendRequestId'] === 'number') &&
    (notification['conversationId'] === null ||
      typeof notification['conversationId'] === 'number') &&
    (notification['messagePreview'] === null || typeof notification['messagePreview'] === 'string') &&
    (notification['messageId'] === undefined ||
      notification['messageId'] === null ||
      typeof notification['messageId'] === 'number') &&
    (notification['postId'] === undefined ||
      notification['postId'] === null ||
      typeof notification['postId'] === 'number') &&
    (notification['eventId'] === undefined ||
      notification['eventId'] === null ||
      typeof notification['eventId'] === 'number')
  );
}

@Injectable({ providedIn: 'root' })
export class ChatRealtimeService {
  private readonly auth = inject(AuthService);
  readonly messages = signal<ChatMessage[]>([]);
  readonly typingStatuses = signal<ChatTypingStatus[]>([]);
  readonly connectionState = signal<'disconnected' | 'connecting' | 'connected'>('disconnected');
  readonly groupSettingsEvent = signal<GroupChangeEvent | null>(null);
  readonly groupCardEvents = signal<GroupCardEvent[]>([]);
  readonly blockedMessages = signal<{ conversationId: number; content: string; replyToId?: number }[]>([]);
  private client?: Client;
  private connectionPromise?: Promise<void>;
  private activeConversationId: number | null = null;
  private activeConversationPublished = false;
  private readonly typingTimers = new Map<string, ReturnType<typeof setTimeout>>();
  private readonly outgoingTypingConversations = new Set<number>();
  private readonly outgoingTypingLastSentAt = new Map<number, number>();

  connect(
    onError: (message: string) => void,
    onNotification: (notification: AppNotification) => void,
    onConnected: () => void,
    onMessage: (message: ChatMessage) => void,
    onPresence: (update: PresenceUpdate) => void,
    onNotificationRemovals: (ids: number[]) => void,
  ): void {
    if (this.client?.active || this.connectionPromise) {
      return;
    }
    this.connectionState.set('connecting');
    this.connectionPromise = this.startClient(
      onError,
      onNotification,
      onConnected,
      onMessage,
      onPresence,
      onNotificationRemovals,
    ).finally(() => {
      this.connectionPromise = undefined;
    });
  }

  private async startClient(
    onError: (message: string) => void,
    onNotification: (notification: AppNotification) => void,
    onConnected: () => void,
    onMessage: (message: ChatMessage) => void,
    onPresence: (update: PresenceUpdate) => void,
    onNotificationRemovals: (ids: number[]) => void,
  ): Promise<void> {
    try {
      const { Client: StompClient } = await import('@stomp/stompjs');
      const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
      this.client = new StompClient({
        brokerURL: `${protocol}//${window.location.host}/ws`,
        reconnectDelay: 3000,
        heartbeatIncoming: 10000,
        heartbeatOutgoing: 10000,
        beforeConnect: async () => {
          try {
            await firstValueFrom(this.auth.initialize());
          } catch {
            onError('Nie udało się sprawdzić sesji przed połączeniem z czatem.');
          }
        },
        onConnect: () => {
          this.connectionState.set('connected');
          this.activeConversationPublished = false;
          onConnected();
          this.client?.subscribe('/user/queue/messages', (frame) => {
            const message = readMessage(frame);
            if (message) {
              this.messages.update((messages) => {
                const index = messages.findIndex((existing) => existing.id === message.id);
                return index === -1
                  ? [...messages, message]
                  : messages.map((existing) => (existing.id === message.id ? message : existing));
              });
              onMessage(message);
            }
          });
          this.client?.subscribe('/user/queue/errors', (frame) => {
            try {
              const body: unknown = JSON.parse(frame.body);
              if (
                body &&
                typeof body === 'object' &&
                'message' in body &&
                typeof body.message === 'string'
              ) {
                onError(body.message);
                if ('conversationId' in body && typeof body.conversationId === 'number' &&
                    'unsentContent' in body && typeof body.unsentContent === 'string') {
                  const blockedMessage = {
                    conversationId: body.conversationId,
                    content: body.unsentContent,
                    replyToId: 'replyToId' in body && typeof body.replyToId === 'number'
                      ? body.replyToId : undefined,
                  };
                  this.blockedMessages.update((messages) => [...messages, blockedMessage]);
                }
              }
            } catch {
              onError('Nie udało się przetworzyć odpowiedzi czatu');
            }
          });
          this.client?.subscribe('/user/queue/notifications', (frame) => {
            try {
              const parsed: unknown = JSON.parse(frame.body);
              if (isAppNotification(parsed)) {
                onNotification(parsed);
              }
            } catch {
              onError('Nie udało się przetworzyć powiadomienia');
            }
          });
          this.client?.subscribe('/user/queue/notification-removals', (frame) => {
            try {
              const ids: unknown = JSON.parse(frame.body);
              if (Array.isArray(ids) && ids.every((id) => typeof id === 'number')) {
                onNotificationRemovals(ids);
              } else {
                onError('Nie udało się przetworzyć aktualizacji powiadomień');
              }
            } catch {
              onError('Nie udało się przetworzyć aktualizacji powiadomień');
            }
          });
          this.client?.subscribe('/user/queue/typing', (frame) => {
            const status = readTypingStatus(frame);
            if (status) {
              this.updateTypingStatus(status);
            }
          });
          this.client?.subscribe('/user/queue/presence', (frame) => {
            const update = readPresenceUpdate(frame);
            if (update) {
              onPresence(update);
            }
          });
          this.client?.subscribe('/user/queue/group-settings', (frame) => {
            const event = readGroupChangeEvent(frame);
            if (event) {
              this.groupSettingsEvent.set(event);
            }
          });
          this.client?.subscribe('/user/queue/group-cards', (frame) => {
            try {
              const event: unknown = JSON.parse(frame.body);
              if (!event || typeof event !== 'object' || !('conversationId' in event)
                  || typeof event.conversationId !== 'number' || !('status' in event)
                  || !event.status || typeof event.status !== 'object'
                  || !('userId' in event.status) || typeof event.status.userId !== 'number'
                  || !('yellowCards' in event.status) || typeof event.status.yellowCards !== 'number'
                  || !('redCards' in event.status) || typeof event.status.redCards !== 'number'
                  || !('blockedUntil' in event.status)
                  || (event.status.blockedUntil !== null && typeof event.status.blockedUntil !== 'string')) {
                throw new Error('Nieprawidłowa aktualizacja kartek');
              }
              const cardEvent = {
                conversationId: event.conversationId,
                status: {
                  userId: event.status.userId,
                  yellowCards: event.status.yellowCards,
                  redCards: event.status.redCards,
                  blockedUntil: event.status.blockedUntil,
                },
              };
              this.groupCardEvents.update((events) => [...events, cardEvent]);
            } catch {
              onError('Nie udało się przetworzyć aktualizacji kartek');
            }
          });
          this.client?.publish({ destination: '/app/presence.sync', body: '{}' });
          this.publishActiveConversation();
        },
        onWebSocketClose: () => {
          this.connectionState.set('disconnected');
          this.activeConversationPublished = false;
          this.clearTypingStatuses();
          this.outgoingTypingConversations.clear();
          this.outgoingTypingLastSentAt.clear();
        },
        onWebSocketError: () =>
          onError('Utracono połączenie z czatem. Trwa ponawianie połączenia.'),
        onStompError: (frame) => {
          this.connectionState.set('disconnected');
          this.activeConversationPublished = false;
          this.clearTypingStatuses();
          onError(frame.headers['message'] || 'Serwer odrzucił połączenie z czatem');
        },
      });
      await this.client.activate();
    } catch (error: unknown) {
      this.connectionState.set('disconnected');
      onError(error instanceof Error ? error.message : 'Nie można połączyć się z czatem');
    }
  }

  send(
    conversationId: number,
    content: string,
    options: { scratchCovered?: boolean; anonymous?: boolean; replyToId?: number } = {},
  ): void {
    if (!this.client?.connected) {
      throw new Error('Połączenie z czatem nie jest gotowe');
    }
    this.client.publish({
      destination: '/app/chat.send',
      body: JSON.stringify({ conversationId, content, ...options }),
    });
  }

  sendScratchProgress(conversationId: number, messageId: number, path: string): void {
    if (!this.client?.connected) {
      return;
    }
    this.client.publish({
      destination: '/app/chat.scratch',
      body: JSON.stringify({ conversationId, messageId, path }),
    });
  }

  setTyping(conversationId: number, typing: boolean): void {
    const alreadyTyping = this.outgoingTypingConversations.has(conversationId);
    if (typing && alreadyTyping) {
      if (
        !this.client?.connected ||
        Date.now() - (this.outgoingTypingLastSentAt.get(conversationId) ?? 0) < 2000
      ) {
        return;
      }
      this.publishTyping(conversationId, true);
      return;
    }
    if (alreadyTyping === typing) {
      return;
    }
    if (typing) {
      this.outgoingTypingConversations.add(conversationId);
    } else {
      this.outgoingTypingConversations.delete(conversationId);
    }
    if (!this.client?.connected) {
      return;
    }
    this.publishTyping(conversationId, typing);
  }

  private publishTyping(conversationId: number, typing: boolean): void {
    const client = this.client;
    if (!client?.connected) {
      return;
    }
    client.publish({
      destination: '/app/chat.typing',
      body: JSON.stringify({ conversationId, typing }),
    });
    if (typing) {
      this.outgoingTypingLastSentAt.set(conversationId, Date.now());
    } else {
      this.outgoingTypingLastSentAt.delete(conversationId);
    }
  }

  setActiveConversation(conversationId: number | null): void {
    if (this.activeConversationId === conversationId && this.activeConversationPublished) {
      return;
    }
    this.activeConversationId = conversationId;
    this.activeConversationPublished = false;
    this.publishActiveConversation();
  }

  async disconnect(): Promise<void> {
    await this.connectionPromise;
    await this.client?.deactivate();
    this.client = undefined;
    this.activeConversationId = null;
    this.activeConversationPublished = false;
    this.messages.set([]);
    this.outgoingTypingConversations.clear();
    this.outgoingTypingLastSentAt.clear();
    this.clearTypingStatuses();
    this.connectionState.set('disconnected');
  }

  private publishActiveConversation(): void {
    if (!this.client?.connected || this.activeConversationPublished) {
      return;
    }
    this.client.publish({
      destination: '/app/chat.active',
      body: JSON.stringify({ conversationId: this.activeConversationId }),
    });
    this.activeConversationPublished = true;
  }

  private updateTypingStatus(status: ChatTypingStatus): void {
    const key = `${status.conversationId}:${status.username}`;
    const timer = this.typingTimers.get(key);
    if (timer) {
      clearTimeout(timer);
      this.typingTimers.delete(key);
    }
    this.typingStatuses.update((statuses) =>
      statuses.filter(
        (existing) =>
          existing.conversationId !== status.conversationId ||
          existing.username !== status.username,
      ),
    );
    if (status.typing) {
      this.typingStatuses.update((statuses) => [...statuses, status]);
      this.typingTimers.set(
        key,
        setTimeout(() => {
          this.typingTimers.delete(key);
          this.typingStatuses.update((statuses) =>
            statuses.filter(
              (existing) =>
                existing.conversationId !== status.conversationId ||
                existing.username !== status.username,
            ),
          );
        }, 5000),
      );
    }
  }

  private clearTypingStatuses(): void {
    this.typingTimers.forEach((timer) => clearTimeout(timer));
    this.typingTimers.clear();
    this.typingStatuses.set([]);
  }
}
