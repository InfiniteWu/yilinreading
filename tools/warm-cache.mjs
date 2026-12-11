#!/usr/bin/env node
// 预热 Cloudflare 边缘缓存：对每个音频对象发一次 GET。
//
// R2 的 /books/ 路径配了 Cache Rule（边缘 TTL 跟随源 Cache-Control），
// 但对象第一次被访问时仍是 MISS（回源 R2）。课前跑一遍这个脚本，
// 学生端首次下载就能命中边缘缓存，速度快一个数量级。
//
// 用法：
//   node tools/warm-cache.mjs
//   node tools/warm-cache.mjs --book 7a --limit 100 --concurrency 12
//
// 之后可用 node tools/verify-r2.mjs 复核。

import { readFile } from "node:fs/promises";
import path from "node:path";
import { pathToFileURL } from "node:url";
import { loadConfig, resolveFromRoot } from "./export-content.mjs";

function argValue(name) {
  const index = process.argv.indexOf(name);
  return index >= 0 ? process.argv[index + 1] : null;
}

async function main() {
  const bookFilter = argValue("--book");
  const limit = argValue("--limit") ? Number(argValue("--limit")) : Infinity;
  const concurrency = Number(argValue("--concurrency") || 8);

  const config = await loadConfig();
  const manifest = JSON.parse(
    await readFile(path.join(resolveFromRoot(config.outputDir ?? "content"), "manifest.json"), "utf8")
  );
  const books = bookFilter
    ? manifest.books.filter((book) => book.id === bookFilter)
    : manifest.books;

  const urls = [];
  for (const book of books) {
    const audioManifest = JSON.parse(
      await readFile(
        path.join(resolveFromRoot(config.outputDir ?? "content"), book.id, "audio-manifest.json"),
        "utf8"
      )
    );
    for (const file of audioManifest.files) {
      if (urls.length >= limit) break;
      urls.push(book.audioBase + file.path);
    }
  }

  let next = 0;
  let done = 0;
  let hits = 0;
  const failures = [];
  const started = Date.now();

  async function worker() {
    while (true) {
      const index = next;
      next += 1;
      if (index >= urls.length) return;
      try {
        const response = await fetch(urls[index]);
        if (!response.ok) {
          failures.push(`HTTP ${response.status} ${urls[index]}`);
        } else {
          if (response.headers.get("cf-cache-status") === "HIT") hits += 1;
          await response.arrayBuffer();
        }
      } catch (error) {
        failures.push(`${urls[index]}: ${error.message}`);
      }
      done += 1;
      if (done % 100 === 0 || done === urls.length) {
        const seconds = (Date.now() - started) / 1000;
        console.log(`  ${done}/${urls.length}（命中 ${hits}, ${(done / seconds).toFixed(1)} 个/秒）`);
      }
    }
  }

  await Promise.all(Array.from({ length: Math.min(concurrency, urls.length) }, () => worker()));

  const seconds = ((Date.now() - started) / 1000).toFixed(1);
  console.log(`done in ${seconds}s：${urls.length} 个对象，命中 ${hits}，失败 ${failures.length}`);
  for (const failure of failures.slice(0, 10)) console.error(`  ${failure}`);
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
