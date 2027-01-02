const ID = /^[\w-]{11}$/;
const HOSTS = ["youtube.com", "www.youtube.com", "m.youtube.com", "youtube-nocookie.com", "www.youtube-nocookie.com"];

/** The video id in whatever an admin pastes: a watch, share, Shorts or embed link, or the id itself. */
export function youtubeIdOf(input: string): string | null {
  const text = input.trim();
  if (ID.test(text)) return text;
  let url: URL;
  try {
    url = new URL(text.includes("://") ? text : `https://${text}`);
  } catch {
    return null;
  }
  const [first, second] = url.pathname.split("/").filter(Boolean);
  const id = url.hostname === "youtu.be" ? first
    : !HOSTS.includes(url.hostname) ? null
    : ["shorts", "embed", "live"].includes(first) ? second
    : url.searchParams.get("v");
  return id && ID.test(id) ? id : null;
}

export const youtubeThumbnail = (id: string) => `https://i.ytimg.com/vi/${id}/hqdefault.jpg`;
/** The privacy-enhanced player: YouTube sets no cookie until the video is played. */
export const youtubePlayer = (id: string) => `https://www.youtube-nocookie.com/embed/${id}?autoplay=1&rel=0`;
