const SIDE = 192;

/** Fits a picture into a small square, so the logo can be saved with the partner and needs no file storage. */
export async function toLogo(file: File): Promise<string> {
  const picture = await createImageBitmap(file);
  const scale = Math.min(1, SIDE / Math.max(picture.width, picture.height));
  const canvas = document.createElement("canvas");
  canvas.width = Math.max(1, Math.round(picture.width * scale));
  canvas.height = Math.max(1, Math.round(picture.height * scale));
  canvas.getContext("2d")!.drawImage(picture, 0, 0, canvas.width, canvas.height);
  picture.close();
  // A browser that cannot write WebP falls back to PNG by itself; the server accepts both.
  return canvas.toDataURL("image/webp", 0.85);
}
