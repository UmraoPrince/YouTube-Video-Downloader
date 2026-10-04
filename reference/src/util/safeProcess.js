// Safe process execution (mirrors SafeProcessRunner.java). Args are an explicit array -
// never a shell string. Hard timeout enforced. Caller can kill the process tree.
import { spawn } from 'node:child_process';

export function run(args, workDir, timeoutMs) {
  return new Promise((resolve, reject) => {
    const p = spawn(args[0], args.slice(1), { cwd: workDir });
    let out = '', errbuf = '';
    const timer = setTimeout(() => { killTree(p); reject(new Error('PROCESS_TIMEOUT')); }, timeoutMs);
    p.stdout.on('data', d => { out += d; if (out.length > 8000) out = out.slice(-8000); });
    p.stderr.on('data', d => { errbuf += d; if (errbuf.length > 8000) errbuf = errbuf.slice(-8000); });
    p.on('error', e => { clearTimeout(timer); reject(e); });
    p.on('close', code => { clearTimeout(timer); resolve({ exitCode: code ?? -1, stdout: out, stderr: errbuf }); });
  });
}

export function startStreaming(args, workDir, onLine) {
  const p = spawn(args[0], args.slice(1), { cwd: workDir });
  let buf = '';
  p.stdout.on('data', d => {
    buf += d.toString();
    let idx;
    while ((idx = buf.indexOf('\n')) >= 0) {
      const line = buf.slice(0, idx); buf = buf.slice(idx + 1);
      try { onLine(true, line); } catch {}
    }
  });
  p.stderr.on('data', d => {
    buf += d.toString();
    let idx;
    while ((idx = buf.indexOf('\n')) >= 0) {
      const line = buf.slice(0, idx); buf = buf.slice(idx + 1);
      try { onLine(false, line); } catch {}
    }
  });
  return p;
}

export function killTree(p) {
  if (!p || p.killed) return;
  try {
    // Best-effort kill of the direct process; yt-dlp spawns no long-lived children for downloads.
    p.kill('SIGTERM');
    setTimeout(() => { if (p.exitCode == null) p.kill('SIGKILL'); }, 2000).unref?.();
  } catch {}
}
