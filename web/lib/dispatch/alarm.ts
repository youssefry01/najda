/** Console sounds, generated in the browser so there is no audio file to load or to fail. */
let context: AudioContext | null = null;

/** Browsers only allow sound after a click: call this from one. */
export function unlockAlarm() {
  context ??= new AudioContext();
  void context.resume();
}

function beep(at: number, frequency: number, seconds: number) {
  if (!context) return;
  const oscillator = context.createOscillator();
  const volume = context.createGain();
  oscillator.frequency.value = frequency;
  volume.gain.setValueAtTime(0.0001, at);
  volume.gain.exponentialRampToValueAtTime(0.25, at + 0.02);
  volume.gain.exponentialRampToValueAtTime(0.0001, at + seconds);
  oscillator.connect(volume).connect(context.destination);
  oscillator.start(at);
  oscillator.stop(at + seconds);
}

/** `new`: two soft rising tones. `overdue`: three sharp ones, for an incident that has waited too long. */
export function playAlarm(kind: "new" | "overdue") {
  if (!context || context.state !== "running") return;
  const now = context.currentTime;
  if (kind === "new") {
    beep(now, 660, 0.18);
    beep(now + 0.2, 880, 0.25);
  } else {
    [0, 0.25, 0.5].forEach((delay) => beep(now + delay, 1040, 0.18));
  }
}
