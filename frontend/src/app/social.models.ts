export type PresenceStatus = 'AVAILABLE' | 'AFK' | 'BUSY' | 'INVISIBLE' | 'OFFLINE';

export interface AccountSettings {
  username: string;
  email: string;
}

export interface Profile {
  id: number;
  username: string;
  displayName: string;
  bio: string;
  photoUrl: string | null;
  availability: PresenceStatus;
  customStatus: string;
  createdAt: string;
  online?: boolean;
  admin?: boolean;
}

export interface AdminUser {
  id: number;
  username: string;
  displayName: string;
  role: 'USER' | 'ADMIN';
  createdAt: string;
}

export interface SocialPost {
  id: number;
  author: Profile;
  content: string;
  imageUrl: string | null;
  createdAt: string;
  updatedAt: string;
  likeCount: number;
  commentCount: number;
  likedByCurrentUser: boolean;
}

export interface PostFeedPage {
  posts: SocialPost[];
  hasMore: boolean;
}

export interface PostComment {
  id: number;
  author: Profile;
  content: string;
  createdAt: string;
  likeCount: number;
  likedByCurrentUser: boolean;
}

export interface PostCommentPage {
  comments: PostComment[];
  hasMore: boolean;
}

export interface PostLiker {
  username: string;
  displayName: string;
}

export interface PresenceUpdate {
  username: string;
  online: boolean;
}

export interface FriendRequest {
  id: number;
  direction: 'INCOMING' | 'OUTGOING';
  status: 'PENDING' | 'ACCEPTED' | 'DECLINED';
  user: Profile;
  createdAt: string;
}

export interface AppNotification {
  id: number;
  type:
    | 'NEW_USER_JOINED'
    | 'FRIEND_REQUEST'
    | 'NEW_MESSAGE'
    | 'NEW_POST'
    | 'NEW_COMMENT'
    | 'POST_LIKED'
    | 'COMMENT_LIKED'
    | 'CROWN_TRANSFERRED'
    | 'EVENT_INVITATION';
  user: Profile;
  createdAt: string;
  read: boolean;
  friendRequestId: number | null;
  conversationId: number | null;
  messagePreview: string | null;
  messageId?: number | null;
  postId?: number | null;
  eventId?: number | null;
}

export type EventAttendance = 'PENDING' | 'ACCEPTED' | 'DECLINED';
export interface CommunityEvent {
  id: number;
  title: string;
  description: string;
  location: string;
  startsAt: string;
  coverUrl: string | null;
  organizer: Profile;
  ownStatus: EventAttendance | 'ORGANIZER';
  participants: { user: Profile; status: EventAttendance }[];
}

export interface EventPost {
  id: number;
  author: Profile;
  content: string;
  imageUrl: string | null;
  createdAt: string;
}

export interface EventPostPage {
  posts: EventPost[];
  hasMore: boolean;
}

export interface FollowStatus {
  following: boolean;
}

export interface Conversation {
  id: number;
  group?: boolean;
  name?: string | null;
  photoUrl?: string | null;
  friend: Profile | null;
  participants?: Profile[];
  lastMessage: string;
  updatedAt: string;
  crownTitle?: string | null;
  crownHolder?: Profile | null;
}

export interface ChatMessage {
  id: number;
  conversationId: number;
  senderUsername: string | null;
  content: string;
  sentAt: string;
  displayedAt: string | null;
  reactions: MessageReaction[];
  imageUrl: string | null;
  audioUrl: string | null;
  readBy: MessageReader[];
  anonymous?: boolean;
  scratchCovered?: boolean;
  scratchPath?: string | null;
  crownTitle?: string | null;
  crownHolderUsername?: string | null;
  replyTo?: ChatReply | null;
}

export interface ChatReply {
  id: number;
  senderUsername: string | null;
  preview: string;
}

export interface MessageSearchResult {
  id: number;
  senderUsername: string | null;
  content: string;
  sentAt: string;
  imageUrl: string | null;
}

export interface MessageSearchPage {
  messages: MessageSearchResult[];
  hasMore: boolean;
}

export interface MessageReader {
  username: string;
  displayName: string;
  readAt: string;
}

export interface MessageHistoryPage {
  messages: ChatMessage[];
  hasMore: boolean;
}

export interface MessageReaction {
  emoji: string;
  usernames: string[];
}

export interface ChatTypingStatus {
  conversationId: number;
  username: string;
  typing: boolean;
}

export interface GroupChangeProposal {
  id: number;
  type: 'NICKNAME' | 'GROUP_NAME' | 'GROUP_PHOTO' | 'CROWN_TITLE' | 'YELLOW_CARD';
  status: 'PENDING' | 'APPROVED';
  proposedValue: string;
  photoUrl: string | null;
  proposer: Profile;
  targetUser: Profile | null;
  createdAt: string;
  approvals: number;
  rejections: number;
  ownVote: boolean | null;
}

export interface GroupChangeEvent {
  proposal: GroupChangeProposal;
  conversationId: number;
}

export interface GroupCardStatus {
  userId: number;
  yellowCards: number;
  redCards: number;
  blockedUntil: string | null;
}

export interface GroupCardEvent {
  conversationId: number;
  status: GroupCardStatus;
}
