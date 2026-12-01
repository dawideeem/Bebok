import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  AppNotification,
  AdminUser,
  ChatMessage,
  Conversation,
  FriendRequest,
  FollowStatus,
  MessageHistoryPage,
  MessageSearchPage,
  MessageReaction,
  PostComment,
  PostCommentPage,
  PostFeedPage,
  PostLiker,
  PresenceStatus,
  Profile,
  SocialPost,
  GroupChangeProposal,
  GroupCardStatus,
  CommunityEvent,
  EventAttendance,
  EventPost,
  EventPostPage,
} from './social.models';

@Injectable({ providedIn: 'root' })
export class SocialApiService {
  private readonly http = inject(HttpClient);

  getEvents(): Observable<CommunityEvent[]> {
    return this.http.get<CommunityEvent[]>('/api/events');
  }

  getEvent(id: number): Observable<CommunityEvent> {
    return this.http.get<CommunityEvent>(`/api/events/${id}`);
  }

  createEvent(data: { title: string; description: string; location: string; startsAt: string;
    inviteeIds: number[] }): Observable<CommunityEvent> {
    return this.http.post<CommunityEvent>('/api/events', data);
  }

  inviteToEvent(id: number, inviteeIds: number[]): Observable<CommunityEvent> {
    return this.http.post<CommunityEvent>(`/api/events/${id}/invitations`, { inviteeIds });
  }

  respondToEvent(id: number, status: Exclude<EventAttendance, 'PENDING'>): Observable<CommunityEvent> {
    return this.http.put<CommunityEvent>(`/api/events/${id}/response`, { status });
  }

  uploadEventCover(id: number, image: File): Observable<CommunityEvent> {
    const form = new FormData();
    form.set('image', image);
    return this.http.put<CommunityEvent>(`/api/events/${id}/cover`, form);
  }

  getEventPosts(id: number, beforeId?: number): Observable<EventPostPage> {
    return this.http.get<EventPostPage>(`/api/events/${id}/posts`, {
      params: beforeId === undefined ? {} : { beforeId },
    });
  }

  createEventPost(id: number, content: string, image: File | null): Observable<EventPost> {
    return this.http.post<EventPost>(`/api/events/${id}/posts`, this.postForm(content, image));
  }

  deleteEventPost(id: number, postId: number): Observable<void> {
    return this.http.delete<void>(`/api/events/${id}/posts/${postId}`);
  }

  deleteEvent(id: number): Observable<void> {
    return this.http.delete<void>(`/api/events/${id}`);
  }

  getGroupCards(conversationId: number): Observable<GroupCardStatus[]> {
    return this.http.get<GroupCardStatus[]>(`/api/chats/${conversationId}/cards`);
  }

  getProfile(): Observable<Profile> {
    return this.http.get<Profile>('/api/profile');
  }

  getPosts(): Observable<SocialPost[]> {
    return this.http.get<SocialPost[]>('/api/posts');
  }

  getPost(postId: number): Observable<SocialPost> {
    return this.http.get<SocialPost>(`/api/posts/${postId}`);
  }

  getPostFeedPage(
    search = '',
    beforeCreatedAt?: string,
    beforeId?: number,
  ): Observable<PostFeedPage> {
    const params: Record<string, string | number> = { search };
    if (beforeCreatedAt !== undefined && beforeId !== undefined) {
      params['beforeCreatedAt'] = beforeCreatedAt;
      params['beforeId'] = beforeId;
    }
    return this.http.get<PostFeedPage>('/api/posts/feed', { params });
  }

  getPostsForUser(userId: number): Observable<SocialPost[]> {
    return this.http.get<SocialPost[]>(`/api/posts/users/${userId}`);
  }

  getUserProfile(username: string): Observable<Profile> {
    return this.http.get<Profile>(`/api/users/${encodeURIComponent(username)}`);
  }

  getFollowStatus(userId: number): Observable<FollowStatus> {
    return this.http.get<FollowStatus>(`/api/users/${userId}/follow`);
  }

  setProfileFollowed(userId: number, following: boolean): Observable<FollowStatus> {
    const url = `/api/users/${userId}/follow`;
    return following
      ? this.http.put<FollowStatus>(url, {})
      : this.http.delete<FollowStatus>(url);
  }

  setPostLiked(postId: number, liked: boolean): Observable<SocialPost> {
    return liked
      ? this.http.put<SocialPost>(`/api/posts/${postId}/like`, {})
      : this.http.delete<SocialPost>(`/api/posts/${postId}/like`);
  }

  getPostLikers(postId: number): Observable<PostLiker[]> {
    return this.http.get<PostLiker[]>(`/api/posts/${postId}/likes`);
  }

  getPostComments(postId: number, beforeCommentId?: number): Observable<PostCommentPage> {
    return this.http.get<PostCommentPage>(`/api/posts/${postId}/comments`, {
      params: beforeCommentId === undefined ? {} : { beforeCommentId },
    });
  }

  addPostComment(postId: number, content: string): Observable<PostComment> {
    return this.http.post<PostComment>(`/api/posts/${postId}/comments`, { content });
  }

  setPostCommentLiked(postId: number, commentId: number, liked: boolean): Observable<PostComment> {
    const url = `/api/posts/${postId}/comments/${commentId}/like`;
    return liked ? this.http.put<PostComment>(url, {}) : this.http.delete<PostComment>(url);
  }

  getAdminUsers(): Observable<AdminUser[]> {
    return this.http.get<AdminUser[]>('/api/admin/users');
  }

  getAdminPosts(): Observable<SocialPost[]> {
    return this.http.get<SocialPost[]>('/api/admin/posts');
  }

  deleteAdminUser(userId: number): Observable<void> {
    return this.http.delete<void>(`/api/admin/users/${userId}`);
  }

  resetAdminUserPassword(userId: number, currentPassword: string, newPassword: string): Observable<void> {
    return this.http.put<void>(`/api/admin/users/${userId}/password`, {
      currentPassword,
      newPassword,
    });
  }

  deleteAdminPost(postId: number): Observable<void> {
    return this.http.delete<void>(`/api/admin/posts/${postId}`);
  }

  createPost(content: string, image: File | null): Observable<SocialPost> {
    const form = this.postForm(content, image);
    return this.http.post<SocialPost>('/api/posts', form);
  }

  updatePost(
    postId: number,
    content: string,
    image: File | null,
    removeImage: boolean,
  ): Observable<SocialPost> {
    const form = this.postForm(content, image);
    form.set('removeImage', String(removeImage));
    return this.http.put<SocialPost>(`/api/posts/${postId}`, form);
  }

  deletePost(postId: number): Observable<void> {
    return this.http.delete<void>(`/api/posts/${postId}`);
  }

  updateProfile(displayName: string, bio: string): Observable<Profile> {
    return this.http.put<Profile>('/api/profile', { displayName, bio });
  }

  updateStatus(availability: PresenceStatus, customStatus: string): Observable<Profile> {
    return this.http.patch<Profile>('/api/profile/status', { availability, customStatus });
  }

  uploadPhoto(photo: File): Observable<Profile> {
    const form = new FormData();
    form.set('photo', photo);
    return this.http.put<Profile>('/api/profile/photo', form);
  }

  searchUsers(query: string): Observable<Profile[]> {
    return this.http.get<Profile[]>('/api/users', { params: { q: query } });
  }

  getSuggestions(): Observable<Profile[]> {
    return this.http.get<Profile[]>('/api/users/suggestions');
  }

  invite(username: string): Observable<FriendRequest> {
    return this.http.post<FriendRequest>(
      `/api/friend-requests/${encodeURIComponent(username)}`,
      {},
    );
  }

  getFriends(): Observable<Profile[]> {
    return this.http.get<Profile[]>('/api/friends');
  }

  getRequests(): Observable<FriendRequest[]> {
    return this.http.get<FriendRequest[]>('/api/friend-requests');
  }

  getNotifications(): Observable<AppNotification[]> {
    return this.http.get<AppNotification[]>('/api/notifications');
  }

  markNotificationRead(id: number): Observable<AppNotification> {
    return this.http.post<AppNotification>(`/api/notifications/${id}/read`, {});
  }

  clearNotifications(): Observable<void> {
    return this.http.delete<void>('/api/notifications');
  }

  respondToRequest(id: number, accept: boolean): Observable<FriendRequest> {
    const action = accept ? 'accept' : 'decline';
    return this.http.post<FriendRequest>(`/api/friend-requests/${id}/${action}`, {});
  }

  getConversations(): Observable<Conversation[]> {
    return this.http.get<Conversation[]>('/api/chats');
  }

  openConversation(username: string): Observable<Conversation> {
    return this.http.post<Conversation>(`/api/chats/${encodeURIComponent(username)}`, {});
  }

  createGroup(name: string, memberIds: number[], crownTitle?: string): Observable<Conversation> {
    return this.http.post<Conversation>('/api/chats/groups', { name, memberIds, crownTitle });
  }

  getMessages(conversationId: number, beforeMessageId?: number): Observable<MessageHistoryPage> {
    const url = `/api/chats/${conversationId}/messages`;
    return beforeMessageId === undefined
      ? this.http.get<MessageHistoryPage>(url)
      : this.http.get<MessageHistoryPage>(url, { params: { beforeMessageId } });
  }

  searchMessages(
    conversationId: number, search: string, photosOnly: boolean, beforeMessageId?: number,
  ): Observable<MessageSearchPage> {
    const params: Record<string, string | number | boolean> = { search, photosOnly };
    if (beforeMessageId !== undefined) params['beforeMessageId'] = beforeMessageId;
    return this.http.get<MessageSearchPage>(`/api/chats/${conversationId}/messages/search`, { params });
  }

  sendChatImage(
    conversationId: number,
    image: File,
    content: string,
    options: { scratchCovered?: boolean; anonymous?: boolean; replyToId?: number } = {},
  ): Observable<ChatMessage> {
    const form = new FormData();
    form.set('image', image);
    form.set('content', content);
    if (options.scratchCovered) {
      form.set('scratchCovered', 'true');
    }
    if (options.anonymous) {
      form.set('anonymous', 'true');
    }
    if (options.replyToId !== undefined) {
      form.set('replyToId', String(options.replyToId));
    }
    return this.http.post<ChatMessage>(`/api/chats/${conversationId}/messages/image`, form);
  }

  sendChatAudio(conversationId: number, audio: File, replyToId?: number): Observable<ChatMessage> {
    const form = new FormData();
    form.set('audio', audio);
    if (replyToId !== undefined) {
      form.set('replyToId', String(replyToId));
    }
    return this.http.post<ChatMessage>(`/api/chats/${conversationId}/messages/audio`, form);
  }

  markMessagesDisplayed(conversationId: number): Observable<ChatMessage[]> {
    return this.http.post<ChatMessage[]>(`/api/chats/${conversationId}/read`, {});
  }

  toggleMessageReaction(
    conversationId: number,
    messageId: number,
    emoji: MessageReaction['emoji'],
  ): Observable<ChatMessage> {
    return this.http.post<ChatMessage>(
      `/api/chats/${conversationId}/messages/${messageId}/reactions`,
      { emoji },
    );
  }

  getGroupChangeProposals(conversationId: number): Observable<GroupChangeProposal[]> {
    return this.http.get<GroupChangeProposal[]>(
      `/api/chats/${conversationId}/settings/proposals`,
    );
  }

  proposeGroupChange(
    conversationId: number,
    type: GroupChangeProposal['type'],
    value: string,
    targetUserId?: number,
  ): Observable<GroupChangeProposal> {
    return this.http.post<GroupChangeProposal>(
      `/api/chats/${conversationId}/settings/proposals`,
      { type, value, targetUserId },
    );
  }

  proposeGroupPhoto(conversationId: number, image: File): Observable<GroupChangeProposal> {
    const form = new FormData();
    form.set('image', image);
    return this.http.post<GroupChangeProposal>(
      `/api/chats/${conversationId}/settings/proposals/photo`,
      form,
    );
  }

  voteGroupChange(
    conversationId: number,
    proposalId: number,
    approved: boolean,
  ): Observable<GroupChangeProposal> {
    return this.http.post<GroupChangeProposal>(
      `/api/chats/${conversationId}/settings/proposals/${proposalId}/vote`,
      { approved },
    );
  }

  private postForm(content: string, image: File | null): FormData {
    const form = new FormData();
    form.set('content', content);
    if (image) {
      form.set('image', image);
    }
    return form;
  }
}
