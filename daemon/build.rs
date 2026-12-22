//! Stamps the binary with the commit it was built from: `otto --version` prints `0.1.0 (<sha> <date>)`; and with the
//! names of Otto's skills under the repo's `skills/`.

use std::process::Command;

fn git(args: &[&str]) -> Option<String> {
    let out = Command::new("git").args(args).output().ok()?;
    out.status.success().then(|| String::from_utf8_lossy(&out.stdout).trim().to_string())
}

fn main() {
    let sha = git(&["rev-parse", "--short=7", "HEAD"]).unwrap_or_else(|| "unknown".into());
    let date = git(&["show", "-s", "--format=%cs", "HEAD"]).unwrap_or_else(|| "unknown".into());
    println!("cargo:rustc-env=OTTO_GIT_SHA={sha}");
    println!("cargo:rustc-env=OTTO_BUILD_DATE={date}");
    println!(
        "cargo:rustc-env=OTTO_LONG_VERSION={} ({sha} {date})",
        std::env::var("CARGO_PKG_VERSION").unwrap_or_default()
    );
    // Otto's skills, `../skills/<name>/SKILL.md`: `otto install` keeps every alias's copies of them current.
    let mut skills: Vec<String> = std::fs::read_dir("../skills")
        .map(|entries| {
            entries
                .flatten()
                .filter(|entry| entry.path().join("SKILL.md").is_file())
                .filter_map(|entry| entry.file_name().into_string().ok())
                .collect()
        })
        .unwrap_or_default();
    skills.sort();
    println!("cargo:rustc-env=OTTO_SKILLS={}", skills.join(" "));
    println!("cargo:rerun-if-changed=../skills");
    // Re-run when HEAD moves or the index changes (a commit, a checkout, a staged edit).
    if let Some(dir) = git(&["rev-parse", "--git-dir"]) {
        println!("cargo:rerun-if-changed={dir}/HEAD");
        println!("cargo:rerun-if-changed={dir}/index");
    }
    if let Some(dir) = git(&["rev-parse", "--git-common-dir"]) {
        println!("cargo:rerun-if-changed={dir}/refs/heads");
        println!("cargo:rerun-if-changed={dir}/packed-refs");
    }
}
