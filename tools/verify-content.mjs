#!/usr/bin/env node
// 校验 content/ 产物与 audio/ 是否自洽（不依赖网页版仓库，可放进 CI）。
//
// 用法：
//   node tools/verify-content.mjs
//   node tools/verify-content.mjs --book 7a
//
// 检查项：书单字段、content 结构、音频引用 ↔ 磁盘文件、size/sha256、
// 音素表 key 是否都是行音频、是否有未引用音频。

import { createHash } from "node:crypto";
import { readFile, readdir } from "node:fs/promises";
import path from "node:path";
import { pathToFileURL } from "node:url";
import {
  ROOT,
  collectAudioRefs,
  collectLineAudioRefs,
  loadConfig,
  resolveFromRoot,
  validateBook,
} from "./export-content.mjs";

async function readJson(file) {
  return JSON.parse(await readFile(file, "utf8"));
}

async function listAudioFiles(audioDir) {
  const out = new Map();
  async function walk(relative) {
    const dir = path.join(audioDir, relative);
    for (const entry of await readdir(dir, { withFileTypes: true })) {
      const relPath = relative ? `${relative}/${entry.name}` : entry.name;
      if (entry.isDirectory()) {
        await walk(relPath);
      } else if (entry.isFile() && entry.name.toLowerCase().endsWith(".m4a")) {
        const bytes = await readFile(path.join(audioDir, relPath));
        out.set(relPath.split(path.sep).join("/"), {
          size: bytes.length,
          sha256: createHash("sha256").update(bytes).digest("hex"),
        });
      }
    }
  }
  await walk("");
  return out;
}

async function verifyBook(config, bookEntry) {
  const errors = [];
  const warnings = [];
  const bookDir = path.join(resolveFromRoot(config.outputDir ?? "content"), bookEntry.id);

  const content = await readJson(path.join(bookDir, "content.json"));
  const phonemes = await readJson(path.join(bookDir, "phonemes.json"));
  const audioManifest = await readJson(path.join(bookDir, "audio-manifest.json"));

  if (content.bookId !== bookEntry.id) {
    errors.push(`content.bookId=${content.bookId} 与书单 ${bookEntry.id} 不一致`);
  }
  if (audioManifest.bookId !== bookEntry.id) {
    errors.push(`audio-manifest.bookId=${audioManifest.bookId} 与书单 ${bookEntry.id} 不一致`);
  }
  if (!bookEntry.audioBase.endsWith(`/books/${bookEntry.id}/audio/`)) {
    errors.push(`audioBase 不是该书的 R2 前缀: ${bookEntry.audioBase}`);
  }
  if (!bookEntry.contentPath.startsWith("books/")) {
    errors.push(`contentPath 不是 R2 key: ${bookEntry.contentPath}`);
  }

  const bookConfig = config.books.find((item) => item.id === bookEntry.id);
  const audioDir = resolveFromRoot(bookConfig?.audioDir ?? config.audioDir ?? "audio");
  const onDisk = await listAudioFiles(audioDir);
  const manifestFiles = new Map(audioManifest.files.map((file) => [file.path, file]));

  for (const [filePath, actual] of onDisk) {
    const expected = manifestFiles.get(filePath);
    if (!expected) {
      errors.push(`audio-manifest 漏了文件: ${filePath}`);
      continue;
    }
    if (expected.size !== actual.size) {
      errors.push(`size 不一致: ${filePath}（清单 ${expected.size} / 磁盘 ${actual.size}）`);
    }
    if (expected.sha256 !== actual.sha256) {
      errors.push(`sha256 不一致: ${filePath}`);
    }
  }
  for (const filePath of manifestFiles.keys()) {
    if (!onDisk.has(filePath)) errors.push(`audio-manifest 里的文件在磁盘上不存在: ${filePath}`);
  }

  if (bookEntry.audioBytes !== audioManifest.files.reduce((sum, file) => sum + file.size, 0)) {
    errors.push(`书单 audioBytes=${bookEntry.audioBytes} 与清单合计不一致`);
  }

  const report = validateBook(bookEntry.id, content, phonemes, audioManifest);
  errors.push(...report.errors);
  warnings.push(...report.warnings);

  return { errors, warnings, stats: report.stats };
}

async function main() {
  const bookFilter = (() => {
    const index = process.argv.indexOf("--book");
    return index >= 0 ? process.argv[index + 1] : null;
  })();

  const config = await loadConfig();
  const manifest = await readJson(
    path.join(resolveFromRoot(config.outputDir ?? "content"), "manifest.json")
  );
  if (manifest.version !== 1 || !Array.isArray(manifest.books) || manifest.books.length === 0) {
    throw new Error("content/manifest.json 结构异常");
  }

  const ids = new Set(manifest.books.map((book) => book.id));
  for (const book of config.books) {
    if (!ids.has(book.id)) throw new Error(`books.json 里的 ${book.id} 没有出现在 content/manifest.json`);
  }

  let failed = false;
  for (const bookEntry of manifest.books) {
    if (bookFilter && bookEntry.id !== bookFilter) continue;
    const { errors, warnings, stats } = await verifyBook(config, bookEntry);
    console.log(
      `${bookEntry.id}: units=${stats.units} parts=${stats.parts} lines=${stats.lines} ` +
        `words=${stats.words} audioRefs=${stats.audioRefs} files=${stats.audioFiles} ` +
        `phonemes=${stats.phonemes}`
    );
    for (const warning of warnings) console.warn(`  warn: ${warning}`);
    for (const error of errors) console.error(`  error: ${error}`);
    if (errors.length > 0) failed = true;
  }

  if (failed) {
    console.error("verify-content: FAILED");
    process.exitCode = 1;
  } else {
    console.log(`verify-content: OK (${path.relative(ROOT, resolveFromRoot(config.outputDir ?? "content"))})`);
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
