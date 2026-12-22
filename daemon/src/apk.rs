//! APKs between the Macs, through Firebase App Distribution in Otto's project: `otto send --attach app.apk` on the
//! work Mac uploads the APK as a release of an Android app registered for its package (made the first time) and
//! distributes it to the tester groups, so it shows in App Tester on the owner's phone, and the relay carries the
//! release's name; `otto apk install <release>` on the home Mac downloads it and installs it on a leased device.
//! Both run in the client — launchd keeps the daemon out of `~/Desktop`, where the builds are.
//!
//! The service account needs the roles Firebase App Distribution Admin and Firebase Admin (to register an app).

use crate::firebase::Firebase;
use crate::protocol::{Attachment, AttachmentKind};
use anyhow::{Context, Result, bail};
use serde_json::{Value, json};
use std::path::{Path, PathBuf};
use std::time::Duration;

const MANAGEMENT: &str = "https://firebase.googleapis.com/v1beta1";
const DISTRIBUTION: &str = "https://firebaseappdistribution.googleapis.com";
const POLL: Duration = Duration::from_secs(3);
/// The tester groups an uploaded release is distributed to: a release only uploaded is not in App Tester.
const GROUPS: &[&str] = &["developers"];

struct Google {
    token: String,
    project: String,
    http: reqwest::Client,
}

async fn google() -> Result<Google> {
    let firebase = Firebase::connect().await?;
    let (token, project, http) = firebase.google().await?.context("App Distribution needs a Firebase project: this computer has none, or runs against the emulator")?;
    Ok(Google { token, project, http })
}

impl Google {
    async fn call(&self, method: reqwest::Method, url: &str, body: Option<Value>) -> Result<Value> {
        let mut request = self.http.request(method, url).bearer_auth(&self.token);
        if let Some(body) = body {
            request = request.json(&body);
        }
        let response = request.send().await?;
        let status = response.status();
        let text = response.text().await?;
        if !status.is_success() {
            if status == reqwest::StatusCode::FORBIDDEN {
                bail!(
                    "{url}: 403 — the service account needs Firebase App Distribution Admin and Firebase Admin \
                     (`gcloud projects add-iam-policy-binding {} --member serviceAccount:… --role roles/firebaseappdistro.admin`)",
                    self.project
                );
            }
            bail!("{url}: {status} {text}");
        }
        Ok(serde_json::from_str(&text).unwrap_or(Value::Null))
    }

    /// Waits for a long-running operation of `base`; its `response`.
    async fn operation(&self, base: &str, name: &str) -> Result<Value> {
        for _ in 0..200 {
            let operation = self.call(reqwest::Method::GET, &format!("{base}/{name}"), None).await?;
            if operation["done"].as_bool() == Some(true) {
                if let Some(error) = operation.get("error") {
                    bail!("{name}: {error}");
                }
                return Ok(operation["response"].clone());
            }
            tokio::time::sleep(POLL).await;
        }
        bail!("{name} did not finish")
    }

    /// The Android app registered for `package`, registered now when there is none: its app id.
    async fn app_for(&self, package: &str) -> Result<String> {
        let apps = self.call(reqwest::Method::GET, &format!("{MANAGEMENT}/projects/{}/androidApps?pageSize=100", self.project), None).await?;
        if let Some(app) = apps["apps"].as_array().into_iter().flatten().find(|app| app["packageName"].as_str() == Some(package)) {
            return app["appId"].as_str().map(str::to_owned).context("an app with no appId");
        }
        let created = self
            .call(
                reqwest::Method::POST,
                &format!("{MANAGEMENT}/projects/{}/androidApps", self.project),
                Some(json!({ "packageName": package, "displayName": format!("Otto · {package}") })),
            )
            .await?;
        let name = created["name"].as_str().context("no operation")?;
        let app = self.operation(MANAGEMENT, name).await?;
        app["appId"].as_str().map(str::to_owned).context("the registered app has no appId")
    }

    /// Gives `release` to the tester `groups`; doing it again is harmless.
    async fn distribute(&self, release: &str, groups: &[&str]) -> Result<()> {
        let (url, body) = distribute_request(release, groups);
        self.call(reqwest::Method::POST, &url, Some(body)).await.map(drop)
    }

    async fn project_number(&self) -> Result<String> {
        let project = self.call(reqwest::Method::GET, &format!("{MANAGEMENT}/projects/{}", self.project), None).await?;
        project["projectNumber"].as_str().map(str::to_owned).context("no projectNumber")
    }
}

/// Uploads the APK as a release; the attachment the relay carries.
pub async fn upload(path: &Path) -> Result<Attachment> {
    let name = path.file_name().map(|name| name.to_string_lossy().into_owned()).unwrap_or_default();
    let package = package_name(path).await?;
    let google = google().await?;
    let app = google.app_for(&package).await?;
    let number = google.project_number().await?;
    eprintln!("otto: uploading {name} ({package}) to App Distribution…");
    let bytes = tokio::fs::read(path).await.with_context(|| format!("reading {}", path.display()))?;
    let url = format!("{DISTRIBUTION}/upload/v1/projects/{number}/apps/{app}/releases:upload");
    let response = google
        .http
        .post(&url)
        .bearer_auth(&google.token)
        .header("X-Goog-Upload-Protocol", "raw")
        .header("X-Goog-Upload-File-Name", &name)
        .header("Content-Type", "application/octet-stream")
        .body(bytes)
        .send()
        .await?;
    if !response.status().is_success() {
        bail!("uploading: {} {}", response.status(), response.text().await.unwrap_or_default());
    }
    let operation: Value = response.json().await?;
    let operation = operation["name"].as_str().context("no upload operation")?;
    let result = google.operation(&format!("{DISTRIBUTION}/v1"), operation).await?;
    let release = result["release"]["name"].as_str().context("the upload made no release")?.to_owned();
    eprintln!("otto: release {release}");
    // The upload is not lost when the distribution fails: the relay still carries the release, which a tester group
    // can be given later.
    match google.distribute(&release, GROUPS).await {
        Ok(()) => eprintln!("otto: distributed to {} — it shows in App Tester", GROUPS.join(", ")),
        Err(error) => {
            let (url, body) = distribute_request(&release, GROUPS);
            eprintln!(
                "otto: warning: release {release} is uploaded but not distributed, so App Tester does not show it: \
                 {error:#}\n\
                 otto: distribute it by hand — Firebase console → App Distribution → the release → Distribute to {}, \
                 or POST {url} with {body} as the service account",
                GROUPS.join(", ")
            );
        }
    }
    Ok(Attachment { name, kind: AttachmentKind::Apk, release: Some(release), package_name: Some(package), data: None, path: None })
}

/// The request that distributes `release` to the tester `groups`: its URL and body.
fn distribute_request(release: &str, groups: &[&str]) -> (String, Value) {
    (format!("{DISTRIBUTION}/v1/{release}:distribute"), json!({ "groupAliases": groups }))
}

/// `otto apk install <release>`: downloads the release and installs it on `serial`, else on a leased emulator.
pub async fn install(release: String, serial: Option<String>) -> Result<()> {
    let google = google().await?;
    let found = google.call(reqwest::Method::GET, &format!("{DISTRIBUTION}/v1/{release}"), None).await?;
    let uri = found["binaryDownloadUri"].as_str().context("the release has no download")?;
    let file = std::env::temp_dir().join(format!("otto-{}.apk", release.rsplit('/').next().unwrap_or("release")));
    let bytes = google.http.get(uri).send().await?.error_for_status()?.bytes().await?;
    tokio::fs::write(&file, &bytes).await?;
    let serial = match serial {
        Some(serial) => serial,
        None => {
            eprintln!("otto: leasing an Android emulator…");
            let output = std::process::Command::new(std::env::current_exe()?).args(["lease", "android", "--wait"]).output()?;
            if !output.status.success() {
                bail!("no emulator: {}", String::from_utf8_lossy(&output.stderr).trim());
            }
            String::from_utf8(output.stdout)?.trim().to_owned()
        }
    };
    let adb = adb().context("adb not found (ANDROID_HOME)")?;
    let status = std::process::Command::new(adb).args(["-s", &serial, "install", "-r", "-t"]).arg(&file).status()?;
    if !status.success() {
        bail!("adb install failed");
    }
    println!("installed on {serial} ({})", file.display());
    Ok(())
}

/// The APK's application id, by `aapt2` of the newest build tools.
async fn package_name(path: &Path) -> Result<String> {
    let aapt2 = build_tool("aapt2").context("aapt2 not found (Android build tools)")?;
    let output = tokio::process::Command::new(aapt2).args(["dump", "packagename"]).arg(path).output().await?;
    if !output.status.success() {
        bail!("aapt2: {}", String::from_utf8_lossy(&output.stderr).trim());
    }
    Ok(String::from_utf8(output.stdout)?.trim().to_owned())
}

fn sdk() -> PathBuf {
    crate::paths::android_sdk()
}

fn build_tool(name: &str) -> Option<PathBuf> {
    let mut versions: Vec<PathBuf> = std::fs::read_dir(sdk().join("build-tools")).ok()?.flatten().map(|entry| entry.path()).collect();
    versions.sort();
    versions.into_iter().rev().map(|version| version.join(name)).find(|tool| tool.is_file())
}

fn adb() -> Option<PathBuf> {
    Some(sdk().join("platform-tools/adb")).filter(|path| path.is_file())
}

#[cfg(test)]
mod tests {
    use super::*;

    const RELEASE: &str = "projects/123456789012/apps/1:123456789012:android:0a1b2c3d4e5f6a7b8c9d0e/releases/1a2b3c4d5e6f7";

    #[test]
    fn a_release_is_distributed_to_its_groups() {
        let (url, body) = distribute_request(RELEASE, &["developers"]);
        assert_eq!(
            url,
            "https://firebaseappdistribution.googleapis.com/v1/projects/123456789012/apps/\
             1:123456789012:android:0a1b2c3d4e5f6a7b8c9d0e/releases/1a2b3c4d5e6f7:distribute"
        );
        assert_eq!(body, json!({ "groupAliases": ["developers"] }));
        assert_eq!(GROUPS, ["developers"]);
    }

    /// Against the real App Distribution, with this Mac's service account — run by hand:
    /// `OTTO_RELEASE=projects/…/releases/… cargo test a_real_release -- --ignored --nocapture`.
    #[tokio::test]
    #[ignore = "calls the real App Distribution"]
    async fn a_real_release_is_distributed_and_still_downloads() {
        let release = std::env::var("OTTO_RELEASE").expect("OTTO_RELEASE: the release to distribute again");
        let google = google().await.unwrap();
        // What `upload` does; any answer but a 2xx is an error.
        google.distribute(&release, GROUPS).await.unwrap();
        // The same request once more, for its status.
        let (url, body) = distribute_request(&release, GROUPS);
        let status = google.http.post(&url).bearer_auth(&google.token).json(&body).send().await.unwrap().status();
        println!("POST {url} {body} → {status}");
        assert_eq!(status, reqwest::StatusCode::OK);
        // What `otto apk install` reads first: a distributed release still has its download.
        let found = google.call(reqwest::Method::GET, &format!("{DISTRIBUTION}/v1/{release}"), None).await.unwrap();
        assert!(found["binaryDownloadUri"].is_string(), "no binaryDownloadUri");
        println!("GET {release} → binaryDownloadUri present");
    }
}
