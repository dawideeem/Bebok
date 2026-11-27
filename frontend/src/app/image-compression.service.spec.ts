import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ImageCompressionService } from './image-compression.service';

describe('ImageCompressionService', () => {
  let context: CanvasRenderingContext2D;
  let bitmap: ImageBitmap;

  beforeEach(async () => {
    context = {
      imageSmoothingEnabled: false,
      imageSmoothingQuality: 'low',
      drawImage: vi.fn(),
      getImageData: vi.fn().mockReturnValue({ data: new Uint8ClampedArray([0, 0, 0, 255]) }),
    } as unknown as CanvasRenderingContext2D;
    bitmap = {
      width: 4000,
      height: 2000,
      close: vi.fn(),
    } as ImageBitmap;

    vi.stubGlobal('createImageBitmap', vi.fn().mockResolvedValue(bitmap));
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(context);

    await TestBed.configureTestingModule({
      providers: [ImageCompressionService],
    }).compileComponents();
  });

  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  it('resizes large JPEG photos and outputs a smaller upload file', async () => {
    const blob = new Blob([new Uint8Array(100 * 1024)], { type: 'image/jpeg' });
    const encode = vi
      .spyOn(HTMLCanvasElement.prototype, 'toBlob')
      .mockImplementation((callback) => callback(blob));
    const source = new File([new Uint8Array(6 * 1024 * 1024)], 'camera.jpeg', {
      type: 'image/jpeg',
    });

    const result = await TestBed.inject(ImageCompressionService).compress(source);

    expect(result.name).toBe('camera.jpg');
    expect(result.type).toBe('image/jpeg');
    expect(result.size).toBeLessThan(source.size);
    expect(context.drawImage).toHaveBeenCalledWith(bitmap, 0, 0, 1600, 800);
    expect(encode).toHaveBeenCalledWith(expect.any(Function), 'image/jpeg', 0.82);
    expect(bitmap.close).toHaveBeenCalled();
  });

  it('preserves transparency when compressing PNG images', async () => {
    vi.mocked(context.getImageData).mockReturnValue({
      data: new Uint8ClampedArray([0, 0, 0, 0]),
    } as ImageData);
    const blob = new Blob([new Uint8Array(4)], { type: 'image/png' });
    const encode = vi
      .spyOn(HTMLCanvasElement.prototype, 'toBlob')
      .mockImplementation((callback) => callback(blob));
    const source = new File(['original png'], 'logo.png', { type: 'image/png' });

    const result = await TestBed.inject(ImageCompressionService).compress(source);

    expect(result.name).toBe('logo.png');
    expect(result.type).toBe('image/png');
    expect(encode).toHaveBeenCalledWith(expect.any(Function), 'image/png', undefined);
  });

  it('keeps opaque PNG graphics lossless', async () => {
    const blob = new Blob([new Uint8Array(100)], { type: 'image/png' });
    const encode = vi
      .spyOn(HTMLCanvasElement.prototype, 'toBlob')
      .mockImplementation((callback) => callback(blob));
    const source = new File([new Uint8Array(10 * 1024)], 'screenshot.png', {
      type: 'image/png',
    });

    const result = await TestBed.inject(ImageCompressionService).compress(source);

    expect(result.name).toBe('screenshot.png');
    expect(result.type).toBe('image/png');
    expect(encode).toHaveBeenCalledWith(expect.any(Function), 'image/png', undefined);
  });

  it('rejects compressed files that still exceed the server upload limit', async () => {
    const blob = new Blob([new Uint8Array(6 * 1024 * 1024)], { type: 'image/jpeg' });
    vi.spyOn(HTMLCanvasElement.prototype, 'toBlob').mockImplementation((callback) =>
      callback(blob),
    );
    const source = new File([new Uint8Array(7 * 1024 * 1024)], 'camera.jpg', {
      type: 'image/jpeg',
    });

    await expect(TestBed.inject(ImageCompressionService).compress(source)).rejects.toThrow(
      'Nie udało się zmniejszyć zdjęcia poniżej 5 MB.',
    );
    expect(bitmap.close).toHaveBeenCalled();
  });
});
