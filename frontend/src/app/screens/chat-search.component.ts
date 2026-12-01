import { DatePipe } from '@angular/common';
import { Component, DestroyRef, effect, inject, input, output, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import type { App } from '../app';
import { SocialApiService } from '../social-api.service';
import { MessageSearchResult } from '../social.models';

@Component({
  selector: 'app-chat-search',
  imports: [DatePipe, ReactiveFormsModule],
  templateUrl: './chat-search.component.html',
  styleUrl: './chat-search.component.scss',
})
export class ChatSearchComponent {
  readonly app = input.required<App>();
  readonly conversationId = input.required<number>();
  readonly album = input(false);
  readonly closed = output<void>();
  readonly albumRequested = output<void>();
  readonly search = new FormControl('', { nonNullable: true });
  readonly photosOnly = new FormControl(false, { nonNullable: true });
  readonly results = signal<MessageSearchResult[]>([]);
  readonly loading = signal(false);
  readonly submitted = signal(false);
  readonly hasMore = signal(false);
  readonly error = signal('');
  private readonly api = inject(SocialApiService);
  private readonly destroyRef = inject(DestroyRef);
  private requestId = 0;
  private submittedSearch = '';
  private submittedPhotosOnly = false;

  constructor() {
    effect(() => {
      this.conversationId();
      const album = this.album();
      this.requestId++;
      this.search.reset();
      this.photosOnly.reset();
      this.results.set([]);
      this.loading.set(false);
      this.submitted.set(false);
      this.hasMore.set(false);
      this.error.set('');
      if (album) {
        this.submittedSearch = '';
        this.submittedPhotosOnly = true;
        this.submitted.set(true);
        untracked(() => this.load());
      }
    });
  }

  submit(): void {
    const search = this.search.value.trim();
    const photosOnly = this.photosOnly.value;
    if (!search && !photosOnly) {
      this.requestId++;
      this.results.set([]);
      this.loading.set(false);
      this.submitted.set(false);
      this.hasMore.set(false);
      this.error.set('Wpisz szukaną treść lub wybierz filtr zdjęć.');
      return;
    }
    this.submittedSearch = search;
    this.submittedPhotosOnly = photosOnly;
    this.results.set([]);
    this.hasMore.set(false);
    this.submitted.set(true);
    this.load();
  }

  loadMore(): void {
    if (!this.loading() && this.hasMore()) {
      this.load(this.results().at(-1)?.id);
    }
  }

  retry(): void {
    this.load(this.hasMore() && this.results().length ? this.results().at(-1)?.id : undefined);
  }

  refreshAlbum(): void {
    this.results.set([]);
    this.hasMore.set(false);
    this.load();
  }

  private load(beforeMessageId?: number): void {
    const conversationId = this.conversationId();
    const requestId = ++this.requestId;
    this.loading.set(true);
    this.error.set('');
    this.api.searchMessages(conversationId, this.submittedSearch, this.submittedPhotosOnly, beforeMessageId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (page) => {
          if (requestId !== this.requestId || conversationId !== this.conversationId()) return;
          this.results.update((results) => beforeMessageId === undefined ? page.messages : [...results, ...page.messages]);
          this.hasMore.set(page.hasMore);
          this.loading.set(false);
        },
        error: () => {
          if (requestId !== this.requestId || conversationId !== this.conversationId()) return;
          this.error.set(this.album()
            ? 'Nie udało się wczytać albumu. Spróbuj ponownie.'
            : 'Nie udało się wyszukać wiadomości. Spróbuj ponownie.');
          this.loading.set(false);
        },
      });
  }
}
