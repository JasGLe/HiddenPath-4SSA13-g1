import { checkImageFile, IMAGE_MAX_BYTES } from './experience-images';

function fakeFile(type: string, size: number): File {
  const file = new File(['x'], 'photo', { type });
  Object.defineProperty(file, 'size', { value: size });
  return file;
}

describe('checkImageFile', () => {
  it('accepts JPG, PNG and WebP up to 5 MB', () => {
    for (const type of ['image/jpeg', 'image/png', 'image/webp']) {
      expect(checkImageFile(fakeFile(type, IMAGE_MAX_BYTES))).toBeNull();
    }
  });

  it('rejects other formats with a clear message', () => {
    expect(checkImageFile(fakeFile('image/gif', 1000))).toContain('JPG, PNG or WebP');
    expect(checkImageFile(fakeFile('application/pdf', 1000))).toContain('JPG, PNG or WebP');
  });

  it('rejects photos larger than 5 MB', () => {
    expect(checkImageFile(fakeFile('image/jpeg', IMAGE_MAX_BYTES + 1))).toContain('Maximum size: 5 MB');
  });
});
