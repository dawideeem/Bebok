import { DatePipe, NgTemplateOutlet, registerLocaleData } from '@angular/common';
import localePl from '@angular/common/locales/pl';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, LOCALE_ID, OnChanges, OnInit, SimpleChanges, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MAT_DATE_LOCALE, provideNativeDateAdapter } from '@angular/material/core';
import { MatDatepickerIntl, MatDatepickerModule } from '@angular/material/datepicker';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatTimepickerModule } from '@angular/material/timepicker';
import { firstValueFrom } from 'rxjs';
import { ImageCompressionService } from '../image-compression.service';
import { SocialApiService } from '../social-api.service';
import { CommunityEvent, EventAttendance, EventPost, Profile } from '../social.models';

registerLocaleData(localePl);

@Component({
  selector: 'app-events-screen',
  imports: [DatePipe, NgTemplateOutlet, FormsModule, MatAutocompleteModule, MatButtonModule,
    MatCardModule, MatDatepickerModule, MatFormFieldModule, MatInputModule, MatTimepickerModule],
  providers: [
    provideNativeDateAdapter(),
    { provide: LOCALE_ID, useValue: 'pl-PL' },
    { provide: MAT_DATE_LOCALE, useValue: 'pl-PL' },
    { provide: MatDatepickerIntl, useFactory: () => Object.assign(new MatDatepickerIntl(), {
      calendarLabel: 'Kalendarz', openCalendarLabel: 'Otwórz kalendarz', closeCalendarLabel: 'Zamknij kalendarz',
      prevMonthLabel: 'Poprzedni miesiąc', nextMonthLabel: 'Następny miesiąc',
      prevYearLabel: 'Poprzedni rok', nextYearLabel: 'Następny rok',
      prevMultiYearLabel: 'Poprzednie lata', nextMultiYearLabel: 'Następne lata',
      switchToMonthViewLabel: 'Wybierz miesiąc', switchToMultiYearViewLabel: 'Wybierz rok',
    }) },
  ],
  templateUrl: './events-screen.component.html',
  styleUrl: './events-screen.component.scss',
})
export class EventsScreenComponent implements OnInit, OnChanges {
  readonly friends = input<Profile[]>([]);
  readonly currentUserId = input.required<number>();
  readonly initialEventId = input<number | null>(null);
  private readonly api = inject(SocialApiService);
  private readonly compression = inject(ImageCompressionService);
  readonly events = signal<CommunityEvent[]>([]);
  readonly selected = signal<CommunityEvent | null>(null);
  readonly posts = signal<EventPost[]>([]);
  readonly hasMore = signal(false);
  readonly loading = signal(false);
  readonly postsLoading = signal(false);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly message = signal('');
  readonly creating = signal(false);
  readonly selectedFriends = signal<Set<number>>(new Set());
  readonly friendQuery = signal('');
  readonly selectedProfiles = computed(() =>
    this.friends().filter((friend) => this.selectedFriends().has(friend.id)));
  readonly availableFriends = computed(() => {
    const invited = new Set(this.selected()?.participants.map((participant) => participant.user.id) ?? []);
    return this.friends().filter((friend) => !invited.has(friend.id));
  });
  readonly filteredFriends = computed(() => {
    const query = this.normalizeSearch(this.friendQuery());
    return this.availableFriends().filter((friend) =>
      !this.selectedFriends().has(friend.id) &&
      this.normalizeSearch(`${friend.displayName} ${friend.username}`).includes(query));
  });
  readonly coverFile = signal<File | null>(null);
  readonly postFile = signal<File | null>(null);
  readonly coverVersion = signal(0);
  title = '';
  description = '';
  location = '';
  eventDate: Date | null = null;
  eventTime: Date | null = null;
  postContent = '';
  private detailRequest = 0;

  ngOnInit(): void {
    void this.loadEvents();
  }

  ngOnChanges(changes: SimpleChanges): void {
    const id = this.initialEventId();
    if (changes['initialEventId'] && id !== null) {
      void this.openEvent(id);
    }
  }

  startCreating(): void {
    this.detailRequest++;
    this.creating.set(true);
    this.error.set('');
    this.message.set('');
  }

  async loadEvents(): Promise<void> {
    this.loading.set(true);
    try {
      this.events.set(await firstValueFrom(this.api.getEvents()));
    } catch (error) {
      this.showError(error);
    } finally {
      this.loading.set(false);
    }
  }

  async openEvent(id: number): Promise<void> {
    const request = ++this.detailRequest;
    this.error.set('');
    this.creating.set(false);
    this.selected.set(null);
    this.posts.set([]);
    this.postsLoading.set(false);
    this.selectedFriends.set(new Set());
    this.friendQuery.set('');
    this.coverFile.set(null);
    this.postFile.set(null);
    this.postContent = '';
    try {
      const event = await firstValueFrom(this.api.getEvent(id));
      if (request !== this.detailRequest) return;
      this.selected.set(event);
      if (this.canPost(event)) await this.loadPosts();
    } catch (error) {
      if (request === this.detailRequest) this.showError(error);
    }
  }

  back(): void {
    this.detailRequest++;
    this.selected.set(null);
    this.postsLoading.set(false);
    this.creating.set(false);
    this.selectedFriends.set(new Set());
    this.friendQuery.set('');
    this.coverFile.set(null);
    this.postFile.set(null);
    this.postContent = '';
    this.error.set('');
    this.message.set('');
    void this.loadEvents();
  }

  selectFriend(id: number): void {
    const selected = new Set(this.selectedFriends());
    selected.add(id);
    this.selectedFriends.set(selected);
    this.friendQuery.set('');
    this.error.set('');
  }

  selectAllFriends(): void {
    this.selectedFriends.set(new Set(this.availableFriends().map((friend) => friend.id)));
    this.error.set('');
  }

  clearFriends(): void {
    this.selectedFriends.set(new Set());
  }

  removeFriend(id: number): void {
    const selected = new Set(this.selectedFriends());
    selected.delete(id);
    this.selectedFriends.set(selected);
  }

  readonly friendOptionLabel = (): string => '';

  updateFriendQuery(event: Event): void {
    this.friendQuery.set((event.target as HTMLInputElement).value);
  }

  selectFile(event: Event, target: 'cover' | 'post'): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    (target === 'cover' ? this.coverFile : this.postFile).set(file);
    input.value = '';
  }

  async create(): Promise<void> {
    if (this.busy()) return;
    if (!this.title.trim() || !this.location.trim() || !this.eventDate || !this.eventTime ||
        Number.isNaN(this.eventDate.getTime()) || Number.isNaN(this.eventTime.getTime())) {
      this.error.set('Podaj nazwę, miejsce oraz datę i godzinę wydarzenia.');
      return;
    }
    const date = new Date(this.eventDate);
    const hours = this.eventTime.getHours();
    const minutes = this.eventTime.getMinutes();
    date.setHours(hours, minutes, 0, 0);
    if (date.getHours() !== hours || date.getMinutes() !== minutes) {
      this.error.set('Wybrana godzina nie istnieje w tym dniu z powodu zmiany czasu.');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    let created: CommunityEvent | null = null;
    try {
      const image = this.coverFile() ? await this.compression.compress(this.coverFile()!) : null;
      created = await firstValueFrom(this.api.createEvent({
        title: this.title.trim(), description: this.description.trim(), location: this.location.trim(),
        startsAt: date.toISOString(), inviteeIds: [...this.selectedFriends()],
      }));
      this.selected.set(created);
      this.creating.set(false);
      this.posts.set([]);
      this.hasMore.set(false);
      this.selectedFriends.set(new Set());
      this.friendQuery.set('');
      this.title = this.description = this.location = '';
      this.eventDate = this.eventTime = null;
      this.coverFile.set(null);
      if (image) {
        this.selected.set(await firstValueFrom(this.api.uploadEventCover(created.id, image)));
        this.coverVersion.update((version) => version + 1);
      }
      this.message.set('Wydarzenie zostało utworzone.');
    } catch (error) {
      this.showError(error, created ? 'Wydarzenie utworzono, ale nie udało się dodać zdjęcia. ' : '');
    } finally {
      this.busy.set(false);
    }
  }

  async invite(): Promise<void> {
    const event = this.selected();
    if (!event || !this.selectedFriends().size || this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    try {
      this.selected.set(await firstValueFrom(this.api.inviteToEvent(event.id, [...this.selectedFriends()])));
      this.selectedFriends.set(new Set());
      this.friendQuery.set('');
      this.message.set('Zaproszenia zostały wysłane.');
    } catch (error) {
      this.showError(error);
    } finally {
      this.busy.set(false);
    }
  }

  async respond(status: Exclude<EventAttendance, 'PENDING'>): Promise<void> {
    const event = this.selected();
    if (!event || this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    try {
      const updated = await firstValueFrom(this.api.respondToEvent(event.id, status));
      this.selected.set(updated);
      this.posts.set([]);
      this.hasMore.set(false);
      if (status === 'ACCEPTED') await this.loadPosts();
      this.message.set(status === 'ACCEPTED' ? 'Udział potwierdzony.' : 'Zaproszenie odrzucone.');
    } catch (error) {
      this.showError(error);
    } finally {
      this.busy.set(false);
    }
  }

  async uploadCover(): Promise<void> {
    const event = this.selected();
    const file = this.coverFile();
    if (!event || !file || this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    try {
      const image = await this.compression.compress(file);
      this.selected.set(await firstValueFrom(this.api.uploadEventCover(event.id, image)));
      this.coverFile.set(null);
      this.coverVersion.update((version) => version + 1);
      this.message.set('Zdjęcie wydarzenia zostało zapisane.');
    } catch (error) {
      this.showError(error);
    } finally {
      this.busy.set(false);
    }
  }

  async loadPosts(more = false): Promise<void> {
    const event = this.selected();
    if (!event || (more && this.postsLoading())) return;
    const request = this.detailRequest;
    const before = more ? this.posts().at(-1)?.id : undefined;
    this.postsLoading.set(true);
    try {
      const page = await firstValueFrom(this.api.getEventPosts(event.id, before));
      if (request !== this.detailRequest) return;
      this.posts.set(more ? [...this.posts(), ...page.posts] : page.posts);
      this.hasMore.set(page.hasMore);
    } catch (error) {
      if (request === this.detailRequest) this.showError(error);
    } finally {
      if (request === this.detailRequest) this.postsLoading.set(false);
    }
  }

  async publish(): Promise<void> {
    const event = this.selected();
    if (!event || this.busy() || (!this.postContent.trim() && !this.postFile())) return;
    this.busy.set(true);
    this.error.set('');
    try {
      const image = this.postFile() ? await this.compression.compress(this.postFile()!) : null;
      const post = await firstValueFrom(this.api.createEventPost(event.id, this.postContent.trim(), image));
      this.posts.update((posts) => [post, ...posts]);
      this.postContent = '';
      this.postFile.set(null);
      this.message.set('Wpis został opublikowany.');
    } catch (error) {
      this.showError(error);
    } finally {
      this.busy.set(false);
    }
  }

  async deletePost(post: EventPost): Promise<void> {
    const event = this.selected();
    if (!event || this.busy() || !window.confirm('Usunąć ten wpis?')) return;
    this.busy.set(true);
    try {
      await firstValueFrom(this.api.deleteEventPost(event.id, post.id));
      this.posts.update((posts) => posts.filter((item) => item.id !== post.id));
    } catch (error) {
      this.showError(error);
    } finally {
      this.busy.set(false);
    }
  }

  async deleteEvent(): Promise<void> {
    const event = this.selected();
    if (!event || this.busy() || !window.confirm('Usunąć wydarzenie wraz ze wszystkimi wpisami?')) return;
    this.busy.set(true);
    try {
      await firstValueFrom(this.api.deleteEvent(event.id));
      this.back();
      this.message.set('Wydarzenie zostało usunięte.');
    } catch (error) {
      this.showError(error);
    } finally {
      this.busy.set(false);
    }
  }

  canPost(event: CommunityEvent): boolean {
    return event.ownStatus === 'ORGANIZER' || event.ownStatus === 'ACCEPTED';
  }

  statusLabel(status: CommunityEvent['ownStatus']): string {
    switch (status) {
      case 'ORGANIZER': return 'Organizator';
      case 'PENDING': return 'Oczekuje na odpowiedź';
      case 'ACCEPTED': return 'Będę';
      case 'DECLINED': return 'Nie mogę';
    }
  }

  private showError(error: unknown, prefix = ''): void {
    const body: unknown = error instanceof HttpErrorResponse ? error.error : null;
    const detail = body && typeof body === 'object' && 'message' in body && typeof body.message === 'string'
      ? body.message : error instanceof Error && !(error instanceof HttpErrorResponse)
        ? error.message : 'Nie udało się wykonać operacji. Spróbuj ponownie.';
    this.error.set(prefix + detail);
  }

  private normalizeSearch(value: string): string {
    return value.trim().toLocaleLowerCase('pl').normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '').replace(/ł/g, 'l');
  }
}
