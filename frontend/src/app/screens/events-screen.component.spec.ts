import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { ImageCompressionService } from '../image-compression.service';
import { SocialApiService } from '../social-api.service';
import { CommunityEvent, Profile } from '../social.models';
import { EventsScreenComponent } from './events-screen.component';

describe('EventsScreenComponent', () => {
  const owner: Profile = {
    id: 1, username: 'owner', displayName: 'Organizator', bio: '', photoUrl: null,
    availability: 'AVAILABLE', customStatus: '', createdAt: '2026-01-01T00:00:00Z',
  };
  const friend = { ...owner, id: 2, username: 'friend', displayName: 'Znajomy' };
  const event: CommunityEvent = {
    id: 12, title: 'Wycieczka', description: '', location: 'Park',
    startsAt: '2030-01-01T12:00:00Z', coverUrl: null, organizer: owner, ownStatus: 'ORGANIZER',
    participants: [{ user: friend, status: 'PENDING' }],
  };
  let api: {
    getEvents: ReturnType<typeof vi.fn>;
    getEvent: ReturnType<typeof vi.fn>;
    createEvent: ReturnType<typeof vi.fn>;
    uploadEventCover: ReturnType<typeof vi.fn>;
    inviteToEvent: ReturnType<typeof vi.fn>;
    respondToEvent: ReturnType<typeof vi.fn>;
    getEventPosts: ReturnType<typeof vi.fn>;
    createEventPost: ReturnType<typeof vi.fn>;
  };
  let compress: ReturnType<typeof vi.fn>;

  beforeEach(async () => {
    api = {
      getEvents: vi.fn(() => of([])),
      getEvent: vi.fn(() => of(event)),
      createEvent: vi.fn(() => of(event)),
      uploadEventCover: vi.fn(() => of({ ...event, coverUrl: '/api/events/12/cover' })),
      inviteToEvent: vi.fn(() => of(event)),
      respondToEvent: vi.fn(() => of({ ...event, ownStatus: 'ACCEPTED' })),
      getEventPosts: vi.fn(() => of({ posts: [], hasMore: false })),
      createEventPost: vi.fn(() => of({
        id: 5, author: owner, content: 'Wspomnienia', imageUrl: '/api/events/12/posts/5/image',
        createdAt: '2030-01-01T12:00:00Z',
      })),
    };
    compress = vi.fn((file: File) => Promise.resolve(file));
    await TestBed.configureTestingModule({
      imports: [EventsScreenComponent],
      providers: [
        { provide: SocialApiService, useValue: api },
        { provide: ImageCompressionService, useValue: { compress } },
      ],
    }).compileComponents();
  });

  it('creates an event with selected friends and uploads its cover', async () => {
    const fixture = TestBed.createComponent(EventsScreenComponent);
    fixture.componentRef.setInput('currentUserId', 1);
    fixture.componentRef.setInput('friends', [friend]);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.startCreating();
    component.title = ' Wycieczka ';
    component.location = ' Park ';
    component.eventDate = new Date(2030, 0, 1);
    component.eventTime = new Date(2000, 0, 1, 12, 0);
    component.selectedFriends.set(new Set([2]));
    const image = new File(['image'], 'cover.png', { type: 'image/png' });
    component.coverFile.set(image);
    await component.create();
    fixture.detectChanges();
    expect(api.createEvent).toHaveBeenCalledWith(expect.objectContaining({
      title: 'Wycieczka', location: 'Park', inviteeIds: [2],
      startsAt: new Date(2030, 0, 1, 12, 0).toISOString(),
    }));
    expect(compress).toHaveBeenCalledWith(image);
    expect(api.uploadEventCover).toHaveBeenCalledWith(12, image);
    expect(fixture.nativeElement.textContent).toContain('Wydarzenie zostało utworzone');
    expect(fixture.nativeElement.querySelector('.cover')).not.toBeNull();
  });

  it('opens an invitation, changes attendance and publishes a photo', async () => {
    const pending = { ...event, ownStatus: 'PENDING' as const };
    api.getEvent.mockReturnValue(of(pending));
    const fixture = TestBed.createComponent(EventsScreenComponent);
    fixture.componentRef.setInput('currentUserId', 2);
    fixture.componentRef.setInput('initialEventId', 12);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Potwierdź udział');
    expect(api.getEventPosts).not.toHaveBeenCalled();
    const component = fixture.componentInstance;
    await component.respond('ACCEPTED');
    expect(api.getEventPosts).toHaveBeenCalledWith(12, undefined);
    const image = new File(['image'], 'photo.png', { type: 'image/png' });
    component.postContent = 'Wspomnienia';
    component.postFile.set(image);
    await component.publish();
    fixture.detectChanges();
    expect(api.createEventPost).toHaveBeenCalledWith(12, 'Wspomnienia', image);
    expect(fixture.nativeElement.textContent).toContain('Wspomnienia');
    expect(fixture.nativeElement.querySelector('.post-image')).not.toBeNull();
  });

  it('keeps the event accessible and reports a failed cover upload', async () => {
    api.uploadEventCover.mockReturnValue(throwError(() => new HttpErrorResponse({
      status: 400, error: { message: 'Błędne zdjęcie' },
    })));
    const fixture = TestBed.createComponent(EventsScreenComponent);
    fixture.componentRef.setInput('currentUserId', 1);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.title = 'Wycieczka';
    component.location = 'Park';
    component.eventDate = new Date(2030, 0, 1);
    component.eventTime = new Date(2000, 0, 1, 12, 0);
    component.coverFile.set(new File(['image'], 'cover.png', { type: 'image/png' }));
    await component.create();
    expect(component.selected()?.id).toBe(12);
    expect(component.error()).toContain('Wydarzenie utworzono, ale nie udało się dodać zdjęcia');
    expect(component.error()).toContain('Błędne zdjęcie');
  });

  it('shows and selects all available friends, with filtering and individual removal', async () => {
    const friends = Array.from({ length: 200 }, (_, index) => ({
      ...friend, id: index + 2, displayName: `Znajomy ${index}`, username: `friend_${index}`,
    }));
    friends[150] = { ...friends[150], displayName: 'Łukasz Żółty' };
    const fixture = TestBed.createComponent(EventsScreenComponent);
    fixture.componentRef.setInput('currentUserId', 1);
    fixture.componentRef.setInput('friends', friends);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.startCreating();
    fixture.detectChanges();
    expect(component.filteredFriends()).toHaveLength(200);
    component.friendQuery.set('lukasz zolty');
    expect(component.filteredFriends().map((item) => item.id)).toEqual([152]);
    component.selectFriend(152);
    expect(component.selectedProfiles().map((item) => item.id)).toEqual([152]);
    component.friendQuery.set('friend_0');
    component.selectFriend(2);
    component.removeFriend(152);
    expect([...component.selectedFriends()]).toEqual([2]);
    component.friendQuery.set('friend_0');
    (fixture.nativeElement.querySelector('.friend-picker-actions button') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(component.selectedFriends().size).toBe(200);
    expect(fixture.nativeElement.textContent).toContain('Wybrano: 200');
    component.removeFriend(152);
    expect(component.selectedFriends().size).toBe(199);
    component.title = 'Spotkanie';
    component.location = 'Park';
    component.eventDate = new Date(2030, 0, 1);
    component.eventTime = new Date(2000, 0, 1, 12, 0);
    await component.create();
    expect(api.createEvent.mock.calls[0][0].inviteeIds).toHaveLength(199);
    expect(api.createEvent.mock.calls[0][0].inviteeIds).not.toContain(152);
  });

  it('selects only friends not already invited to an existing event', async () => {
    const friends = Array.from({ length: 200 }, (_, index) => ({
      ...friend, id: index + 2, displayName: `Znajomy ${index}`, username: `friend_${index}`,
    }));
    const fixture = TestBed.createComponent(EventsScreenComponent);
    fixture.componentRef.setInput('currentUserId', 1);
    fixture.componentRef.setInput('friends', friends);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.selected.set({ ...event, participants: [{ user: friends[10], status: 'PENDING' }] });
    component.selectFriend(friends[1].id);
    component.friendQuery.set('friend_10');
    expect(component.filteredFriends().some((item) => item.id === friends[10].id)).toBe(false);
    fixture.detectChanges();
    (fixture.nativeElement.querySelector('.friend-picker-actions button') as HTMLButtonElement).click();
    expect(component.selectedFriends().size).toBe(199);
    expect(component.selectedFriends().has(friends[1].id)).toBe(true);
    expect(component.selectedFriends().has(friends[10].id)).toBe(false);
    component.removeFriend(friends[5].id);
    await component.invite();
    expect(api.inviteToEvent.mock.calls[0][1]).toHaveLength(198);
    expect(api.inviteToEvent.mock.calls[0][1]).not.toContain(friends[10].id);
    expect(api.inviteToEvent.mock.calls[0][1]).not.toContain(friends[5].id);
  });

  it('does not submit without both a date and a time', async () => {
    const fixture = TestBed.createComponent(EventsScreenComponent);
    fixture.componentRef.setInput('currentUserId', 1);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.title = 'Spotkanie';
    component.location = 'Park';
    component.eventDate = new Date(2030, 0, 1);
    await component.create();
    expect(api.createEvent).not.toHaveBeenCalled();
    expect(component.error()).toContain('datę i godzinę');
  });
});
