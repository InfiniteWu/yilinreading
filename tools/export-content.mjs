#!/usr/bin/env node
// 把网页版 yilin-grade7A 的内容数据导出成 App 用的 content/ 产物。
//
// 用法：
//   node tools/export-content.mjs                    # 生成 content/
//   node tools/export-content.mjs --check            # 只校验，不写文件
//   node tools/export-content.mjs --config other.json  # 指定书单配置（用于新增书验证）
//
// 说明：data.js / phonemes.js 是浏览器脚本（赋值到 window 上），不是纯 JSON，
// 所以用 node:vm 在沙箱里求值，再取 window.STUDENT_DATA / window.PHONEMES。
//
// 产物：
//   content/manifest.json                 书单（App 也内置一份作离线兜底）
//   content/<bookId>/content.json         课文/生词
//   content/<bookId>/phonemes.json        音素表（仅行音频）
//   content/<bookId>/audio-manifest.json  逐文件 size + sha256

import { createHash } from "node:crypto";
import { mkdir, readFile, readdir, writeFile } from "node:fs/promises";
import path from "node:path";
import vm from "node:vm";
import { fileURLToPath, pathToFileURL } from "node:url";

const TOOLS_DIR = path.dirname(fileURLToPath(import.meta.url));
export const ROOT = path.resolve(TOOLS_DIR, "..");
export const DEFAULT_CONFIG_PATH = path.join(TOOLS_DIR, "books.json");

/** 读取并校验 books.json。 */
export async function loadConfig(configPath = DEFAULT_CONFIG_PATH) {
  const config = JSON.parse(await readFile(configPath, "utf8"));
  if (!Array.isArray(config.books) || config.books.length === 0) {
    throw new Error("books.json 里没有登记任何书");
  }
  const seen = new Set();
  for (const book of config.books) {
    if (!book.id || !/^[a-z0-9]+$/.test(book.id)) {
      throw new Error(`非法 bookId: ${JSON.stringify(book.id)}（只允许小写字母与数字，bookId 一旦发布不可改）`);
    }
    if (seen.has(book.id)) throw new Error(`bookId 重复: ${book.id}`);
    seen.add(book.id);
    if (!book.source?.data || !book.source?.phonemes) {
      throw new Error(`${book.id} 缺少 source.data / source.phonemes`);
    }
  }
  return config;
}

/** 相对仓库根的路径转绝对路径。 */
export function resolveFromRoot(value) {
  return path.isAbsolute(value) ? value : path.join(ROOT, value);
}

/** 在沙箱里执行 data.js / phonemes.js，取出挂在 window 上的对象。 */
export function evaluateWindowScript(source, globalName, filename = globalName) {
  const sandbox = { window: {} };
  vm.runInNewContext(source, sandbox, { filename, timeout: 10_000 });
  const value = sandbox.window[globalName];
  if (value == null) throw new Error(`${filename} 没有设置 window.${globalName}`);
  return value;
}

/**
 * 源音频路径 -> App 清单里的相对路径（直接复用网页版已上传的 mp3，保留扩展名）。
 *
 * 7A:       "audio/u1-welcome-a/01.mp3"      -> "u1-welcome-a/01.mp3"
 * 多书句子: "audio/books/7b/audio/u1/xx.mp3" -> "audio/u1/xx.mp3"
 * 多书生词: "audio/books/7b/words/u1/xx.mp3" -> "words/u1/xx.mp3"
 *
 * 与 buildManifestBook 的 audioBasePath 配套：
 * 7A 的 audioBase 是域名根，新书的 audioBase 是 .../books/<id>/，
 * 所以新书路径需要保留 audio/、words/ 前缀来区分两类音频。
 */
export function toRelativeAudio(audioPath, bookId, audioFormat = "mp3") {
  if (!audioPath) return "";
  let value = String(audioPath);
  if (bookId) {
    const prefix = `audio/books/${bookId}/`;
    if (value.startsWith(prefix)) {
      // 新书复用网页版 mp3：保留 audio/、words/ 前缀，由 audioBasePath 决定根。
      value = value.slice(prefix.length);
    } else {
      value = value.replace(/^audio\//, "");
    }
  } else {
    value = value.replace(/^audio\//, "");
  }
  // 7A 沿用在 R2 上已有的 m4a（audioBase 指 books/7a/audio/），不重复上传。
  if (audioFormat === "m4a") value = value.replace(/\.mp3$/i, ".m4a");
  return value;
}

/** 把 data.js 的 STUDENT_DATA 变成 content.json（生词在 unit 层，音频路径相对）。 */
export function buildContent(book, data) {
  if (!Array.isArray(data?.units) || !Array.isArray(data?.sections)) {
    throw new Error("data.js 结构异常：缺少 units / sections");
  }
  return {
    version: book.contentVersion ?? data.version ?? 1,
    bookId: book.id,
    sections: data.sections.map((section) => ({
      id: section.id,
      name: section.name,
      en: section.en ?? "",
    })),
    units: data.units.map((unit) => ({
      no: unit.no,
      title: unit.title ?? "",
      titleCn: unit.titleCn ?? "",
      words: (unit.words ?? []).map((word) => ({
        en: word.en,
        pos: word.pos ?? "",
        cn: word.cn ?? "",
        phonetic: word.phonetic ?? "",
        example: word.example ?? "",
        audio: toRelativeAudio(word.audio, book.id, book.audioFormat),
        exampleAudio: toRelativeAudio(word.exampleAudio, book.id, book.audioFormat),
      })),
      parts: (unit.parts ?? []).map((part) => {
        const lines = (part.blocks ?? []).flatMap((block) => block.lines ?? []);
        if (!Array.isArray(part.blocks) || part.blocks.length === 0) {
          throw new Error(`${book.id} / ${part.id} 没有 blocks`);
        }
        return {
          id: part.id,
          section: part.section,
          key: part.key ?? "",
          title: part.title ?? "",
          note: { en: part.note?.en ?? "", cn: part.note?.cn ?? "" },
          duration: part.duration ?? 0,
          lines: lines.map((line) => ({
            en: line.en,
            cn: line.cn ?? "",
            role: line.role ?? "",
            audio: toRelativeAudio(line.audio, book.id, book.audioFormat),
            start: line.start ?? 0,
            end: line.end ?? 0,
          })),
        };
      }),
    })),
  };
}

/**
 * 音素表 -> phonemes.json。
 *
 * 7A 的 phonemes.js 用 "audio/u1/..." key，不过滤；
 * phonemes-extra.js 含多本书的 "audio/books/<id>/..." key，按 bookId 过滤后
 * 再映射成 App 相对路径，避免不同书的相对 key 互相覆盖。
 */
export function buildPhonemes(phonemes, bookId, audioFormat = "mp3") {
  const out = {};
  const keys = Object.keys(phonemes);
  const multiBook = keys.some((key) => key.startsWith("audio/books/"));
  const prefix = bookId ? `audio/books/${bookId}/` : null;
  for (const [key, value] of Object.entries(phonemes)) {
    if (!Array.isArray(value)) throw new Error(`音素表 ${key} 的值不是数组`);
    if (multiBook && prefix && !key.startsWith(prefix)) continue;
    out[toRelativeAudio(key, bookId, audioFormat)] = value;
  }
  return out;
}

/** 遍历音频目录，生成 size + sha256 清单。 */
export async function buildAudioManifest(bookId, audioDir) {
  const files = [];
  async function walk(relative) {
    const dir = path.join(audioDir, relative);
    const entries = await readdir(dir, { withFileTypes: true });
    for (const entry of entries) {
      const relPath = relative ? `${relative}/${entry.name}` : entry.name;
      const full = path.join(audioDir, relPath);
      if (entry.isDirectory()) {
        // audio/books/ 是多年级音频的容器，由各书自己的 audioDir 单独处理。
        // 顶层 audio 的 7A 清单必须排除它，否则会把其他书的音频算进 7A。
        if (relative === "" && entry.name === "books") continue;
        await walk(relPath);
      } else if (entry.isFile() && /\.(m4a|mp3)$/i.test(entry.name)) {
        const bytes = await readFile(full);
        files.push({
          path: relPath.split(path.sep).join("/"),
          size: bytes.length,
          sha256: createHash("sha256").update(bytes).digest("hex"),
        });
      }
    }
  }
  await walk("");
  files.sort((a, b) => a.path.localeCompare(b.path));
  return { version: 1, bookId, files };
}

/** content.json 里所有非空的音频引用（去重）。 */
export function collectAudioRefs(content) {
  const refs = new Set();
  for (const unit of content.units) {
    for (const word of unit.words) {
      if (word.audio) refs.add(word.audio);
      if (word.exampleAudio) refs.add(word.exampleAudio);
    }
    for (const part of unit.parts) {
      for (const line of part.lines) if (line.audio) refs.add(line.audio);
    }
  }
  return refs;
}

/** 行音频集合（音素表只覆盖行音频）。 */
export function collectLineAudioRefs(content) {
  const refs = new Set();
  for (const unit of content.units) {
    for (const part of unit.parts) {
      for (const line of part.lines) if (line.audio) refs.add(line.audio);
    }
  }
  return refs;
}

/**
 * 校验一本书的产物是否自洽。
 * 返回 { errors: string[], warnings: string[], stats: {...} }。
 */
export function validateBook(bookId, content, phonemes, audioManifest) {
  const errors = [];
  const warnings = [];
  const fileByPath = new Map(audioManifest.files.map((file) => [file.path, file]));
  const refs = collectAudioRefs(content);
  const lineRefs = collectLineAudioRefs(content);
  const phonemeKeys = Object.keys(phonemes);

  let parts = 0;
  let lines = 0;
  let words = 0;
  const duplicateWords = [];

  for (const unit of content.units) {
    const seen = new Set();
    for (const word of unit.words) {
      words += 1;
      if (seen.has(word.en)) duplicateWords.push(`u${unit.no}:${word.en}`);
      seen.add(word.en);
    }
    for (const part of unit.parts) {
      parts += 1;
      lines += part.lines.length;
      for (const line of part.lines) {
        if (!line.audio) errors.push(`${bookId} / ${part.id} 有句子没有音频`);
        if (!(line.end > line.start)) {
          errors.push(`${bookId} / ${part.id} 时间轴异常: ${line.start}..${line.end}`);
        }
      }
    }
  }

  for (const ref of refs) {
    if (!fileByPath.has(ref)) errors.push(`引用缺失: ${bookId} / ${ref}`);
  }
  for (const file of audioManifest.files) {
    if (!refs.has(file.path)) warnings.push(`音频未被引用: ${bookId} / ${file.path}`);
  }
  for (const key of phonemeKeys) {
    if (!lineRefs.has(key)) errors.push(`音素表 key 不是行音频: ${bookId} / ${key}`);
  }

  if (duplicateWords.length > 0) {
    warnings.push(`${bookId} 生词表有重复词条: ${duplicateWords.join(", ")}`);
  }

  return {
    errors,
    warnings,
    stats: {
      units: content.units.length,
      sections: content.sections.length,
      parts,
      lines,
      words,
      audioRefs: refs.size,
      audioFiles: audioManifest.files.length,
      phonemes: phonemeKeys.length,
      audioBytes: audioManifest.files.reduce((sum, file) => sum + file.size, 0),
    },
  };
}

/** 书单里的一行。 */
export function buildManifestBook(config, book, audioManifest) {
  const root = String(config.audioBase).replace(/\/+$/, "");
  // 7A 的网页版音频在域名根，新书在 books/<id>/ 下（含 audio/ 与 words/ 两类）。
  const audioBasePath = book.audioBasePath ?? `books/${book.id}/audio/`;
  const audioBase = `${root}/${String(audioBasePath).replace(/^\/+/, "")}`;
  return {
    id: book.id,
    grade: book.grade ?? "",
    volume: book.volume ?? "",
    title: book.title ?? book.id,
    edition: book.edition ?? "",
    contentPath: `books/${book.id}/content.json`,
    phonemesPath: `books/${book.id}/phonemes.json`,
    audioManifest: `books/${book.id}/audio-manifest.json`,
    audioBase,
    audioVersion: book.audioVersion ?? null,
    contentVersion: book.contentVersion ?? 1,
    audioBytes: audioManifest.files.reduce((sum, file) => sum + file.size, 0),
    cover: book.cover ?? null,
  };
}

async function writeJson(file, value) {
  await mkdir(path.dirname(file), { recursive: true });
  await writeFile(file, `${JSON.stringify(value, null, 2)}\n`, "utf8");
}

async function main() {
  const checkOnly = process.argv.includes("--check");
  const configIndex = process.argv.indexOf("--config");
  const configPath = configIndex >= 0 ? process.argv[configIndex + 1] : DEFAULT_CONFIG_PATH;
  const config = await loadConfig(configPath);
  const outDir = resolveFromRoot(config.outputDir ?? "content");
  const manifestBooks = [];
  let failed = false;

  for (const book of config.books) {
    const sourceDir = resolveFromRoot(book.sourceDir ?? config.sourceDir);
    const audioDir = resolveFromRoot(book.audioDir ?? config.audioDir ?? "audio");

    // 7A 的数据挂在 window.STUDENT_DATA；新书挂在 window.BOOK_DATA[bookId]。
    const dataGlobal = book.source.dataGlobal ?? "STUDENT_DATA";
    const dataRaw = evaluateWindowScript(
      await readFile(path.join(sourceDir, book.source.data), "utf8"),
      dataGlobal,
      book.source.data
    );
    const data = dataGlobal === "BOOK_DATA" ? dataRaw?.[book.id] : dataRaw;
    if (!data) throw new Error(`${book.source.data} 里没有 BOOK_DATA['${book.id}']`);
    const phonemes = evaluateWindowScript(
      await readFile(path.join(sourceDir, book.source.phonemes), "utf8"),
      "PHONEMES",
      book.source.phonemes
    );

    const content = buildContent(book, data);
    const phonemesJson = buildPhonemes(phonemes, book.id, book.audioFormat);
    const audioManifest = await buildAudioManifest(book.id, audioDir);
    const report = validateBook(book.id, content, phonemesJson, audioManifest);

    const s = report.stats;
    console.log(
      `${book.id}: units=${s.units} parts=${s.parts} lines=${s.lines} words=${s.words} ` +
        `audioRefs=${s.audioRefs} files=${s.audioFiles} phonemes=${s.phonemes} ` +
        `size=${(s.audioBytes / 1024 / 1024).toFixed(1)}MB`
    );
    for (const warning of report.warnings) console.warn(`  warn: ${warning}`);
    for (const error of report.errors) console.error(`  error: ${error}`);
    if (report.errors.length > 0) failed = true;

    manifestBooks.push(buildManifestBook(config, book, audioManifest));

    if (!checkOnly) {
      const bookDir = path.join(outDir, book.id);
      await writeJson(path.join(bookDir, "content.json"), content);
      await writeJson(path.join(bookDir, "phonemes.json"), phonemesJson);
      await writeJson(path.join(bookDir, "audio-manifest.json"), audioManifest);
    }
  }

  const manifest = { version: 1, books: manifestBooks };
  if (!checkOnly) {
    await writeJson(path.join(outDir, "manifest.json"), manifest);
    // App 内置一份书单做离线兜底；远端刷新仍以 R2 为准。
    const assetManifestPath = resolveFromRoot(
      config.appManifestPath ?? "app/src/main/assets/manifest.json"
    );
    await writeJson(assetManifestPath, manifest);
  }

  console.log(
    checkOnly
      ? `check done: ${manifestBooks.length} book(s)`
      : `wrote ${path.relative(ROOT, outDir)}/ (${manifestBooks.length} book(s))`
  );
  if (failed) process.exitCode = 1;
}

const invokedDirectly =
  process.argv[1] && pathToFileURL(path.resolve(process.argv[1])).href === import.meta.url;
if (invokedDirectly) {
  main().catch((error) => {
    console.error(error.message);
    process.exitCode = 1;
  });
}
