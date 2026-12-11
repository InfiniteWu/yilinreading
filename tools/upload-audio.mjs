#!/usr/bin/env node
// 把 content/ 产物上传到 R2（音频 + 书单/元数据）。
//
// 对象键：
//   books/<bookId>/audio/<path>          音频（audio/mp4，长期缓存）
//   books/manifest.json                  书单（application/json，短缓存）
//   books/<bookId>/content.json          课文/生词
//   books/<bookId>/phonemes.json         音素表
//   books/<bookId>/audio-manifest.json   逐文件校验清单
//
// 用法：
//   node tools/upload-audio.mjs --dry-run        # 只列出要传的键
//   node tools/upload-audio.mjs --meta          # 只传书单与元数据（4 个文件）
//   node tools/upload-audio.mjs                 # 传音频（已存在则跳过）
//   node tools/upload-audio.mjs --force         # 强制重传
//   node tools/upload-audio.mjs --book 7a --limit 10
//
// 认证优先级：环境变量 CLOUDFLARE_API_TOKEN → wrangler 保存的 OAuth token。
// 可选环境变量：CLOUDFLARE_ACCOUNT_ID、R2_BUCKET、UPLOAD_CONCURRENCY、
//               XDG_CONFIG_HOME（wrangler 配置被重定向时）。

import { readFile } from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { pathToFileURL } from "node:url";
import { loadConfig, resolveFromRoot } from "./export-content.mjs";

const AUDIO_CONTENT_TYPE = "audio/mp4";
const AUDIO_CACHE_CONTROL = "public, max-age=31536000, immutable";
const META_CONTENT_TYPE = "application/json; charset=utf-8";
// 元数据会被 App 定期刷新，边缘缓存短一些，改内容后几分钟内生效。
const META_CACHE_CONTROL = "public, max-age=300";

function argValue(name) {
  const index = process.argv.indexOf(name);
  return index >= 0 ? process.argv[index + 1] : null;
}

async function readWranglerToken() {
  const xdg = process.env.XDG_CONFIG_HOME || path.join(os.homedir(), ".config");
  const file = path.join(xdg, ".wrangler", "config", "default.toml");
  const text = await readFile(file, "utf8");
  const match = text.match(/oauth_token\s*=\s*"([^"]+)"/);
  if (!match) throw new Error(`找不到 wrangler OAuth token：${file}`);
  return match[1];
}

function objectUrl(accountId, bucket, key) {
  const encoded = key.split("/").map(encodeURIComponent).join("/");
  return `https://api.cloudflare.com/client/v4/accounts/${accountId}/r2/buckets/${bucket}/objects/${encoded}`;
}

async function main() {
  const dryRun = process.argv.includes("--dry-run");
  const force = process.argv.includes("--force");
  const metaOnly = process.argv.includes("--meta");
  const bookFilter = argValue("--book");
  const limit = argValue("--limit") ? Number(argValue("--limit")) : Infinity;

  const config = await loadConfig();
  const accountId = process.env.CLOUDFLARE_ACCOUNT_ID || config.r2?.accountId;
  const bucket = process.env.R2_BUCKET || config.r2?.bucket;
  if (!accountId || !bucket) throw new Error("缺少 R2 accountId / bucket 配置");

  const books = bookFilter ? config.books.filter((book) => book.id === bookFilter) : config.books;
  if (books.length === 0) throw new Error(`没有匹配的书: ${bookFilter}`);

  const contentDir = resolveFromRoot(config.outputDir ?? "content");
  const jobs = [];

  if (metaOnly) {
    jobs.push({
      key: "books/manifest.json",
      full: path.join(contentDir, "manifest.json"),
      contentType: META_CONTENT_TYPE,
      cacheControl: META_CACHE_CONTROL,
    });
    for (const book of books) {
      for (const name of ["content.json", "phonemes.json", "audio-manifest.json"]) {
        jobs.push({
          key: `books/${book.id}/${name}`,
          full: path.join(contentDir, book.id, name),
          contentType: META_CONTENT_TYPE,
          cacheControl: META_CACHE_CONTROL,
        });
      }
    }
  } else {
    for (const book of books) {
      const manifestPath = path.join(contentDir, book.id, "audio-manifest.json");
      const manifest = JSON.parse(await readFile(manifestPath, "utf8"));
      for (const file of manifest.files) {
        jobs.push({
          key: `books/${book.id}/audio/${file.path}`,
          full: path.join(resolveFromRoot(book.audioDir ?? config.audioDir ?? "audio"), file.path),
          contentType: AUDIO_CONTENT_TYPE,
          cacheControl: AUDIO_CACHE_CONTROL,
        });
      }
    }
  }

  const selected = jobs.slice(0, limit);

  if (dryRun) {
    console.log(`would upload ${selected.length} object(s) to r2://${bucket}`);
    for (const job of selected.slice(0, 20)) console.log(`  ${job.key}`);
    if (selected.length > 20) console.log(`  ... 其余 ${selected.length - 20} 个`);
    return;
  }

  const token = process.env.CLOUDFLARE_API_TOKEN || (await readWranglerToken());
  const authHeaders = { Authorization: `Bearer ${token}` };
  const concurrency = Number(process.env.UPLOAD_CONCURRENCY || 24);

  let next = 0;
  let done = 0;
  let skipped = 0;
  const failures = [];

  async function upload(job) {
    const url = objectUrl(accountId, bucket, job.key);

    if (!force) {
      const head = await fetch(url, { method: "HEAD", headers: authHeaders });
      if (head.ok) {
        skipped += 1;
        return;
      }
    }

    const body = await readFile(job.full);
    for (let attempt = 1; attempt <= 3; attempt += 1) {
      const response = await fetch(url, {
        method: "PUT",
        headers: {
          ...authHeaders,
          "Content-Type": job.contentType,
          "Cache-Control": job.cacheControl,
        },
        body,
      });
      if (response.ok) return;
      const text = (await response.text()).slice(0, 300);
      if (attempt === 3) throw new Error(`${job.key}: HTTP ${response.status} ${text}`);
      await new Promise((resolve) => setTimeout(resolve, 400 * attempt));
    }
  }

  async function worker() {
    while (true) {
      const index = next;
      next += 1;
      if (index >= selected.length) return;
      const job = selected[index];
      try {
        await upload(job);
      } catch (error) {
        failures.push(String(error));
      }
      done += 1;
      if (done % 50 === 0 || done === selected.length) {
        console.log(`  ${done}/${selected.length}（跳过 ${skipped}）`);
      }
    }
  }

  const started = Date.now();
  await Promise.all(
    Array.from({ length: Math.min(concurrency, selected.length) }, () => worker())
  );

  const seconds = ((Date.now() - started) / 1000).toFixed(1);
  console.log(`done in ${seconds}s：上传 ${done - skipped}，跳过 ${skipped}，失败 ${failures.length}`);
  for (const failure of failures.slice(0, 20)) console.error(`  ${failure}`);
  if (failures.length > 0) process.exitCode = 1;
}

const invokedDirectly =
  process.argv[1] && pathToFileURL(path.resolve(process.argv[1])).href === import.meta.url;
if (invokedDirectly) {
  main().catch((error) => {
    console.error(error.message);
    process.exitCode = 1;
  });
}
