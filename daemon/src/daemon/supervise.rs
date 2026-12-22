//! Every background task of the daemon runs under a supervisor: its end or panic is logged and it starts again,
//! with a backoff, so one panic never ends a feature until the daemon restarts.

use crate::log::log;
use std::future::Future;
use std::time::Duration;
use tokio::task::{AbortHandle, JoinHandle};

/// The wait before a restart: doubled from `min` up to `max`, and `min` again after a run that lasted `max`.
#[derive(Clone, Copy)]
struct Backoff {
    min: Duration,
    max: Duration,
}

const BACKOFF: Backoff = Backoff { min: Duration::from_secs(1), max: Duration::from_secs(60) };

/// Aborts the task with its supervisor.
struct Abort(AbortHandle);

impl Drop for Abort {
    fn drop(&mut self) {
        self.0.abort();
    }
}

/// Runs the task `make` gives, for good: it is made again when it ends or panics.
pub(super) fn supervise<F, T>(name: impl Into<String>, make: F) -> JoinHandle<()>
where
    F: Fn() -> T + Send + 'static,
    T: Future<Output = ()> + Send + 'static,
{
    tokio::spawn(keep(name.into(), BACKOFF, true, make))
}

/// The same for a task that is done once it returns: it is made again only after a panic.
pub(super) fn supervise_until_done<F, T>(name: impl Into<String>, make: F) -> JoinHandle<()>
where
    F: Fn() -> T + Send + 'static,
    T: Future<Output = ()> + Send + 'static,
{
    tokio::spawn(keep(name.into(), BACKOFF, false, make))
}

async fn keep<F, T>(name: String, backoff: Backoff, forever: bool, make: F)
where
    F: Fn() -> T,
    T: Future<Output = ()> + Send + 'static,
{
    let mut delay = backoff.min;
    loop {
        let started = tokio::time::Instant::now();
        let task = tokio::spawn(make());
        let _abort = Abort(task.abort_handle());
        let how = match task.await {
            Ok(()) if !forever => return,
            Ok(()) => "ended".to_owned(),
            Err(error) => match error.try_into_panic() {
                Ok(panic) => format!("panicked: {}", said(panic.as_ref())),
                // Cancelled: the runtime is shutting down.
                Err(_) => return,
            },
        };
        if started.elapsed() >= backoff.max {
            delay = backoff.min;
        }
        log!("task {name} {how}; starting it again in {} s", delay.as_secs_f32());
        tokio::time::sleep(delay).await;
        delay = (delay * 2).min(backoff.max);
    }
}

/// What a panic said.
pub(super) fn said(panic: &(dyn std::any::Any + Send)) -> &str {
    panic.downcast_ref::<&str>().copied().or_else(|| panic.downcast_ref::<String>().map(String::as_str)).unwrap_or("no message")
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::Arc;
    use std::sync::atomic::{AtomicUsize, Ordering};
    use tokio::time::Instant;

    const QUICK: Backoff = Backoff { min: Duration::from_secs(1), max: Duration::from_secs(4) };

    #[tokio::test(start_paused = true)]
    async fn a_panicking_task_is_started_again_with_a_growing_wait() {
        let runs = Arc::new(std::sync::Mutex::new(Vec::new()));
        let seen = runs.clone();
        let supervisor = tokio::spawn(keep("test".to_owned(), QUICK, true, move || {
            let seen = seen.clone();
            async move {
                let run = {
                    let mut runs = seen.lock().unwrap();
                    runs.push(Instant::now());
                    runs.len()
                };
                match run {
                    // The fifth run lasts past `max`, so the wait starts over; the others panic or end at once.
                    5 => {
                        tokio::time::sleep(Duration::from_secs(10)).await;
                        panic!("late");
                    }
                    2 => {}
                    6 => std::future::pending().await,
                    _ => panic!("run {run}"),
                }
            }
        }));
        tokio::time::sleep(Duration::from_secs(60)).await;
        let runs = runs.lock().unwrap().clone();
        let gaps: Vec<u64> = runs.windows(2).map(|pair| (pair[1] - pair[0]).as_secs()).collect();
        assert_eq!(gaps, [1, 2, 4, 4, 11]);
        assert!(!supervisor.is_finished());
        supervisor.abort();
    }

    #[tokio::test(start_paused = true)]
    async fn a_task_that_is_done_is_not_started_again_unless_it_panicked() {
        let runs = Arc::new(AtomicUsize::new(0));
        let seen = runs.clone();
        let supervisor = tokio::spawn(keep("once".to_owned(), QUICK, false, move || {
            let seen = seen.clone();
            async move {
                if seen.fetch_add(1, Ordering::SeqCst) == 0 {
                    panic!("first");
                }
            }
        }));
        supervisor.await.unwrap();
        assert_eq!(runs.load(Ordering::SeqCst), 2);
    }

    #[tokio::test]
    async fn aborting_the_supervisor_ends_its_task() {
        let alive = Arc::new(());
        let held = alive.clone();
        let supervisor = supervise("held", move || {
            let held = held.clone();
            async move {
                let _held = held;
                std::future::pending::<()>().await;
            }
        });
        tokio::time::sleep(Duration::from_millis(50)).await;
        supervisor.abort();
        tokio::time::sleep(Duration::from_millis(50)).await;
        assert_eq!(Arc::strong_count(&alive), 1);
    }
}
