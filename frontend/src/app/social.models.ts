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
  type: 'NEW_USER_JOINED' | 'FRIEND_REQUEST' | 'NEW_MESSAGE' | 'NEW_POST' | 'NEW_COMMENT';
  user: Profile;
  createdAt: string;
  read: boolean;
  friendRequestId: number | null;
  conversationId: number | null;
  messagePreview: string | null;
}

export interface FollowStatus {
  following: boolean;
}

export interface Conversation {
  id: number;
  group?: boolean;
  name?: string | null;
  friend: Profile | null;
  participants?: Profile[];
  lastMessage: string;
  updatedAt: string;
}

export interface ChatMessage {
  id: number;
  conversationId: number;
  senderUsername: string;
  content: string;
  sentAt: string;
  displayedAt: string | null;
  reactions: MessageReaction[];
  imageUrl: string | null;
  audioUrl: string | null;
  readBy: MessageReader[];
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
