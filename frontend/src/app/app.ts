import { DatePipe, DOCUMENT } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  DestroyRef,
  HostListener,
  afterNextRender,
  afterRenderEffect,
  computed,
  effect,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import {
  AbstractControl,
  FormBuilder,
  ValidationErrors,
  ValidatorFn,
  Validators,
} from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { TimeoutError, forkJoin, from, switchMap, timeout } from 'rxjs';
import { AuthService } from './auth.service';
import { ChatRealtimeService } from './chat-realtime.service';
import { ImageCompressionService, MAX_IMAGE_SOURCE_BYTES } from './image-compression.service';
import { PushNotificationService } from './push-notification.service';
import { SocialApiService } from './social-api.service';
import { ProfileAvatar } from './profile-avatar';
import { AuthScreenComponent } from './auth/auth-screen.component';
import { AppNavigationComponent } from './navigation/app-navigation.component';
import { FeedScreenComponent } from './screens/feed-screen.component';
import { PeopleScreenComponent } from './screens/people-screen.component';
import { SettingsScreenComponent } from './screens/settings-screen.component';
import { AdminScreenComponent } from './screens/admin-screen.component';
import { ProfileScreenComponent } from './screens/profile-screen.component';
import { ChatScreenComponent } from './screens/chat-screen.component';
import { EventsScreenComponent } from './screens/events-screen.component';
import { AppUpdateService } from './app-update.service';
import {
  AdminUser,
  AccountSettings,
  AppNotification,
  ChatMessage,
  ChatReply,
  Conversation,
  FriendRequest,
  PostFeedPage,
  PostComment,
  PostLiker,
  PresenceStatus,
  PresenceUpdate,
  Profile,
  SocialPost,
  GroupChangeEvent,
  GroupChangeProposal,
  GroupCardStatus,
} from './social.models';

type Panel = 'home' | 'chat' | 'people' | 'events' | 'profile' | 'settings' | 'admin';
type AdminTab = 'users' | 'posts';
type ThemePreference = 'light' | 'dark';
const LAST_THEME_STORAGE_KEY = 'bebok.theme.last';

const matchingPasswords: ValidatorFn = (control: AbstractControl): ValidationErrors | null => {
  const newPassword = control.get('newPassword')?.value;
  const confirmation = control.get('confirmation')?.value;
  return !confirmation || newPassword === confirmation ? null : { passwordMismatch: true };
};
const PUSH_DETACH_BEFORE_LOGOUT_TIMEOUT_MS = 2000;

const POST_SAVE_TIMEOUT_MS = 30_000;
const MAX_VOICE_RECORDING_SECONDS = 120;
const MAX_VOICE_MESSAGE_BYTES = 5 * 1024 * 1024;

@Component({
  imports: [
    DatePipe,
    MatButtonModule,
    ProfileAvatar,
    AuthScreenComponent,
    AppNavigationComponent,
    FeedScreenComponent,
    PeopleScreenComponent,
    SettingsScreenComponent,
    AdminScreenComponent,
    ProfileScreenComponent,
    ChatScreenComponent,
    EventsScreenComponent,
  ],
  host: {
    '[class.chat-active]': "activePanel() === 'chat' && !!auth.currentUser()",
    '[class.chat-list-active]':
      "activePanel() === 'chat' && !!auth.currentUser() && (mobileConversationListOpen() || !selectedConversation())",
    '[class.group-settings-active]':
      "activePanel() === 'chat' && !!auth.currentUser() && !!selectedConversation()?.group && groupSettingsOpen()",
  },
  selector: 'app-root',
  styleUrl: './app.scss',
  templateUrl: './app.html',
})
export class App {
  readonly screenController = this;
  private readonly appUpdate = inject(AppUpdateService);
  readonly auth = inject(AuthService);
  readonly realtime = inject(ChatRealtimeService);
  readonly pushNotifications = inject(PushNotificationService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly imageCompression = inject(ImageCompressionService);
  private readonly document = inject(DOCUMENT);
  private readonly api = inject(SocialApiService);
  private readonly formBuilder = inject(FormBuilder);

  readonly activePanel = signal<Panel>('home');
  readonly initialEventId = signal<number | null>(null);
  private readonly documentVisible = signal(false);
  readonly theme = signal<ThemePreference>('dark');
  readonly authReady = signal(false);
  readonly sessionError = signal('');
  readonly registerMode = signal(false);
  readonly busy = signal(false);
  readonly errorMessage = signal('');
  readonly successMessage = signal('');
  readonly notificationsOpen = signal(false);
  readonly mobileMenuOpen = signal(false);
  readonly groupCreationOpen = signal(false);
  readonly selectedGroupMemberIds = signal<Set<number>>(new Set());
  readonly groupSettingsOpen = signal(false);
  readonly groupChangeProposals = signal<GroupChangeProposal[]>([]);
  readonly groupCards = signal<GroupCardStatus[]>([]);
  readonly groupCardsLoaded = signal(false);
  readonly groupCardsError = signal(false);
  private groupCardsRevision = 0;
  private readonly blockedDrafts = new Map<number, { content: string; replyToId?: number }>();
  private readonly replySnapshots = new Map<string, ChatReply>();
  readonly replyTarget = signal<ChatReply | null>(null);
  readonly cardClock = signal(Date.now());
  readonly ownCardStatus = computed(() =>
    this.groupCards().find((card) => card.userId === this.auth.currentUser()?.id),
  );
  readonly chatBlocked = computed(() => {
    if (!this.selectedConversation()?.group) return false;
    if (!this.groupCardsLoaded()) return true;
    const until = this.ownCardStatus()?.blockedUntil;
    return !!until && Date.parse(until) > this.cardClock();
  });
  readonly cardCountdown = computed(() => {
    const until = this.ownCardStatus()?.blockedUntil;
    if (!until) return null;
    const seconds = Math.max(0, Math.ceil((Date.parse(until) - this.cardClock()) / 1000));
    const minutes = Math.floor(seconds / 60).toString().padStart(2, '0');
    return `${minutes}:${(seconds % 60).toString().padStart(2, '0')}`;
  });
  readonly proposingGroupChange = signal(false);
  readonly scratchMessageMode = signal(false);
  readonly anonymousMessageMode = signal(false);
  readonly reactionPickerMessageId = signal<number | null>(null);
  private readonly messageMetaOverrides = signal(new Map<number, boolean>());
  readonly pendingReactionMessageIds = signal<Set<number>>(new Set());
  readonly sendingImage = signal(false);
  readonly recordingVoice = signal(false);
  readonly recordingVoiceSeconds = signal(0);
  readonly sendingVoice = signal(false);
  readonly loadingOlderMessages = signal(false);
  readonly hasOlderMessages = signal(false);
  readonly realtimeError = signal('');
  readonly notifications = signal<AppNotification[]>([]);
  readonly clearingNotifications = signal(false);
  readonly viewedProfileFollowed = signal(false);
  readonly followStatusLoading = signal(false);
  readonly followMutationPending = signal(false);
  readonly accountSettingsLoading = signal(false);
  readonly adminUsers = signal<AdminUser[]>([]);
  readonly adminPosts = signal<SocialPost[]>([]);
  readonly adminLoading = signal(false);
  readonly adminMutationPending = signal(false);
  readonly adminPasswordTarget = signal<AdminUser | null>(null);
  readonly adminTab = signal<AdminTab>('users');
  readonly notificationSoundEnabled = signal(true);
  readonly friends = signal<Profile[]>([]);
  readonly sortedFriends = computed(() =>
    [...this.friends()].sort(
      (first, second) => this.friendSortPriority(first) - this.friendSortPriority(second),
    ),
  );
  readonly unreadNotifications = computed(
    () => this.notifications().filter((notification) => !notification.read).length,
  );
  readonly requests = signal<FriendRequest[]>([]);
  readonly searchResults = signal<Profile[]>([]);
  readonly suggestions = signal<Profile[]>([]);
  readonly conversations = signal<Conversation[]>([]);
  readonly selectedConversation = signal<Conversation | null>(null);
  readonly mobileConversationListOpen = signal(false);
  readonly viewedProfile = signal<Profile | null>(null);
  readonly feedPosts = signal<SocialPost[]>([]);
  readonly focusedPost = signal<SocialPost | null>(null);
  readonly displayedFeedPosts = computed(() => {
    const post = this.focusedPost();
    return post ? [post] : this.feedPosts();
  });
  readonly feedSearchInput = signal('');
  readonly feedSearchQuery = signal('');
  readonly loadingFeedPosts = signal(false);
  readonly hasMoreFeedPosts = signal(false);
  readonly profilePosts = signal<SocialPost[]>([]);
  readonly postComments = signal<Record<number, PostComment[]>>({});
  readonly postLikers = signal<Record<number, PostLiker[]>>({});
  readonly activePostLikerTooltipId = signal<number | null>(null);
  readonly expandedPostIds = signal<Set<number>>(new Set());
  readonly postCommentsHasMore = signal<Record<number, boolean>>({});
  readonly postCommentsLoading = signal<Set<number>>(new Set());
  readonly commentDrafts = signal<Record<number, string>>({});
  readonly postingCommentIds = signal<Set<number>>(new Set());
  readonly pendingPostLikeIds = signal<Set<number>>(new Set());
  readonly pendingPostCommentLikeIds = signal<Set<number>>(new Set());
  readonly postLikersLoading = signal<Set<number>>(new Set());
  readonly profileEditorOpen = signal(false);
  readonly statusEditorOpen = signal(false);
  readonly savingPost = signal(false);
  readonly editingPostId = signal<number | null>(null);
  readonly selectedPostImage = signal<File | null>(null);
  readonly removeExistingPostImage = signal(false);
  readonly editingPost = computed(
    () =>
      this.feedPosts().find((post) => post.id === this.editingPostId()) ??
      this.profilePosts().find((post) => post.id === this.editingPostId()) ??
      (this.focusedPost()?.id === this.editingPostId() ? this.focusedPost() : null) ??
      null,
  );
  private profilePostsRequestId = 0;
  private feedRequestId = 0;
  private focusedPostRequestId = 0;
  private feedSearchTimer?: ReturnType<typeof setTimeout>;
  private errorNoticeTimer?: ReturnType<typeof setTimeout>;
  private successNoticeTimer?: ReturnType<typeof setTimeout>;
  private profileReturnPanel: Panel = 'home';
  private followStatusRequestId = 0;
  private readonly removedNotificationIds = new Set<number>();
  private accountSettingsLoaded = false;
  private realtimeHasConnected = false;
  readonly groupName = this.formBuilder.nonNullable.control('', [Validators.maxLength(60)]);
  readonly groupCrownTitle = this.formBuilder.nonNullable.control('', [
    Validators.maxLength(60),
  ]);
  readonly groupSettingsName = this.formBuilder.nonNullable.control('', [
    Validators.maxLength(60),
  ]);
  readonly groupSettingsCrownTitle = this.formBuilder.nonNullable.control('', [
    Validators.maxLength(60),
  ]);
  private readonly chatScreen = viewChild(ChatScreenComponent);
  private typingTimer?: ReturnType<typeof setTimeout>;
  private typingConversationId?: number;
  private previousMessageScrollHeight = 0;
  private shouldStickToMessageBottom = true;
  private voiceRecorder: MediaRecorder | null = null;
  private voiceStream: MediaStream | null = null;
  private voiceChunks: Blob[] = [];
  private voiceRecordingTimer?: ReturnType<typeof setInterval>;
  private voiceRecordingStartedAt = 0;
  private voiceConversationId: number | null = null;
  private voiceShouldSend = false;
  readonly visibleMessages = computed(() => {
    const conversationId = this.selectedConversation()?.id;
    return conversationId === undefined
      ? []
      : this.realtime.messages().filter((message) => message.conversationId === conversationId);
  });
  readonly latestSentMessageId = computed(() => {
    const username = this.auth.currentUser()?.username;
    return username
      ? (this.visibleMessages()
          .filter((message) => message.senderUsername === username)
          .at(-1)?.id ?? null)
      : null;
  });
  readonly latestIncomingMessageId = computed(() => {
    const username = this.auth.currentUser()?.username.toLowerCase();
    return username
      ? (this.visibleMessages()
          .filter(
            (message) =>
              message.anonymous || message.senderUsername?.toLowerCase() !== username,
          )
          .at(-1)?.id ?? null)
      : null;
  });
  readonly postForm = this.formBuilder.nonNullable.group({
    content: ['', [Validators.maxLength(2000)]],
  });
  readonly postContent = this.postForm.controls.content;
  readonly typingParticipants = computed(() => {
    const conversation = this.selectedConversation();
    if (!conversation) {
      return [];
    }

    const participants =
      conversation.participants ?? (conversation.friend ? [conversation.friend] : []);
    const peerUsernames = new Set(
      participants
        .filter((participant) => participant.username !== this.auth.currentUser()?.username)
        .map((participant) => participant.username.toLowerCase()),
    );
    return this.realtime
      .typingStatuses()
      .filter(
        (status) =>
          status.conversationId === conversation.id &&
          status.typing &&
          peerUsernames.has(status.username.toLowerCase()),
      );
  });
  readonly friendTyping = computed(() => this.typingParticipants().length > 0);
  private readonly messageScrollKey = computed(() => {
    const messages = this.visibleMessages();
    return `${this.activePanel()}:${this.mobileConversationListOpen()}:${this.conversationSelectionVersion()}:${this.selectedConversation()?.id ?? ''}:${this.messageHistoryLoadedId() ?? ''}:${messages.length}:${
      messages.at(-1)?.id ?? ''
    }`;
  });
  private readonly conversationSelectionVersion = signal(0);
  private readonly messageHistoryLoadedId = signal<number | null>(null);
  private forcedScrollConversationId: number | null = null;
  private lastMessageScrollKey = '';
  private preserveMessageScroll = false;
  private messageHistoryRequestId = 0;

  readonly authForm = this.formBuilder.nonNullable.group({
    displayName: [''],
    username: ['', [Validators.required, Validators.pattern(/^[a-zA-Z0-9_]{3,30}$/)]],
    email: [''],
    password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
  });
  readonly profileForm = this.formBuilder.nonNullable.group({
    displayName: ['', [Validators.required, Validators.maxLength(60)]],
    bio: ['', [Validators.maxLength(500)]],
  });
  readonly statusForm = this.formBuilder.nonNullable.group({
    availability: ['AVAILABLE' as PresenceStatus, [Validators.required]],
    customStatus: ['', [Validators.maxLength(30)]],
  });
  readonly availabilityOptions: { value: PresenceStatus; label: string }[] = [
    { value: 'AVAILABLE', label: 'Dostępny' },
    { value: 'AFK', label: 'Zaraz wracam (AFK)' },
    { value: 'BUSY', label: 'Zajęty' },
    { value: 'INVISIBLE', label: 'Niewidoczny' },
  ];
  readonly searchForm = this.formBuilder.nonNullable.group({
    query: [''],
  });
  readonly accountForm = this.formBuilder.nonNullable.group({
    username: ['', [Validators.required, Validators.pattern(/^[a-zA-Z0-9_]{3,30}$/)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    currentPassword: ['', [Validators.required, Validators.maxLength(72)]],
  });
  readonly passwordForm = this.formBuilder.nonNullable.group(
    {
      currentPassword: ['', [Validators.required, Validators.maxLength(72)]],
      newPassword: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
      confirmation: ['', [Validators.required, Validators.maxLength(72)]],
    },
    { validators: matchingPasswords },
  );
  readonly adminPasswordForm = this.formBuilder.nonNullable.group(
    {
      currentPassword: ['', [Validators.required, Validators.maxLength(72)]],
      newPassword: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
      confirmation: ['', [Validators.required, Validators.maxLength(72)]],
    },
    { validators: matchingPasswords },
  );
  readonly messageForm = this.formBuilder.nonNullable.group({
    content: ['', [Validators.required, Validators.maxLength(2000)]],
  });

  constructor() {
    this.appUpdate.start();
    this.destroyRef.onDestroy(() => {
      this.cancelVoiceRecording();
      if (this.feedSearchTimer) {
        clearTimeout(this.feedSearchTimer);
      }
      if (this.errorNoticeTimer) {
        clearTimeout(this.errorNoticeTimer);
      }
      if (this.successNoticeTimer) {
        clearTimeout(this.successNoticeTimer);
      }
    });
    effect(() => {
      const message = this.errorMessage();
      if (this.errorNoticeTimer) {
        clearTimeout(this.errorNoticeTimer);
        this.errorNoticeTimer = undefined;
      }
      if (message) {
        this.errorNoticeTimer = setTimeout(() => this.errorMessage.set(''), 3000);
      }
    });
    effect(() => {
      const message = this.successMessage();
      if (this.successNoticeTimer) {
        clearTimeout(this.successNoticeTimer);
        this.successNoticeTimer = undefined;
      }
      if (message) {
        this.successNoticeTimer = setTimeout(() => this.successMessage.set(''), 3000);
      }
    });
    effect(() => {
      const conversationId =
        this.activePanel() === 'chat' && this.documentVisible()
          ? (this.selectedConversation()?.id ?? null)
          : null;
      this.realtime.setActiveConversation(conversationId);
    });
    effect(() => {
      const conversationId = this.selectedConversation()?.id ?? null;
      if (
        this.recordingVoice() &&
        (this.activePanel() !== 'chat' || this.voiceConversationId !== conversationId)
      ) {
        this.cancelVoiceRecording();
      }
    });
    afterRenderEffect(() => {
      const scrollKey = this.messageScrollKey();
      if (scrollKey === this.lastMessageScrollKey) {
        return;
      }
      this.lastMessageScrollKey = scrollKey;
      const messageList = this.chatScreen()?.messageListElement();
      if (messageList) {
        if (this.preserveMessageScroll) {
          messageList.scrollTop += messageList.scrollHeight - this.previousMessageScrollHeight;
          this.preserveMessageScroll = false;
        } else {
          this.shouldStickToMessageBottom = true;
          const conversationId = this.selectedConversation()?.id;
          this.scheduleMessageScrollToBottom(
            messageList,
            this.forcedScrollConversationId === conversationId,
            this.messageHistoryLoadedId() === conversationId,
          );
        }
      }
    });
    effect(() => {
      const event = this.realtime.groupSettingsEvent();
      if (event) {
        this.handleGroupSettingsEvent(event);
      }
    });
    effect(() => {
      const events = this.realtime.groupCardEvents();
      if (!events.length) return;
      for (const event of events) {
        if (this.selectedConversation()?.id === event.conversationId) {
          this.groupCardsRevision++;
          this.updateCardStatus(event.status);
        }
      }
      this.realtime.groupCardEvents.set([]);
    });
    effect(() => {
      const messages = this.realtime.blockedMessages();
      if (!messages.length) return;
      for (const message of [...messages].reverse()) {
        if (this.selectedConversation()?.id === message.conversationId) {
          this.restoreBlockedDraft(message.content);
          this.restoreBlockedReply(message.conversationId, message.replyToId);
          if (this.selectedConversation()?.group) this.loadGroupCards(message.conversationId);
        } else {
          const previous = this.blockedDrafts.get(message.conversationId);
          this.blockedDrafts.set(message.conversationId, {
            content: previous ? `${message.content}\n${previous.content}` : message.content,
            replyToId: message.replyToId ?? previous?.replyToId,
          });
        }
      }
      this.realtime.blockedMessages.set([]);
    });
    effect((onCleanup) => {
      const until = this.ownCardStatus()?.blockedUntil;
      if (!until) return;
      const end = Date.parse(until);
      let timer: ReturnType<typeof setTimeout> | undefined;
      const tick = () => {
        const now = Date.now();
        this.cardClock.set(now);
        const remaining = end - now;
        if (remaining > 0) timer = setTimeout(tick, Math.min(1000, remaining));
      };
      tick();
      onCleanup(() => clearTimeout(timer));
    });
    effect(() => {
      if (this.chatBlocked() && this.recordingVoice()) this.cancelVoiceRecording();
    });
    afterNextRender(() => {
      const updateVisibility = () =>
        this.documentVisible.set(this.document.visibilityState === 'visible');
      updateVisibility();
      this.document.addEventListener('visibilitychange', updateVisibility);
      this.destroyRef.onDestroy(() =>
        this.document.removeEventListener('visibilitychange', updateVisibility),
      );
      this.restoreNotificationSoundPreference();
      this.restoreLastThemePreference();
      this.restoreSession();
    });
  }

  private loadAdminPanel(): void {
    this.adminLoading.set(true);
    forkJoin({
      users: this.api.getAdminUsers(),
      posts: this.api.getAdminPosts(),
    }).subscribe({
      next: ({ users, posts }) => {
        this.adminUsers.set(users);
        this.adminPosts.set(posts);
        this.adminLoading.set(false);
      },
      error: (error: unknown) => {
        this.adminLoading.set(false);
        this.fail(error);
      },
    });
  }

  onFeedSearchInput(event: Event): void {
    if (!(event.target instanceof HTMLInputElement)) {
      return;
    }

    const search = event.target.value;
    this.feedSearchInput.set(search);
    if (this.feedSearchTimer) {
      clearTimeout(this.feedSearchTimer);
    }
    this.feedSearchTimer = setTimeout(() => {
      this.feedSearchTimer = undefined;
      this.loadFeedSearch(search);
    }, 250);
  }

  loadMoreFeedPosts(): void {
    if (this.loadingFeedPosts() || !this.hasMoreFeedPosts()) {
      return;
    }
    const oldestPost = this.feedPosts().at(-1);
    if (!oldestPost) {
      return;
    }

    const requestId = this.feedRequestId;
    this.loadingFeedPosts.set(true);
    this.api
      .getPostFeedPage(this.feedSearchQuery(), oldestPost.createdAt, oldestPost.id)
      .subscribe({
        next: (page) => {
          if (requestId !== this.feedRequestId) {
            return;
          }
          this.feedPosts.update((posts) => {
            const knownIds = new Set(posts.map((post) => post.id));
            return [...posts, ...page.posts.filter((post) => !knownIds.has(post.id))];
          });
          this.hasMoreFeedPosts.set(page.hasMore);
          this.loadingFeedPosts.set(false);
        },
        error: (error: unknown) => {
          if (requestId !== this.feedRequestId) {
            return;
          }
          this.loadingFeedPosts.set(false);
          this.fail(error);
        },
      });
  }

  @HostListener('window:scroll')
  onFeedScroll(): void {
    const view = this.document.defaultView;
    if (
      this.activePanel() !== 'home' ||
      this.focusedPost() !== null ||
      !view ||
      this.loadingFeedPosts() ||
      !this.hasMoreFeedPosts()
    ) {
      return;
    }

    const scrollElement = this.document.scrollingElement ?? this.document.documentElement;
    const scrollPosition = Math.max(scrollElement.scrollTop, view.scrollY);
    const distanceToBottom = scrollElement.scrollHeight - scrollPosition - view.innerHeight;
    if (distanceToBottom <= 320) {
      this.loadMoreFeedPosts();
    }
  }

  onMessageListScroll(): void {
    const messageList = this.chatScreen()?.messageListElement();
    if (messageList) {
      const forcingConversation = this.forcedScrollConversationId === this.selectedConversation()?.id;
      this.shouldStickToMessageBottom =
        forcingConversation ||
        messageList.scrollHeight - messageList.clientHeight - messageList.scrollTop <= 24;
    }
    if (
      !messageList ||
      messageList.scrollTop > 24 ||
      !this.hasOlderMessages() ||
      this.loadingOlderMessages()
    ) {
      return;
    }

    const conversation = this.selectedConversation();
    const oldestMessage = this.visibleMessages()[0];
    if (!conversation || !oldestMessage) {
      return;
    }

    this.loadingOlderMessages.set(true);
    const requestId = ++this.messageHistoryRequestId;
    this.previousMessageScrollHeight = messageList.scrollHeight;
    this.preserveMessageScroll = true;
    this.api.getMessages(conversation.id, oldestMessage.id).subscribe({
      next: (page) => {
        if (
          this.messageHistoryRequestId !== requestId ||
          this.selectedConversation()?.id !== conversation.id
        ) {
          return;
        }
        this.realtime.messages.update((messages) => {
          const knownIds = new Set(messages.map((message) => message.id));
          return [...page.messages.filter((message) => !knownIds.has(message.id)), ...messages];
        });
        this.hasOlderMessages.set(page.hasMore);
        this.loadingOlderMessages.set(false);
        if (this.activePanel() === 'chat') {
          this.markMessagesDisplayed(conversation.id);
        }
      },
      error: (error: unknown) => {
        if (this.messageHistoryRequestId !== requestId) {
          return;
        }
        this.preserveMessageScroll = false;
        this.loadingOlderMessages.set(false);
        this.fail(error);
      },
    });
  }

  onMessageContentLoaded(): void {
    const messageList = this.chatScreen()?.messageListElement();
    if (messageList && this.shouldStickToMessageBottom) {
      this.scheduleMessageScrollToBottom(messageList);
    }
  }

  onChatLayoutChanged(): void {
    const messageList = this.chatScreen()?.messageListElement();
    if (messageList) {
      const conversationId = this.selectedConversation()?.id;
      const forcing = this.forcedScrollConversationId === conversationId;
      if (this.shouldStickToMessageBottom || forcing) {
        this.scheduleMessageScrollToBottom(
          messageList,
          forcing,
          this.messageHistoryLoadedId() === conversationId,
        );
      }
    }
  }

  onMessageInput(): void {
    const conversationId = this.selectedConversation()?.id;
    if (conversationId === undefined || this.realtime.connectionState() !== 'connected') {
      return;
    }
    if (this.typingConversationId !== undefined && this.typingConversationId !== conversationId) {
      this.stopTyping();
    }
    this.typingConversationId = conversationId;
    this.realtime.setTyping(conversationId, true);
    if (this.typingTimer) {
      clearTimeout(this.typingTimer);
    }
    this.typingTimer = setTimeout(() => this.stopTyping(conversationId), 1200);
  }

  private stopTyping(conversationId = this.typingConversationId): void {
    if (this.typingTimer) {
      clearTimeout(this.typingTimer);
      this.typingTimer = undefined;
    }
    if (conversationId !== undefined) {
      this.realtime.setTyping(conversationId, false);
    }
    this.typingConversationId = undefined;
  }

  private handleRealtimeMessage(message: ChatMessage): void {
    this.updateConversationPreview(message);
    const conversation = this.selectedConversation();
    const username = this.auth.currentUser()?.username.toLowerCase();
    const alreadyRead = conversation?.group
      ? message.readBy.some((reader) => reader.username.toLowerCase() === username)
      : !!message.displayedAt;
    if (
      this.activePanel() === 'chat' &&
      conversation?.id === message.conversationId &&
      message.senderUsername !== this.auth.currentUser()?.username &&
      !alreadyRead
    ) {
      this.markMessagesDisplayed(conversation.id);
    }
  }

  private updateConversationPreview(message: ChatMessage): void {
    const updatedAt = Date.parse(message.sentAt);
    const lastMessage =
      (message.anonymous ? 'Anonim: ' : '') +
      (message.content || (message.imageUrl ? '📷 Zdjęcie' : message.audioUrl ? '🎤 Głosówka' : ''));

    this.conversations.update((conversations) => {
      const current = conversations.find(
        (conversation) => conversation.id === message.conversationId,
      );
      if (!current) {
        return conversations;
      }

      const crownHolder = message.crownHolderUsername
        ? current.participants?.find(
            (participant) => participant.username === message.crownHolderUsername,
          )
        : current.crownHolder;
      const newerMessage = Date.parse(current.updatedAt) <= updatedAt;
      const updated = {
        ...current,
        lastMessage: newerMessage ? lastMessage : current.lastMessage,
        updatedAt: newerMessage ? message.sentAt : current.updatedAt,
        crownTitle: message.crownTitle ?? current.crownTitle,
        crownHolder,
      };
      return this.sortConversationsByActivity([
        updated,
        ...conversations.filter((conversation) => conversation.id !== message.conversationId),
      ]);
    });

    this.selectedConversation.update((conversation) =>
      conversation?.id === message.conversationId
        ? {
            ...conversation,
            lastMessage:
              Date.parse(conversation.updatedAt) <= updatedAt ? lastMessage : conversation.lastMessage,
            updatedAt:
              Date.parse(conversation.updatedAt) <= updatedAt
                ? message.sentAt
                : conversation.updatedAt,
            crownTitle: message.crownTitle ?? conversation.crownTitle,
            crownHolder: message.crownHolderUsername
              ? conversation.participants?.find(
                  (participant) => participant.username === message.crownHolderUsername,
                )
              : conversation.crownHolder,
          }
        : conversation,
    );
  }

  updateMessageScratch(message: ChatMessage, path: string): void {
    if (!message.scratchCovered) {
      return;
    }
    this.realtime.sendScratchProgress(message.conversationId, message.id, path);
  }

  private sortConversationsByActivity(conversations: Conversation[]): Conversation[] {
    return [...conversations].sort(
      (left, right) => Date.parse(right.updatedAt) - Date.parse(left.updatedAt),
    );
  }

  messageStatusLabel(message: ChatMessage): string {
    if (!this.selectedConversation()?.group) {
      return message.displayedAt ? 'Wyświetlono' : 'Wysłano';
    }
    if (message.readBy.length === 0) {
      return 'Wysłano';
    }
    return `Wyświetlono: ${message.readBy.map((reader) => reader.displayName).join(', ')}`;
  }

  hasCurrentUserReacted(message: ChatMessage): boolean {
    const username = this.auth.currentUser()?.username;
    return (
      !!username && message.reactions.some((reaction) => reaction.usernames.includes(username))
    );
  }

  isMessageMetaExpanded(messageId: number): boolean {
    return this.messageMetaOverrides().get(messageId) ?? this.latestSentMessageId() === messageId;
  }

  toggleMessageMeta(messageId: number, event: Event): void {
    const target = event.target;
    if (target instanceof Element && target.closest('audio, button, a, input')) {
      return;
    }

    event.preventDefault();
    const expanded = this.isMessageMetaExpanded(messageId);
    if (expanded && this.reactionPickerMessageId() === messageId) {
      this.reactionPickerMessageId.set(null);
    }
    this.messageMetaOverrides.update((overrides) => {
      const next = new Map(overrides);
      next.set(messageId, !expanded);
      return next;
    });
  }

  private handlePresenceUpdate(update: PresenceUpdate): void {
    const updateProfile = (profile: Profile): Profile =>
      profile.username.toLowerCase() === update.username.toLowerCase()
        ? { ...profile, online: update.online }
        : profile;

    this.friends.update((profiles) => profiles.map(updateProfile));
    this.suggestions.update((profiles) => profiles.map(updateProfile));
    this.searchResults.update((profiles) => profiles.map(updateProfile));
    this.requests.update((requests) =>
      requests.map((request) => ({ ...request, user: updateProfile(request.user) })),
    );
    this.notifications.update((notifications) =>
      notifications.map((notification) => ({
        ...notification,
        user: updateProfile(notification.user),
      })),
    );
    this.viewedProfile.update((profile) => (profile ? updateProfile(profile) : null));
    this.selectedConversation.update((conversation) =>
      conversation
        ? {
            ...conversation,
            friend: conversation.friend ? updateProfile(conversation.friend) : null,
            participants: conversation.participants?.map(updateProfile),
          }
        : null,
    );
    this.conversations.update((conversations) =>
      conversations.map((conversation) => ({
        ...conversation,
        friend: conversation.friend ? updateProfile(conversation.friend) : null,
        participants: conversation.participants?.map(updateProfile),
      })),
    );
  }

  private markMessagesDisplayed(conversationId: number): void {
    this.api.markMessagesDisplayed(conversationId).subscribe({
      next: (updatedMessages) => {
        if (
          this.notifications().some(
            (notification) =>
              notification.type === 'NEW_MESSAGE' && notification.conversationId === conversationId,
          )
        ) {
          this.loadNotifications();
        }
        if (this.selectedConversation()?.id !== conversationId || updatedMessages.length === 0) {
          return;
        }
        const updates = new Map(updatedMessages.map((message) => [message.id, message]));
        this.realtime.messages.update((messages) =>
          messages.map((message) => updates.get(message.id) ?? message),
        );
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  private loadProfilePosts(userId: number): void {
    const requestId = ++this.profilePostsRequestId;
    this.profilePosts.set([]);
    this.api.getPostsForUser(userId).subscribe({
      next: (posts) => {
        if (requestId === this.profilePostsRequestId) {
          this.profilePosts.set(posts);
        }
      },
      error: (error: unknown) => {
        if (requestId === this.profilePostsRequestId) {
          this.fail(error);
        }
      },
    });
  }

  setRegisterMode(value: boolean): void {
    this.errorMessage.set('');
    this.registerMode.set(value);
    this.authForm.controls.username.setValidators(
      value
        ? [Validators.required, Validators.pattern(/^[a-zA-Z0-9_]{3,30}$/)]
        : [Validators.required],
    );
    this.authForm.controls.username.updateValueAndValidity();
    this.authForm.controls.email.setValidators(
      value ? [Validators.required, Validators.email] : [],
    );
    this.authForm.controls.displayName.setValidators(
      value ? [Validators.required, Validators.maxLength(60)] : [],
    );
    this.authForm.controls.email.updateValueAndValidity();
    this.authForm.controls.displayName.updateValueAndValidity();
  }

  submitAuth(): void {
    if (this.authForm.invalid || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.errorMessage.set('');
    const { username, password, email, displayName } = this.authForm.getRawValue();
    const result = this.registerMode()
      ? this.auth.register(username, email, password, displayName)
      : this.auth.login(username, password);
    result.subscribe({
      next: () => {
        this.busy.set(false);
        this.sessionError.set('');
        this.authReady.set(true);
        this.authForm.reset();
        this.clearDashboard();
        this.setRegisterMode(false);
        this.loadDashboard();
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  saveProfile(): void {
    if (this.profileForm.invalid || this.busy()) {
      return;
    }
    this.busy.set(true);
    const { displayName, bio } = this.profileForm.getRawValue();
    this.api.updateProfile(displayName, bio).subscribe({
      next: (profile) => {
        this.auth.currentUser.set(profile);
        this.busy.set(false);
        this.profileEditorOpen.set(false);
        this.successMessage.set('Profil został zapisany.');
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  saveAccountSettings(): void {
    if (this.accountForm.invalid || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.errorMessage.set('');
    this.successMessage.set('');
    const previousUsername = this.auth.currentUser()?.username;
    const { username, email, currentPassword } = this.accountForm.getRawValue();
    this.auth.updateAccountSettings(username.trim(), email.trim(), currentPassword).subscribe({
      next: (settings) => {
        this.updateCurrentUsername(settings);
        this.accountForm.reset({
          username: settings.username,
          email: settings.email,
          currentPassword: '',
        });
        this.busy.set(false);
        this.successMessage.set('Dane konta zostały zapisane.');
        if (previousUsername !== settings.username) {
          this.reconnectAfterUsernameChange();
        }
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  savePassword(): void {
    if (this.passwordForm.invalid || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.errorMessage.set('');
    this.successMessage.set('');
    const { currentPassword, newPassword } = this.passwordForm.getRawValue();
    this.auth.changePassword(currentPassword, newPassword).subscribe({
      next: () => {
        this.passwordForm.reset();
        this.busy.set(false);
        this.successMessage.set('Hasło zostało zmienione.');
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  saveStatus(): void {
    if (this.statusForm.invalid || this.busy()) {
      return;
    }
    this.busy.set(true);
    const { availability, customStatus } = this.statusForm.getRawValue();
    this.api.updateStatus(availability, customStatus).subscribe({
      next: (profile) => {
        this.auth.currentUser.set(profile);
        this.busy.set(false);
        this.statusEditorOpen.set(false);
        this.successMessage.set('Twój status został zaktualizowany.');
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  presenceLabel(status: PresenceStatus): string {
    switch (status) {
      case 'AVAILABLE':
        return 'Dostępny';
      case 'AFK':
        return 'AFK';
      case 'BUSY':
        return 'Zajęty';
      case 'INVISIBLE':
        return 'Niewidoczny';
      case 'OFFLINE':
        return 'Offline';
    }
  }

  profilePresenceLabel(profile: Profile): string {
    return profile.online ? this.presenceLabel(profile.availability) : 'Offline';
  }

  staggerDelay(index: number): number {
    return Math.min(index, 6) * 22;
  }

  canViewProfilePosts(profile: Profile): boolean {
    return (
      profile.id === this.auth.currentUser()?.id ||
      this.friends().some((friend) => friend.id === profile.id)
    );
  }

  private friendSortPriority(profile: Profile): number {
    if (
      !profile.online ||
      profile.availability === 'OFFLINE' ||
      profile.availability === 'INVISIBLE'
    ) {
      return 2;
    }
    if (profile.availability === 'AVAILABLE') {
      return 0;
    }
    if (profile.availability === 'AFK') {
      return 1;
    }
    return 2;
  }

  toggleProfileEditor(): void {
    const opening = !this.profileEditorOpen();
    this.profileEditorOpen.set(opening);
    if (opening) {
      const profile = this.auth.currentUser();
      this.profileForm.patchValue({
        displayName: profile?.displayName ?? '',
        bio: profile?.bio ?? '',
      });
      this.statusEditorOpen.set(false);
    }
  }

  toggleStatusEditor(): void {
    const opening = !this.statusEditorOpen();
    this.statusEditorOpen.set(opening);
    if (opening) {
      const profile = this.auth.currentUser();
      this.statusForm.patchValue({
        availability:
          !profile?.availability || profile.availability === 'OFFLINE'
            ? 'AVAILABLE'
            : profile.availability,
        customStatus: profile?.customStatus ?? '',
      });
      this.profileEditorOpen.set(false);
    }
  }

  closeProfileEditor(): void {
    this.profileEditorOpen.set(false);
  }

  closeStatusEditor(): void {
    this.statusEditorOpen.set(false);
  }

  uploadPhoto(event: Event): void {
    const input = event.target as HTMLInputElement;
    const photo = input.files?.[0];
    input.value = '';
    if (!photo || this.busy()) {
      return;
    }
    if (!['image/jpeg', 'image/png'].includes(photo.type) || photo.size > MAX_IMAGE_SOURCE_BYTES) {
      this.errorMessage.set('Wybierz zdjęcie PNG lub JPG o maksymalnym rozmiarze 20 MB.');
      return;
    }
    this.busy.set(true);
    from(this.imageCompression.compress(photo))
      .pipe(switchMap((compressedPhoto) => this.api.uploadPhoto(compressedPhoto)))
      .subscribe({
        next: (profile) => {
          this.auth.currentUser.set(profile);
          this.busy.set(false);
          this.successMessage.set('Zdjęcie profilowe zostało zmienione.');
        },
        error: (error: unknown) => this.fail(error),
      });
  }

  selectPostImage(event: Event): void {
    const input = event.target as HTMLInputElement;
    const image = input.files?.[0] ?? null;
    input.value = '';
    if (!image) {
      return;
    }
    if (!['image/png', 'image/jpeg'].includes(image.type) || image.size > MAX_IMAGE_SOURCE_BYTES) {
      this.errorMessage.set('Wybierz zdjęcie PNG lub JPG o maksymalnym rozmiarze 20 MB.');
      return;
    }
    this.errorMessage.set('');
    this.selectedPostImage.set(image);
    this.removeExistingPostImage.set(false);
  }

  clearSelectedPostImage(): void {
    this.selectedPostImage.set(null);
  }

  toggleRemoveExistingPostImage(event: Event): void {
    this.removeExistingPostImage.set((event.target as HTMLInputElement).checked);
  }

  startEditPost(post: SocialPost): void {
    this.editingPostId.set(post.id);
    this.postContent.setValue(post.content);
    this.selectedPostImage.set(null);
    this.removeExistingPostImage.set(false);
    this.activePanel.set('home');
    this.mobileMenuOpen.set(false);
  }

  cancelPostEdit(): void {
    this.editingPostId.set(null);
    this.postContent.reset('');
    this.selectedPostImage.set(null);
    this.removeExistingPostImage.set(false);
  }

  private loadFeedSearch(search: string): void {
    const query = search.trim();
    this.feedSearchQuery.set(query);
    this.feedPosts.set([]);
    this.hasMoreFeedPosts.set(false);
    const requestId = ++this.feedRequestId;
    this.loadingFeedPosts.set(true);
    this.api.getPostFeedPage(query).subscribe({
      next: (page) => {
        if (requestId !== this.feedRequestId) {
          return;
        }
        this.feedPosts.set(page.posts);
        this.hasMoreFeedPosts.set(page.hasMore);
        this.loadingFeedPosts.set(false);
      },
      error: (error: unknown) => {
        if (requestId !== this.feedRequestId) {
          return;
        }
        this.loadingFeedPosts.set(false);
        this.fail(error);
      },
    });
  }

  private matchesFeedSearch(post: SocialPost): boolean {
    const query = this.feedSearchQuery().toLowerCase();
    return (
      !query ||
      [post.content, post.author.username, post.author.displayName].some((value) =>
        value.toLowerCase().includes(query),
      )
    );
  }

  submitPost(): void {
    if (this.savingPost() || this.postContent.invalid) {
      return;
    }
    const content = this.postContent.value.trim();
    const image = this.selectedPostImage();
    const existingPost = this.editingPost();
    if (!content && !image && !(existingPost?.imageUrl && !this.removeExistingPostImage())) {
      this.errorMessage.set('Wpis musi zawierać tekst lub zdjęcie.');
      return;
    }

    this.savingPost.set(true);
    this.errorMessage.set('');
    const postId = this.editingPostId();
    const savePost = (uploadImage: File | null) =>
      postId === null
        ? this.api.createPost(content, uploadImage)
        : this.api.updatePost(postId, content, uploadImage, this.removeExistingPostImage());
    const request = image
      ? from(this.imageCompression.compress(image)).pipe(
          switchMap((compressed) => savePost(compressed)),
        )
      : savePost(null);
    request.pipe(timeout({ first: POST_SAVE_TIMEOUT_MS })).subscribe({
      next: (post) => {
        this.feedPosts.update((posts) => {
          const withoutPost = posts.filter((item) => item.id !== post.id);
          if (!this.matchesFeedSearch(post)) {
            return withoutPost;
          }
          return [post, ...withoutPost].sort(
            (first, second) =>
              new Date(second.createdAt).getTime() - new Date(first.createdAt).getTime(),
          );
        });
        this.profilePosts.update((posts) =>
          [post, ...posts.filter((item) => item.id !== post.id)].sort(
            (first, second) =>
              new Date(second.createdAt).getTime() - new Date(first.createdAt).getTime(),
          ),
        );
        this.focusedPost.update((current) => current?.id === post.id ? post : current);
        this.savingPost.set(false);
        this.cancelPostEdit();
        this.successMessage.set(
          postId === null ? 'Wpis został opublikowany.' : 'Wpis został zapisany.',
        );
      },
      error: (error: unknown) => {
        this.savingPost.set(false);
        if (error instanceof TimeoutError) {
          this.errorMessage.set(
            'Zapisywanie wpisu trwało zbyt długo. Sprawdź połączenie i spróbuj ponownie.',
          );
        } else {
          this.fail(error);
        }
      },
    });
  }

  deletePost(post: SocialPost): void {
    this.api.deletePost(post.id).subscribe({
      next: () => {
        this.feedPosts.update((posts) => posts.filter((item) => item.id !== post.id));
        this.profilePosts.update((posts) => posts.filter((item) => item.id !== post.id));
        if (this.focusedPost()?.id === post.id) {
          this.focusedPost.set(null);
        }
        this.successMessage.set('Wpis został usunięty.');
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  isPostCommentsExpanded(postId: number): boolean {
    return this.expandedPostIds().has(postId);
  }

  postCommentDraft(postId: number): string {
    return this.commentDrafts()[postId] ?? '';
  }

  postLikeTooltip(postId: number): string {
    const likers = this.postLikers()[postId];
    if (likers !== undefined) {
      return likers.length
        ? `Polubili: ${likers.map((liker) => `${liker.displayName} (@${liker.username})`).join(', ')}`
        : 'Nikt jeszcze nie polubił tego wpisu.';
    }
    return this.postLikersLoading().has(postId)
      ? 'Wczytuję listę polubień…'
      : 'Najedź, aby zobaczyć, kto polubił wpis.';
  }

  showPostLikersTooltip(postId: number): void {
    this.activePostLikerTooltipId.set(postId);
    this.loadPostLikers(postId);
  }

  hidePostLikersTooltip(postId: number): void {
    if (this.activePostLikerTooltipId() === postId) {
      this.activePostLikerTooltipId.set(null);
    }
  }

  loadPostLikers(postId: number): void {
    if (this.postLikers()[postId] !== undefined || this.postLikersLoading().has(postId)) {
      return;
    }
    this.postLikersLoading.update((ids) => new Set(ids).add(postId));
    this.api.getPostLikers(postId).subscribe({
      next: (likers) => {
        this.postLikers.update((current) => ({ ...current, [postId]: likers }));
        this.postLikersLoading.update((ids) => {
          const updated = new Set(ids);
          updated.delete(postId);
          return updated;
        });
      },
      error: (error: unknown) => {
        this.postLikersLoading.update((ids) => {
          const updated = new Set(ids);
          updated.delete(postId);
          return updated;
        });
        this.hidePostLikersTooltip(postId);
        this.fail(error);
      },
    });
  }

  updatePostCommentDraft(postId: number, event: Event): void {
    const content = (event.target as HTMLTextAreaElement).value;
    this.commentDrafts.update((drafts) => ({ ...drafts, [postId]: content }));
  }

  togglePostComments(post: SocialPost): void {
    const expanded = new Set(this.expandedPostIds());
    if (expanded.has(post.id)) {
      expanded.delete(post.id);
      this.expandedPostIds.set(expanded);
      return;
    }

    expanded.add(post.id);
    this.expandedPostIds.set(expanded);
    if (this.postComments()[post.id] === undefined) {
      this.loadPostComments(post);
    }
  }

  loadMorePostComments(post: SocialPost): void {
    const oldestComment = this.postComments()[post.id]?.[0];
    if (oldestComment && this.postCommentsHasMore()[post.id]) {
      this.loadPostComments(post, oldestComment.id);
    }
  }

  submitPostComment(post: SocialPost, event: Event): void {
    event.preventDefault();
    const content = this.postCommentDraft(post.id).trim();
    if (!content || this.postingCommentIds().has(post.id)) {
      return;
    }

    this.postingCommentIds.update((ids) => new Set(ids).add(post.id));
    this.api.addPostComment(post.id, content).subscribe({
      next: (comment) => {
        this.postComments.update((comments) => ({
          ...comments,
          [post.id]: [...(comments[post.id] ?? []), comment],
        }));
        this.commentDrafts.update((drafts) => ({ ...drafts, [post.id]: '' }));
        this.updatePostCommentCount(post.id, 1);
        this.postingCommentIds.update((ids) => {
          const updated = new Set(ids);
          updated.delete(post.id);
          return updated;
        });
      },
      error: (error: unknown) => {
        this.postingCommentIds.update((ids) => {
          const updated = new Set(ids);
          updated.delete(post.id);
          return updated;
        });
        this.fail(error);
      },
    });
  }

  togglePostLike(post: SocialPost): void {
    if (this.pendingPostLikeIds().has(post.id)) {
      return;
    }
    this.pendingPostLikeIds.update((ids) => new Set(ids).add(post.id));
    this.api.setPostLiked(post.id, !post.likedByCurrentUser).subscribe({
      next: (updatedPost) => {
        this.updatePostInLists(updatedPost);
        this.updatePostLikers(post.id, updatedPost.likedByCurrentUser);
        this.pendingPostLikeIds.update((ids) => {
          const updated = new Set(ids);
          updated.delete(post.id);
          return updated;
        });
      },
      error: (error: unknown) => {
        this.pendingPostLikeIds.update((ids) => {
          const updated = new Set(ids);
          updated.delete(post.id);
          return updated;
        });
        this.fail(error);
      },
    });
  }

  togglePostCommentLike(postId: number, comment: PostComment): void {
    if (this.pendingPostCommentLikeIds().has(comment.id)) {
      return;
    }
    this.pendingPostCommentLikeIds.update((ids) => new Set(ids).add(comment.id));
    this.api.setPostCommentLiked(postId, comment.id, !comment.likedByCurrentUser).subscribe({
      next: (updatedComment) => {
        this.postComments.update((comments) => ({
          ...comments,
          [postId]: (comments[postId] ?? []).map((item) =>
            item.id === updatedComment.id ? updatedComment : item,
          ),
        }));
        this.pendingPostCommentLikeIds.update((ids) => {
          const updated = new Set(ids);
          updated.delete(comment.id);
          return updated;
        });
      },
      error: (error: unknown) => {
        this.pendingPostCommentLikeIds.update((ids) => {
          const updated = new Set(ids);
          updated.delete(comment.id);
          return updated;
        });
        this.fail(error);
      },
    });
  }

  private loadPostComments(post: SocialPost, beforeCommentId?: number): void {
    if (this.postCommentsLoading().has(post.id)) {
      return;
    }
    this.postCommentsLoading.update((ids) => new Set(ids).add(post.id));
    this.api.getPostComments(post.id, beforeCommentId).subscribe({
      next: (page) => {
        this.postComments.update((comments) => {
          const existing = comments[post.id] ?? [];
          const combined =
            beforeCommentId === undefined ? page.comments : [...page.comments, ...existing];
          return {
            ...comments,
            [post.id]: combined.filter(
              (comment, index) => combined.findIndex((item) => item.id === comment.id) === index,
            ),
          };
        });
        this.postCommentsHasMore.update((hasMore) => ({
          ...hasMore,
          [post.id]: page.hasMore,
        }));
        this.postCommentsLoading.update((ids) => {
          const updated = new Set(ids);
          updated.delete(post.id);
          return updated;
        });
      },
      error: (error: unknown) => {
        this.postCommentsLoading.update((ids) => {
          const updated = new Set(ids);
          updated.delete(post.id);
          return updated;
        });
        this.fail(error);
      },
    });
  }

  private updatePostInLists(updatedPost: SocialPost): void {
    const replacePost = (posts: SocialPost[]) =>
      posts.map((post) => (post.id === updatedPost.id ? updatedPost : post));
    this.feedPosts.update(replacePost);
    this.profilePosts.update(replacePost);
    this.adminPosts.update(replacePost);
    this.focusedPost.update((post) => post?.id === updatedPost.id ? updatedPost : post);
  }

  private updatePostLikers(postId: number, liked: boolean): void {
    const likers = this.postLikers()[postId];
    const currentUser = this.auth.currentUser();
    if (likers === undefined || !currentUser) {
      return;
    }
    const remaining = likers.filter(
      (liker) => liker.username.toLowerCase() !== currentUser.username.toLowerCase(),
    );
    if (liked) {
      remaining.push({
        username: currentUser.username,
        displayName: currentUser.displayName,
      });
    }
    this.postLikers.update((current) => ({ ...current, [postId]: remaining }));
  }

  private updatePostCommentCount(postId: number, change: number): void {
    const adjustCount = (posts: SocialPost[]) =>
      posts.map((post) =>
        post.id === postId ? { ...post, commentCount: post.commentCount + change } : post,
      );
    this.feedPosts.update(adjustCount);
    this.profilePosts.update(adjustCount);
    this.adminPosts.update(adjustCount);
    this.focusedPost.update((post) =>
      post?.id === postId ? { ...post, commentCount: post.commentCount + change } : post,
    );
  }

  openAdminPasswordReset(user: AdminUser): void {
    if (user.role === 'ADMIN' || this.adminMutationPending()) {
      return;
    }
    this.adminPasswordForm.reset();
    this.adminPasswordTarget.set(user);
  }

  closeAdminPasswordReset(): void {
    this.adminPasswordForm.reset();
    this.adminPasswordTarget.set(null);
  }

  resetAdminUserPassword(): void {
    const user = this.adminPasswordTarget();
    if (!user || user.role === 'ADMIN' || this.adminPasswordForm.invalid || this.adminMutationPending()) {
      this.adminPasswordForm.markAllAsTouched();
      return;
    }
    const { currentPassword, newPassword } = this.adminPasswordForm.getRawValue();
    this.adminMutationPending.set(true);
    this.api.resetAdminUserPassword(user.id, currentPassword, newPassword).subscribe({
      next: () => {
        this.adminMutationPending.set(false);
        this.closeAdminPasswordReset();
        this.successMessage.set(`Hasło użytkownika @${user.username} zostało zmienione.`);
      },
      error: (error: unknown) => {
        this.adminMutationPending.set(false);
        this.adminPasswordForm.controls.currentPassword.reset();
        this.fail(error);
      },
    });
  }

  deleteAdminPost(post: SocialPost): void {
    if (
      !this.document.defaultView?.confirm(
        `Usunąć wpis użytkownika @${post.author.username}? Tej operacji nie można cofnąć.`,
      )
    ) {
      return;
    }
    this.adminMutationPending.set(true);
    this.api.deleteAdminPost(post.id).subscribe({
      next: () => {
        this.adminPosts.update((posts) => posts.filter((item) => item.id !== post.id));
        this.feedPosts.update((posts) => posts.filter((item) => item.id !== post.id));
        this.profilePosts.update((posts) => posts.filter((item) => item.id !== post.id));
        this.adminMutationPending.set(false);
        this.successMessage.set('Wpis został usunięty przez administratora.');
      },
      error: (error: unknown) => {
        this.adminMutationPending.set(false);
        this.fail(error);
      },
    });
  }

  deleteAdminUser(user: AdminUser): void {
    if (user.id === this.auth.currentUser()?.id || user.role === 'ADMIN') {
      return;
    }
    if (
      !this.document.defaultView?.confirm(
        `Usunąć konto @${user.username} i powiązane dane? Tej operacji nie można cofnąć.`,
      )
    ) {
      return;
    }
    this.adminMutationPending.set(true);
    this.api.deleteAdminUser(user.id).subscribe({
      next: () => {
        this.adminUsers.update((users) => users.filter((item) => item.id !== user.id));
        this.adminPosts.update((posts) => posts.filter((post) => post.author.id !== user.id));
        this.feedPosts.update((posts) => posts.filter((post) => post.author.id !== user.id));
        this.profilePosts.update((posts) => posts.filter((post) => post.author.id !== user.id));
        this.friends.update((friends) => friends.filter((friend) => friend.id !== user.id));
        this.requests.update((requests) =>
          requests.filter((request) => request.user.id !== user.id),
        );
        this.suggestions.update((suggestions) =>
          suggestions.filter((suggestion) => suggestion.id !== user.id),
        );
        const deletedConversationIds = new Set(
          this.conversations()
            .filter((conversation) => !conversation.group && conversation.friend?.id === user.id)
            .map((conversation) => conversation.id),
        );
        this.conversations.update((conversations) =>
          conversations
            .filter((conversation) => !deletedConversationIds.has(conversation.id))
            .map((conversation) =>
              conversation.group
                ? {
                    ...conversation,
                    participants: conversation.participants?.filter(
                      (participant) => participant.id !== user.id,
                    ),
                  }
                : conversation,
            ),
        );
        const selectedConversation = this.selectedConversation();
        if (selectedConversation && deletedConversationIds.has(selectedConversation.id)) {
          this.selectedConversation.set(null);
          this.blockedDrafts.delete(selectedConversation.id);
          this.realtime.messages.set([]);
        } else if (selectedConversation?.group) {
          this.selectedConversation.set({
            ...selectedConversation,
            participants: selectedConversation.participants?.filter(
              (participant) => participant.id !== user.id,
            ),
          });
          this.realtime.messages.update((messages) =>
            messages.filter(
              (message) =>
                message.senderUsername?.toLowerCase() !== user.username.toLowerCase(),
            ),
          );
        }
        this.adminMutationPending.set(false);
        this.successMessage.set('Konto użytkownika i powiązane dane zostały usunięte.');
      },
      error: (error: unknown) => {
        this.adminMutationPending.set(false);
        this.fail(error);
      },
    });
  }

  searchUsers(): void {
    const query = this.searchForm.controls.query.value.trim();
    if (!query) {
      this.searchResults.set([]);
      return;
    }
    this.api.searchUsers(query).subscribe({
      next: (people) => this.searchResults.set(people),
      error: (error: unknown) => this.fail(error),
    });
  }

  invite(person: Profile): void {
    this.api.invite(person.username).subscribe({
      next: () => {
        this.successMessage.set(`Wysłano zaproszenie do ${person.displayName}.`);
        this.refreshSocialLists();
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  respond(request: FriendRequest, accept: boolean): void {
    this.api.respondToRequest(request.id, accept).subscribe({
      next: () => {
        this.successMessage.set(accept ? 'Zaproszenie zaakceptowane.' : 'Zaproszenie odrzucone.');
        this.refreshSocialLists();
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  openConversation(friend: Profile): void {
    this.api.openConversation(friend.username).subscribe({
      next: (conversation) => {
        this.conversations.update((items) =>
          this.sortConversationsByActivity([
            conversation,
            ...items.filter((item) => item.id !== conversation.id),
          ]),
        );
        this.activePanel.set('chat');
        this.selectConversation(conversation);
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  toggleGroupCreation(): void {
    if (this.groupCreationOpen()) {
      this.closeGroupCreation();
    } else {
      this.groupCreationOpen.set(true);
    }
  }

  onGroupFormSubmit(event: Event): void {
    event.preventDefault();
    this.createGroupConversation();
  }

  toggleGroupMember(friendId: number): void {
    this.selectedGroupMemberIds.update((memberIds) => {
      const updatedIds = new Set(memberIds);
      if (updatedIds.has(friendId)) {
        updatedIds.delete(friendId);
      } else {
        updatedIds.add(friendId);
      }
      return updatedIds;
    });
  }

  closeGroupCreation(): void {
    this.groupCreationOpen.set(false);
    this.selectedGroupMemberIds.set(new Set());
    this.groupName.reset();
    this.groupCrownTitle.reset();
  }

  createGroupConversation(): void {
    const selectedFriends = this.friends().filter((friend) =>
      this.selectedGroupMemberIds().has(friend.id),
    );
    if (selectedFriends.length < 2) {
      this.errorMessage.set('Wybierz co najmniej dwie osoby do rozmowy grupowej.');
      return;
    }
    this.api
      .createGroup(
        this.groupName.value.trim(),
        selectedFriends.map((friend) => friend.id),
        this.groupCrownTitle.value.trim(),
      )
      .subscribe({
        next: (conversation) => {
          this.conversations.update((conversations) =>
            this.sortConversationsByActivity([
              conversation,
              ...conversations.filter((item) => item.id !== conversation.id),
            ]),
          );
          this.closeGroupCreation();
          this.selectConversation(conversation);
        },
        error: (error: unknown) => this.fail(error),
      });
  }

  conversationTitle(conversation: Conversation): string {
    if (!conversation.group) {
      return conversation.friend?.displayName ?? 'Rozmowa';
    }
    return (
      conversation.name?.trim() ||
      conversation.participants?.map((participant) => participant.displayName).join(', ') ||
      'Rozmowa grupowa'
    );
  }

  messageSenderProfile(message: ChatMessage): Profile | null {
    if (!message.senderUsername) {
      return null;
    }
    const conversation = this.selectedConversation();
    const participants =
      conversation?.participants ?? (conversation?.friend ? [conversation.friend] : []);
    return (
      participants.find(
        (participant) =>
          participant.username.toLowerCase() === message.senderUsername?.toLowerCase(),
      ) ?? null
    );
  }

  messageSenderDisplayName(message: ChatMessage): string {
    return (
      this.messageSenderProfile(message)?.displayName ??
      (message.anonymous ? 'Anonim' : (message.senderUsername ?? 'Nieznany użytkownik'))
    );
  }

  replyAuthor(reply: Pick<ChatReply, 'senderUsername'>): string {
    if (!reply.senderUsername) return 'Anonim';
    const user = this.auth.currentUser();
    if (user?.username.toLowerCase() === reply.senderUsername.toLowerCase()) return user.displayName;
    const conversation = this.selectedConversation();
    const people = conversation?.participants ?? (conversation?.friend ? [conversation.friend] : []);
    return people.find((person) => person.username.toLowerCase() === reply.senderUsername?.toLowerCase())
      ?.displayName ?? reply.senderUsername;
  }

  selectReply(message: ChatMessage): void {
    if (message.conversationId !== this.selectedConversation()?.id || this.chatBlocked()
        || this.recordingVoice() || this.sendingVoice() || this.sendingImage()) return;
    const preview = message.scratchCovered ? 'Zdrapka'
      : message.content ? Array.from(message.content).slice(0, 120).join('')
      : message.imageUrl ? 'Zdjęcie' : 'Głosówka';
    this.replyTarget.set({ id: message.id, senderUsername: message.senderUsername, preview });
    this.reactionPickerMessageId.set(null);
  }

  private rememberReply(conversationId: number, reply: ChatReply | null): void {
    if (!reply) return;
    const key = `${conversationId}:${reply.id}`;
    this.replySnapshots.delete(key);
    this.replySnapshots.set(key, reply);
    if (this.replySnapshots.size > 100) {
      const oldest = this.replySnapshots.keys().next().value;
      if (oldest !== undefined) this.replySnapshots.delete(oldest);
    }
  }

  private restoreBlockedReply(conversationId: number, replyToId?: number): void {
    if (replyToId === undefined) return;
    if (this.replyTarget() && this.replyTarget()?.id !== replyToId) {
      this.errorMessage.set('Nie udało się przywrócić cytatu: wybrano już inną wiadomość do odpowiedzi.');
      return;
    }
    const reply = this.replySnapshots.get(`${conversationId}:${replyToId}`);
    if (reply) {
      this.replyTarget.set(reply);
    } else {
      this.errorMessage.set('Nie udało się przywrócić cytowanej wiadomości. Wybierz ją ponownie.');
    }
  }

  isFirstMessageInSenderRun(message: ChatMessage): boolean {
    const messages = this.visibleMessages();
    const index = messages.findIndex((candidate) => candidate.id === message.id);
    return (
      index <= 0 ||
      (messages[index - 1].senderUsername ?? '').toLowerCase() !==
        (message.senderUsername ?? 'anonymous:' + message.id).toLowerCase()
    );
  }

  isLastMessageInSenderRun(message: ChatMessage): boolean {
    const messages = this.visibleMessages();
    const index = messages.findIndex((candidate) => candidate.id === message.id);
    return (
      index === -1 ||
      index === messages.length - 1 ||
      (messages[index + 1].senderUsername ?? '').toLowerCase() !==
        (message.senderUsername ?? 'anonymous:' + message.id).toLowerCase()
    );
  }

  groupParticipantsLabel(conversation: Conversation): string {
    return (
      conversation.participants?.map((participant) => participant.displayName).join(', ') ?? ''
    );
  }

  groupChangeLabel(type: GroupChangeProposal['type']): string {
    switch (type) {
      case 'NICKNAME':
        return 'Nowy pseudonim';
      case 'GROUP_NAME':
        return 'Nowa nazwa grupy';
      case 'GROUP_PHOTO':
        return 'Nowe zdjęcie grupy';
      case 'YELLOW_CARD':
        return 'Żółta kartka';
      case 'CROWN_TITLE':
        return 'Nowy tytuł korony';
    }
  }

  typingParticipantsLabel(): string {
    const conversation = this.selectedConversation();
    const names = this.typingParticipants().map((status) => {
      const participant =
        conversation?.participants?.find(
          (profile) => profile.username.toLowerCase() === status.username.toLowerCase(),
        ) ??
        (conversation?.friend?.username.toLowerCase() === status.username.toLowerCase()
          ? conversation.friend
          : undefined);
      return participant?.displayName ?? status.username;
    });
    if (names.length <= 1) {
      return `${names[0] ?? ''} pisze…`;
    }
    return `${names.join(', ')} piszą…`;
  }

  selectConversation(conversation: Conversation): void {
    this.stopTyping();
    this.resetMessageModes();
    this.forcedScrollConversationId = conversation.id;
    this.messageHistoryLoadedId.set(null);
    this.groupSettingsOpen.set(false);
    this.mobileConversationListOpen.set(false);
    this.conversationSelectionVersion.update((version) => version + 1);
    this.selectedConversation.set(conversation);
    this.replyTarget.set(null);
    const blockedDraft = this.blockedDrafts.get(conversation.id);
    if (blockedDraft) {
      this.restoreBlockedDraft(blockedDraft.content);
      this.restoreBlockedReply(conversation.id, blockedDraft.replyToId);
      this.blockedDrafts.delete(conversation.id);
    }
    this.groupCards.set([]);
    this.groupCardsRevision++;
    this.groupCardsError.set(false);
    this.groupCardsLoaded.set(!conversation.group);
    this.cardClock.set(Date.now());
    this.messageMetaOverrides.set(new Map());
    this.shouldStickToMessageBottom = true;
    this.messageHistoryRequestId++;
    this.reactionPickerMessageId.set(null);
    this.realtime.messages.set([]);
    this.hasOlderMessages.set(false);
    this.loadingOlderMessages.set(false);
    this.preserveMessageScroll = false;
    this.api.getMessages(conversation.id).subscribe({
      next: (page) => {
        if (this.selectedConversation()?.id === conversation.id) {
          this.realtime.messages.set(page.messages);
          this.hasOlderMessages.set(page.hasMore);
          this.messageHistoryLoadedId.set(conversation.id);
          if (this.activePanel() === 'chat') {
            this.markMessagesDisplayed(conversation.id);
          }
        }
      },
      error: (error: unknown) => {
        if (this.selectedConversation()?.id === conversation.id) {
          this.messageHistoryLoadedId.set(conversation.id);
        }
        this.fail(error);
      },
    });
    if (conversation.group) {
      this.loadGroupChangeProposals(conversation.id);
      this.loadGroupCards(conversation.id);
    } else {
      this.groupChangeProposals.set([]);
    }
  }

  loadGroupCards(conversationId: number): void {
    const revision = this.groupCardsRevision;
    this.groupCardsError.set(false);
    this.api.getGroupCards(conversationId).subscribe({
      next: (cards) => {
        if (this.selectedConversation()?.id === conversationId) {
          if (revision !== this.groupCardsRevision) {
            this.loadGroupCards(conversationId);
            return;
          }
          this.groupCards.set(cards);
          this.groupCardsLoaded.set(true);
          this.cardClock.set(Date.now());
        }
      },
      error: (error: unknown) => {
        if (this.selectedConversation()?.id === conversationId) this.groupCardsError.set(true);
        this.fail(error);
      },
    });
  }

  giveGroupCard(userId: number): void {
    const conversation = this.selectedConversation();
    if (!conversation?.group || this.proposingGroupChange()) return;
    const participant = conversation.participants?.find((person) => person.id === userId);
    if (!participant || !this.document.defaultView?.confirm(
      `Zaproponować żółtą kartkę dla ${participant.displayName}?`,
    )) return;
    this.proposeGroupChange('YELLOW_CARD', 'Żółta kartka', userId);
  }

  private updateCardStatus(card: GroupCardStatus): void {
    this.groupCards.update((cards) => [...cards.filter((item) => item.userId !== card.userId), card]);
    this.cardClock.set(Date.now());
  }

  private restoreBlockedDraft(content: string): void {
    const control = this.messageForm.controls.content;
    control.setValue(control.value ? `${content}\n${control.value}` : content);
  }

  showConversationList(): void {
    this.mobileConversationListOpen.set(true);
  }

  toggleGroupSettings(): void {
    if (!this.selectedConversation()?.group) {
      return;
    }
    this.groupSettingsOpen.update((open) => !open);
    if (this.groupSettingsOpen()) {
      const conversation = this.selectedConversation();
      this.groupSettingsName.setValue(conversation?.name ?? '');
      this.groupSettingsCrownTitle.setValue(conversation?.crownTitle ?? 'Korona grupy');
    }
  }

  loadGroupChangeProposals(conversationId: number): void {
    this.api.getGroupChangeProposals(conversationId).subscribe({
      next: (proposals) => {
        if (this.selectedConversation()?.id === conversationId) {
          this.groupChangeProposals.set(proposals);
        }
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  proposeGroupChange(
    type: GroupChangeProposal['type'],
    value: string,
    targetUserId?: number,
  ): void {
    const conversation = this.selectedConversation();
    if (!conversation?.group || this.proposingGroupChange()) {
      return;
    }
    this.proposingGroupChange.set(true);
    this.api.proposeGroupChange(conversation.id, type, value.trim(), targetUserId).subscribe({
      next: (proposal) => {
        this.upsertGroupChangeProposal(proposal);
        if (type === 'YELLOW_CARD' && this.selectedConversation()?.id === conversation.id) {
          this.groupSettingsOpen.set(false);
        }
        this.proposingGroupChange.set(false);
      },
      error: (error: unknown) => {
        this.proposingGroupChange.set(false);
        this.fail(error);
      },
    });
  }

  proposeGroupPhoto(image: File, onUploaded?: () => void): void {
    const conversation = this.selectedConversation();
    if (!conversation?.group || this.proposingGroupChange()) {
      return;
    }
    this.proposingGroupChange.set(true);
    this.api.proposeGroupPhoto(conversation.id, image).subscribe({
      next: (proposal) => {
        this.upsertGroupChangeProposal(proposal);
        this.proposingGroupChange.set(false);
        onUploaded?.();
      },
      error: (error: unknown) => {
        this.proposingGroupChange.set(false);
        this.fail(error);
      },
    });
  }

  dismissErrorNotice(): void {
    if (this.errorNoticeTimer) {
      clearTimeout(this.errorNoticeTimer);
      this.errorNoticeTimer = undefined;
    }
    this.errorMessage.set('');
  }

  dismissSuccessNotice(): void {
    if (this.successNoticeTimer) {
      clearTimeout(this.successNoticeTimer);
      this.successNoticeTimer = undefined;
    }
    this.successMessage.set('');
  }

  voteGroupChange(proposal: GroupChangeProposal, approved: boolean): void {
    const conversation = this.selectedConversation();
    if (!conversation?.group || proposal.proposer.id === this.auth.currentUser()?.id) {
      return;
    }
    this.api.voteGroupChange(conversation.id, proposal.id, approved).subscribe({
      next: (updated) => this.upsertGroupChangeProposal(updated),
      error: (error: unknown) => this.fail(error),
    });
  }

  private upsertGroupChangeProposal(proposal: GroupChangeProposal): void {
    this.groupChangeProposals.update((proposals) => {
      const previous = proposals.find((existing) => existing.id === proposal.id);
      const merged = {
        ...proposal,
        ownVote: proposal.ownVote ?? previous?.ownVote ?? null,
      };
      return [merged, ...proposals.filter((existing) => existing.id !== proposal.id)].filter(
        (item) => item.status === 'PENDING',
      );
    });
  }

  private handleGroupSettingsEvent(event: GroupChangeEvent): void {
    if (this.selectedConversation()?.id === event.conversationId) {
      this.upsertGroupChangeProposal(event.proposal);
    }
    if (event.proposal.status === 'APPROVED') {
      this.successMessage.set(event.proposal.type === 'YELLOW_CARD'
        ? 'Żółta kartka została zatwierdzona.'
        : 'Zmiana grupy została zatwierdzona.');
      this.api.getConversations().subscribe({
        next: (conversations) => {
          const refreshedConversations = conversations.map((conversation) =>
            event.proposal.type === 'GROUP_PHOTO' &&
            conversation.id === event.conversationId &&
            conversation.photoUrl
              ? {
                  ...conversation,
                  photoUrl: `${conversation.photoUrl}?v=${Date.now()}`,
                }
              : conversation,
          );
          this.conversations.set(this.sortConversationsByActivity(refreshedConversations));
          const refreshed = refreshedConversations.find(
            (conversation) => conversation.id === event.conversationId,
          );
          if (this.selectedConversation()?.id === event.conversationId && refreshed) {
            this.selectedConversation.set(refreshed);
          }
        },
        error: (error: unknown) => this.fail(error),
      });
    }
    this.realtime.groupSettingsEvent.set(null);
  }

  toggleMessageMode(mode: 'scratch' | 'anonymous'): void {
    if (mode === 'anonymous' && !this.selectedConversation()?.group) {
      return;
    }
    if (mode === 'scratch') {
      this.scratchMessageMode.update((enabled) => !enabled);
    } else {
      this.anonymousMessageMode.update((enabled) => !enabled);
    }
  }

  resetMessageModes(): void {
    this.scratchMessageMode.set(false);
    this.anonymousMessageMode.set(false);
  }

  sendMessage(): void {
    const conversation = this.selectedConversation();
    const content = this.messageForm.controls.content.value.trim();
    if (
      !conversation ||
      this.chatBlocked() ||
      !content ||
      this.messageForm.invalid ||
      this.recordingVoice() ||
      this.sendingVoice()
    ) {
      return;
    }
    try {
      const reply = this.replyTarget();
      this.realtime.send(conversation.id, content, {
        scratchCovered: this.scratchMessageMode(),
        anonymous: this.anonymousMessageMode(),
        ...(reply ? { replyToId: reply.id } : {}),
      });
      this.rememberReply(conversation.id, reply);
      this.replyTarget.set(null);
      this.playSentMessageSound();
      this.stopTyping();
      this.messageForm.reset();
      this.resetMessageModes();
    } catch (error: unknown) {
      this.fail(error);
    }
  }

  sendChatImage(event: Event): void {
    const input = event.target as HTMLInputElement;
    const image = input.files?.[0];
    input.value = '';
    if (!image) {
      return;
    }
    if (!['image/jpeg', 'image/png'].includes(image.type) || image.size > MAX_IMAGE_SOURCE_BYTES) {
      this.errorMessage.set('Wybierz zdjęcie PNG lub JPG o maksymalnym rozmiarze 20 MB.');
      return;
    }
    const conversation = this.selectedConversation();
    if (!conversation || this.sendingImage() || this.recordingVoice() || this.sendingVoice()) {
      return;
    }

    const content = this.messageForm.controls.content.value.trim();
    const reply = this.replyTarget();
    this.sendingImage.set(true);
    from(this.imageCompression.compress(image))
      .pipe(
        switchMap((compressed) =>
          this.api.sendChatImage(conversation.id, compressed, content, {
            scratchCovered: this.scratchMessageMode(),
            anonymous: this.anonymousMessageMode(),
            ...(reply ? { replyToId: reply.id } : {}),
          }),
        ),
      )
      .subscribe({
        next: (message) => {
          if (this.selectedConversation()?.id === conversation.id && this.replyTarget()?.id === reply?.id) {
            this.replyTarget.set(null);
          }
          this.updateConversationPreview(message);
          this.realtime.messages.update((messages) =>
            messages.some((item) => item.id === message.id) ? messages : [...messages, message],
          );
          this.playSentMessageSound();
          this.messageForm.reset();
          this.resetMessageModes();
          this.stopTyping();
          this.sendingImage.set(false);
        },
        error: (error: unknown) => {
          this.sendingImage.set(false);
          this.fail(error);
        },
      });
  }

  async startVoiceRecording(): Promise<void> {
    const conversation = this.selectedConversation();
    if (!conversation || this.sendingImage() || this.sendingVoice() || this.recordingVoice()) {
      return;
    }
    if (
      typeof MediaRecorder === 'undefined' ||
      typeof navigator.mediaDevices?.getUserMedia !== 'function'
    ) {
      this.errorMessage.set('Ta przeglądarka nie obsługuje nagrywania głosówek.');
      return;
    }

    this.errorMessage.set('');
    let stream: MediaStream | null = null;
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      if (this.selectedConversation()?.id !== conversation.id) {
        stream.getTracks().forEach((track) => track.stop());
        return;
      }

      const supportedTypes = [
        'audio/mp4;codecs=mp4a.40.2',
        'audio/webm;codecs=opus',
        'audio/ogg;codecs=opus',
        'audio/mp4',
        'audio/webm',
      ];
      const mimeType = supportedTypes.find((type) => MediaRecorder.isTypeSupported(type));
      const recorder = mimeType
        ? new MediaRecorder(stream, { mimeType })
        : new MediaRecorder(stream);
      this.voiceRecorder = recorder;
      this.voiceStream = stream;
      this.voiceChunks = [];
      this.voiceConversationId = conversation.id;
      this.voiceShouldSend = false;
      this.recordingVoiceSeconds.set(0);
      this.recordingVoice.set(true);
      this.stopTyping();
      recorder.ondataavailable = (event) => {
        if (event.data.size) {
          this.voiceChunks.push(event.data);
        }
      };
      recorder.onerror = () => {
        this.errorMessage.set('Nagrywanie głosówki zostało przerwane.');
        this.stopVoiceRecording(false);
      };
      recorder.onstop = () => this.completeVoiceRecording(recorder);
      this.voiceRecordingStartedAt = Date.now();
      recorder.start(1000);
      this.voiceRecordingTimer = setInterval(() => {
        const elapsed = Math.floor((Date.now() - this.voiceRecordingStartedAt) / 1000);
        this.recordingVoiceSeconds.set(elapsed);
        if (elapsed >= MAX_VOICE_RECORDING_SECONDS) {
          this.stopVoiceRecording();
        }
      }, 1000);
    } catch (error: unknown) {
      stream?.getTracks().forEach((track) => track.stop());
      this.voiceRecorder = null;
      this.voiceStream = null;
      this.voiceChunks = [];
      this.voiceConversationId = null;
      this.recordingVoice.set(false);
      this.clearVoiceRecordingTimer();
      if (error instanceof DOMException && error.name === 'NotAllowedError') {
        this.errorMessage.set('Zezwól na dostęp do mikrofonu, aby nagrać głosówkę.');
      } else {
        this.fail(error);
      }
    }
  }

  stopVoiceRecording(send = true): void {
    const recorder = this.voiceRecorder;
    if (!recorder) {
      return;
    }
    this.voiceShouldSend = send;
    this.recordingVoice.set(false);
    this.clearVoiceRecordingTimer();
    if (recorder.state === 'inactive') {
      this.completeVoiceRecording(recorder);
    } else {
      recorder.stop();
    }
  }

  cancelVoiceRecording(): void {
    this.stopVoiceRecording(false);
  }

  voiceRecordingDuration(): string {
    const seconds = this.recordingVoiceSeconds();
    return `${Math.floor(seconds / 60)
      .toString()
      .padStart(2, '0')}:${(seconds % 60).toString().padStart(2, '0')}`;
  }

  private completeVoiceRecording(recorder: MediaRecorder): void {
    if (this.voiceRecorder !== recorder) {
      return;
    }
    const chunks = this.voiceChunks;
    const conversationId = this.voiceConversationId;
    const shouldSend = this.voiceShouldSend;
    const mimeType = (recorder.mimeType || chunks.find((chunk) => chunk.type)?.type || '')
      .split(';', 2)[0]
      .trim()
      .toLowerCase();
    this.voiceRecorder = null;
    this.voiceChunks = [];
    this.voiceConversationId = null;
    this.voiceShouldSend = false;
    this.recordingVoice.set(false);
    this.clearVoiceRecordingTimer();
    this.voiceStream?.getTracks().forEach((track) => track.stop());
    this.voiceStream = null;
    if (!shouldSend || conversationId === null) {
      return;
    }

    const extension =
      mimeType === 'audio/webm'
        ? '.webm'
        : mimeType === 'audio/ogg'
          ? '.ogg'
          : mimeType === 'audio/mp4'
            ? '.m4a'
            : null;
    if (!extension) {
      this.errorMessage.set('Nieobsługiwany format nagrania. Spróbuj w innej przeglądarce.');
      return;
    }
    const blob = new Blob(chunks, { type: mimeType });
    if (blob.size === 0) {
      this.errorMessage.set('Nagranie jest puste. Spróbuj nagrać ponownie.');
      return;
    }
    if (blob.size > MAX_VOICE_MESSAGE_BYTES) {
      this.errorMessage.set('Głosówka przekracza limit 5 MB.');
      return;
    }

    const reply = this.selectedConversation()?.id === conversationId ? this.replyTarget() : null;
    const file = new File([blob], `glosowka${extension}`, { type: mimeType });
    this.sendingVoice.set(true);
    this.api.sendChatAudio(conversationId, file, reply?.id).subscribe({
      next: (message) => {
        if (this.selectedConversation()?.id === conversationId && this.replyTarget()?.id === reply?.id) {
          this.replyTarget.set(null);
        }
        this.updateConversationPreview(message);
        this.realtime.messages.update((messages) =>
          messages.some((item) => item.id === message.id) ? messages : [...messages, message],
        );
        this.playSentMessageSound();
        this.sendingVoice.set(false);
      },
      error: (error: unknown) => {
        this.sendingVoice.set(false);
        this.fail(error);
      },
    });
  }

  private clearVoiceRecordingTimer(): void {
    if (this.voiceRecordingTimer) {
      clearInterval(this.voiceRecordingTimer);
      this.voiceRecordingTimer = undefined;
    }
  }

  toggleReactionPicker(messageId: number): void {
    this.reactionPickerMessageId.update((currentId) =>
      currentId === messageId ? null : messageId,
    );
  }

  toggleMessageReaction(messageId: number, emoji: string): void {
    const conversation = this.selectedConversation();
    if (!conversation || this.pendingReactionMessageIds().has(messageId)) {
      return;
    }

    this.reactionPickerMessageId.set(null);
    this.pendingReactionMessageIds.update((ids) => new Set(ids).add(messageId));
    this.api.toggleMessageReaction(conversation.id, messageId, emoji).subscribe({
      next: (message) => {
        this.realtime.messages.update((messages) =>
          messages.map((existing) => (existing.id === message.id ? message : existing)),
        );
        this.updateConversationPreview(message);
        this.pendingReactionMessageIds.update((ids) => {
          const next = new Set(ids);
          next.delete(messageId);
          return next;
        });
      },
      error: (error: unknown) => {
        this.pendingReactionMessageIds.update((ids) => {
          const next = new Set(ids);
          next.delete(messageId);
          return next;
        });
        this.fail(error);
      },
    });
  }

  toggleNotifications(): void {
    this.mobileMenuOpen.set(false);
    this.notificationsOpen.update((open) => !open);
  }

  toggleMobileMenu(): void {
    this.notificationsOpen.set(false);
    this.mobileMenuOpen.update((open) => !open);
  }

  closeMobileMenu(): void {
    this.mobileMenuOpen.set(false);
  }

  setActivePanel(panel: Panel): void {
    if (panel === 'events') {
      this.initialEventId.set(null);
      this.refreshSocialLists();
    }
    this.focusedPostRequestId++;
    this.focusedPost.set(null);
    if (panel !== 'admin') {
      this.closeAdminPasswordReset();
    }
    if (panel === 'admin' && !this.auth.currentUser()?.admin) {
      this.activePanel.set('home');
      return;
    }
    if (panel !== 'chat') {
      this.stopTyping();
    }
    this.viewedProfile.set(null);
    if (panel !== 'profile') {
      this.profileEditorOpen.set(false);
      this.statusEditorOpen.set(false);
    }
    this.activePanel.set(panel);
    if (panel === 'profile') {
      const currentUser = this.auth.currentUser();
      if (currentUser) {
        this.loadProfilePosts(currentUser.id);
      }
    }
    if (panel === 'admin') {
      this.loadAdminPanel();
    }
    this.mobileMenuOpen.set(false);
    this.notificationsOpen.set(false);
    const conversation = this.selectedConversation();
    if (panel === 'chat' && conversation) {
      this.markMessagesDisplayed(conversation.id);
    }
  }

  setTheme(theme: ThemePreference): void {
    this.applyTheme(theme);
    try {
      localStorage.setItem(LAST_THEME_STORAGE_KEY, theme);
      const userId = this.auth.currentUser()?.id;
      if (userId !== undefined) {
        localStorage.setItem(`bebok.theme.${userId}`, theme);
      }
    } catch {
      this.errorMessage.set('Nie udało się zapisać ustawienia motywu w tej przeglądarce.');
    }
  }

  navigateHome(event: MouseEvent): void {
    if (event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) {
      return;
    }
    event.preventDefault();
    this.setActivePanel('home');
  }

  openUserProfile(profile: Profile): void {
    this.focusedPostRequestId++;
    this.focusedPost.set(null);
    if (this.activePanel() !== 'profile' || this.viewedProfile() === null) {
      this.profileReturnPanel = this.activePanel();
    }
    this.stopTyping();
    this.profileEditorOpen.set(false);
    this.statusEditorOpen.set(false);
    this.viewedProfile.set(profile);
    this.viewedProfileFollowed.set(false);
    this.activePanel.set('profile');
    if (this.canViewProfilePosts(profile)) {
      this.loadProfilePosts(profile.id);
    } else {
      this.profilePostsRequestId++;
      this.profilePosts.set([]);
    }
    this.loadFollowStatus(profile);
    this.mobileMenuOpen.set(false);
    this.notificationsOpen.set(false);
  }

  returnFromUserProfile(): void {
    const returnPanel = this.profileReturnPanel;
    this.profileReturnPanel = 'home';
    this.setActivePanel(returnPanel);
  }

  toggleViewedProfileFollow(): void {
    const profile = this.viewedProfile();
    if (
      !profile ||
      profile.id === this.auth.currentUser()?.id ||
      this.followStatusLoading() ||
      this.followMutationPending()
    ) {
      return;
    }

    const following = !this.viewedProfileFollowed();
    this.followMutationPending.set(true);
    this.api.setProfileFollowed(profile.id, following).subscribe({
      next: (status) => {
        this.followMutationPending.set(false);
        if (this.viewedProfile()?.id === profile.id) {
          this.viewedProfileFollowed.set(status.following);
          this.successMessage.set(
            status.following
              ? `Obserwujesz ${profile.displayName}.`
              : `Nie obserwujesz już ${profile.displayName}.`,
          );
        }
      },
      error: (error: unknown) => {
        this.followMutationPending.set(false);
        this.fail(error);
      },
    });
  }

  markNotificationRead(notification: AppNotification): void {
    this.notifications.update((items) => items.filter((item) => item.id !== notification.id));
    if (notification.read) {
      return;
    }
    this.api.markNotificationRead(notification.id).subscribe({
      next: (updated) => {
        this.notifications.update((items) =>
          items.map((item) => (item.id === updated.id ? updated : item)),
        );
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  clearNotifications(): void {
    if (this.notifications().length === 0 || this.clearingNotifications()) {
      return;
    }

    this.clearingNotifications.set(true);
    this.api.clearNotifications().subscribe({
      next: () => {
        this.notifications.set([]);
        this.clearingNotifications.set(false);
        this.loadNotifications();
      },
      error: (error: unknown) => {
        this.clearingNotifications.set(false);
        this.fail(error);
      },
    });
  }

  openNotification(notification: AppNotification): void {
    this.focusedPostRequestId++;
    const opensPost = notification.type === 'NEW_COMMENT' ||
      notification.type === 'POST_LIKED' || notification.type === 'COMMENT_LIKED';
    if (notification.type !== 'NEW_MESSAGE' && !opensPost) {
      this.markNotificationRead(notification);
    }
    this.notificationsOpen.set(false);
    if (notification.type === 'EVENT_INVITATION' && notification.eventId != null) {
      this.stopTyping();
      this.initialEventId.set(notification.eventId);
      this.activePanel.set('events');
      this.refreshSocialLists();
      this.mobileMenuOpen.set(false);
    } else if (notification.type === 'FRIEND_REQUEST') {
      this.activePanel.set('people');
      this.refreshSocialLists();
    } else if (
      (notification.type === 'NEW_MESSAGE' || notification.type === 'CROWN_TRANSFERRED') &&
      notification.conversationId !== null
    ) {
      const conversation = this.conversations().find(
        (item) => item.id === notification.conversationId,
      );
      if (conversation) {
        this.activePanel.set('chat');
        this.selectConversation(conversation);
      } else {
        this.api.getConversations().subscribe({
          next: (conversations) => {
            this.conversations.set(this.sortConversationsByActivity(conversations));
            const latest = conversations.find((item) => item.id === notification.conversationId);
            if (latest) {
              this.activePanel.set('chat');
              this.selectConversation(latest);
            }
          },
          error: (error: unknown) => this.fail(error),
        });
      }
    } else if (opensPost) {
      if (notification.postId != null) {
        this.openPost(notification.postId, notification);
      } else {
        this.errorMessage.set('Starsze powiadomienie nie zawiera informacji o wpisie.');
      }
    } else if (notification.type === 'NEW_POST') {
      this.openUserProfile(notification.user);
    }
  }

  private openPost(postId: number, notification?: AppNotification): void {
    const requestId = ++this.focusedPostRequestId;
    this.api.getPost(postId).subscribe({
      next: (post) => {
        if (requestId !== this.focusedPostRequestId) {
          return;
        }
        this.stopTyping();
        this.focusedPost.set(post);
        this.activePanel.set('home');
        this.mobileMenuOpen.set(false);
        if (notification) {
          this.markNotificationRead(notification);
        }
        this.expandedPostIds.update((ids) => new Set(ids).add(post.id));
        this.loadPostComments(post);
        this.document.defaultView?.scrollTo({ top: 0 });
      },
      error: (error: unknown) => {
        if (requestId === this.focusedPostRequestId) {
          this.fail(error);
        }
      },
    });
  }

  setNotificationSoundEnabled(event: Event): void {
    const enabled = (event.target as HTMLInputElement).checked;
    this.notificationSoundEnabled.set(enabled);
    try {
      localStorage.setItem('bebok.notification-sound', String(enabled));
    } catch {
      this.errorMessage.set('Nie udało się zapisać ustawienia dźwięku w tej przeglądarce.');
    }
  }

  testNotificationSound(): void {
    this.playNotificationSound();
  }

  togglePushNotifications(): void {
    if (this.pushNotifications.enabled()) {
      void this.pushNotifications.disable();
    } else {
      void this.pushNotifications.enable();
    }
  }

  logout(): void {
    this.stopTyping();
    this.mobileMenuOpen.set(false);
    let detachTimeout: ReturnType<typeof setTimeout> | undefined;
    const detachPromise = this.pushNotifications.detachFromAccount().catch(() => {
      this.errorMessage.set('Nie udało się odłączyć powiadomień z tego urządzenia.');
    });
    const detachTimeoutPromise = new Promise<void>((resolve) => {
      detachTimeout = setTimeout(() => {
        this.errorMessage.set(
          'Odłączanie powiadomień trwa zbyt długo. Wylogowuję bez czekania na tę operację.',
        );
        resolve();
      }, PUSH_DETACH_BEFORE_LOGOUT_TIMEOUT_MS);
    });
    void Promise.race([detachPromise, detachTimeoutPromise]).finally(() => {
      if (detachTimeout !== undefined) {
        clearTimeout(detachTimeout);
      }
      this.auth.logout().subscribe({
        next: () => {
          void this.realtime.disconnect();
          this.clearDashboard();
          this.activePanel.set('chat');
        },
        error: (error: unknown) => this.fail(error),
      });
    });
  }

  retrySession(): void {
    this.sessionError.set('');
    this.authReady.set(false);
    this.restoreSession();
  }

  private restoreSession(): void {
    this.auth.initialize().subscribe({
      next: () => {
        this.sessionError.set('');
        this.authReady.set(true);
        this.loadDashboard();
      },
      error: (error: unknown) => {
        if (error instanceof HttpErrorResponse && error.status === 401) {
          this.auth.currentUser.set(null);
          this.authReady.set(true);
          return;
        }
        this.sessionError.set(
          error instanceof HttpErrorResponse && error.status === 0
            ? 'Nie można połączyć się z serwerem. Sprawdź, czy backend działa, i spróbuj ponownie.'
            : 'Nie udało się sprawdzić sesji. Spróbuj ponownie.',
        );
      },
    });
  }

  private connectRealtime(): void {
    this.realtime.connect(
      (message) => this.realtimeError.set(message),
      (notification) => this.receiveNotification(notification),
      () => {
        this.realtimeError.set('');
        this.realtime.setActiveConversation(
          this.activePanel() === 'chat' && this.documentVisible()
            ? (this.selectedConversation()?.id ?? null)
            : null,
        );
        if (this.realtimeHasConnected) {
          this.refreshSelectedConversationMessages();
          this.loadNotifications();
          const conversation = this.selectedConversation();
          if (conversation?.group) this.loadGroupCards(conversation.id);
        }
        this.realtimeHasConnected = true;
      },
      (message) => this.handleRealtimeMessage(message),
      (update) => this.handlePresenceUpdate(update),
      (ids) => {
        ids.forEach((id) => this.removedNotificationIds.add(id));
        while (this.removedNotificationIds.size > 1000) {
          const oldest = this.removedNotificationIds.values().next().value;
          if (oldest !== undefined) {
            this.removedNotificationIds.delete(oldest);
          }
        }
        const removed = new Set(ids);
        this.notifications.update((items) => items.filter((item) => !removed.has(item.id)));
      },
    );
  }

  private refreshSelectedConversationMessages(): void {
    const conversationId = this.selectedConversation()?.id;
    if (conversationId === undefined) {
      return;
    }

    this.api.getMessages(conversationId).subscribe({
      next: (page) => {
        if (this.selectedConversation()?.id !== conversationId) {
          return;
        }
        this.realtime.messages.update((currentMessages) => {
          const messagesById = new Map(currentMessages.map((message) => [message.id, message]));
          page.messages.forEach((message) => messagesById.set(message.id, message));
          return [...messagesById.values()].sort((first, second) => first.id - second.id);
        });
        if (this.activePanel() === 'chat') {
          this.markMessagesDisplayed(conversationId);
        }
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  private loadDashboard(): void {
    const feedRequestId = ++this.feedRequestId;
    this.loadingFeedPosts.set(true);
    forkJoin({
      profile: this.api.getProfile(),
      posts: this.api.getPostFeedPage(this.feedSearchQuery()),
      friends: this.api.getFriends(),
      requests: this.api.getRequests(),
      suggestions: this.api.getSuggestions(),
      conversations: this.api.getConversations(),
    }).subscribe({
      next: ({ profile, posts, friends, requests, suggestions, conversations }) => {
        const sortedConversations = this.sortConversationsByActivity(conversations);
        this.auth.currentUser.set(profile);
        this.restoreThemePreference(profile.id);
        if (feedRequestId === this.feedRequestId) {
          this.feedPosts.set(posts.posts);
          this.hasMoreFeedPosts.set(posts.hasMore);
          this.loadingFeedPosts.set(false);
        }
        this.friends.set(friends);
        this.requests.set(requests);
        this.suggestions.set(suggestions);
        this.conversations.set(sortedConversations);
        this.profileForm.patchValue({ displayName: profile.displayName, bio: profile.bio });
        this.statusForm.patchValue({
          availability:
            !profile.availability || profile.availability === 'OFFLINE'
              ? 'AVAILABLE'
              : profile.availability,
          customStatus: profile.customStatus ?? '',
        });
        void this.pushNotifications.syncForCurrentUser();
        this.loadNotifications();
        this.connectRealtime();
        const urlParameters = new URLSearchParams(window.location.search);
        const requestedConversationId = urlParameters.get('conversationId');
        const requestedProfileUsername = urlParameters.get('profileUsername');
        const requestedPostId = urlParameters.get('postId');
        const requestedConversation = sortedConversations.find(
          (conversation) => conversation.id === Number(requestedConversationId),
        );
        if (requestedConversationId !== null || requestedProfileUsername !== null || requestedPostId !== null) {
          const currentUrl = new URL(window.location.href);
          if (requestedConversationId !== null) {
            currentUrl.searchParams.delete('conversationId');
          }
          if (requestedProfileUsername !== null) {
            currentUrl.searchParams.delete('profileUsername');
          }
          currentUrl.searchParams.delete('postId');
          window.history.replaceState(window.history.state, '', currentUrl);
        }
        if (requestedPostId !== null) {
          const postId = Number(requestedPostId);
          if (Number.isSafeInteger(postId) && postId > 0) {
            this.openPost(postId);
          } else {
            this.errorMessage.set('Nieprawidłowy adres wpisu.');
          }
        } else if (requestedConversation) {
          this.activePanel.set('chat');
          this.selectConversation(requestedConversation);
        } else if (requestedProfileUsername) {
          this.api.getUserProfile(requestedProfileUsername).subscribe({
            next: (profile) => this.openUserProfile(profile),
            error: (error: unknown) => this.fail(error),
          });
        } else if (!this.selectedConversation() && sortedConversations.length) {
          this.selectConversation(sortedConversations[0]);
        }
      },
      error: (error: unknown) => {
        if (feedRequestId === this.feedRequestId) {
          this.loadingFeedPosts.set(false);
        }
        this.fail(error);
      },
    });
  }

  private loadNotifications(): void {
    const existingIds = new Set(this.notifications().map((notification) => notification.id));
    this.api.getNotifications().subscribe({
      next: (notifications) => {
        const savedIds = new Set(notifications.map((notification) => notification.id));
        const liveNotifications = this.notifications().filter(
          (notification) =>
            !notification.read &&
            !existingIds.has(notification.id) &&
            !savedIds.has(notification.id) &&
            !this.removedNotificationIds.has(notification.id),
        );
        this.notifications.set(
          [
            ...liveNotifications,
            ...notifications.filter(
              (notification) => !notification.read && !this.removedNotificationIds.has(notification.id),
            ),
          ].slice(0, 50),
        );
      },
      error: (error: unknown) => {
        if (error instanceof HttpErrorResponse && error.status === 401) {
          this.errorMessage.set(
            'Nie udało się pobrać powiadomień; pozostałe funkcje nadal działają.',
          );
          return;
        }
        this.fail(error);
      },
    });
  }

  private refreshSocialLists(): void {
    forkJoin({
      friends: this.api.getFriends(),
      requests: this.api.getRequests(),
      suggestions: this.api.getSuggestions(),
    }).subscribe({
      next: ({ friends, requests, suggestions }) => {
        this.friends.set(friends);
        this.requests.set(requests);
        this.suggestions.set(suggestions);
      },
      error: (error: unknown) => this.fail(error),
    });
  }

  loadAccountSettings(): void {
    if (this.accountSettingsLoaded || this.accountSettingsLoading()) {
      return;
    }
    this.accountSettingsLoading.set(true);
    this.auth.getAccountSettings().subscribe({
      next: (settings) => {
        this.accountSettingsLoaded = true;
        this.accountForm.reset({
          username: settings.username,
          email: settings.email,
          currentPassword: '',
        });
        this.accountSettingsLoading.set(false);
      },
      error: (error: unknown) => {
        this.accountSettingsLoading.set(false);
        this.fail(error);
      },
    });
  }

  private updateCurrentUsername(settings: AccountSettings): void {
    const currentUser = this.auth.currentUser();
    if (!currentUser) {
      return;
    }
    const updatedUser = { ...currentUser, username: settings.username };
    this.auth.currentUser.set(updatedUser);
    const updateAuthor = (author: Profile) => (author.id === updatedUser.id ? updatedUser : author);
    this.feedPosts.update((posts) =>
      posts.map((post) => ({ ...post, author: updateAuthor(post.author) })),
    );
    this.profilePosts.update((posts) =>
      posts.map((post) => ({ ...post, author: updateAuthor(post.author) })),
    );
    const updateConversation = (conversation: Conversation): Conversation => ({
      ...conversation,
      friend: conversation.friend ? updateAuthor(conversation.friend) : null,
      participants: conversation.participants?.map(updateAuthor),
    });
    this.conversations.update((conversations) => conversations.map(updateConversation));
    this.selectedConversation.update((conversation) =>
      conversation ? updateConversation(conversation) : null,
    );
  }

  private reconnectAfterUsernameChange(): void {
    const selectedConversation = this.selectedConversation();
    void this.realtime
      .disconnect()
      .then(() => {
        this.connectRealtime();
        if (selectedConversation) {
          this.selectConversation(selectedConversation);
        }
      })
      .catch((error: unknown) => this.fail(error));
  }

  private clearDashboard(): void {
    this.closeAdminPasswordReset();
    this.feedRequestId++;
    if (this.feedSearchTimer) {
      clearTimeout(this.feedSearchTimer);
      this.feedSearchTimer = undefined;
    }
    this.followStatusRequestId++;
    this.accountSettingsLoaded = false;
    this.accountSettingsLoading.set(false);
    this.accountForm.reset();
    this.passwordForm.reset();
    this.friends.set([]);
    this.requests.set([]);
    this.searchResults.set([]);
    this.suggestions.set([]);
    this.adminUsers.set([]);
    this.adminPosts.set([]);
    this.adminLoading.set(false);
    this.adminMutationPending.set(false);
    this.conversations.set([]);
    this.feedPosts.set([]);
    this.focusedPostRequestId++;
    this.focusedPost.set(null);
    this.feedSearchInput.set('');
    this.feedSearchQuery.set('');
    this.loadingFeedPosts.set(false);
    this.hasMoreFeedPosts.set(false);
    this.profilePosts.set([]);
    this.viewedProfile.set(null);
    this.viewedProfileFollowed.set(false);
    this.followStatusLoading.set(false);
    this.followMutationPending.set(false);
    this.postComments.set({});
    this.postLikers.set({});
    this.activePostLikerTooltipId.set(null);
    this.expandedPostIds.set(new Set());
    this.postCommentsHasMore.set({});
    this.postCommentsLoading.set(new Set());
    this.commentDrafts.set({});
    this.postingCommentIds.set(new Set());
    this.pendingPostLikeIds.set(new Set());
    this.pendingPostCommentLikeIds.set(new Set());
    this.postLikersLoading.set(new Set());
    this.cancelPostEdit();
    this.selectedConversation.set(null);
    this.blockedDrafts.clear();
    this.replySnapshots.clear();
    this.replyTarget.set(null);
    this.notifications.set([]);
    this.removedNotificationIds.clear();
    this.notificationsOpen.set(false);
    this.mobileMenuOpen.set(false);
    this.realtimeError.set('');
  }

  private loadFollowStatus(profile: Profile): void {
    const requestId = ++this.followStatusRequestId;
    if (profile.id === this.auth.currentUser()?.id) {
      this.followStatusLoading.set(false);
      return;
    }

    this.followStatusLoading.set(true);
    this.api.getFollowStatus(profile.id).subscribe({
      next: (status) => {
        if (requestId === this.followStatusRequestId && this.viewedProfile()?.id === profile.id) {
          this.viewedProfileFollowed.set(status.following);
          this.followStatusLoading.set(false);
        }
      },
      error: (error: unknown) => {
        if (requestId === this.followStatusRequestId) {
          this.followStatusLoading.set(false);
          this.fail(error);
        }
      },
    });
  }

  private restoreLastThemePreference(): void {
    try {
      const savedPreference = localStorage.getItem(LAST_THEME_STORAGE_KEY);
      if (savedPreference === 'dark' || savedPreference === 'light') {
        this.applyTheme(savedPreference);
      } else {
        this.applyTheme('dark');
      }
    } catch {
      this.errorMessage.set('Nie udało się odczytać ustawienia motywu w tej przeglądarce.');
    }
  }

  private restoreThemePreference(userId: number): void {
    let preference = this.theme();
    try {
      const savedPreference = localStorage.getItem(`bebok.theme.${userId}`);
      if (savedPreference === 'dark' || savedPreference === 'light') {
        preference = savedPreference;
      }
      localStorage.setItem(LAST_THEME_STORAGE_KEY, preference);
    } catch {
      this.errorMessage.set('Nie udało się przywrócić ustawienia motywu w tej przeglądarce.');
    }
    this.applyTheme(preference);
  }

  private applyTheme(theme: ThemePreference): void {
    this.theme.set(theme);
    this.document.documentElement.classList.toggle('theme-dark', theme === 'dark');
    this.document
      .querySelector('meta[name="theme-color"]')
      ?.setAttribute('content', theme === 'dark' ? '#17171f' : '#f7f7fa');
  }

  private receiveNotification(notification: AppNotification): void {
    if (
      this.removedNotificationIds.has(notification.id) ||
      this.notifications().some((item) => item.id === notification.id)
    ) {
      return;
    }
    this.notifications.update((items) => [notification, ...items]);
    if (
      this.notificationSoundEnabled() &&
      (notification.type === 'FRIEND_REQUEST' ||
        notification.type === 'NEW_MESSAGE' ||
        notification.type === 'NEW_POST' ||
        notification.type === 'NEW_COMMENT' ||
        notification.type === 'POST_LIKED' ||
        notification.type === 'COMMENT_LIKED' ||
        notification.type === 'EVENT_INVITATION' ||
        notification.type === 'CROWN_TRANSFERRED')
    ) {
      this.playNotificationSound();
    }
  }

  private restoreNotificationSoundPreference(): void {
    try {
      const savedPreference = localStorage.getItem('bebok.notification-sound');
      this.notificationSoundEnabled.set(savedPreference !== 'false');
    } catch {
      this.errorMessage.set('Nie udało się odczytać ustawienia dźwięku z tej przeglądarki.');
    }
  }

  private playSentMessageSound(): void {
    if (this.notificationSoundEnabled()) {
      this.playNotificationSound();
    }
  }

  private playNotificationSound(): void {
    if (typeof window.AudioContext === 'undefined') {
      this.errorMessage.set('Ta przeglądarka nie obsługuje dźwięków powiadomień.');
      return;
    }
    let context: AudioContext | undefined;
    try {
      context = new window.AudioContext();
      const oscillator = context.createOscillator();
      const gain = context.createGain();
      oscillator.type = 'sine';
      oscillator.frequency.setValueAtTime(740, context.currentTime);
      oscillator.frequency.setValueAtTime(980, context.currentTime + 0.12);
      gain.gain.setValueAtTime(0.0001, context.currentTime);
      gain.gain.exponentialRampToValueAtTime(0.14, context.currentTime + 0.025);
      gain.gain.exponentialRampToValueAtTime(0.0001, context.currentTime + 0.32);
      oscillator.connect(gain);
      gain.connect(context.destination);
      oscillator.onended = () => void context?.close();
      const audioContext = context;
      const start = () => {
        oscillator.start();
        oscillator.stop(audioContext.currentTime + 0.34);
      };
      if (audioContext.state === 'suspended') {
        void audioContext
          .resume()
          .then(start)
          .catch(() => {
            this.errorMessage.set('Nie udało się odtworzyć dźwięku powiadomienia.');
            void audioContext.close();
          });
      } else {
        start();
      }
    } catch {
      this.errorMessage.set('Nie udało się odtworzyć dźwięku powiadomienia.');
      void context?.close();
    }
  }

  private fail(error: unknown): void {
    this.busy.set(false);
    if (error instanceof TimeoutError) {
      this.errorMessage.set(
        'Serwer nie odpowiedział na czas. Sprawdź połączenie i spróbuj ponownie.',
      );
      return;
    }
    if (error instanceof HttpErrorResponse) {
      if (error.status === 401 && this.auth.currentUser()) {
        this.auth.initialize().subscribe({
          next: () => {
            const requestPath = error.url?.split('?')[0] ?? 'API';
            this.errorMessage.set(
              `Żądanie ${requestPath} zwróciło HTTP 401, ale sesja nadal działa. Spróbuj ponownie.`,
            );
          },
          error: (sessionError: unknown) => {
            if (sessionError instanceof HttpErrorResponse && sessionError.status === 401) {
              this.auth.currentUser.set(null);
              this.clearDashboard();
              void this.realtime.disconnect();
              this.errorMessage.set('Sesja wygasła. Zaloguj się ponownie.');
            } else {
              this.errorMessage.set('Nie udało się sprawdzić sesji. Spróbuj ponownie.');
            }
          },
        });
        return;
      }
      const body: unknown = error.error;
      if (
        body &&
        typeof body === 'object' &&
        'message' in body &&
        typeof body.message === 'string'
      ) {
        this.errorMessage.set(body.message);
        return;
      }
      this.errorMessage.set(
        error.status === 0
          ? 'Nie można połączyć się z serwerem. Sprawdź, czy backend jest uruchomiony.'
          : `Nie udało się wykonać żądania ${error.url?.split('?')[0] ?? 'API'} (HTTP ${error.status}).`,
      );
      return;
    }
    this.errorMessage.set(error instanceof Error ? error.message : 'Wystąpił nieoczekiwany błąd.');
  }

  private scheduleMessageScrollToBottom(
    messageList: HTMLDivElement,
    force = false,
    releaseForce = false,
  ): void {
    const conversationId = this.selectedConversation()?.id;
    let remainingFrames = force ? 3 : 2;
    const scrollToBottom = () => {
      const forceActive = force && this.forcedScrollConversationId === conversationId;
      if (
        this.chatScreen()?.messageListElement() !== messageList ||
        this.selectedConversation()?.id !== conversationId ||
        (!forceActive && !this.shouldStickToMessageBottom)
      ) {
        return;
      }
      this.shouldStickToMessageBottom = true;
      messageList.scrollTop = messageList.scrollHeight;
      remainingFrames--;
      if (remainingFrames > 0 && typeof requestAnimationFrame !== 'undefined') {
        requestAnimationFrame(scrollToBottom);
      } else if (releaseForce && this.forcedScrollConversationId === conversationId) {
        this.forcedScrollConversationId = null;
      }
    };
    scrollToBottom();
  }
}
