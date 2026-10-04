// Free/Premium business policy (mirrors MediaAccessPolicy.java). Config-driven.
import { CONFIG } from '../config.js';

export const AccessLevel = { FREE: 'FREE', PREMIUM: 'PREMIUM' };

export function maxAllowedHeight(level) {
  return level === AccessLevel.PREMIUM ? Number.MAX_SAFE_INTEGER : CONFIG.freeMaxHeight;
}
export function isAllowed(height, level) { return height <= maxAllowedHeight(level); }
export function isPremiumLocked(height, level) { return !isAllowed(height, level); }
