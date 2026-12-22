package io.thernal.otto.features.sessions.impl.presentation.view

/** What Claude Code draws, in its own colours, at a phone's width. */
internal val TerminalSample = """
    [48;2;55;55;55m[38;2;255;255;255m❯ Run the archive tests and fix what fails[49m[39m

    [38;2;78;186;101m⏺[39m [1mRead[22m(src/daemon/archive.rs)
      ⎿  Read [1m142[22m lines

    [38;2;78;186;101m⏺[39m [1mUpdate[22m(src/daemon/archive.rs)
      ⎿  Added [1m2[22m lines, removed [1m1[22m line
          41   [38;2;204;120;50mlet[39m path = root.join(id);
          [48;2;74;34;29m42 - if path.exists() { return; }                  [49m
          [48;2;24;56;33m42 + if path.try_exists()? {                       [49m
          [48;2;24;56;33m43 +     return Ok(());                            [49m
          44   }

    [38;2;255;107;128m⏺[39m [1mBash[22m(cargo test archive)
      ⎿  test result: [38;2;78;186;101mok[39m. [1m24[22m passed; 0 failed
         ✔ arxiv oxunur   ✅ 完成   ⚠ 1 warning
         … +18 lines [2m(ctrl+o to expand)[22m

    Testlər keçdi: arxiv artıq fayl olmayanda da açılır.
    ┌──────────┬────────┐
    │ [1mCommand[22m  │ Result │
    ├──────────┼────────┤
    │ test     │ [32mok[39m     │
    │ clippy   │ [33mwarn[39m   │
    └──────────┴────────┘

    [38;2;215;119;87m✻ Schlepping… [38;2;153;153;153m(1m 12s · ↓ 3.4k tokens · esc to interrupt)[39m

    [38;2;136;136;136m─────────────────────────────────────────────────────────[39m
    ❯ [2mTry "refactor archive.rs"[22m
    [38;2;136;136;136m─────────────────────────────────────────────────────────[39m
      [38;2;153;153;153mOpus 5.5 · context 22% · 5h 3% till 01:40[39m
      [38;2;255;193;7m⏵⏵ auto mode on[38;2;153;153;153m (shift+tab to cycle)[39m
""".trimIndent().replace(oldValue = "[", newValue = "\u001b[")
