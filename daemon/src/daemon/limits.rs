//! Rate limits (`docs/protocol` → `/limits`): what a session's statusline reports of its account, written when it
//! changed.

use super::Daemon;
use crate::log::{log, now_ms};
use crate::protocol::{Day, Limits, Millis, Window};
use serde_json::Value;
use std::collections::{BTreeMap, HashMap};
use std::sync::Arc;
use tokio::sync::Mutex;

/// What this daemon last wrote for each account.
#[derive(Default)]
pub struct Reported {
    accounts: Mutex<HashMap<String, Limits>>,
}

impl Daemon {
    /// Writes the account's limits from a statusline's `rate_limits`, when they changed.
    pub(super) fn report_limits(self: &Arc<Self>, account_id: &str, rate_limits: &Value) {
        let window = |key: &str| {
            let window = rate_limits.get(key)?;
            Some(Window {
                used_percentage: window["used_percentage"].as_f64()?.round() as i64,
                resets_at: window["resets_at"].as_i64()? * 1000,
            })
        };
        let (five_hour, seven_day) = (window("five_hour"), window("seven_day"));
        if account_id.is_empty() || (five_hour.is_none() && seven_day.is_none()) {
            return;
        }
        let mut limits = Limits { five_hour, seven_day, day: None, updated_at: now_ms() };
        let (daemon, account_id) = (self.clone(), account_id.to_owned());
        tokio::spawn(async move {
            {
                let mut accounts = daemon.limits.accounts.lock().await;
                let is_same = accounts.get(&account_id).is_some_and(|written| {
                    written.five_hour == limits.five_hour && written.seven_day == limits.seven_day
                });
                if is_same {
                    return;
                }
                // The node as the store holds it, whichever computer wrote it last. Just after the daemon starts the
                // store has not mirrored `/limits` yet: read it there, or the day would begin anew at every start.
                let mirrored = daemon.state.get("limits", None, &account_id);
                let previous = match mirrored {
                    Some(value) => serde_json::from_value::<Limits>(value).ok(),
                    None => match daemon.firebase.get::<Limits>(&format!("limits/{account_id}")).await {
                        Ok(node) => node,
                        // Unknown, not absent: the next report tries again rather than lose the day's start.
                        Err(error) => {
                            log!("limits: {account_id}: the day's start unread, not written: {error:#}");
                            return;
                        }
                    },
                };
                // A session idle since its last call still shows what it read then: an older reading never
                // undoes a newer one.
                let before = previous.as_ref();
                limits.five_hour = newer(before.and_then(|before| before.five_hour), limits.five_hour, limits.updated_at);
                limits.seven_day = newer(before.and_then(|before| before.seven_day), limits.seven_day, limits.updated_at);
                if before.is_some_and(|before| before.five_hour == limits.five_hour && before.seven_day == limits.seven_day) {
                    return;
                }
                limits.day = day(previous.as_ref(), limits.seven_day, day_start());
                accounts.insert(account_id.clone(), limits.clone());
            }
            if let Err(error) = daemon.store("limits", None, &account_id, &format!("limits/{account_id}"), Some(&limits)).await {
                log!("limits: {account_id}: {error:#}");
                daemon.limits.accounts.lock().await.remove(&account_id);
            }
        });
    }

    /// What this Mac's sessions last reported of the account, since the daemon started.
    pub(super) async fn reported_limits(&self, account_id: &str) -> Option<Limits> {
        self.limits.accounts.lock().await.get(account_id).cloned()
    }

    /// The accounts' limits: this computer's own from its memory, and those only another one reported from the
    /// database, when it answers soon.
    pub(super) async fn limits(&self) -> BTreeMap<String, Limits> {
        let held = self.state.items("limits").into_iter();
        let mut all: BTreeMap<String, Limits> =
            held.filter_map(|item| Some((item.key, serde_json::from_value(item.value).ok()?))).collect();
        if crate::accounts::aliases().values().any(|account| !all.contains_key(account)) {
            match tokio::time::timeout(OTHERS, self.firebase.get::<BTreeMap<String, Limits>>("limits")).await {
                Ok(Ok(others)) => others.unwrap_or_default().into_iter().for_each(|(account, limits)| {
                    all.entry(account).or_insert(limits);
                }),
                Ok(Err(error)) => log!("limits: the other computers': {error:#}"),
                Err(_) => log!("limits: the other computers' did not come in {} s", OTHERS.as_secs()),
            }
        }
        all
    }
}

/// How long the limits other computers reported are waited for.
const OTHERS: std::time::Duration = std::time::Duration::from_secs(3);

/// Whether a window that still runs is used up.
pub fn is_spent(limits: &Limits, now: Millis) -> bool {
    [limits.five_hour, limits.seven_day].iter().flatten().any(|window| window.used_percentage >= 100 && window.resets_at > now)
}

/// How much is left of an account, by its tighter window: 0–100.
pub fn left(limits: &Limits) -> i64 {
    let used = [limits.five_hour, limits.seven_day].iter().flatten().map(|window| window.used_percentage).max();
    100 - used.unwrap_or_default().clamp(0, 100)
}

/// When the window that ran out resets: the one used up, else the fuller one.
pub fn resets_at(limits: &Limits) -> Option<i64> {
    [limits.five_hour, limits.seven_day]
        .into_iter()
        .flatten()
        .max_by_key(|window| window.used_percentage)
        .map(|window| window.resets_at)
}

/// A window resets at one time; a report a little off it still names the same window.
const SAME_WEEK: Millis = 60 * 60 * 1000;

/// A window as a report has it, against the one written before: in the same window the fuller reading — use only
/// grows, so the emptier one is a session's old reading; a later window replaces an earlier one, and a report of an
/// earlier window, or of none, leaves the written one while it runs.
fn newer(before: Option<Window>, reported: Option<Window>, now: Millis) -> Option<Window> {
    let running = before.filter(|before| before.resets_at > now);
    match (before, reported) {
        (None, reported) => reported,
        (Some(_), None) => running,
        (Some(before), Some(reported)) if (reported.resets_at - before.resets_at).abs() < SAME_WEEK => {
            Some(if reported.used_percentage >= before.used_percentage { reported } else { before })
        }
        (Some(before), Some(reported)) if reported.resets_at > before.resets_at => Some(reported),
        (Some(_), Some(reported)) => running.or(Some(reported)),
    }
}
const WEEK: Millis = 7 * 24 * 60 * 60 * 1000;

/// Where the week stood when the day that began at `day_start` began, from the node before this report and the week
/// now reported: today's is kept; else the week's use at its last report, since nothing reported came between; 0 from
/// the moment a new week began, when one did since. With no week reported the day stays as it was.
fn day(previous: Option<&Limits>, week: Option<Window>, day_start: Millis) -> Option<Day> {
    let Some(week) = week else { return previous.and_then(|previous| previous.day) };
    match previous.and_then(|previous| previous.seven_day) {
        Some(before) if (before.resets_at - week.resets_at).abs() < SAME_WEEK => {
            let today = previous.and_then(|previous| previous.day).filter(|day| day.started_at >= day_start);
            Some(today.unwrap_or(Day { started_at: day_start, week_used: before.used_percentage }))
        }
        Some(_) => Some(Day { started_at: (week.resets_at - WEEK).max(day_start), week_used: 0 }),
        None => Some(Day { started_at: day_start, week_used: week.used_percentage }),
    }
}

/// This computer's last local midnight.
fn day_start() -> Millis {
    midnight(now_ms())
}

/// The local midnight that began the day of `at`; `at` itself on a day that skips it.
pub fn midnight(at: Millis) -> Millis {
    let Some(local) = chrono::DateTime::from_timestamp_millis(at).map(|at| at.with_timezone(&chrono::Local)) else { return at };
    local
        .date_naive()
        .and_hms_opt(0, 0, 0)
        .and_then(|midnight| midnight.and_local_timezone(chrono::Local).earliest())
        .map_or(at, |midnight| midnight.timestamp_millis())
}

const DAY: Millis = 24 * 60 * 60 * 1000;

/// The day's allowance (Otto's rules → Load) and how much of it is spent.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct Today {
    /// How much of the allowance is spent, in percent: past 100 when more was used.
    pub used: f64,
    /// The allowance, in percent of the week.
    pub allowance: f64,
    pub days_left: i64,
}

/// The day's allowance at `now`, its day begun at `midnight` (`docs/protocol` → `/limits`): what was left of the week
/// when the day began over the days left of it, counted from then and rounded up. A `day` from before midnight means
/// nothing was reported today; a week that has reset since its report is a new one, nothing of it reported yet.
pub fn today(limits: &Limits, now: Millis, midnight: Millis) -> Option<Today> {
    let week = limits.seven_day?;
    let is_over = week.resets_at <= now;
    let used = if is_over { 0 } else { week.used_percentage.clamp(0, 100) };
    let day = limits.day.filter(|day| !is_over && day.started_at >= midnight);
    let start = day.map_or(used, |day| day.week_used.clamp(0, used));
    // A week that has reset since: the one running now resets at the first of its weekly resets still ahead.
    let resets = if is_over { week.resets_at + ((now - week.resets_at) / WEEK + 1) * WEEK } else { week.resets_at };
    let from = match day {
        Some(day) => day.started_at,
        None if is_over => midnight.max(resets - WEEK),
        None => midnight,
    };
    let days_left = ((resets - from + DAY - 1) / DAY).max(1);
    let allowance = (100 - start) as f64 / days_left as f64;
    let spent = if allowance > 0.0 { (used - start) as f64 * 100.0 / allowance } else { 100.0 };
    Some(Today { used: spent, allowance, days_left })
}

#[cfg(test)]
mod tests {
    use super::{DAY, Today, WEEK, day, newer, today};
    use crate::protocol::{Day, Limits, Window};

    const HOUR: i64 = 60 * 60 * 1000;
    const MIDNIGHT: i64 = 1_793_000_000_000;
    const RESETS: i64 = MIDNIGHT + 58 * HOUR;

    fn node(used: i64, resets_at: i64, day: Option<Day>) -> Limits {
        Limits {
            five_hour: None,
            seven_day: Some(Window { used_percentage: used, resets_at }),
            day,
            updated_at: 1,
        }
    }

    fn week(used: i64, resets_at: i64) -> Option<Window> {
        Some(Window { used_percentage: used, resets_at })
    }

    #[test]
    fn the_first_change_of_a_day_counts_it_from_the_last_report_and_later_ones_keep_it() {
        let yesterday = node(40, RESETS, Some(Day { started_at: MIDNIGHT - 24 * HOUR, week_used: 31 }));
        let started = day(Some(&yesterday), week(43, RESETS), MIDNIGHT);
        assert_eq!(started, Some(Day { started_at: MIDNIGHT, week_used: 40 }));
        let today = node(43, RESETS + 30_000, started);
        assert_eq!(day(Some(&today), week(47, RESETS), MIDNIGHT), started);
    }

    #[test]
    fn a_new_week_counts_from_0_when_it_began() {
        let last_week = node(96, MIDNIGHT + 10 * HOUR, Some(Day { started_at: MIDNIGHT, week_used: 90 }));
        let began = day(Some(&last_week), week(2, MIDNIGHT + 10 * HOUR + WEEK), MIDNIGHT);
        assert_eq!(began, Some(Day { started_at: MIDNIGHT + 10 * HOUR, week_used: 0 }));
        let long_ago = node(60, MIDNIGHT - 3 * WEEK, None);
        let today = day(Some(&long_ago), week(5, RESETS), MIDNIGHT);
        assert_eq!(today, Some(Day { started_at: MIDNIGHT, week_used: 0 }));
    }

    #[test]
    fn with_nothing_before_the_day_starts_where_the_week_is_and_a_report_without_a_week_keeps_it() {
        assert_eq!(day(None, week(12, RESETS), MIDNIGHT), Some(Day { started_at: MIDNIGHT, week_used: 12 }));
        let kept = Some(Day { started_at: MIDNIGHT, week_used: 20 });
        assert_eq!(day(Some(&node(25, RESETS, kept)), None, MIDNIGHT), kept);
        assert_eq!(day(None, None, MIDNIGHT), None);
    }

    #[test]
    fn the_day_s_allowance_is_what_was_left_at_midnight_over_the_days_left_and_what_of_it_is_spent() {
        let now = MIDNIGHT + 7 * HOUR;
        let resets = now + 3 * DAY;
        let started = Some(Day { started_at: MIDNIGHT, week_used: 35 });
        let Today { used, allowance, days_left } = today(&node(41, resets, started), now, MIDNIGHT).unwrap();
        assert_eq!((used.round(), allowance, days_left), (37.0, 16.25, 4));
        assert_eq!(today(&node(60, resets, started), now, MIDNIGHT).unwrap().used.round(), 154.0);
        let yesterday = Some(Day { started_at: MIDNIGHT - DAY, week_used: 20 });
        let quiet = today(&node(41, resets, yesterday), now, MIDNIGHT).unwrap();
        assert_eq!((quiet.used, quiet.allowance, quiet.days_left), (0.0, 14.75, 4));
    }

    #[test]
    fn an_older_reading_never_undoes_a_newer_one() {
        let now = MIDNIGHT + 18 * HOUR;
        let at = |used, resets_at| Some(Window { used_percentage: used, resets_at });
        // An idle session's reading from the morning, against the one written since.
        assert_eq!(newer(at(21, RESETS), at(19, RESETS), now), at(21, RESETS));
        assert_eq!(newer(at(21, RESETS), at(19, RESETS - 1000), now), at(21, RESETS), "a little off, the same window");
        assert_eq!(newer(at(21, RESETS), at(23, RESETS), now), at(23, RESETS));
        // A new window starts low; a report of the one before it changes nothing.
        assert_eq!(newer(at(90, now - HOUR), at(2, now + 5 * HOUR), now), at(2, now + 5 * HOUR));
        assert_eq!(newer(at(2, now + 5 * HOUR), at(90, now - HOUR), now), at(2, now + 5 * HOUR));
        // A report without the window leaves it while it runs, and drops it once it has reset.
        assert_eq!(newer(at(21, RESETS), None, now), at(21, RESETS));
        assert_eq!(newer(at(21, now - HOUR), None, now), None);
        assert_eq!(newer(None, at(5, RESETS), now), at(5, RESETS));
    }

    #[test]
    fn a_week_reset_since_its_report_is_a_new_one_and_no_week_has_no_day() {
        let now = MIDNIGHT + 7 * HOUR;
        let reset = today(&node(90, now - HOUR, None), now, MIDNIGHT).unwrap();
        assert_eq!((reset.used, reset.days_left), (0.0, 7));
        let long_ago = today(&node(90, now - 16 * DAY, None), now, MIDNIGHT).unwrap();
        assert_eq!((long_ago.used, long_ago.days_left), (0.0, 6));
        let no_week = Limits { five_hour: None, seven_day: None, day: None, updated_at: 1 };
        assert_eq!(today(&no_week, now, MIDNIGHT), None);
    }

    #[tokio::test]
    async fn a_report_just_after_a_start_keeps_the_day_the_database_holds() {
        use crate::firebase::testing::Fake;
        use serde_json::json;
        let midnight = super::day_start();
        let resets = 1_900_000_000_i64;
        let held = json!({
            "sevenDay": { "usedPercentage": 33, "resetsAt": resets * 1000 },
            "day": { "startedAt": midnight, "weekUsed": 30 },
            "updatedAt": 1,
        });
        let (firebase, database) = Fake::start(json!({ "limits": { "a1": held } })).await;
        // A daemon just started: its store has mirrored nothing.
        let daemon = crate::daemon::Daemon::for_test(firebase, "m1");
        daemon.report_limits("a1", &json!({ "seven_day": { "used_percentage": 36, "resets_at": resets } }));
        let deadline = tokio::time::Instant::now() + std::time::Duration::from_secs(5);
        while database.at("limits/a1/sevenDay/usedPercentage") != json!(36) {
            assert!(tokio::time::Instant::now() < deadline, "{}", database.at("limits/a1"));
            tokio::time::sleep(std::time::Duration::from_millis(20)).await;
        }
        assert_eq!(database.at("limits/a1/day"), json!({ "startedAt": midnight, "weekUsed": 30 }));
    }
}
