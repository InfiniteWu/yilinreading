#!/usr/bin/env node
// 校验 R2 公共域名上的对象是否齐全（书单、content、音频）。
//
// 用法：
//   node tools/verify-r2.mjs
//   node tools/verify-r2.mjs --book 7a --limit 50
//   node tools/verify-r2.mjs --meta-only          # 只查 manifest/content/phonemes
//
// 依赖：content/ 已由 export-content.mjs 生成。

import { readFile } from "node:fs/promises";
import path from "node:path";
import { pathToFileURL } from "node:url";
import { loadConfig, resolveFromRoot } from "./export-content.mjs";

function argValue(name) {
  const index = process.argv.indexOf(name);
  return index >= 0 ? process.argv[index + 1] : null;
}

async function head(url) {
  const response = await fetch(url, { method: "HEAD", redirect: "follow" });
  return {
    url,
    status: response.status,
    length: Number(response.headers.get("content-length") || 0),
    cache: response.headers.get("cf-cache-status") || "-",
  };
}

function normalizeBase(base) {
  return String(base).replace(/\/+$/, "");
}

async function main() {
  const bookFilter = argValue("--book");
  const limit = argValue("--limit") ? Number(argValue("--limit")) : Infinity;
  const concurrency = Number(argValue("--concurrency") || 16);
  const metaOnly = process.argv.includes("--meta-only");

  const config = await loadConfig();
  const base = normalizeBase(config.audioBase);
  const manifestPath = path.join(resolveFromRoot(config.outputDir ?? "content"), "manifest.json");
  const manifest = JSON.parse(await readFile(manifestPath, "utf8"));
  const books = bookFilter ? manifest.books.filter((book) => book.id === bookFilter) : manifest.books;
  if (books.length === 0) throw new Error(`没有匹配的书: ${bookFilter}`);

  const failures = [];
  const addFailure = (what, result) => {
    if (result.status !== 200) {
      failures.push(`${what}: HTTP ${result.status} ${result.url}`);
    }
  };

  // 书单本身放在域名根下的 books/manifest.json
  const manifestUrl = `${base}/books/manifest.json`;
  const manifestResult = await head(manifestUrl);
  addFailure("book manifest", manifestResult);
  console.log(`manifest: ${manifestResult.status} ${manifestResult.cache}`);

  for (const book of books) {
    for (const [label, relative] of [
      ["content", `${book.contentPath}`],
      ["phonemes", `${book.phonemesPath}`],
      ["audio-manifest", `${book.audioManifest}`],
    ]) {
      const result = await head(`${base}/${relative}`);
      if (result.status !== 200) failures.push(`${book.id} ${label}: HTTP ${result.status} ${result.url}`);
    }
  }

  if (!metaOnly) {
    const jobs = [];
    for (const book of books) {
      const audioManifestPath = path.join(
        resolveFromRoot(config.outputDir ?? "content"),
        book.id,
        "audio-manifest.json"
      );
      const audioManifest = JSON.parse(await readFile(audioManifestPath, "utf8"));
      for (const file of audioManifest.files) {
        if (jobs.length >= limit) break;
        jobs.push({ url: `${normalizeBase(book.audioBase)}/${file.path}`, size: file.size });
      }
    }

    let next = 0;
    let done = 0;
    let hits = 0;
    async function worker() {
      while (true) {
        const index = next;
        next += 1;
        if (index >= jobs.length) return;
        const job = jobs[index];
        try {
          const result = await head(job.url);
          if (result.status === 200 && result.length === job.size) {
            if (result.cache === "HIT") hits += 1;
          } else {
            failures.push(
              result.status === 200
                ? `size 不一致 ${job.url}（期望 ${job.size} / 实际 ${result.length}）`
                : `HTTP ${result.status} ${job.url}`
            );
          }
        } catch (error) {
          failures.push(`${job.url}: ${error.message}`);
        }
        done += 1;
        if (done % 200 === 0 || done === jobs.length) {
          console.log(`  ${done}/${jobs.length}（缓存命中 ${hits}）`);
        }
      }
    }

    await Promise.all(Array.from({ length: Math.min(concurrency, jobs.length) }, () => worker()));
    console.log(`audio: ${jobs.length} 个对象，缓存命中 ${hits}`);
  }

  if (failures.length > 0) {
    console.error(`verify-r2: FAILED（${failures.length} 个问题）`);
    for (const failure of failures.slice(0, 30)) console.error(`  ${failure}`);
    process.exitCode = 1;
  } else {
    console.log("verify-r2: OK");
  }
}

const invokedDirectly =
  process.argv[1] && pathToFileURL(path.resolve(process.argv[1])).href === import.meta.url;
if (invokedDirectly) {
  main().catch((error) => {
    console.error(error.message);
    process.exitCode = 1;
  });
}
