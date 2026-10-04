// FFmpeg processing (mirrors FFmpegProcessor.java). Prefers stream copy; transcodes only when needed.
import { CONFIG } from '../config.js';
import { run } from '../util/safeProcess.js';

async function ffmpeg(args) {
  const res = await run([CONFIG.ffmpegBinary, ...args], CONFIG.storageDir, CONFIG.processTimeoutMs);
  return res.exitCode === 0;
}

export async function mergeStreams(videoFile, audioFile, outputFile) {
  return ffmpeg(['-y', '-i', videoFile, '-i', audioFile, '-map', '0:v:0', '-map', '1:a:0', '-c', 'copy', outputFile]);
}

export async function extractAudioToMp3(sourceFile, outputFile) {
  return ffmpeg(['-y', '-i', sourceFile, '-vn', '-acodec', 'libmp3lame', '-q:a', '2', outputFile]);
}

export async function convertToFile(inputFile, targetContainer, outputFile) {
  // Fast path: stream-copy remux.
  if (await ffmpeg(['-y', '-i', inputFile, '-c', 'copy', outputFile])) return true;
  // Fallback: targeted transcode.
  return ffmpeg(['-y', '-i', inputFile, '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '23', '-c:a', 'aac', '-b:a', '192k', outputFile]);
}
