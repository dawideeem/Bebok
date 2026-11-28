import { Component, OnDestroy, input, signal } from '@angular/core';
import { ReactiveFormsModule } from '@angular/forms';
import type { App } from '../app';
import { Conversation } from '../social.models';

@Component({
  selector: 'app-group-settings-panel',
  imports: [ReactiveFormsModule],
  templateUrl: './group-settings-panel.component.html',
  styleUrl: './group-settings-panel.component.scss',
})
export class GroupSettingsPanelComponent implements OnDestroy {
  readonly app = input.required<App>();
  readonly conversation = input.required<Conversation>();
  readonly nicknameDrafts = signal<Record<number, string>>({});
  readonly selectedGroupPhoto = signal<File | null>(null);
  readonly groupPhotoPreviewUrl = signal<string | null>(null);

  nicknameValue(userId: number, fallback: string): string {
    return this.nicknameDrafts()[userId] ?? fallback;
  }

  updateNickname(userId: number, event: Event): void {
    this.nicknameDrafts.update((drafts) => ({
      ...drafts,
      [userId]: (event.target as HTMLInputElement).value,
    }));
  }

  proposeNickname(userId: number, fallback: string): void {
    this.app().proposeGroupChange('NICKNAME', this.nicknameValue(userId, fallback), userId);
  }

  selectGroupPhoto(event: Event): void {
    const input = event.target as HTMLInputElement;
    const image = input.files?.[0] ?? null;
    this.clearGroupPhotoPreview();
    this.selectedGroupPhoto.set(image);
    if (image) {
      this.groupPhotoPreviewUrl.set(URL.createObjectURL(image));
    }
  }

  proposeSelectedGroupPhoto(input: HTMLInputElement): void {
    const image = this.selectedGroupPhoto();
    if (image) {
      this.app().proposeGroupPhoto(image, () => {
        input.value = '';
        this.clearGroupPhotoSelection();
      });
    }
  }

  ngOnDestroy(): void {
    this.clearGroupPhotoPreview();
  }

  private clearGroupPhotoSelection(): void {
    this.selectedGroupPhoto.set(null);
    this.clearGroupPhotoPreview();
  }

  private clearGroupPhotoPreview(): void {
    const previewUrl = this.groupPhotoPreviewUrl();
    if (previewUrl) {
      URL.revokeObjectURL(previewUrl);
    }
    this.groupPhotoPreviewUrl.set(null);
  }
}
