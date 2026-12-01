import { DatePipe } from '@angular/common';
import { Component, ElementRef, afterRenderEffect, input, output, signal, viewChild } from '@angular/core';
import { ChatMessage, Profile } from '../social.models';
import { ProfileAvatar } from '../profile-avatar';
import { REACTION_EMOJIS } from './chat-ui.constants';

@Component({
  selector: 'app-chat-message',
  imports: [DatePipe, ProfileAvatar],
  host: {
    class: 'message-row',
    '[class.mine]': 'mine()',
    '[class.continued]': '!firstInRun()',
    '[class.audio-message]': '!!message().audioUrl',
  },
  templateUrl: './chat-message.component.html',
  styleUrl: './chat-message.component.scss',
})
export class ChatMessageComponent {
  readonly reactionEmojis = REACTION_EMOJIS;
  readonly message = input.required<ChatMessage>();
  readonly currentUsername = input('');
  readonly sender = input<Profile | null>(null);
  readonly senderDisplayName = input.required<string>();
  readonly group = input(false);
  readonly mine = input(false);
  readonly firstInRun = input(false);
  readonly lastInRun = input(false);
  readonly expanded = input(false);
  readonly showActions = input(false);
  readonly statusLabel = input('');
  readonly currentUserReacted = input(false);
  readonly reactionPending = input(false);
  readonly pickerOpen = input(false);
  readonly replyAuthor = input('');
  readonly replyDisabled = input(false);
  readonly swipeOffset = signal(0);
  readonly swiping = signal(false);
  readonly swipeReady = signal(false);
  private readonly scratchCanvas = viewChild<ElementRef<HTMLCanvasElement>>('scratchCanvas');
  private scratchPoints: ScratchPoint[] = [];
  private scratchPointerActive = false;
  private lastScratchEmission = 0;
  private swipe: { pointerId: number; x: number; y: number; active: boolean } | null = null;
  private suppressSwipeClick = false;

  readonly profileOpened = output<Profile>();
  readonly metaToggled = output<Event>();
  readonly contentLoaded = output<void>();
  readonly pickerToggled = output<void>();
  readonly pickerClosed = output<void>();
  readonly reactionToggled = output<string>();
  readonly scratchUpdated = output<string>();
  readonly replyRequested = output<void>();

  constructor() {
    afterRenderEffect(() => {
      const message = this.message();
      const canvas = this.scratchCanvas()?.nativeElement;
      if (!canvas || !message.scratchCovered) {
        return;
      }
      this.loadScratchPoints(message.scratchPath);
      this.renderScratch(canvas);
    });
  }

  onBubblePointerDown(event: PointerEvent): void {
    this.suppressSwipeClick = false;
    if (this.replyDisabled() || !event.isPrimary || event.pointerType !== 'touch'
        || (event.target instanceof Element && event.target.closest('audio, canvas, button, a, input'))) {
      return;
    }
    this.swipe = { pointerId: event.pointerId, x: event.clientX, y: event.clientY, active: false };
  }

  onBubblePointerMove(event: PointerEvent): void {
    const swipe = this.swipe;
    if (!swipe || swipe.pointerId !== event.pointerId) return;
    if (this.replyDisabled()) {
      this.resetSwipe();
      return;
    }
    const dx = event.clientX - swipe.x;
    const dy = event.clientY - swipe.y;
    const distance = this.mine() ? -dx : dx;
    if (!swipe.active) {
      if (Math.abs(dy) > 10 && Math.abs(dy) >= Math.abs(dx)) {
        this.resetSwipe();
        return;
      }
      if (distance < -10) {
        this.resetSwipe();
        return;
      }
      if (distance < 10 || distance <= Math.abs(dy)) return;
      swipe.active = true;
      this.swiping.set(true);
    }
    const offset = Math.min(72, Math.max(0, distance));
    this.swipeOffset.set(this.mine() ? -offset : offset);
    this.swipeReady.set(offset >= 44);
  }

  onBubblePointerUp(event: PointerEvent): void {
    const swipe = this.swipe;
    if (!swipe || swipe.pointerId !== event.pointerId) return;
    const shouldReply = swipe.active && this.swipeReady() && !this.replyDisabled();
    this.suppressSwipeClick = swipe.active;
    this.resetSwipe();
    if (shouldReply) this.replyRequested.emit();
  }

  onBubblePointerCancel(event: PointerEvent): void {
    if (this.swipe?.pointerId === event.pointerId) this.resetSwipe();
  }

  onBubbleClick(event: MouseEvent): void {
    if (this.suppressSwipeClick && event.detail !== 0) {
      this.suppressSwipeClick = false;
      event.preventDefault();
      return;
    }
    this.metaToggled.emit(event);
  }

  private resetSwipe(): void {
    this.swipe = null;
    this.swiping.set(false);
    this.swipeReady.set(false);
    this.swipeOffset.set(0);
  }

  onScratchStart(event: PointerEvent): void {
    if (this.mine()) {
      return;
    }
    event.preventDefault();
    event.stopPropagation();
    this.scratchPointerActive = true;
    (event.currentTarget as HTMLCanvasElement).setPointerCapture(event.pointerId);
    this.addScratchPoint(event, true);
  }

  onScratchMove(event: PointerEvent): void {
    if (this.mine() || !this.scratchPointerActive) {
      return;
    }
    event.preventDefault();
    event.stopPropagation();
    this.addScratchPoint(event, false);
  }

  onScratchEnd(event: PointerEvent): void {
    if (!this.scratchPointerActive) {
      return;
    }
    this.scratchPointerActive = false;
    event.preventDefault();
    event.stopPropagation();
    this.emitScratch(true);
  }

  onMessageImageLoaded(): void {
    this.contentLoaded.emit();
    const canvas = this.scratchCanvas()?.nativeElement;
    if (canvas) {
      this.renderScratch(canvas);
    }
  }

  private addScratchPoint(event: PointerEvent, startsStroke: boolean): void {
    if (this.scratchPoints.length >= 1000) {
      return;
    }
    const canvas = event.currentTarget as HTMLCanvasElement;
    const bounds = canvas.getBoundingClientRect();
    if (!bounds.width || !bounds.height) {
      return;
    }
    this.scratchPoints.push({
      x: Math.max(0, Math.min(100, ((event.clientX - bounds.left) / bounds.width) * 100)),
      y: Math.max(0, Math.min(100, ((event.clientY - bounds.top) / bounds.height) * 100)),
      break: startsStroke,
    });
    this.renderScratch(canvas);
    this.emitScratch(false);
  }

  private emitScratch(force: boolean): void {
    const now = Date.now();
    if (!force && now - this.lastScratchEmission < 120) {
      return;
    }
    this.lastScratchEmission = now;
    this.scratchUpdated.emit(JSON.stringify(this.scratchPoints));
  }

  private loadScratchPoints(path: string | null | undefined): void {
    if (!path) {
      if (this.scratchPoints.length === 0) {
        return;
      }
      this.scratchPoints = [];
      return;
    }
    try {
      const parsed: unknown = JSON.parse(path);
      if (Array.isArray(parsed) && parsed.every(isScratchPoint)) {
        this.scratchPoints = parsed;
      }
    } catch {
      this.scratchPoints = [];
    }
  }

  private renderScratch(canvas: HTMLCanvasElement): void {
    const width = canvas.clientWidth;
    const height = canvas.clientHeight;
    if (!width || !height) {
      return;
    }
    const ratio = Math.max(1, this.documentPixelRatio());
    canvas.width = Math.round(width * ratio);
    canvas.height = Math.round(height * ratio);
    const context = canvas.getContext('2d');
    if (!context) {
      return;
    }
    context.scale(ratio, ratio);
    context.globalCompositeOperation = 'source-over';
    context.fillStyle = '#8c32e8';
    context.fillRect(0, 0, width, height);
    context.globalCompositeOperation = 'destination-out';
    context.lineCap = 'round';
    context.lineJoin = 'round';
    context.lineWidth = 28;
    this.scratchPoints.forEach((point, index) => {
      const x = (point.x / 100) * width;
      const y = (point.y / 100) * height;
      if (index === 0 || point.break) {
        context.beginPath();
        context.moveTo(x, y);
      } else {
        context.lineTo(x, y);
        context.stroke();
        context.beginPath();
        context.moveTo(x, y);
      }
    });
  }

  private documentPixelRatio(): number {
    return typeof window === 'undefined' ? 1 : window.devicePixelRatio;
  }
}

interface ScratchPoint {
  x: number;
  y: number;
  break?: boolean;
}

function isScratchPoint(value: unknown): value is ScratchPoint {
  if (!value || typeof value !== 'object') {
    return false;
  }
  const point = value as Record<string, unknown>;
  return typeof point['x'] === 'number' && typeof point['y'] === 'number';
}
