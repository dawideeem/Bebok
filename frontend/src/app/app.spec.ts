import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { NEVER, of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';
import { AuthService } from './auth.service';
import { App } from './app';
import { ChatRealtimeService } from './chat-realtime.service';
import { ImageCompressionService } from './image-compression.service';
import { PushNotificationService } from './push-notification.service';
import { SocialApiService } from './social-api.service';
import {
  AdminUser,
  AppNotification,
  ChatMessage,
  Conversation,
  MessageSearchPage,
  Profile,
  SocialPost,
} from './social.models';

describe('App', () => {
  beforeEach(async () => {
    localStorage.clear();
    document.documentElement.classList.remove('theme-dark');
    const currentUser = signal<Profile | null>(null);
    const auth = {
      currentUser,
      initialize: () => throwError(() => new HttpErrorResponse({ status: 401 })),
      logout: () => {
        currentUser.set(null);
        return of(undefined);
      },
      getAccountSettings: () => of({ username: 'ada', email: 'ada@example.com' }),
      updateAccountSettings: (username: string, email: string) => of({ username, email }),
      changePassword: () => of(undefined),
    };
    const socialApi = {
      getProfile: () => of({}),
      getUserProfile: () => of({}),
      getPosts: () => of([]),
      getPost: () => of({}),
      getPostFeedPage: () => of({ posts: [], hasMore: false }),
      getPostsForUser: () => of([]),
      getFollowStatus: () => of({ following: false }),
      setProfileFollowed: () => of({ following: false }),
      setPostLiked: () => of({}),
      getPostLikers: () => of([]),
      getPostComments: () => of({ comments: [], hasMore: false }),
      addPostComment: () => of({}),
      setPostCommentLiked: () => of({}),
      getAdminUsers: () => of([]),
      getAdminPosts: () => of([]),
      deleteAdminUser: () => of(undefined),
      resetAdminUserPassword: () => of(undefined),
      deleteAdminPost: () => of(undefined),
      createPost: () => of({}),
      updatePost: () => of({}),
      deletePost: () => of(undefined),
      getFriends: () => of([]),
      getEvents: () => of([]),
      getEvent: () => of({}),
      getRequests: () => of([]),
      getSuggestions: () => of([]),
      getConversations: () => of([]),
      getMessages: () => of({ messages: [], hasMore: false }),
      searchMessages: () => of({ messages: [], hasMore: false }),
      sendChatImage: () => of({}),
      sendChatAudio: () => of({}),
      getGroupChangeProposals: () => of([]),
      getGroupCards: () => of([]),
      proposeGroupChange: () => of({}),
      proposeGroupPhoto: () => of({}),
      voteGroupChange: () => of({}),
      getNotifications: () => of([]),
      markNotificationRead: () => of({}),
      clearNotifications: () => of(undefined),
      markMessagesDisplayed: () => of([]),
      updateStatus: () => of({}),
      toggleMessageReaction: () => of({}),
    };
    const realtime = {
      messages: signal([]),
      typingStatuses: signal([]),
      groupSettingsEvent: signal(null),
      groupCardEvents: signal([]),
      blockedMessages: signal([]),
      connectionState: signal('disconnected'),
      connect: () => undefined,
      disconnect: async () => undefined,
      send: () => undefined,
      setActiveConversation: vi.fn(),
      setTyping: vi.fn(),
    };
    const pushNotifications = {
      supported: signal(false),
      configured: signal(false),
      serviceWorkerAvailable: signal(false),
      enabled: signal(false),
      permission: signal('default'),
      busy: signal(false),
      status: signal(''),
      syncForCurrentUser: vi.fn().mockResolvedValue(undefined),
      enable: vi.fn().mockResolvedValue(undefined),
      disable: vi.fn().mockResolvedValue(undefined),
      detachFromAccount: vi.fn().mockResolvedValue(undefined),
    };
    const imageCompression = {
      compress: vi.fn((file: File) => Promise.resolve(file)),
    };

    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: SocialApiService, useValue: socialApi },
        { provide: ChatRealtimeService, useValue: realtime },
        { provide: ImageCompressionService, useValue: imageCompression },
        { provide: PushNotificationService, useValue: pushNotifications },
      ],
    }).compileComponents();
  });

  it('opens event invitations from notifications', async () => {
    const user: Profile = {
      id: 1, username: 'ada', displayName: 'Ada', bio: '', photoUrl: null,
      availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(user);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(user));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(user));
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const app = fixture.componentInstance;
    app.openNotification({
      id: 7, type: 'EVENT_INVITATION', user, createdAt: user.createdAt, read: false,
      friendRequestId: null, conversationId: null, messagePreview: null, eventId: 12,
    });
    expect(app.activePanel()).toBe('events');
    expect(app.initialEventId()).toBe(12);
  });

  it('replies with a quote and restores it when the send is rejected', async () => {
    const user: Profile = {
      id: 1, username: 'ada', displayName: 'Ada', bio: '', photoUrl: null,
      availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
    };
    const friend = { ...user, id: 2, username: 'bea', displayName: 'Bea' };
    const original: ChatMessage = {
      id: 9, conversationId: 20, senderUsername: 'bea', content: 'Cześć!',
      sentAt: user.createdAt, displayedAt: null, reactions: [], imageUrl: null,
      audioUrl: null, readBy: [],
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(user);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(user));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(user));
    const realtime = TestBed.inject(ChatRealtimeService);
    realtime.connectionState.set('connected');
    const send = vi.spyOn(realtime, 'send');
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const app = fixture.componentInstance;
    app.setActivePanel('chat');
    app.selectedConversation.set({ id: 20, friend, lastMessage: '', updatedAt: user.createdAt });
    realtime.messages.set([original]);
    fixture.detectChanges();

    (fixture.nativeElement.querySelector('.message-bubble') as HTMLElement).click();
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('[aria-label="Odpowiedz na wiadomość"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.reply-composer-preview')?.textContent).toContain('Bea');
    app.messageForm.controls.content.setValue('Hej!');
    app.sendMessage();
    expect(send).toHaveBeenCalledWith(20, 'Hej!', {
      scratchCovered: false, anonymous: false, replyToId: 9,
    });
    expect(app.replyTarget()).toBeNull();
    realtime.blockedMessages.set([{ conversationId: 20, content: 'Hej!', replyToId: 9 }]);
    fixture.detectChanges();
    expect(app.replyTarget()?.id).toBe(9);
    expect(app.messageForm.controls.content.value).toBe('Hej!');

    realtime.messages.set([{
      ...original, id: 10, senderUsername: 'ada', content: 'Hej!',
      replyTo: { id: 9, senderUsername: 'bea', preview: 'Cześć!' },
    }]);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.message-quote')?.textContent).toContain('Cześć!');
    app.selectReply({ ...original, anonymous: true, senderUsername: null, scratchCovered: true });
    expect(app.replyTarget()).toEqual({ id: 9, senderUsername: null, preview: 'Zdrapka' });
  });

  it('searches photos and paginates results in the selected conversation', async () => {
    const user: Profile = {
      id: 1, username: 'ada', displayName: 'Ada', bio: '', photoUrl: null,
      availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
    };
    const friend = { ...user, id: 2, username: 'bea', displayName: 'Bea' };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(user);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(user));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(user));
    const search = vi.spyOn(TestBed.inject(SocialApiService), 'searchMessages')
      .mockReturnValueOnce(of({ messages: [{
        id: 9, senderUsername: 'bea', content: 'Wakacje',
        sentAt: user.createdAt, imageUrl: '/api/chats/20/messages/9/image',
      }], hasMore: true }))
      .mockReturnValueOnce(of({ messages: [{
        id: 8, senderUsername: null, content: 'Drugie zdjęcie',
        sentAt: user.createdAt, imageUrl: '/api/chats/20/messages/8/image',
      }], hasMore: false }));
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    fixture.componentInstance.setActivePanel('chat');
    fixture.componentInstance.selectedConversation.set({ id: 20, friend, lastMessage: '', updatedAt: user.createdAt });
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('[aria-label="Szukaj w rozmowie"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    const input = fixture.nativeElement.querySelector('#chat-search') as HTMLInputElement;
    input.value = 'wakacje';
    input.dispatchEvent(new Event('input'));
    (fixture.nativeElement.querySelector('.photo-filter input') as HTMLInputElement).click();
    (fixture.nativeElement.querySelector('.search-form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    expect(search).toHaveBeenCalledWith(20, 'wakacje', true, undefined);
    expect(fixture.nativeElement.querySelector('.result')?.textContent).toContain('Bea');
    expect(fixture.nativeElement.querySelector('.result img')?.getAttribute('src'))
      .toBe('/api/chats/20/messages/9/image');
    (fixture.nativeElement.querySelector('.more') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(search).toHaveBeenLastCalledWith(20, 'wakacje', true, 9);
    expect(fixture.nativeElement.querySelectorAll('.result')).toHaveLength(2);
    expect(fixture.nativeElement.querySelectorAll('.result')[1].textContent).toContain('Anonim');
    (fixture.nativeElement.querySelector('[aria-label="Zamknij wyszukiwarkę"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.search-panel')).toBeNull();
  });

  it('discards search results from a conversation that is no longer selected', async () => {
    const user: Profile = {
      id: 1, username: 'ada', displayName: 'Ada', bio: '', photoUrl: null,
      availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
    };
    const friend = { ...user, id: 2, username: 'bea', displayName: 'Bea' };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(user);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(user));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(user));
    const pending = new Subject<MessageSearchPage>();
    const search = vi.spyOn(TestBed.inject(SocialApiService), 'searchMessages').mockReturnValue(pending);
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    fixture.componentInstance.setActivePanel('chat');
    fixture.componentInstance.selectedConversation.set({ id: 20, friend, lastMessage: '', updatedAt: user.createdAt });
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('[aria-label="Szukaj w rozmowie"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    const input = fixture.nativeElement.querySelector('#chat-search') as HTMLInputElement;
    input.value = 'sekret';
    input.dispatchEvent(new Event('input'));
    (fixture.nativeElement.querySelector('.search-form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    fixture.componentInstance.selectedConversation.set({ id: 21, friend, lastMessage: '', updatedAt: user.createdAt });
    fixture.detectChanges();
    pending.next({ messages: [{ id: 9, senderUsername: 'bea', content: 'Stara rozmowa',
      sentAt: user.createdAt, imageUrl: null }], hasMore: false });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.result')).toBeNull();
    expect((fixture.nativeElement.querySelector('#chat-search') as HTMLInputElement).value).toBe('');
    search.mockReturnValue(throwError(() => new Error('network error')));
    (fixture.nativeElement.querySelector('.photo-filter input') as HTMLInputElement).click();
    (fixture.nativeElement.querySelector('.search-form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    expect(search).toHaveBeenLastCalledWith(21, '', true, undefined);
    expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent)
      .toContain('Nie udało się wyszukać');
  });

  it('opens a group album, pages through photos and refreshes it', async () => {
    const user: Profile = {
      id: 1, username: 'ada', displayName: 'Ada', bio: '', photoUrl: null,
      availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
    };
    const friend = { ...user, id: 2, username: 'bea', displayName: 'Bea' };
    const group: Conversation = {
      id: 20, group: true, name: 'Paczka', friend: null, participants: [user, friend],
      lastMessage: '', updatedAt: user.createdAt,
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(user);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(user));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(user));
    const first = { id: 9, senderUsername: 'bea', content: 'Wycieczka',
      sentAt: user.createdAt, imageUrl: '/api/chats/20/messages/9/image' };
    const second = { id: 8, senderUsername: null, content: '',
      sentAt: user.createdAt, imageUrl: '/api/chats/20/messages/8/image' };
    const search = vi.spyOn(TestBed.inject(SocialApiService), 'searchMessages')
      .mockReturnValueOnce(of({ messages: [first], hasMore: true }))
      .mockReturnValueOnce(of({ messages: [second], hasMore: false }))
      .mockReturnValueOnce(of({ messages: [first], hasMore: false }));
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    fixture.componentInstance.setActivePanel('chat');
    fixture.componentInstance.selectedConversation.set(group);
    fixture.detectChanges();

    (fixture.nativeElement.querySelector('.group-album-link') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(search).toHaveBeenCalledWith(20, '', true, undefined);
    expect(fixture.nativeElement.querySelector('.album-item')?.textContent).toContain('Bea');
    expect(fixture.nativeElement.querySelector('.album-item img')?.getAttribute('src')).toBe(first.imageUrl);
    expect(fixture.nativeElement.querySelector('.album-item a')?.getAttribute('href')).toBe(first.imageUrl);
    (fixture.nativeElement.querySelector('.more') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(search).toHaveBeenLastCalledWith(20, '', true, 9);
    expect(fixture.nativeElement.querySelectorAll('.album-item')).toHaveLength(2);
    expect(fixture.nativeElement.querySelectorAll('.album-item')[1].textContent).toContain('Anonim');
    (fixture.nativeElement.querySelector('.refresh') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(search).toHaveBeenLastCalledWith(20, '', true, undefined);
    expect(fixture.nativeElement.querySelectorAll('.album-item')).toHaveLength(1);
    (fixture.nativeElement.querySelector('[aria-label="Zamknij album"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.group-album-link')).toBeTruthy();

    (fixture.nativeElement.querySelector('[aria-label="Szukaj w rozmowie"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.album-shortcut')).toBeTruthy();
    fixture.componentInstance.selectedConversation.set({
      id: 21, friend, lastMessage: '', updatedAt: user.createdAt,
    });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.album-shortcut')).toBeNull();
    expect(fixture.nativeElement.querySelector('.group-album-link')).toBeNull();
  });

  it('reloads the album for a new group and ignores an earlier response', async () => {
    const user: Profile = {
      id: 1, username: 'ada', displayName: 'Ada', bio: '', photoUrl: null,
      availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
    };
    const group: Conversation = {
      id: 20, group: true, name: 'Paczka', friend: null, participants: [user],
      lastMessage: '', updatedAt: user.createdAt,
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(user);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(user));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(user));
    const pending = new Subject<MessageSearchPage>();
    const search = vi.spyOn(TestBed.inject(SocialApiService), 'searchMessages')
      .mockReturnValueOnce(pending)
      .mockReturnValueOnce(throwError(() => new Error('offline')))
      .mockReturnValueOnce(of({ messages: [], hasMore: false }));
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    fixture.componentInstance.setActivePanel('chat');
    fixture.componentInstance.selectedConversation.set(group);
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('.group-album-link') as HTMLButtonElement).click();
    fixture.detectChanges();
    fixture.componentInstance.selectedConversation.set({ ...group, id: 21 });
    fixture.detectChanges();
    pending.next({ messages: [{ id: 5, senderUsername: 'ada', content: 'Stara grupa',
      sentAt: user.createdAt, imageUrl: '/api/chats/20/messages/5/image' }], hasMore: false });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.album-item')).toBeNull();
    expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent).toContain('Nie udało się wczytać albumu');
    (fixture.nativeElement.querySelector('.retry') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(search).toHaveBeenLastCalledWith(21, '', true, undefined);
    expect(fixture.nativeElement.querySelector('.search-results')?.textContent).toContain('W albumie nie ma jeszcze zdjęć');
    fixture.componentInstance.selectedConversation.set({
      id: 22, friend: user, lastMessage: '', updatedAt: user.createdAt,
    });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[aria-label="Album grupowy"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('.group-album-link')).toBeNull();
  });

  it('links to installation instructions on the login screen', async () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    const link = fixture.nativeElement.querySelector('.install-guide-link') as HTMLAnchorElement;
    expect(link.getAttribute('href')).toBe('/instrukcja.html');
  });

  it('updates the group message block when a card arrives in real time', async () => {
    const user: Profile = {
      id: 1, username: 'ada', displayName: 'Ada', bio: '', photoUrl: null,
      availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(user);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(user));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(user));
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const app = fixture.componentInstance;
    app.setActivePanel('chat');
    app.selectedConversation.set({
      id: 20, group: true, friend: null, participants: [user], lastMessage: '',
      updatedAt: user.createdAt,
    });
    app.groupCardsLoaded.set(true);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.composer')).toBeTruthy();

    TestBed.inject(ChatRealtimeService).groupCardEvents.set([
      {
        conversationId: 20,
        status: { userId: 1, yellowCards: 1, redCards: 0,
          blockedUntil: new Date(Date.now() + 300_000).toISOString() },
      },
      {
        conversationId: 20,
        status: { userId: 2, yellowCards: 1, redCards: 0, blockedUntil: null },
      },
    ]);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.composer')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Blokada wysyłania wiadomości do');
    expect(app.groupCards().map((card) => card.userId)).toEqual([1, 2]);

    app.messageForm.controls.content.setValue('Następna wiadomość');
    TestBed.inject(ChatRealtimeService).blockedMessages.set([
      { conversationId: 20, content: 'Pierwsza wiadomość' },
      { conversationId: 20, content: 'Druga wiadomość' },
    ]);
    fixture.detectChanges();
    expect(app.messageForm.controls.content.value).toBe(
      'Pierwsza wiadomość\nDruga wiadomość\nNastępna wiadomość',
    );

    TestBed.inject(ChatRealtimeService).groupCardEvents.set([{
      conversationId: 20,
      status: { userId: 1, yellowCards: 1, redCards: 0, blockedUntil: null },
    }]);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.composer')).toBeTruthy();
  });

  it('proposes a yellow card for a group vote without blocking immediately', async () => {
    const user: Profile = {
      id: 1, username: 'ada', displayName: 'Ada', bio: '', photoUrl: null,
      availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
    };
    const target: Profile = { ...user, id: 2, username: 'ola', displayName: 'Ola' };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(user);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(user));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(user));
    const propose = vi.spyOn(TestBed.inject(SocialApiService), 'proposeGroupChange').mockReturnValue(of({
      id: 5, type: 'YELLOW_CARD', status: 'PENDING', proposedValue: 'Żółta kartka',
      photoUrl: null, proposer: user, targetUser: target, createdAt: user.createdAt,
      approvals: 0, rejections: 0, ownVote: null,
    }));
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(true);
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const app = fixture.componentInstance;
    app.setActivePanel('chat');
    app.selectedConversation.set({
      id: 20, group: true, friend: null, participants: [user, target], lastMessage: '',
      updatedAt: user.createdAt,
    });

    app.groupCardsLoaded.set(true);
    app.groupSettingsOpen.set(true);
    fixture.detectChanges();

    const button = Array.from(fixture.nativeElement.querySelectorAll('button') as NodeListOf<HTMLButtonElement>)
      .find((item) => item.textContent?.includes('Zaproponuj żółtą kartkę'));
    expect(button).toBeTruthy();
    button!.click();
    fixture.detectChanges();

    expect(propose).toHaveBeenCalledWith(20, 'YELLOW_CARD', 'Żółta kartka', 2);
    expect(fixture.nativeElement.querySelector('.group-change-card')?.textContent).toContain('Ola');
    expect(fixture.nativeElement.querySelector('.composer')).toBeTruthy();
    confirm.mockRestore();
  });

  it('counts down the remaining block time and restores the composer when it expires', async () => {
    const user: Profile = {
      id: 1, username: 'ada', displayName: 'Ada', bio: '', photoUrl: null,
      availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(user);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(user));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(user));
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const app = fixture.componentInstance;
    app.setActivePanel('chat');
    app.selectedConversation.set({
      id: 20, group: true, friend: null, participants: [user], lastMessage: '',
      updatedAt: user.createdAt,
    });
    app.groupCardsLoaded.set(true);
    vi.useFakeTimers();
    try {
      const now = Date.now();
      app.cardClock.set(now);
      app.groupCards.set([{
        userId: 1, yellowCards: 1, redCards: 0,
        blockedUntil: new Date(now + 300_000).toISOString(),
      }]);
      fixture.detectChanges();
      expect(fixture.nativeElement.textContent).toContain('Pozostało: 05:00');
      vi.advanceTimersByTime(65_000);
      fixture.detectChanges();
      expect(fixture.nativeElement.textContent).toContain('Pozostało: 03:55');
      vi.advanceTimersByTime(234_000);
      fixture.detectChanges();
      expect(fixture.nativeElement.textContent).toContain('Pozostało: 00:01');
      vi.advanceTimersByTime(1_000);
      fixture.detectChanges();
      expect(fixture.nativeElement.querySelector('.composer')).toBeTruthy();

      const later = Date.now();
      app.cardClock.set(later);
      app.groupCards.set([{
        userId: 1, yellowCards: 0, redCards: 2,
        blockedUntil: new Date(later + 86_400_000).toISOString(),
      }]);
      fixture.detectChanges();
      expect(fixture.nativeElement.textContent).toContain('Pozostało: 1440:00');
    } finally {
      fixture.destroy();
      vi.useRealTimers();
    }
  });

  it('links to installation instructions from navigation and notifications', async () => {
    const profile: Profile = {
      id: 1, username: 'ada', displayName: 'Ada', bio: '', photoUrl: null,
      availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.componentInstance.toggleNotifications();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.main-nav a[href="/instrukcja.html"]')).toBeTruthy();
    const guide = fixture.nativeElement.querySelector(
      '.notification-panel a[href="/instrukcja.html"]',
    ) as HTMLAnchorElement;
    expect(guide.textContent?.trim()).toBe('Jak włączyć powiadomienia?');
  });

  it('removes displayed-message notifications from live state and ignores late delivery', async () => {
    const profile: Profile = {
      id: 1, username: 'ada', displayName: 'Ada', bio: '', photoUrl: null,
      availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));
    const connect = vi.spyOn(TestBed.inject(ChatRealtimeService), 'connect');
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();

    const messageNotification: AppNotification = {
      id: 42, type: 'NEW_MESSAGE', user: profile, createdAt: profile.createdAt,
      read: false, friendRequestId: null, conversationId: 7, messagePreview: 'Cześć',
    };
    const otherNotification: AppNotification = {
      ...messageNotification, id: 43, type: 'NEW_POST', conversationId: null,
    };
    fixture.componentInstance.notifications.set([messageNotification, otherNotification]);
    const callbacks = connect.mock.calls[0];
    callbacks[5]([42]);
    expect(fixture.componentInstance.notifications()).toEqual([otherNotification]);
    callbacks[1](messageNotification);
    expect(fixture.componentInstance.notifications()).toEqual([otherNotification]);
  });

  it('resets a user password from the administrator panel and clears the form', async () => {
    const adminProfile: Profile = {
      id: 8, username: 'admin', displayName: 'Admin', bio: '', photoUrl: null,
      availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z', admin: true,
    };
    const target: AdminUser = {
      id: 9, username: 'user', displayName: 'User', role: 'USER', createdAt: adminProfile.createdAt,
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(adminProfile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(adminProfile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(adminProfile));
    vi.spyOn(api, 'getAdminUsers').mockReturnValue(of([target]));
    const reset = vi.spyOn(api, 'resetAdminUserPassword').mockReturnValue(of(undefined));
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    const component = fixture.componentInstance;
    component.setActivePanel('admin');
    await fixture.whenStable();
    fixture.detectChanges();
    const button = Array.from(fixture.nativeElement.querySelectorAll('.admin-row button') as NodeListOf<HTMLButtonElement>)
      .find((element) => element.textContent?.includes('Zmień hasło'));
    expect(button).toBeTruthy();
    button!.click();
    fixture.detectChanges();
    component.adminPasswordForm.setValue({
      currentPassword: 'admin-password',
      newPassword: 'new-password',
      confirmation: 'new-password',
    });
    fixture.detectChanges();
    const form = fixture.nativeElement.querySelector('.admin-password-form') as HTMLFormElement;
    form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    fixture.detectChanges();
    expect(reset).toHaveBeenCalledWith(9, 'admin-password', 'new-password');
    expect(component.adminPasswordTarget()).toBeNull();
    expect(component.adminPasswordForm.getRawValue()).toEqual({
      currentPassword: '', newPassword: '', confirmation: '',
    });
  });

  it('renders the Bebook sign-in screen', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('h1')?.textContent).toContain('Witaj w Bebooku');
    expect(compiled.querySelector('input[autocomplete="username"]')).toBeTruthy();
  });

  it('shows the administrator panel only to admins and loads moderation data', async () => {
    const adminProfile: Profile = {
      id: 8,
      username: 'munio',
      displayName: 'Munio',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
      admin: true,
    };
    const adminUsers: AdminUser[] = [
      {
        id: 8,
        username: 'munio',
        displayName: 'Munio',
        role: 'ADMIN',
        createdAt: adminProfile.createdAt,
      },
    ];
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(adminProfile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(adminProfile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(adminProfile));
    const getAdminUsers = vi.spyOn(api, 'getAdminUsers').mockReturnValue(of(adminUsers));
    const getAdminPosts = vi.spyOn(api, 'getAdminPosts').mockReturnValue(of([]));

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const adminButtons = fixture.nativeElement.querySelectorAll(
      '.main-nav button',
    ) as NodeListOf<HTMLButtonElement>;
    const adminButton = Array.from(adminButtons).find((button) =>
      button.textContent?.includes('Administracja'),
    );
    expect(adminButton).toBeTruthy();
    fixture.componentInstance.setActivePanel('admin');
    await fixture.whenStable();
    fixture.detectChanges();

    expect(getAdminUsers).toHaveBeenCalledOnce();
    expect(getAdminPosts).toHaveBeenCalledOnce();
    expect(fixture.nativeElement.querySelector('.admin-page h1')?.textContent).toContain(
      'Panel administratora',
    );
    expect(fixture.nativeElement.querySelector('.admin-row')?.textContent).toContain('@munio');

    auth.currentUser.set({ ...adminProfile, admin: false });
    fixture.componentInstance.setActivePanel('admin');
    fixture.detectChanges();
    expect(fixture.componentInstance.activePanel()).toBe('home');
    expect(
      Array.from(
        fixture.nativeElement.querySelectorAll('.main-nav button') as NodeListOf<HTMLButtonElement>,
      ).some((button) => button.textContent?.includes('Administracja')),
    ).toBe(false);
  });

  it('opens on the news feed and returns there when the logo is clicked', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.componentInstance.activePanel()).toBe('home');
    expect(fixture.nativeElement.querySelector('.feed-page')).toBeTruthy();

    fixture.componentInstance.setActivePanel('chat');
    fixture.detectChanges();
    const logo = fixture.nativeElement.querySelector('.wordmark') as HTMLAnchorElement;
    const click = new MouseEvent('click', { bubbles: true, cancelable: true, button: 0 });
    logo.dispatchEvent(click);
    fixture.detectChanges();

    expect(click.defaultPrevented).toBe(true);
    expect(fixture.componentInstance.activePanel()).toBe('home');
  });

  it('loads the next feed page on scroll and resets pagination for search', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const makePost = (id: number, content: string): SocialPost => {
      const createdAt = new Date(Date.UTC(2026, 0, id)).toISOString();
      return {
        id,
        author: profile,
        content,
        imageUrl: null,
        createdAt,
        updatedAt: createdAt,
        likeCount: 0,
        commentCount: 0,
        likedByCurrentUser: false,
      };
    };
    const firstPage = Array.from({ length: 8 }, (_, index) =>
      makePost(20 - index, `Post ${20 - index}`),
    );
    const nextPost = makePost(12, 'Next post');
    const searchedPost = makePost(30, 'A matching post');
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    const getPostFeedPage = vi
      .spyOn(api, 'getPostFeedPage')
      .mockReturnValueOnce(of({ posts: firstPage, hasMore: true }))
      .mockReturnValueOnce(of({ posts: [nextPost], hasMore: false }))
      .mockReturnValueOnce(of({ posts: [searchedPost], hasMore: false }));

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const component = fixture.componentInstance;
    expect(component.feedPosts()).toHaveLength(8);
    expect(component.hasMoreFeedPosts()).toBe(true);

    component.onFeedScroll();
    expect(getPostFeedPage).toHaveBeenNthCalledWith(2, '', firstPage[7].createdAt, firstPage[7].id);
    expect(component.feedPosts()).toHaveLength(9);
    expect(component.feedPosts().at(-1)?.id).toBe(nextPost.id);
    expect(component.hasMoreFeedPosts()).toBe(false);

    const searchInput = fixture.nativeElement.querySelector(
      '.feed-search input',
    ) as HTMLInputElement;
    searchInput.value = 'matching';
    searchInput.dispatchEvent(new Event('input', { bubbles: true }));
    await new Promise((resolve) => setTimeout(resolve, 300));

    expect(getPostFeedPage).toHaveBeenNthCalledWith(3, 'matching');
    expect(component.feedPosts()).toEqual([searchedPost]);
    expect(component.hasMoreFeedPosts()).toBe(false);
  });

  it('shows group creation with too few friends and prevents native form submission', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.componentInstance.setActivePanel('chat');
    fixture.detectChanges();
    const newGroupButton = fixture.nativeElement.querySelector(
      '.new-group-button',
    ) as HTMLButtonElement;
    expect(newGroupButton).toBeTruthy();
    newGroupButton.click();
    fixture.detectChanges();

    expect(
      fixture.nativeElement
        .querySelector('.conversation-panel')
        ?.classList.contains('group-creation-active'),
    ).toBe(true);
    const form = fixture.nativeElement.querySelector('.group-creation-form') as HTMLFormElement;
    expect(form.textContent).toContain('co najmniej dwóch zaakceptowanych znajomych');
    const submitEvent = new Event('submit', { bubbles: true, cancelable: true });
    form.dispatchEvent(submitEvent);

    expect(submitEvent.defaultPrevented).toBe(true);
  });

  it('toggles the mobile menu and closes it after choosing a section', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const toggle = fixture.nativeElement.querySelector('.mobile-menu-toggle') as HTMLButtonElement;
    expect(toggle.getAttribute('aria-expanded')).toBe('false');

    toggle.click();
    fixture.detectChanges();
    expect(toggle.getAttribute('aria-expanded')).toBe('true');

    const peopleButton = Array.from(
      fixture.nativeElement.querySelectorAll('.main-nav button') as NodeListOf<HTMLButtonElement>,
    ).find((button) => button.textContent?.includes('Znajomi'));
    peopleButton?.click();
    fixture.detectChanges();

    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    expect(fixture.componentInstance.activePanel()).toBe('people');
    expect(fixture.nativeElement.querySelectorAll('.main-nav button')).toHaveLength(5);

    toggle.click();
    fixture.detectChanges();
    const profileButton = fixture.nativeElement.querySelector('.user-chip') as HTMLButtonElement;
    profileButton.click();
    fixture.detectChanges();

    expect(fixture.componentInstance.activePanel()).toBe('profile');
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
  });

  it('restores a user theme and saves changes from settings', async () => {
    const profile: Profile = {
      id: 8,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    localStorage.setItem('bebok.theme.8', 'dark');
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    const component = fixture.componentInstance;

    expect(component.theme()).toBe('dark');
    expect(document.documentElement.classList.contains('theme-dark')).toBe(true);

    component.setActivePanel('settings');
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.theme-settings-card')).toBeTruthy();
    expect(fixture.nativeElement.querySelectorAll('.theme-option')).toHaveLength(2);
    expect(
      fixture.nativeElement
        .querySelector('.settings-page')
        ?.children[1]?.classList.contains('theme-settings-card'),
    ).toBe(true);
    const accountPanels = fixture.nativeElement.querySelectorAll('.account-settings-panel');
    expect(accountPanels).toHaveLength(2);
    expect(
      accountPanels[0].querySelector('mat-expansion-panel-header')?.getAttribute('aria-expanded'),
    ).toBe('false');
    component.setTheme('light');
    fixture.detectChanges();

    expect(localStorage.getItem('bebok.theme.8')).toBe('light');
    expect(localStorage.getItem('bebok.theme.last')).toBe('light');
    expect(document.documentElement.classList.contains('theme-dark')).toBe(false);
  });

  it('restores the last saved theme on the sign-in screen', async () => {
    localStorage.setItem('bebok.theme.last', 'dark');

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.auth-card')).toBeTruthy();
    expect(fixture.componentInstance.theme()).toBe('dark');
    expect(document.documentElement.classList.contains('theme-dark')).toBe(true);
  });

  it('uses the dark theme by default without a saved preference', async () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.componentInstance.theme()).toBe('dark');
    expect(document.documentElement.classList.contains('theme-dark')).toBe(true);
  });

  it('keeps the saved theme when logging out', async () => {
    const profile: Profile = {
      id: 8,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    localStorage.setItem('bebok.theme.8', 'dark');
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    const component = fixture.componentInstance;

    expect(component.theme()).toBe('dark');
    component.logout();
    await new Promise<void>((resolve) => setTimeout(resolve, 0));
    fixture.detectChanges();

    expect(auth.currentUser()).toBeNull();
    expect(component.theme()).toBe('dark');
    expect(localStorage.getItem('bebok.theme.last')).toBe('dark');
    expect(document.documentElement.classList.contains('theme-dark')).toBe(true);
  });

  it('continues logging out when push cleanup does not finish', async () => {
    const fixture = TestBed.createComponent(App);
    const auth = TestBed.inject(AuthService);
    const logout = vi.spyOn(auth, 'logout');
    vi.spyOn(TestBed.inject(PushNotificationService), 'detachFromAccount').mockReturnValue(
      new Promise<void>(() => undefined),
    );
    fixture.detectChanges();

    vi.useFakeTimers();
    try {
      fixture.componentInstance.logout();
      await vi.advanceTimersByTimeAsync(2000);
      expect(logout).toHaveBeenCalled();
    } finally {
      vi.useRealTimers();
    }
  });

  it('includes the failed API path and status in otherwise generic errors', () => {
    const fixture = TestBed.createComponent(App);
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getPostLikers').mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 502,
            url: '/api/posts/17/likers',
          }),
      ),
    );

    fixture.componentInstance.loadPostLikers(17);

    expect(fixture.componentInstance.errorMessage()).toBe(
      'Nie udało się wykonać żądania /api/posts/17/likers (HTTP 502).',
    );
  });

  it('includes the HTTP status when an API request fails but the session is still valid', () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getPostLikers').mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 401,
            url: '/api/chats/5/messages/image',
          }),
      ),
    );
    const fixture = TestBed.createComponent(App);

    fixture.componentInstance.loadPostLikers(17);

    expect(fixture.componentInstance.errorMessage()).toBe(
      'Żądanie /api/chats/5/messages/image zwróciło HTTP 401, ale sesja nadal działa. Spróbuj ponownie.',
    );
  });

  it('updates account identifiers and changes the password from settings', async () => {
    const profile: Profile = {
      id: 8,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));
    const getAccountSettings = vi.spyOn(auth, 'getAccountSettings');
    const updateAccount = vi.spyOn(auth, 'updateAccountSettings');
    const changePassword = vi.spyOn(auth, 'changePassword');

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.setActivePanel('settings');
    fixture.detectChanges();
    expect(getAccountSettings).not.toHaveBeenCalled();
    component.loadAccountSettings();
    expect(getAccountSettings).toHaveBeenCalledTimes(1);
    component.loadAccountSettings();
    expect(getAccountSettings).toHaveBeenCalledTimes(1);

    component.accountForm.setValue({
      username: 'ada_new',
      email: 'ada.new@example.com',
      currentPassword: 'currentPassword123',
    });
    component.saveAccountSettings();
    expect(updateAccount).toHaveBeenCalledWith(
      'ada_new',
      'ada.new@example.com',
      'currentPassword123',
    );
    expect(auth.currentUser()?.username).toBe('ada_new');

    component.passwordForm.setValue({
      currentPassword: 'currentPassword123',
      newPassword: 'newPassword123',
      confirmation: 'differentPassword123',
    });
    expect(component.passwordForm.invalid).toBe(true);
    expect(changePassword).not.toHaveBeenCalled();

    component.passwordForm.setValue({
      currentPassword: 'currentPassword123',
      newPassword: 'newPassword123',
      confirmation: 'newPassword123',
    });
    component.savePassword();
    expect(changePassword).toHaveBeenCalledWith('currentPassword123', 'newPassword123');
    expect(component.successMessage()).toBe('Hasło zostało zmienione.');
  });

  it('creates and edits posts in the home feed', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const post: SocialPost = {
      id: 4,
      author: profile,
      content: 'Pierwszy wpis',
      imageUrl: null,
      createdAt: '2026-01-02T00:00:00Z',
      updatedAt: '2026-01-02T00:00:00Z',
      likeCount: 0,
      commentCount: 1,
      likedByCurrentUser: false,
    };
    const createdPost: SocialPost = { ...post, id: 5, content: 'Nowy wpis' };
    const editedPost: SocialPost = { ...post, content: 'Zmieniony wpis' };
    const likedPost: SocialPost = {
      ...editedPost,
      likeCount: 1,
      likedByCurrentUser: true,
    };
    const commenter: Profile = {
      ...profile,
      id: 2,
      username: 'bea',
      displayName: 'Bea',
    };
    const comment = {
      id: 8,
      author: commenter,
      content: 'Fajny wpis!',
      createdAt: '2026-01-03T00:00:00Z',
      likeCount: 0,
      likedByCurrentUser: false,
    };
    const likedComment = { ...comment, likeCount: 1, likedByCurrentUser: true };
    const newComment = {
      ...comment,
      id: 9,
      content: 'Dziękuję!',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(api, 'getPostFeedPage').mockReturnValue(of({ posts: [post], hasMore: false }));
    const createPost = vi.spyOn(api, 'createPost').mockReturnValue(of(createdPost));
    const updatePost = vi.spyOn(api, 'updatePost').mockReturnValue(of(editedPost));
    const setPostLiked = vi.spyOn(api, 'setPostLiked').mockReturnValue(of(likedPost));
    const getPostLikers = vi
      .spyOn(api, 'getPostLikers')
      .mockReturnValue(of([{ username: 'bea', displayName: 'Bea' }]));
    const getPostComments = vi
      .spyOn(api, 'getPostComments')
      .mockReturnValue(of({ comments: [comment], hasMore: false }));
    const addPostComment = vi.spyOn(api, 'addPostComment').mockReturnValue(of(newComment));
    const setPostCommentLiked = vi
      .spyOn(api, 'setPostCommentLiked')
      .mockReturnValue(of(likedComment));

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.setActivePanel('home');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Pierwszy wpis');
    component.postContent.setValue('Nowy wpis');
    fixture.detectChanges();
    const submitEvent = new Event('submit', { bubbles: true, cancelable: true });
    (fixture.nativeElement.querySelector('.post-composer') as HTMLFormElement).dispatchEvent(
      submitEvent,
    );
    fixture.detectChanges();
    expect(submitEvent.defaultPrevented).toBe(true);
    expect(createPost).toHaveBeenCalledWith('Nowy wpis', null);
    expect(component.feedPosts().map((item) => item.content)).toContain('Nowy wpis');

    const image = new File(['image'], 'photo.png', { type: 'image/png' });
    const imageInput = fixture.nativeElement.querySelector('#post-image') as HTMLInputElement;
    Object.defineProperty(imageInput, 'files', { configurable: true, value: [image] });
    imageInput.dispatchEvent(new Event('change'));
    component.postContent.setValue('Opis ze zdjęciem');
    component.submitPost();
    await vi.waitFor(() => expect(createPost).toHaveBeenLastCalledWith('Opis ze zdjęciem', image));

    component.startEditPost(post);
    component.postContent.setValue('Zmieniony wpis');
    component.submitPost();
    expect(updatePost).toHaveBeenCalledWith(4, 'Zmieniony wpis', null, false);
    expect(component.feedPosts().find((item) => item.id === 4)?.content).toBe('Zmieniony wpis');

    component.togglePostLike(post);
    expect(setPostLiked).toHaveBeenCalledWith(4, true);
    expect(component.feedPosts().find((item) => item.id === 4)?.likeCount).toBe(1);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.post-like-count')?.textContent).toContain(
      'Polubienia: 1',
    );
    expect(
      fixture.nativeElement.querySelector('.post-interactions button')?.textContent,
    ).not.toContain('1');
    const likeCount = fixture.nativeElement.querySelector('.post-like-count-wrap') as HTMLElement;
    likeCount.dispatchEvent(new Event('mouseenter'));
    fixture.detectChanges();
    expect(getPostLikers).toHaveBeenCalledWith(4);
    expect(component.postLikeTooltip(4)).toBe('Polubili: Bea (@bea)');
    expect(fixture.nativeElement.querySelector('[role="tooltip"]')?.textContent).toContain(
      'Bea (@bea)',
    );

    component.togglePostComments(post);
    expect(getPostComments).toHaveBeenCalledWith(4, undefined);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Fajny wpis!');

    const commentInput = fixture.nativeElement.querySelector(
      '.post-comment-form textarea',
    ) as HTMLTextAreaElement;
    commentInput.value = ' Dziękuję! ';
    commentInput.dispatchEvent(new Event('input', { bubbles: true }));
    fixture.detectChanges();
    const commentForm = fixture.nativeElement.querySelector(
      '.post-comment-form',
    ) as HTMLFormElement;
    const commentSubmit = new Event('submit', { bubbles: true, cancelable: true });
    commentForm.dispatchEvent(commentSubmit);
    fixture.detectChanges();
    expect(commentSubmit.defaultPrevented).toBe(true);
    expect(addPostComment).toHaveBeenCalledWith(4, 'Dziękuję!');
    expect(component.feedPosts().find((item) => item.id === 4)?.commentCount).toBe(2);
    expect(fixture.nativeElement.textContent).toContain('Dziękuję!');

    component.togglePostCommentLike(4, comment);
    expect(setPostCommentLiked).toHaveBeenCalledWith(4, 8, true);
    expect(component.postComments()[4][0]).toMatchObject({
      likeCount: 1,
      likedByCurrentUser: true,
    });
  });

  it('clears the post saving state when an image upload times out', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    const createPost = vi.spyOn(api, 'createPost').mockReturnValue(NEVER);

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    const component = fixture.componentInstance;
    const image = new File(['image'], 'photo.png', { type: 'image/png' });
    component.selectedPostImage.set(image);
    component.postContent.setValue('Opis ze zdjęciem');

    vi.useFakeTimers();
    try {
      component.submitPost();
      await vi.advanceTimersByTimeAsync(29_999);
      expect(component.savingPost()).toBe(true);
      await vi.advanceTimersByTimeAsync(1);

      expect(createPost).toHaveBeenCalledWith('Opis ze zdjęciem', image);
      expect(component.savingPost()).toBe(false);
      expect(component.errorMessage()).toContain('zbyt długo');
    } finally {
      vi.useRealTimers();
    }
  });

  it('lets the user enable push notifications for this device', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));
    const pushNotifications = TestBed.inject(PushNotificationService);
    pushNotifications.configured.set(true);
    pushNotifications.serviceWorkerAvailable.set(true);
    const enable = vi.spyOn(pushNotifications, 'enable');

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    fixture.componentInstance.toggleNotifications();
    fixture.detectChanges();

    const pushButton = fixture.nativeElement.querySelector(
      '.notification-sound-controls .push-notification-toggle',
    ) as HTMLButtonElement;
    expect(pushButton.parentElement?.classList.contains('notification-sound-controls')).toBe(true);
    expect(pushButton.textContent).toContain('Włącz push');
    expect(pushButton.classList.contains('push-enable')).toBe(true);
    pushNotifications.busy.set(true);
    fixture.detectChanges();
    expect(pushButton.textContent).toContain('Włączanie');
    pushNotifications.busy.set(false);
    fixture.detectChanges();
    pushButton.click();
    expect(enable).toHaveBeenCalledOnce();
  });

  it('opens the conversation selected by a Web Push notification link', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const conversation: Conversation = {
      id: 42,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: '',
      updatedAt: '2026-01-02T00:00:00Z',
    };
    const originalUrl = window.location.href;
    window.history.replaceState({}, '', '/?conversationId=42');
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(api, 'getConversations').mockReturnValue(of([conversation]));

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.componentInstance.activePanel()).toBe('chat');
    expect(fixture.componentInstance.selectedConversation()?.id).toBe(conversation.id);
    expect(window.location.search).toBe('');
    window.history.replaceState({}, '', originalUrl);
  });

  it('refreshes missed messages after the realtime connection reconnects', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const conversation: Conversation = {
      id: 42,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: '',
      updatedAt: '2026-01-02T00:00:00Z',
    };
    const earlierMessage: ChatMessage = {
      id: 1,
      conversationId: conversation.id,
      senderUsername: 'bea',
      content: 'First',
      sentAt: '2026-01-01T00:00:00Z',
      displayedAt: null,
      reactions: [],
      imageUrl: null,
      audioUrl: null,
      readBy: [],
    };
    const missedMessage: ChatMessage = {
      ...earlierMessage,
      id: 2,
      content: 'Missed while offline',
      sentAt: '2026-01-02T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(api, 'getConversations').mockReturnValue(of([conversation]));
    const getMessages = vi
      .spyOn(api, 'getMessages')
      .mockReturnValueOnce(of({ messages: [earlierMessage], hasMore: false }))
      .mockReturnValueOnce(of({ messages: [earlierMessage, missedMessage], hasMore: false }));
    const connect = vi.spyOn(TestBed.inject(ChatRealtimeService), 'connect');

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();

    expect(getMessages).toHaveBeenCalledTimes(1);
    const onConnected = connect.mock.calls[0]?.[2];
    expect(onConnected).toBeTypeOf('function');
    onConnected?.();
    onConnected?.();
    await fixture.whenStable();

    expect(getMessages).toHaveBeenCalledTimes(2);
    expect(fixture.componentInstance.realtime.messages().map((message) => message.id)).toEqual([
      1, 2,
    ]);
  });

  it('opens a read-only friend profile from the chat avatar and name', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const friend: Profile = {
      id: 2,
      username: 'bea',
      displayName: 'Bea',
      bio: 'Lubię góry.',
      photoUrl: null,
      availability: 'BUSY',
      customStatus: 'Na szlaku',
      createdAt: '2026-01-02T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));

    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    fixture.componentInstance.setActivePanel('chat');
    fixture.componentInstance.selectedConversation.set({
      id: 10,
      friend,
      lastMessage: '',
      updatedAt: '2026-01-02T00:00:00Z',
    });
    fixture.detectChanges();

    const avatarButton = fixture.nativeElement.querySelector(
      '.chat-avatar-link',
    ) as HTMLButtonElement;
    expect(avatarButton.getAttribute('aria-label')).toBe('Otwórz profil: Bea');
    avatarButton.click();
    fixture.detectChanges();

    expect(fixture.componentInstance.activePanel()).toBe('profile');
    expect(fixture.componentInstance.viewedProfile()).toEqual(friend);
    expect(fixture.nativeElement.querySelector('.profile-form')).toBeFalsy();
    expect(fixture.nativeElement.querySelector('.public-profile-details')?.textContent).toContain(
      'Lubię góry.',
    );

    (fixture.nativeElement.querySelector('.profile-page button') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.componentInstance.activePanel()).toBe('chat');
    (fixture.nativeElement.querySelector('.chat-profile-link') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.componentInstance.viewedProfile()).toEqual(friend);

    (fixture.nativeElement.querySelector('.user-chip') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.componentInstance.viewedProfile()).toBeNull();
    expect(fixture.nativeElement.querySelector('.profile-form')).toBeFalsy();
    (fixture.nativeElement.querySelector('.edit-profile-button') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.profile-form')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('.status-form')).toBeFalsy();
    (
      fixture.nativeElement.querySelector(
        'button[aria-controls="status-editor"]',
      ) as HTMLButtonElement
    ).click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.profile-form')).toBeFalsy();
    expect(fixture.nativeElement.querySelector('.status-form')).toBeTruthy();
  });

  it('opens a profile by clicking a friend in the friends list', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const friend: Profile = {
      ...profile,
      id: 2,
      username: 'bea',
      displayName: 'Bea',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(api, 'getFollowStatus').mockReturnValue(of({ following: false }));

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.componentInstance.setActivePanel('people');
    fixture.componentInstance.friends.set([friend]);
    fixture.detectChanges();

    const profileButton = fixture.nativeElement.querySelector(
      '.person-profile-link',
    ) as HTMLButtonElement;
    expect(profileButton.getAttribute('aria-label')).toBe('Otwórz profil: Bea');
    profileButton.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.componentInstance.activePanel()).toBe('profile');
    expect(fixture.componentInstance.viewedProfile()).toEqual(friend);
    (fixture.nativeElement.querySelector('.profile-page button') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.componentInstance.activePanel()).toBe('people');
    expect(fixture.componentInstance.viewedProfile()).toBeNull();
  });

  it('lets the current user follow and unfollow a viewed profile', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const followedProfile: Profile = {
      ...profile,
      id: 2,
      username: 'bea',
      displayName: 'Bea',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(api, 'getFollowStatus').mockReturnValue(of({ following: false }));
    const getProfilePosts = vi.spyOn(api, 'getPostsForUser');
    const setFollowed = vi
      .spyOn(api, 'setProfileFollowed')
      .mockReturnValueOnce(of({ following: true }))
      .mockReturnValueOnce(of({ following: false }));

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.componentInstance.openUserProfile(followedProfile);
    await fixture.whenStable();
    fixture.detectChanges();

    const followButton = fixture.nativeElement.querySelector(
      '.profile-follow-button',
    ) as HTMLButtonElement;
    expect(getProfilePosts).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Wpisy są widoczne tylko dla znajomych.');
    expect(followButton.textContent).toContain('Obserwuj');
    followButton.click();
    fixture.detectChanges();

    expect(setFollowed).toHaveBeenNthCalledWith(1, followedProfile.id, true);
    expect(followButton.textContent).toContain('Przestań obserwować');
    followButton.click();
    fixture.detectChanges();

    expect(setFollowed).toHaveBeenNthCalledWith(2, followedProfile.id, false);
    expect(followButton.textContent).toContain('Obserwuj');
  });

  it('opens the commented post and its comments without replacing the feed', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const followedProfile: Profile = {
      ...profile,
      id: 2,
      username: 'bea',
      displayName: 'Bea',
    };
    const notification: AppNotification = {
      id: 12,
      type: 'NEW_COMMENT',
      user: followedProfile,
      createdAt: '2026-01-02T00:00:00Z',
      read: false,
      friendRequestId: null,
      conversationId: null,
      messagePreview: null,
      postId: 99,
    };
    const post: SocialPost = {
      id: 99, author: profile, content: 'Komentowany wpis', imageUrl: null,
      createdAt: profile.createdAt, updatedAt: profile.createdAt, likeCount: 0,
      commentCount: 1, likedByCurrentUser: false,
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    const getPost = vi.spyOn(api, 'getPost').mockReturnValue(of(post));
    const getComments = vi.spyOn(api, 'getPostComments').mockReturnValue(of({
      comments: [{
        id: 8, author: followedProfile, content: 'Nowy komentarz', createdAt: post.createdAt,
        likeCount: 0, likedByCurrentUser: false,
      }],
      hasMore: false,
    }));
    vi.spyOn(window, 'scrollTo').mockImplementation(() => undefined);
    const markRead = vi
      .spyOn(api, 'markNotificationRead')
      .mockReturnValue(of({ ...notification, read: true }));

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.componentInstance.feedPosts.set([{ ...post, id: 100, content: 'Inny wpis' }]);
    fixture.componentInstance.openNotification(notification);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(markRead).toHaveBeenCalledWith(notification.id);
    expect(getPost).toHaveBeenCalledWith(99);
    expect(getComments).toHaveBeenCalledWith(99, undefined);
    expect(fixture.componentInstance.activePanel()).toBe('home');
    expect(fixture.componentInstance.focusedPost()).toEqual(post);
    expect(fixture.nativeElement.textContent).toContain('Komentowany wpis');
    expect(fixture.nativeElement.textContent).toContain('Nowy komentarz');
    expect(fixture.nativeElement.textContent).not.toContain('Inny wpis');
    fixture.componentInstance.setActivePanel('home');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Inny wpis');
  });

  it.each([
    ['POST_LIKED', 'polubił(a) Twój wpis.'],
    ['COMMENT_LIKED', 'polubił(a) Twój komentarz.'],
  ] as const)('shows and opens a %s notification', async (type, summary) => {
    const profile: Profile = {
      id: 1, username: 'ada', displayName: 'Ada', bio: '', photoUrl: null,
      availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
    };
    const notification: AppNotification = {
      id: 12, type, user: { ...profile, id: 2, displayName: 'Bea' }, createdAt: profile.createdAt,
      read: false, friendRequestId: null, conversationId: null, messagePreview: null, postId: 99,
    };
    const post: SocialPost = {
      id: 99, author: profile, content: 'Wpis', imageUrl: null, createdAt: profile.createdAt,
      updatedAt: profile.createdAt, likeCount: 1, commentCount: 1, likedByCurrentUser: false,
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(api, 'getNotifications').mockReturnValue(of([notification]));
    const getPost = vi.spyOn(api, 'getPost').mockReturnValue(of(post));
    const markRead = vi.spyOn(api, 'markNotificationRead')
      .mockReturnValue(of({ ...notification, read: true }));
    vi.spyOn(window, 'scrollTo').mockImplementation(() => undefined);
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.componentInstance.toggleNotifications();
    fixture.detectChanges();
    const button = fixture.nativeElement.querySelector('.notification-item') as HTMLButtonElement;
    expect(button.textContent).toContain(`Bea ${summary}`);
    button.click();
    fixture.detectChanges();
    expect(getPost).toHaveBeenCalledWith(99);
    expect(markRead).toHaveBeenCalledWith(12);
    expect(fixture.componentInstance.focusedPost()).toEqual(post);
    expect(fixture.componentInstance.isPostCommentsExpanded(99)).toBe(true);
  });

  it('opens a post from a push notification URL', async () => {
    const originalUrl = window.location.href;
    window.history.replaceState({}, '', '/?postId=99');
    try {
      const profile: Profile = {
        id: 1, username: 'ada', displayName: 'Ada', bio: '', photoUrl: null,
        availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
      };
      const post: SocialPost = {
        id: 99, author: profile, content: 'Wpis z powiadomienia', imageUrl: null,
        createdAt: profile.createdAt, updatedAt: profile.createdAt, likeCount: 0,
        commentCount: 0, likedByCurrentUser: false,
      };
      const auth = TestBed.inject(AuthService);
      auth.currentUser.set(profile);
      vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
      const api = TestBed.inject(SocialApiService);
      vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
      const getPost = vi.spyOn(api, 'getPost').mockReturnValue(of(post));
      vi.spyOn(window, 'scrollTo').mockImplementation(() => undefined);
      const fixture = TestBed.createComponent(App);
      fixture.detectChanges();
      await fixture.whenStable();
      expect(getPost).toHaveBeenCalledWith(99);
      expect(fixture.componentInstance.focusedPost()).toEqual(post);
      expect(window.location.search).not.toContain('postId');
    } finally {
      window.history.replaceState({}, '', originalUrl);
    }
  });

  it('explains why an older comment notification cannot open a post', async () => {
    const profile: Profile = {
      id: 1, username: 'ada', displayName: 'Ada', bio: '', photoUrl: null,
      availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
    };
    const fixture = TestBed.createComponent(App);
    fixture.componentInstance.openNotification({
      id: 12, type: 'NEW_COMMENT', user: profile, createdAt: profile.createdAt, read: false,
      friendRequestId: null, conversationId: null, messagePreview: null,
    });
    expect(fixture.componentInstance.errorMessage()).toContain('Starsze powiadomienie');
  });

  it('keeps a comment notification unread when its post cannot be opened', () => {
    const profile: Profile = {
      id: 1, username: 'ada', displayName: 'Ada', bio: '', photoUrl: null,
      availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
    };
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getPost').mockReturnValue(throwError(() => new HttpErrorResponse({
      status: 400, error: { message: 'Nie znaleziono wpisu' },
    })));
    const markRead = vi.spyOn(api, 'markNotificationRead');
    const fixture = TestBed.createComponent(App);
    fixture.componentInstance.openNotification({
      id: 12, type: 'NEW_COMMENT', user: profile, createdAt: profile.createdAt, read: false,
      friendRequestId: null, conversationId: null, messagePreview: null, postId: 99,
    });
    expect(markRead).not.toHaveBeenCalled();
    expect(fixture.componentInstance.errorMessage()).toBe('Nie znaleziono wpisu');
  });

  it('marks incoming messages as displayed and renders sent/read receipts', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const conversation: Conversation = {
      id: 10,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: '',
      updatedAt: '2026-01-01T00:00:00Z',
    };
    const incomingMessage: ChatMessage = {
      id: 3,
      conversationId: conversation.id,
      senderUsername: 'bea',
      content: 'Cześć!',
      sentAt: '2026-01-01T00:00:00Z',
      displayedAt: null,
      reactions: [],
      imageUrl: null,
      audioUrl: null,
      readBy: [],
    };
    const displayedMessage = { ...incomingMessage, displayedAt: '2026-01-01T00:01:00Z' };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getMessages').mockReturnValue(
      of({ messages: [incomingMessage], hasMore: false }),
    );
    const markDisplayed = vi
      .spyOn(api, 'markMessagesDisplayed')
      .mockReturnValue(of([displayedMessage]));

    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    fixture.componentInstance.setActivePanel('chat');
    fixture.componentInstance.selectConversation(conversation);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(markDisplayed).toHaveBeenCalledWith(conversation.id);
    expect(fixture.componentInstance.realtime.messages()[0].displayedAt).toBe(
      displayedMessage.displayedAt,
    );

    const outgoingMessage: ChatMessage = {
      ...incomingMessage,
      id: 4,
      senderUsername: 'ada',
      content: 'Witaj!',
      displayedAt: null,
    };
    fixture.componentInstance.realtime.messages.update((messages) => [
      ...messages,
      outgoingMessage,
    ]);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.message-status')?.textContent).toContain(
      'Wysłano',
    );

    fixture.componentInstance.realtime.messages.update((messages) =>
      messages.map((message) =>
        message.id === outgoingMessage.id
          ? { ...message, displayedAt: '2026-01-01T00:02:00Z' }
          : message,
      ),
    );
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.message-status')?.textContent).toContain(
      'Wyświetlono',
    );

    const groupConversation: Conversation = {
      id: 20,
      group: true,
      friend: null,
      participants: [profile, { ...profile, id: 2, username: 'bea', displayName: 'Bea' }],
      lastMessage: '',
      updatedAt: '2026-01-01T00:00:00Z',
    };
    fixture.componentInstance.selectConversation(groupConversation);
    await fixture.whenStable();
    fixture.componentInstance.realtime.messages.set([
      {
        ...outgoingMessage,
        conversationId: groupConversation.id,
        readBy: [
          {
            username: 'bea',
            displayName: 'Bea',
            readAt: '2026-01-01T00:03:00Z',
          },
        ],
      },
    ]);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.message-status')?.textContent).toContain(
      'Wyświetlono: Bea',
    );
  });

  it('shows sender avatars for incoming messages and names in group conversations', async () => {
    const currentUser: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const sender: Profile = {
      ...currentUser,
      id: 2,
      username: 'bea',
      displayName: 'Bea',
      photoUrl: '/uploads/bea.jpg',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(currentUser);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(currentUser));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(currentUser));

    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const component = fixture.componentInstance;
    const group: Conversation = {
      id: 20,
      group: true,
      friend: null,
      participants: [currentUser, sender],
      lastMessage: '',
      updatedAt: '2026-01-01T00:00:00Z',
    };
    component.setActivePanel('chat');
    component.selectedConversation.set(group);
    component.groupCardsLoaded.set(true);
    TestBed.inject(ChatRealtimeService).messages.set([
      {
        id: 1,
        conversationId: group.id,
        senderUsername: sender.username,
        content: 'Cześć od Bei',
        sentAt: '2026-01-01T00:00:00Z',
        displayedAt: null,
        reactions: [],
        imageUrl: null,
        audioUrl: null,
        readBy: [],
      },
      {
        id: 2,
        conversationId: group.id,
        senderUsername: sender.username,
        content: 'Druga wiadomość',
        sentAt: '2026-01-01T00:00:30Z',
        displayedAt: null,
        reactions: [],
        imageUrl: null,
        audioUrl: null,
        readBy: [],
      },
      {
        id: 3,
        conversationId: group.id,
        senderUsername: currentUser.username,
        content: 'Cześć!',
        sentAt: '2026-01-01T00:01:00Z',
        displayedAt: null,
        reactions: [],
        imageUrl: null,
        audioUrl: null,
        readBy: [],
      },
    ]);
    fixture.detectChanges();

    expect(
      fixture.nativeElement.querySelector('.composer textarea[aria-label="Napisz wiadomość"]'),
    ).toBeTruthy();

    const messageRows = fixture.nativeElement.querySelectorAll(
      '.message-row',
    ) as NodeListOf<HTMLElement>;
    expect(messageRows[0].querySelector('.message-sender-avatar')).toBeNull();
    expect(messageRows[0].querySelector('.message-avatar-spacer')).toBeTruthy();
    const avatarButton = messageRows[1].querySelector(
      'button.message-sender-avatar',
    ) as HTMLButtonElement;
    expect(avatarButton?.getAttribute('aria-label')).toBe('Otwórz profil: Bea');
    expect(avatarButton.querySelector('img')?.getAttribute('src')).toContain('bea.jpg');
    expect(messageRows[0].querySelector('.message-author-name')?.textContent).toContain('Bea');
    expect(messageRows[1].querySelector('.message-author-name')).toBeNull();
    expect(messageRows[2].querySelector('.message-sender-avatar')).toBeNull();

    component.selectedConversation.set({
      id: 21,
      friend: sender,
      participants: [currentUser, sender],
      lastMessage: '',
      updatedAt: '2026-01-01T00:00:00Z',
    });
    TestBed.inject(ChatRealtimeService).messages.set([
      { ...TestBed.inject(ChatRealtimeService).messages()[0], conversationId: 21 },
    ]);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.message-sender-avatar')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('.message-author-name')).toBeNull();
  });

  it('switches between a mobile conversation and the full conversation list', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const conversation: Conversation = {
      id: 10,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: 'Cześć!',
      updatedAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();

    const component = fixture.componentInstance;
    component.setActivePanel('chat');
    component.selectedConversation.set(null);
    component.mobileConversationListOpen.set(false);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).classList.contains('chat-list-active')).toBe(true);
    component.conversations.set([conversation]);
    component.selectConversation(conversation);
    fixture.detectChanges();

    const chatLayout = fixture.nativeElement.querySelector('.chat-layout') as HTMLElement;
    expect(component.mobileConversationListOpen()).toBe(false);
    expect(chatLayout.classList.contains('mobile-conversation-list-open')).toBe(false);
    expect((fixture.nativeElement as HTMLElement).classList.contains('chat-list-active')).toBe(
      false,
    );

    (fixture.nativeElement.querySelector('.mobile-chat-back') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(component.mobileConversationListOpen()).toBe(true);
    expect(chatLayout.classList.contains('mobile-conversation-list-open')).toBe(true);
    expect((fixture.nativeElement as HTMLElement).classList.contains('chat-list-active')).toBe(
      true,
    );
    expect(fixture.nativeElement.querySelector('.conversation-heading h1')?.textContent).toContain(
      'Wiadomości',
    );
    expect(fixture.nativeElement.querySelector('.new-group-button')?.textContent).toContain(
      'Nowa grupa',
    );
    expect(
      fixture.nativeElement.querySelector('.chat-send-button')?.getAttribute('aria-label'),
    ).toBe('Wyślij wiadomość');

    (fixture.nativeElement.querySelector('.conversation-item') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(component.mobileConversationListOpen()).toBe(false);
    expect((fixture.nativeElement as HTMLElement).classList.contains('chat-list-active')).toBe(
      false,
    );
  });

  it('shows when the friend is typing and sends the local typing state', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const conversation: Conversation = {
      id: 10,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: '',
      updatedAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));

    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    fixture.componentInstance.setActivePanel('chat');
    fixture.componentInstance.selectedConversation.set(conversation);
    const realtime = fixture.componentInstance.realtime;
    const send = vi.spyOn(realtime, 'send');
    realtime.connectionState.set('connected');
    realtime.typingStatuses.set([
      { conversationId: conversation.id, username: 'bea', typing: true },
    ]);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.typing-indicator')?.textContent).toContain(
      'Bea pisze',
    );

    const input = fixture.nativeElement.querySelector(
      'textarea[formControlName="content"]',
    ) as HTMLTextAreaElement;
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    fixture.componentInstance.messageForm.controls.content.setValue('Hej!');
    fixture.componentInstance.scratchMessageMode.set(true);
    const shiftEnter = new KeyboardEvent('keydown', {
      key: 'Enter',
      shiftKey: true,
      bubbles: true,
      cancelable: true,
    });
    input.dispatchEvent(shiftEnter);
    expect(send).not.toHaveBeenCalled();
    input.dispatchEvent(
      new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true }),
    );

    expect(realtime.setTyping).toHaveBeenCalledWith(conversation.id, true);
    expect(realtime.setTyping).toHaveBeenCalledWith(conversation.id, false);
    expect(send).toHaveBeenCalledWith(conversation.id, 'Hej!', {
      scratchCovered: true,
      anonymous: false,
    });
    expect(fixture.componentInstance.scratchMessageMode()).toBe(false);
  });

  it('shows the group crown and sends anonymous scratch messages', async () => {
    const currentUser: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const friend: Profile = { ...currentUser, id: 2, username: 'bea', displayName: 'Bea' };
    const third: Profile = { ...currentUser, id: 3, username: 'cyla', displayName: 'Cyla' };
    const conversation: Conversation = {
      id: 10,
      group: true,
      name: 'Paczka',
      friend: null,
      participants: [currentUser, friend, third],
      lastMessage: '',
      updatedAt: '2026-01-01T00:00:00Z',
      crownTitle: 'Dyżurny Błazen',
      crownHolder: friend,
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(currentUser);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(currentUser));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(currentUser));
    const realtime = TestBed.inject(ChatRealtimeService);
    realtime.connectionState.set('connected');
    const send = vi.spyOn(realtime, 'send');

    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const component = fixture.componentInstance;
    component.setActivePanel('chat');
    component.selectedConversation.set(conversation);
    component.groupCardsLoaded.set(true);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.group-crown')?.textContent).toMatch(
      /Dyżurny Błazen:\s*Bea/,
    );
    const settingsToggle = fixture.nativeElement.querySelector(
      '[aria-label="Ustawienia grupy"]',
    ) as HTMLButtonElement;
    settingsToggle.click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.group-settings-panel')).toBeTruthy();
    (fixture.nativeElement.querySelector(
      '[aria-label="Wróć do rozmowy"]',
    ) as HTMLButtonElement).click();
    fixture.detectChanges();
    (fixture.nativeElement.querySelector(
      '[aria-label="Wybierz tryb wiadomości"]',
    ) as HTMLButtonElement).click();
    fixture.detectChanges();
    const anonymous = fixture.nativeElement.querySelector(
      '[aria-label="Wyślij anonimowo"]',
    ) as HTMLButtonElement;
    expect(fixture.nativeElement.querySelector('[aria-label="Wyślij wyzwanie o koronę"]')).toBeNull();
    anonymous.click();
    fixture.detectChanges();
    expect(component.anonymousMessageMode()).toBe(true);
    (fixture.nativeElement.querySelector(
      '[aria-label="Wybierz tryb wiadomości"]',
    ) as HTMLButtonElement).click();
    fixture.detectChanges();
    (fixture.nativeElement.querySelector(
      '[aria-label="Wyślij jako zdrapkę"]',
    ) as HTMLButtonElement).click();
    expect(component.scratchMessageMode()).toBe(true);

    component.messageForm.controls.content.setValue('Najlepsze wejście dnia');
    component.sendMessage();

    expect(send).toHaveBeenCalledWith(conversation.id, 'Najlepsze wejście dnia', {
      scratchCovered: true,
      anonymous: true,
    });
  });

  it('sends and displays a chat image with the optional caption', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const conversation: Conversation = {
      id: 10,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: '',
      updatedAt: '2026-01-01T00:00:00Z',
    };
    const photoMessage: ChatMessage = {
      id: 4,
      conversationId: conversation.id,
      senderUsername: 'ada',
      content: 'Wspomnienia',
      sentAt: '2026-01-02T00:00:00Z',
      displayedAt: null,
      reactions: [],
      imageUrl: `/api/chats/${conversation.id}/messages/4/image`,
      audioUrl: null,
      readBy: [],
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    const sendImage = vi.spyOn(api, 'sendChatImage').mockReturnValue(of(photoMessage));
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.componentInstance.setActivePanel('chat');
    fixture.componentInstance.selectedConversation.set(conversation);
    fixture.componentInstance.conversations.set([conversation]);
    fixture.componentInstance.messageForm.controls.content.setValue('Wspomnienia');
    fixture.componentInstance.selectReply({ ...photoMessage, id: 8, content: 'Poprzednia wiadomość' });
    fixture.detectChanges();

    const file = new File(['image'], 'photo.png', { type: 'image/png' });
    const imageInput = fixture.nativeElement.querySelector(
      'input[type="file"][accept="image/png,image/jpeg"]',
    ) as HTMLInputElement;
    Object.defineProperty(imageInput, 'files', { configurable: true, value: [file] });
    imageInput.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    await vi.waitFor(() =>
      expect(sendImage).toHaveBeenCalledWith(conversation.id, file, 'Wspomnienia', {
        scratchCovered: false,
        anonymous: false,
        replyToId: 8,
      }),
    );
    expect(fixture.componentInstance.replyTarget()).toBeNull();
    expect(fixture.nativeElement.querySelector('.message-image')?.getAttribute('src')).toBe(
      photoMessage.imageUrl,
    );
    expect(fixture.componentInstance.conversations()[0].lastMessage).toBe('Wspomnienia');
    expect(fixture.componentInstance.messageForm.controls.content.value).toBe('');
  });

  it('records and sends a voice message', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const conversation: Conversation = {
      id: 10,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: '',
      updatedAt: '2026-01-01T00:00:00Z',
    };
    const voiceMessage: ChatMessage = {
      id: 5,
      conversationId: conversation.id,
      senderUsername: 'ada',
      content: '',
      sentAt: '2026-01-02T00:00:00Z',
      displayedAt: null,
      reactions: [],
      imageUrl: null,
      audioUrl: `/api/chats/${conversation.id}/messages/5/audio`,
      readBy: [],
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    const sendAudio = vi.spyOn(api, 'sendChatAudio').mockReturnValue(of(voiceMessage));
    const trackStop = vi.fn();
    const stream = { getTracks: () => [{ stop: trackStop }] } as unknown as MediaStream;
    const mediaDevicesDescriptor = Object.getOwnPropertyDescriptor(navigator, 'mediaDevices');
    Object.defineProperty(navigator, 'mediaDevices', {
      configurable: true,
      value: { getUserMedia: vi.fn().mockResolvedValue(stream) },
    });
    class FakeMediaRecorder {
      static isTypeSupported(type: string): boolean {
        return type.startsWith('audio/webm');
      }

      state: RecordingState = 'inactive';
      mimeType = 'audio/webm;codecs=opus';
      ondataavailable: ((event: BlobEvent) => void) | null = null;
      onerror: ((event: Event) => void) | null = null;
      onstop: ((event: Event) => void) | null = null;

      start(): void {
        this.state = 'recording';
      }

      stop(): void {
        this.state = 'inactive';
        this.ondataavailable?.({
          data: new Blob([new Uint8Array([0x1a, 0x45, 0xdf, 0xa3])], { type: 'audio/webm' }),
        } as BlobEvent);
        this.onstop?.(new Event('stop'));
      }
    }
    vi.stubGlobal('MediaRecorder', FakeMediaRecorder);

    try {
      const fixture = TestBed.createComponent(App);
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.componentInstance.setActivePanel('chat');
      fixture.componentInstance.selectedConversation.set(conversation);
      fixture.componentInstance.conversations.set([conversation]);
      fixture.componentInstance.selectReply({ ...voiceMessage, id: 8, content: 'Poprzednia wiadomość' });
      fixture.detectChanges();

      await fixture.componentInstance.startVoiceRecording();
      expect(fixture.componentInstance.recordingVoice()).toBe(true);
      fixture.componentInstance.stopVoiceRecording();

      expect(sendAudio).toHaveBeenCalledOnce();
      expect(sendAudio.mock.calls[0][0]).toBe(conversation.id);
      expect(sendAudio.mock.calls[0][1].type).toBe('audio/webm');
      expect(sendAudio.mock.calls[0][2]).toBe(8);
      expect(fixture.componentInstance.replyTarget()).toBeNull();
      expect(trackStop).toHaveBeenCalledOnce();
      expect(fixture.componentInstance.conversations()[0].lastMessage).toBe('🎤 Głosówka');
      fixture.detectChanges();
      const player = fixture.nativeElement.querySelector('.message-audio') as HTMLAudioElement;
      expect(player.getAttribute('src')).toBe(voiceMessage.audioUrl);
      expect(player.controls).toBe(true);
      expect(player.closest('.message-bubble')?.classList.contains('audio-message')).toBe(true);
      expect(player.closest('app-chat-message')?.classList.contains('audio-message')).toBe(true);
    } finally {
      vi.unstubAllGlobals();
      if (mediaDevicesDescriptor) {
        Object.defineProperty(navigator, 'mediaDevices', mediaDevicesDescriptor);
      } else {
        Reflect.deleteProperty(navigator, 'mediaDevices');
      }
    }
  });

  it('scrolls the message list to the newest incoming message', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));

    const conversation: Conversation = {
      id: 10,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: '',
      updatedAt: '2026-01-01T00:00:00Z',
    };
    const realtime = TestBed.inject(ChatRealtimeService);
    const fixture = TestBed.createComponent(App);
    fixture.componentInstance.setActivePanel('chat');
    fixture.componentInstance.selectedConversation.set(conversation);
    realtime.messages.set([
      {
        id: 1,
        conversationId: conversation.id,
        senderUsername: 'bea',
        content: 'Cześć!',
        sentAt: '2026-01-01T00:00:00Z',
        displayedAt: null,
        reactions: [],
        imageUrl: null,
        audioUrl: null,
        readBy: [],
      },
    ]);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const messageList = fixture.nativeElement.querySelector('.message-list') as HTMLElement;
    let scrollHeight = 300;
    let scrollTop = 0;
    Object.defineProperty(messageList, 'scrollHeight', {
      configurable: true,
      get: () => scrollHeight,
    });
    Object.defineProperty(messageList, 'scrollTop', {
      configurable: true,
      get: () => scrollTop,
      set: (value: number) => {
        scrollTop = value;
      },
    });

    realtime.messages.update((messages) => [
      ...messages,
      {
        id: 2,
        conversationId: conversation.id,
        senderUsername: 'ada',
        content: 'Hej!',
        sentAt: '2026-01-01T00:00:01Z',
        displayedAt: null,
        reactions: [],
        imageUrl: null,
        audioUrl: null,
        readBy: [],
      },
    ]);
    fixture.detectChanges();
    await fixture.whenStable();
    expect(scrollTop).toBe(300);

    scrollHeight = 600;
    realtime.messages.update((messages) => [
      ...messages,
      {
        id: 3,
        conversationId: conversation.id,
        senderUsername: 'bea',
        content: 'Co słychać?',
        sentAt: '2026-01-01T00:00:02Z',
        displayedAt: null,
        reactions: [],
        imageUrl: null,
        audioUrl: null,
        readBy: [],
      },
    ]);
    fixture.detectChanges();
    await fixture.whenStable();
    expect(scrollTop).toBe(600);

    scrollHeight = 700;
    fixture.componentInstance.onMessageContentLoaded();
    expect(scrollTop).toBe(700);

    scrollTop = 100;
    messageList.dispatchEvent(new Event('scroll'));
    scrollHeight = 900;
    realtime.messages.update((messages) =>
      messages.map((message) =>
        message.id === 3
          ? { ...message, reactions: [{ emoji: '😀', usernames: ['ada'] }] }
          : message,
      ),
    );
    fixture.detectChanges();
    await fixture.whenStable();
    expect(scrollTop).toBe(100);

    scrollHeight = 1100;
    fixture.componentInstance.onMessageContentLoaded();
    expect(scrollTop).toBe(100);
  });

  it('updates and reorders conversations when a realtime message arrives', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const firstConversation: Conversation = {
      id: 10,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: 'Stara wiadomość',
      updatedAt: '2026-01-01T00:00:00Z',
    };
    const secondConversation: Conversation = {
      id: 20,
      friend: { ...profile, id: 3, username: 'celia', displayName: 'Celia' },
      lastMessage: 'Nowsza wiadomość',
      updatedAt: '2026-01-02T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(api, 'getConversations').mockReturnValue(of([firstConversation, secondConversation]));

    const realtime = TestBed.inject(ChatRealtimeService);
    let receiveMessage: ((message: ChatMessage) => void) | undefined;
    vi.spyOn(realtime, 'connect').mockImplementation(
      (_onError, _onNotification, _onConnected, onMessage) => {
        receiveMessage = onMessage;
      },
    );

    const fixture = TestBed.createComponent(App);
    fixture.componentInstance.setActivePanel('chat');
    await fixture.whenStable();
    fixture.detectChanges();

    expect(
      fixture.componentInstance.conversations().map((conversation) => conversation.id),
    ).toEqual([secondConversation.id, firstConversation.id]);

    receiveMessage?.({
      id: 1,
      conversationId: firstConversation.id,
      senderUsername: 'bea',
      content: 'Właśnie odebrana wiadomość',
      sentAt: '2026-01-03T00:00:00Z',
      displayedAt: null,
      reactions: [],
      imageUrl: null,
      audioUrl: null,
      readBy: [],
    });
    fixture.detectChanges();

    expect(
      fixture.componentInstance.conversations().map((conversation) => conversation.id),
    ).toEqual([firstConversation.id, secondConversation.id]);
    expect(fixture.componentInstance.conversations()[0].lastMessage).toBe(
      'Właśnie odebrana wiadomość',
    );
    expect(
      (fixture.nativeElement.querySelector('.conversation-item') as HTMLElement).textContent,
    ).toContain('Właśnie odebrana wiadomość');
  });

  it('scrolls to the latest message each time a conversation is reopened', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const conversation: Conversation = {
      id: 10,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: 'Wiadomość 20',
      updatedAt: '2026-01-01T00:00:20Z',
    };
    const messages: ChatMessage[] = Array.from({ length: 20 }, (_, index) => ({
      id: index + 1,
      conversationId: conversation.id,
      senderUsername: 'bea',
      content: `Wiadomość ${index + 1}`,
      sentAt: `2026-01-01T00:00:${String(index + 1).padStart(2, '0')}Z`,
      displayedAt: null,
      reactions: [],
      imageUrl: null,
      audioUrl: null,
      readBy: [],
    }));
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(api, 'getMessages').mockReturnValue(of({ messages, hasMore: false }));

    const fixture = TestBed.createComponent(App);
    const component = fixture.componentInstance;
    component.setActivePanel('chat');
    component.conversations.set([conversation]);
    component.selectConversation(conversation);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const messageList = fixture.nativeElement.querySelector('.message-list') as HTMLElement;
    let scrollTop = 0;
    Object.defineProperty(messageList, 'scrollHeight', {
      configurable: true,
      get: () => 1200,
    });
    Object.defineProperty(messageList, 'clientHeight', {
      configurable: true,
      get: () => 300,
    });
    Object.defineProperty(messageList, 'scrollTop', {
      configurable: true,
      get: () => scrollTop,
      set: (value: number) => {
        scrollTop = value;
      },
    });

    scrollTop = 0;
    messageList.dispatchEvent(new Event('scroll'));
    component.selectConversation(conversation);
    fixture.detectChanges();
    await fixture.whenStable();

    expect(scrollTop).toBe(1200);
  });

  it('scrolls to the latest message when the chat panel becomes visible', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const conversation: Conversation = {
      id: 10,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: 'Wiadomość 20',
      updatedAt: '2026-01-01T00:00:20Z',
    };
    const messages: ChatMessage[] = Array.from({ length: 20 }, (_, index) => ({
      id: index + 1,
      conversationId: conversation.id,
      senderUsername: 'bea',
      content: `Wiadomość ${index + 1}`,
      sentAt: `2026-01-01T00:00:${String(index + 1).padStart(2, '0')}Z`,
      displayedAt: null,
      reactions: [],
      imageUrl: null,
      audioUrl: null,
      readBy: [],
    }));
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(api, 'getMessages').mockReturnValue(of({ messages, hasMore: false }));
    const originalScrollHeight = Object.getOwnPropertyDescriptor(
      HTMLElement.prototype,
      'scrollHeight',
    );
    const originalClientHeight = Object.getOwnPropertyDescriptor(
      HTMLElement.prototype,
      'clientHeight',
    );
    Object.defineProperty(HTMLElement.prototype, 'scrollHeight', {
      configurable: true,
      get: () => 1200,
    });
    Object.defineProperty(HTMLElement.prototype, 'clientHeight', {
      configurable: true,
      get: () => 300,
    });

    try {
      const fixture = TestBed.createComponent(App);
      const component = fixture.componentInstance;
      await fixture.whenStable();
      component.conversations.set([conversation]);
      component.selectConversation(conversation);
      fixture.detectChanges();
      await fixture.whenStable();

      expect(fixture.nativeElement.querySelector('.message-list')).toBeNull();

      component.setActivePanel('chat');
      fixture.detectChanges();
      const messageList = fixture.nativeElement.querySelector('.message-list') as HTMLElement;

      expect(messageList.scrollTop).toBeGreaterThanOrEqual(900);
    } finally {
      if (originalScrollHeight) {
        Object.defineProperty(HTMLElement.prototype, 'scrollHeight', originalScrollHeight);
      } else {
        Reflect.deleteProperty(HTMLElement.prototype, 'scrollHeight');
      }
      if (originalClientHeight) {
        Object.defineProperty(HTMLElement.prototype, 'clientHeight', originalClientHeight);
      } else {
        Reflect.deleteProperty(HTMLElement.prototype, 'clientHeight');
      }
    }
  });

  it('keeps bottom-scroll intent while conversation history is loading', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const conversation: Conversation = {
      id: 10,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: '',
      updatedAt: '2026-01-01T00:00:00Z',
    };
    const messages: ChatMessage[] = Array.from({ length: 20 }, (_, index) => ({
      id: index + 1,
      conversationId: conversation.id,
      senderUsername: 'bea',
      content: `Wiadomość ${index + 1}`,
      sentAt: `2026-01-01T00:00:${String(index + 1).padStart(2, '0')}Z`,
      displayedAt: null,
      reactions: [],
      imageUrl: null,
      audioUrl: null,
      readBy: [],
    }));
    const history = new Subject<{ messages: ChatMessage[]; hasMore: boolean }>();
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getMessages').mockReturnValue(history);

    const fixture = TestBed.createComponent(App);
    const component = fixture.componentInstance;
    component.setActivePanel('chat');
    component.conversations.set([conversation]);
    component.selectConversation(conversation);
    fixture.detectChanges();
    const messageList = fixture.nativeElement.querySelector('.message-list') as HTMLDivElement;
    let scrollTop = 0;
    Object.defineProperty(messageList, 'scrollHeight', {
      configurable: true,
      get: () => 1200,
    });
    Object.defineProperty(messageList, 'clientHeight', {
      configurable: true,
      get: () => 300,
    });
    Object.defineProperty(messageList, 'scrollTop', {
      configurable: true,
      get: () => scrollTop,
      set: (value: number) => {
        scrollTop = value;
      },
    });

    scrollTop = 600;
    messageList.dispatchEvent(new Event('scroll'));
    history.next({ messages, hasMore: false });
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(scrollTop).toBe(1200);
  });

  it('loads the previous message page at the top and preserves the scroll position', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const conversation: Conversation = {
      id: 10,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: '',
      updatedAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));
    const realtime = TestBed.inject(ChatRealtimeService);
    const api = TestBed.inject(SocialApiService);
    const currentPage: ChatMessage[] = Array.from({ length: 20 }, (_, index) => ({
      id: index + 21,
      conversationId: conversation.id,
      senderUsername: 'bea',
      content: `Message ${index + 21}`,
      sentAt: `2026-01-01T00:00:${String(index + 21).padStart(2, '0')}Z`,
      displayedAt: null,
      reactions: [],
      imageUrl: null,
      audioUrl: null,
      readBy: [],
    }));
    const olderPage: ChatMessage[] = Array.from({ length: 20 }, (_, index) => ({
      id: index + 1,
      conversationId: conversation.id,
      senderUsername: 'bea',
      content: `Message ${index + 1}`,
      sentAt: `2026-01-01T00:00:${String(index + 1).padStart(2, '0')}Z`,
      displayedAt: null,
      reactions: [],
      imageUrl: null,
      audioUrl: null,
      readBy: [],
    }));
    const getMessages = vi
      .spyOn(api, 'getMessages')
      .mockReturnValue(of({ messages: olderPage, hasMore: false }));
    const fixture = TestBed.createComponent(App);
    fixture.componentInstance.setActivePanel('chat');
    fixture.componentInstance.selectedConversation.set(conversation);
    fixture.componentInstance.hasOlderMessages.set(true);
    realtime.messages.set(currentPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const messageList = fixture.nativeElement.querySelector('.message-list') as HTMLElement;
    let scrollTop = 0;
    Object.defineProperty(messageList, 'scrollHeight', {
      configurable: true,
      get: () => messageList.querySelectorAll('.message-row').length * 50,
    });
    Object.defineProperty(messageList, 'scrollTop', {
      configurable: true,
      get: () => scrollTop,
      set: (value: number) => {
        scrollTop = value;
      },
    });
    scrollTop = 0;
    messageList.dispatchEvent(new Event('scroll'));
    fixture.detectChanges();
    await fixture.whenStable();

    expect(getMessages).toHaveBeenCalledWith(conversation.id, 21);
    expect(fixture.componentInstance.visibleMessages().map((message) => message.id)).toEqual([
      ...olderPage.map((message) => message.id),
      ...currentPage.map((message) => message.id),
    ]);
    expect(fixture.componentInstance.hasOlderMessages()).toBe(false);
    expect(scrollTop).toBe(olderPage.length * 50);
  });

  it('inserts a chosen emoji at the message cursor', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));

    const conversation: Conversation = {
      id: 10,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: '',
      updatedAt: '2026-01-01T00:00:00Z',
    };
    const fixture = TestBed.createComponent(App);
    fixture.componentInstance.setActivePanel('chat');
    fixture.componentInstance.selectedConversation.set(conversation);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const app = fixture.componentInstance;
    const input = fixture.nativeElement.querySelector(
      'textarea[formControlName="content"]',
    ) as HTMLTextAreaElement;
    app.messageForm.controls.content.setValue('Hello');
    fixture.detectChanges();
    input.focus();
    fixture.detectChanges();
    const composer = fixture.nativeElement.querySelector('.composer') as HTMLFormElement;
    expect(composer.classList.contains('composer-focused')).toBe(true);

    const actionsToggle = fixture.nativeElement.querySelector(
      '.composer-actions-toggle',
    ) as HTMLButtonElement;
    actionsToggle.click();
    fixture.detectChanges();
    expect(composer.classList.contains('composer-actions-expanded')).toBe(true);
    expect(actionsToggle.getAttribute('aria-expanded')).toBe('true');
    actionsToggle.click();
    fixture.detectChanges();
    expect(composer.classList.contains('composer-actions-expanded')).toBe(false);
    expect(actionsToggle.getAttribute('aria-expanded')).toBe('false');

    const mobileEmojiToggle = fixture.nativeElement.querySelector(
      '.mobile-emoji-toggle',
    ) as HTMLButtonElement;
    expect(mobileEmojiToggle.getAttribute('aria-label')).toBe('Wybierz emoji');
    input.setSelectionRange(1, 3);

    const toggle = fixture.nativeElement.querySelector('.emoji-toggle') as HTMLButtonElement;
    toggle.click();
    fixture.detectChanges();
    expect(toggle.getAttribute('aria-expanded')).toBe('true');

    const emojiButton = fixture.nativeElement.querySelector('.emoji-option') as HTMLButtonElement;
    emojiButton.click();
    fixture.detectChanges();

    expect(app.messageForm.controls.content.value).toBe('H😀lo');
    expect(input.selectionStart).toBe(3);
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
  });

  it('saves a reaction and updates the message', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));

    const conversation: Conversation = {
      id: 10,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: '',
      updatedAt: '2026-01-01T00:00:00Z',
    };
    const message = {
      id: 12,
      conversationId: conversation.id,
      senderUsername: 'bea',
      content: 'Hello!',
      sentAt: '2026-01-01T00:00:00Z',
      displayedAt: null,
      reactions: [{ emoji: '❤️', usernames: ['bea'] }],
      imageUrl: null,
      audioUrl: null,
      readBy: [],
    };
    const updatedMessage = {
      ...message,
      reactions: [
        { emoji: '❤️', usernames: ['bea'] },
        { emoji: '😀', usernames: ['ada'] },
      ],
    };
    const updatedMessageAfterRemoval = {
      ...message,
      reactions: [{ emoji: '❤️', usernames: ['bea'] }],
    };
    const realtime = TestBed.inject(ChatRealtimeService);
    realtime.messages.set([message]);
    const api = TestBed.inject(SocialApiService);
    const toggleReaction = vi
      .spyOn(api, 'toggleMessageReaction')
      .mockReturnValueOnce(of(updatedMessage))
      .mockReturnValueOnce(of(updatedMessageAfterRemoval));
    const fixture = TestBed.createComponent(App);
    fixture.componentInstance.setActivePanel('chat');
    fixture.componentInstance.selectedConversation.set(conversation);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.message-reaction-toggle')).toBeTruthy();
    const reactionToggle = fixture.nativeElement.querySelector(
      '.message-reaction-toggle',
    ) as HTMLButtonElement;
    reactionToggle.click();
    fixture.detectChanges();
    const reactionOptions = fixture.nativeElement.querySelectorAll(
      '.message-reaction-picker-options .emoji-option',
    ) as NodeListOf<HTMLButtonElement>;
    expect(reactionOptions).toHaveLength(7);
    expect(Array.from(reactionOptions).map((button) => button.textContent?.trim())).toContain('😮');
    const emojiButton = reactionOptions[0];
    emojiButton.click();
    fixture.detectChanges();
    await fixture.whenStable();

    expect(toggleReaction).toHaveBeenCalledWith(conversation.id, message.id, '😀');
    expect(realtime.messages()[0].reactions).toEqual(updatedMessage.reactions);
    expect(fixture.nativeElement.querySelector('.reaction-chip.selected')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('.message-reaction-toggle')).toBeNull();

    const myReactionChip = fixture.nativeElement.querySelector(
      '.reaction-chip.selected',
    ) as HTMLButtonElement;
    myReactionChip.click();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(toggleReaction).toHaveBeenCalledTimes(2);
    expect(realtime.messages()[0].reactions).toEqual(updatedMessageAfterRemoval.reactions);
    expect(fixture.nativeElement.querySelector('.message-reaction-toggle')).toBeTruthy();
  });

  it('keeps reactions on the latest incoming message and expanded messages', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(profile));

    const conversation: Conversation = {
      id: 10,
      friend: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      lastMessage: '',
      updatedAt: '2026-01-01T00:00:00Z',
    };
    const incomingMessage: ChatMessage = {
      id: 11,
      conversationId: conversation.id,
      senderUsername: 'bea',
      content: 'Earlier',
      sentAt: '2026-01-01T00:00:00Z',
      displayedAt: null,
      reactions: [],
      imageUrl: null,
      audioUrl: null,
      readBy: [],
    };
    const latestSentMessage: ChatMessage = {
      ...incomingMessage,
      id: 12,
      senderUsername: 'ada',
      content: 'Sent by me',
    };
    const latestIncomingMessage: ChatMessage = {
      ...incomingMessage,
      id: 13,
      content: 'Latest received',
    };
    const voiceMessage: ChatMessage = {
      ...incomingMessage,
      id: 14,
      content: '',
      audioUrl: '/api/chats/10/messages/14/audio',
    };
    TestBed.inject(ChatRealtimeService).messages.set([
      incomingMessage,
      latestSentMessage,
      latestIncomingMessage,
      voiceMessage,
    ]);

    const fixture = TestBed.createComponent(App);
    fixture.componentInstance.setActivePanel('chat');
    fixture.componentInstance.selectedConversation.set(conversation);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const bubbles = fixture.nativeElement.querySelectorAll(
      '.message-bubble',
    ) as NodeListOf<HTMLElement>;
    expect(fixture.nativeElement.querySelectorAll('.message-meta-collapse.expanded')).toHaveLength(
      1,
    );
    expect(
      bubbles[0].closest('.message-row')?.querySelector('.message-reaction-toggle'),
    ).toBeNull();
    expect(
      bubbles[2].closest('.message-row')?.querySelector('.message-reaction-toggle'),
    ).toBeNull();
    expect(
      bubbles[1].closest('.message-row')?.querySelector('.message-reaction-toggle'),
    ).toBeTruthy();
    expect(
      bubbles[3].closest('.message-row')?.querySelector('.message-reaction-toggle'),
    ).toBeTruthy();
    expect(bubbles[1].getAttribute('aria-expanded')).toBe('true');
    expect(bubbles[0].getAttribute('aria-expanded')).toBe('false');

    bubbles[0].dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true }));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('.message-meta-collapse.expanded')).toHaveLength(
      2,
    );
    expect(
      bubbles[0].closest('.message-row')?.querySelector('.message-reaction-toggle'),
    ).toBeTruthy();

    bubbles[0].click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('.message-meta-collapse.expanded')).toHaveLength(
      1,
    );

    const audio = bubbles[3].querySelector('audio') as HTMLAudioElement;
    audio.dispatchEvent(new Event('click', { bubbles: true }));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('.message-meta-collapse.expanded')).toHaveLength(
      1,
    );
    expect(
      bubbles[3].closest('.message-row')?.querySelector('.message-reaction-toggle'),
    ).toBeTruthy();

    bubbles[2].click();
    fixture.detectChanges();
    expect(
      bubbles[2].closest('.message-row')?.querySelector('.message-reaction-toggle'),
    ).toBeTruthy();
    bubbles[2].click();
    fixture.detectChanges();
    expect(
      bubbles[2].closest('.message-row')?.querySelector('.message-reaction-toggle'),
    ).toBeNull();
    expect(
      bubbles[3].closest('.message-row')?.querySelector('.message-reaction-toggle'),
    ).toBeTruthy();
  });

  it('does not show the sign-in form while restoring a session', () => {
    const auth = TestBed.inject(AuthService);
    const initialization = new Subject<Profile>();
    vi.spyOn(auth, 'initialize').mockReturnValue(initialization);
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Sprawdzam Twoją sesję');
    expect(fixture.nativeElement.querySelector('input[autocomplete="username"]')).toBeFalsy();

    initialization.error(new HttpErrorResponse({ status: 401 }));
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('input[autocomplete="username"]')).toBeTruthy();
  });

  it('does not treat a backend connection failure as a logged-out session', () => {
    const auth = TestBed.inject(AuthService);
    const initialization = new Subject<Profile>();
    vi.spyOn(auth, 'initialize').mockReturnValue(initialization);
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    initialization.error(new HttpErrorResponse({ status: 0 }));
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Nie można połączyć się z serwerem');
    expect(fixture.nativeElement.querySelector('input[autocomplete="username"]')).toBeFalsy();
  });

  it('keeps the session active when only the notifications endpoint fails', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(api, 'getNotifications').mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401 })),
    );

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(auth.currentUser()).toEqual(profile);
    expect(fixture.nativeElement.querySelector('.topbar')).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('Nie udało się pobrać powiadomień');
  });

  it('shows registration fields when registration is selected', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const buttons = fixture.nativeElement.querySelectorAll(
      'button',
    ) as NodeListOf<HTMLButtonElement>;
    const registerButton = Array.from(buttons).find((button) =>
      button.textContent?.includes('Rejestracja'),
    );

    registerButton?.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('input[type="email"]')).toBeTruthy();
  });

  it('explains why registration fields are invalid', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    fixture.componentInstance.setRegisterMode(true);
    const form = fixture.componentInstance.authForm;
    form.controls.displayName.setValue('a'.repeat(61));
    form.controls.username.setValue('ab!');
    form.controls.email.setValue('invalid-email');
    form.controls.password.setValue('short');
    form.markAllAsTouched();
    fixture.detectChanges();

    const errors = Array.from(
      fixture.nativeElement.querySelectorAll('mat-error') as NodeListOf<HTMLElement>,
    ).map((error) => error.textContent);

    expect(errors).toContain('Nazwa wyświetlana może mieć maksymalnie 60 znaków.');
    expect(errors).toContain('Użyj od 3 do 30 znaków: liter bez polskich znaków, cyfr lub _.');
    expect(errors).toContain('Wpisz poprawny adres e-mail, np. osoba@example.com.');
    expect(errors).toContain('Hasło musi mieć co najmniej 8 znaków.');
  });

  it('enables notification sounds by default', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));

    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();

    expect(fixture.componentInstance.notificationSoundEnabled()).toBe(true);
  });

  it('keeps notification sounds disabled when explicitly disabled before', async () => {
    localStorage.setItem('bebok.notification-sound', 'false');
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));

    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();

    expect(fixture.componentInstance.notificationSoundEnabled()).toBe(false);
  });

  it('does not log out when saving status returns a transient 401', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(api, 'updateStatus').mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401, url: '/api/profile/status' })),
    );

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.componentInstance.statusForm.patchValue({
      availability: 'BUSY',
      customStatus: 'Test',
    });
    fixture.componentInstance.saveStatus();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(auth.currentUser()).toEqual(profile);
    expect(fixture.nativeElement.querySelector('.auth-screen')).toBeFalsy();
  });

  it('does not log out when marking a notification read returns a transient 401', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const notification: AppNotification = {
      id: 5,
      type: 'NEW_MESSAGE',
      user: { ...profile, id: 2, username: 'dave', displayName: 'Dave' },
      createdAt: '2026-01-02T00:00:00Z',
      read: false,
      friendRequestId: null,
      conversationId: 7,
      messagePreview: 'Hej',
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(api, 'getNotifications').mockReturnValue(of([notification]));
    vi.spyOn(api, 'markNotificationRead').mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401, url: '/api/notifications/5/read' })),
    );

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.componentInstance.openNotification(notification);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(auth.currentUser()).toEqual(profile);
    expect(fixture.nativeElement.querySelector('.auth-screen')).toBeFalsy();
  });

  it('shows unread join notifications and marks them as read', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const notification: AppNotification = {
      id: 5,
      type: 'NEW_USER_JOINED',
      user: { ...profile, id: 2, username: 'new_user', displayName: 'New User' },
      createdAt: '2026-01-02T00:00:00Z',
      read: false,
      friendRequestId: null,
      conversationId: null,
      messagePreview: null,
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(api, 'getNotifications').mockReturnValue(of([notification]));
    const markRead = vi
      .spyOn(api, 'markNotificationRead')
      .mockReturnValue(of({ ...notification, read: true }));

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const toggle = fixture.nativeElement.querySelector('.notification-toggle') as HTMLButtonElement;
    expect(toggle.getAttribute('aria-label')).toBe('Powiadomienia, nieprzeczytane: 1');
    expect(toggle.querySelector('.notification-bell')).toBeTruthy();
    toggle?.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.notification-count')?.textContent).toBe('1');
    const notificationButton = fixture.nativeElement.querySelector(
      '.notification-item',
    ) as HTMLButtonElement;
    notificationButton.click();
    fixture.detectChanges();

    expect(markRead).toHaveBeenCalledWith(notification.id);
    expect(fixture.nativeElement.querySelector('.notification-count')).toBeFalsy();
    expect(fixture.nativeElement.querySelector('.notification-item')).toBeFalsy();
  });

  it('clears notifications through the API and removes them from the panel', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const notification: AppNotification = {
      id: 5,
      type: 'NEW_MESSAGE',
      user: { ...profile, id: 2, username: 'bea', displayName: 'Bea' },
      createdAt: '2026-01-02T00:00:00Z',
      read: false,
      friendRequestId: null,
      conversationId: 7,
      messagePreview: 'x'.repeat(300),
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(api, 'getNotifications')
      .mockReturnValueOnce(of([notification]))
      .mockReturnValue(of([]));
    const clearNotifications = vi.spyOn(api, 'clearNotifications').mockReturnValue(of(undefined));

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    fixture.componentInstance.toggleNotifications();
    fixture.detectChanges();
    const summary = fixture.nativeElement.querySelector('.notification-summary') as HTMLSpanElement;
    expect(summary.textContent).toContain('x'.repeat(100));
    expect(summary.classList.contains('notification-summary')).toBe(true);

    (fixture.nativeElement.querySelector('.clear-notifications') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(clearNotifications).toHaveBeenCalledOnce();
    expect(fixture.componentInstance.notifications()).toEqual([]);
    expect(fixture.nativeElement.querySelector('.notification-item')).toBeFalsy();
    expect(fixture.nativeElement.querySelector('.clear-notifications')).toBeFalsy();
  });

  it('does not show notifications already marked as read by the server', async () => {
    const profile: Profile = {
      id: 1,
      username: 'ada',
      displayName: 'Ada',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
    };
    const notification: AppNotification = {
      id: 5,
      type: 'NEW_USER_JOINED',
      user: { ...profile, id: 2, username: 'new_user', displayName: 'New User' },
      createdAt: '2026-01-02T00:00:00Z',
      read: true,
      friendRequestId: null,
      conversationId: null,
      messagePreview: null,
    };
    const auth = TestBed.inject(AuthService);
    auth.currentUser.set(profile);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(profile));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(profile));
    vi.spyOn(api, 'getNotifications').mockReturnValue(of([notification]));

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.componentInstance.notifications()).toEqual([]);
  });

  it('shows the friend presence and custom status in the chat header', async () => {
    const profile: Profile = {
      id: 2,
      username: 'bea',
      displayName: 'Bea',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: 'W pracy',
      createdAt: '2026-01-01T00:00:00Z',
      online: false,
    };
    const auth = TestBed.inject(AuthService);
    const currentUser = { ...profile, id: 1, username: 'ada', displayName: 'Ada' };
    auth.currentUser.set(currentUser);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(currentUser));
    vi.spyOn(TestBed.inject(SocialApiService), 'getProfile').mockReturnValue(of(currentUser));

    const fixture = TestBed.createComponent(App);
    TestBed.inject(ChatRealtimeService).connectionState.set('connected');
    fixture.componentInstance.setActivePanel('chat');
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.componentInstance.selectedConversation.set({
      id: 7,
      friend: profile,
      lastMessage: '',
      updatedAt: '2026-01-02T00:00:00Z',
    } satisfies Conversation);
    fixture.detectChanges();

    const nameRow = fixture.nativeElement.querySelector('.chat-name-row') as HTMLElement;
    expect(nameRow.querySelector('h2')?.textContent).toContain('Bea');
    expect(fixture.nativeElement.querySelector('.presence-label')?.textContent).toContain(
      'Offline',
    );
    expect(
      fixture.nativeElement
        .querySelector('.presence-label')
        ?.classList.contains('presence-offline'),
    ).toBe(true);
    expect(nameRow.querySelector('.connection-label')).toBeNull();
    expect(fixture.nativeElement.querySelector('.friend-status-message')).toBeNull();

    fixture.componentInstance.selectedConversation.update((conversation) =>
      conversation
        ? {
            ...conversation,
            friend: conversation.friend ? { ...conversation.friend, online: true } : null,
          }
        : null,
    );
    fixture.detectChanges();
    const customStatus = fixture.nativeElement.querySelector(
      '.friend-status-message',
    ) as HTMLElement;
    expect(
      fixture.nativeElement
        .querySelector('.presence-label')
        ?.classList.contains('presence-offline'),
    ).toBe(false);
    expect(customStatus.textContent).toContain('💬');
    expect(customStatus.textContent).toContain('W pracy');
  });

  it('shows the online status indicator in the friends tab', async () => {
    const profile: Profile = {
      id: 2,
      username: 'bea',
      displayName: 'Bea',
      bio: '',
      photoUrl: null,
      availability: 'AVAILABLE',
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
      online: true,
    };
    const auth = TestBed.inject(AuthService);
    const currentUser = { ...profile, id: 1, username: 'ada', displayName: 'Ada' };
    auth.currentUser.set(currentUser);
    vi.spyOn(auth, 'initialize').mockReturnValue(of(currentUser));
    const api = TestBed.inject(SocialApiService);
    vi.spyOn(api, 'getProfile').mockReturnValue(of(currentUser));
    vi.spyOn(api, 'getFriends').mockReturnValue(of([profile]));

    const fixture = TestBed.createComponent(App);
    fixture.componentInstance.activePanel.set('people');
    fixture.componentInstance.friends.set([profile]);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const friendPresence = fixture.nativeElement.querySelector(
      '.friends-card .presence-copy',
    ) as HTMLElement;
    expect(friendPresence.textContent).toContain('Dostępny');
    expect(friendPresence.querySelector('.presence-dot')?.classList.contains('online')).toBe(true);
    expect(friendPresence.classList.contains('presence-offline')).toBe(false);
  });

  it('sorts friends by available, AFK, then unavailable status', () => {
    const makeFriend = (
      id: number,
      displayName: string,
      availability: Profile['availability'],
      online: boolean,
    ): Profile => ({
      id,
      username: displayName.toLowerCase(),
      displayName,
      bio: '',
      photoUrl: null,
      availability,
      customStatus: '',
      createdAt: '2026-01-01T00:00:00Z',
      online,
    });

    const component = TestBed.createComponent(App).componentInstance;
    component.friends.set([
      makeFriend(1, 'Offline', 'AVAILABLE', false),
      makeFriend(2, 'Away', 'AFK', true),
      makeFriend(3, 'Available', 'AVAILABLE', true),
      makeFriend(4, 'Busy', 'BUSY', true),
    ]);

    expect(component.sortedFriends().map((friend) => friend.displayName)).toEqual([
      'Available',
      'Away',
      'Offline',
      'Busy',
    ]);
  });
});
