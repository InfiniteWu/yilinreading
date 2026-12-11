// 数据管道单测：node --test tools/test/
import assert from "node:assert/strict";
import { stat } from "node:fs/promises";
import path from "node:path";
import test from "node:test";

import {
  ROOT,
  buildAudioManifest,
  buildContent,
  buildManifestBook,
  buildPhonemes,
  collectAudioRefs,
  evaluateWindowScript,
  loadConfig,
  resolveFromRoot,
  toRelativeAudio,
  validateBook,
} from "../export-content.mjs";

const book = { id: "7a", contentVersion: 2 };

test("toRelativeAudio 去掉 audio/ 前缀并改后缀", () => {
  assert.equal(toRelativeAudio("audio/u1-welcome-a/01.mp3"), "u1-welcome-a/01.m4a");
  assert.equal(toRelativeAudio("audio/words/u1/example/greet.mp3"), "words/u1/example/greet.m4a");
  assert.equal(toRelativeAudio(""), "");
  assert.equal(toRelativeAudio(undefined), "");
});

test("buildContent 把生词保留在 unit 层并重写音频路径", () => {
  const data = {
    version: 2,
    sections: [{ id: "welcome", name: "导入", en: "Welcome" }],
    units: [
      {
        no: 1,
        title: "T",
        titleCn: "题",
        words: [
          {
            en: "greet",
            pos: "vt.",
            cn: "问好",
            phonetic: "/ɡriːt/",
            example: "Greet!",
            audio: "audio/words/u1/greet.mp3",
            exampleAudio: "audio/words/u1/example/greet.mp3",
          },
        ],
        parts: [
          {
            id: "u1-welcome-a",
            section: "welcome",
            key: "A",
            title: "打招呼",
            note: { en: "note", cn: "注" },
            duration: 10.5,
            blocks: [
              {
                type: "lines",
                lines: [
                  {
                    en: "Hello.",
                    cn: "你好。",
                    role: "A",
                    audio: "audio/u1-welcome-a/01.mp3",
                    start: 1,
                    end: 2,
                  },
                ],
              },
            ],
          },
        ],
      },
    ],
  };

  const content = buildContent(book, data);
  assert.equal(content.bookId, "7a");
  assert.equal(content.units.length, 1);
  assert.equal(content.units[0].words.length, 1);
  assert.equal(content.units[0].words[0].audio, "words/u1/greet.m4a");
  assert.equal(content.units[0].words[0].exampleAudio, "words/u1/example/greet.m4a");
  assert.equal(content.units[0].parts[0].duration, 10.5);
  assert.equal(content.units[0].parts[0].lines[0].audio, "u1-welcome-a/01.m4a");
  assert.deepEqual([...collectAudioRefs(content)].sort(), [
    "u1-welcome-a/01.m4a",
    "words/u1/example/greet.m4a",
    "words/u1/greet.m4a",
  ]);
});

test("buildPhonemes 转换 key", () => {
  const phonemes = buildPhonemes({ "audio/u1-welcome-a/01.mp3": ["g", "ʊ"] });
  assert.deepEqual(phonemes, { "u1-welcome-a/01.m4a": ["g", "ʊ"] });
});

test("validateBook 能报出缺失音频、音素表错位", () => {
  const content = {
    version: 1,
    bookId: "7a",
    sections: [{ id: "welcome", name: "导入", en: "" }],
    units: [
      {
        no: 1,
        title: "",
        titleCn: "",
        words: [],
        parts: [
          {
            id: "u1-welcome-a",
            section: "welcome",
            key: "A",
            title: "",
            note: { en: "", cn: "" },
            duration: 1,
            lines: [{ en: "Hi", cn: "", role: "", audio: "missing.m4a", start: 0, end: 1 }],
          },
        ],
      },
    ],
  };
  const report = validateBook("7a", content, { "other.m4a": ["a"] }, { version: 1, bookId: "7a", files: [] });
  assert.equal(report.errors.length, 2);
  assert.ok(report.errors.some((line) => line.includes("引用缺失")));
  assert.ok(report.errors.some((line) => line.includes("音素表 key")));
});

test("buildManifestBook 生成 R2 路径与 audioBase", () => {
  const entry = buildManifestBook(
    { audioBase: "https://reading-audio.jorinedu.top/" },
    { id: "7a", grade: "7", volume: "A", title: "书", edition: "译林版", contentVersion: 2 },
    { version: 1, bookId: "7a", files: [{ path: "a.m4a", size: 100, sha256: "x" }] }
  );
  assert.equal(entry.id, "7a");
  assert.equal(entry.contentPath, "books/7a/content.json");
  assert.equal(entry.audioManifest, "books/7a/audio-manifest.json");
  assert.equal(entry.audioBase, "https://reading-audio.jorinedu.top/books/7a/audio/");
  assert.equal(entry.audioBytes, 100);
  assert.equal(entry.cover, null);
});

test("真实源数据：8 单元 / 46 parts / 584 句 / 396 词 / 1372 音频", async (t) => {
  const config = await loadConfig();
  const sourceDir = resolveFromRoot(config.sourceDir);
  try {
    await stat(path.join(sourceDir, "data.js"));
  } catch {
    t.skip("源仓库 ../yilin-grade7A 不存在，跳过集成测试");
    return;
  }

  const data = evaluateWindowScript(
    await import("node:fs/promises").then((fs) => fs.readFile(path.join(sourceDir, "data.js"), "utf8")),
    "STUDENT_DATA"
  );
  const content = buildContent(book, data);
  const counts = content.units.reduce(
    (acc, unit) => {
      acc.parts += unit.parts.length;
      acc.lines += unit.parts.reduce((sum, part) => sum + part.lines.length, 0);
      acc.words += unit.words.length;
      return acc;
    },
    { parts: 0, lines: 0, words: 0 }
  );

  assert.equal(content.units.length, 8);
  assert.equal(counts.parts, 46);
  assert.equal(counts.lines, 584);
  assert.equal(counts.words, 396);
  assert.equal(collectAudioRefs(content).size, 1372);

  const audioDir = resolveFromRoot(config.audioDir);
  try {
    await stat(path.join(audioDir, "u1-welcome-a/01.m4a"));
  } catch {
    t.skip("audio/ 不存在，跳过音频清单测试");
    return;
  }
  const audioManifest = await buildAudioManifest("7a", audioDir);
  assert.equal(audioManifest.files.length, 1372);
  assert.ok(audioManifest.files.every((file) => file.sha256.length === 64));

  const phonemes = evaluateWindowScript(
    await import("node:fs/promises").then((fs) =>
      fs.readFile(path.join(sourceDir, "phonemes.js"), "utf8")
    ),
    "PHONEMES"
  );
  const report = validateBook("7a", content, buildPhonemes(phonemes), audioManifest);
  assert.deepEqual(report.errors, []);
  assert.equal(report.stats.phonemes, 584);
  assert.ok(ROOT.endsWith("yilinreading"));
});
