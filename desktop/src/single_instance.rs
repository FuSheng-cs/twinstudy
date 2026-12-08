use std::path::{Path, PathBuf};

/// Result of acquiring the per-data-directory single-instance guard.
pub enum AcquireOutcome {
    /// This process owns the single-instance lock and may start the UI and tray icon.
    Primary(SingleInstanceGuard),
    /// Another instance is already running for the same data directory and has been signaled
    /// to restore and focus its window; this process should exit immediately.
    SecondaryNotified,
}

/// Computes a stable 16-hex-character identifier for a desktop data directory.
///
/// Two launches pointing at the same data directory (e.g., default `%APPDATA%\TwinStudyDesktop`,
/// regardless of which `.exe` copy or shortcut launched them) share the same key, while isolated
/// test runs with distinct `TWINSTUDY_DESKTOP_DIR` paths get distinct keys and never collide.
pub fn instance_key_for_dir(data_dir: &Path) -> String {
    let resolved = resolve_normalized_path(data_dir);
    let mut hash: u64 = 0xcbf2_9ce4_8422_2325;
    for b in resolved.as_bytes() {
        hash ^= u64::from(*b);
        hash = hash.wrapping_mul(0x0100_0000_01b3);
    }
    format!("{hash:016x}")
}

fn resolve_normalized_path(data_dir: &Path) -> String {
    let candidate: PathBuf = if let Ok(canon) = std::fs::canonicalize(data_dir) {
        canon
    } else if data_dir.is_absolute() {
        data_dir.to_path_buf()
    } else if let Ok(cwd) = std::env::current_dir() {
        cwd.join(data_dir)
    } else {
        data_dir.to_path_buf()
    };

    let raw = candidate.to_string_lossy();
    let stripped = raw.strip_prefix(r"\\?\").unwrap_or(&raw);
    let unified = stripped.replace('/', "\\");
    let trimmed = if unified.len() > 3 {
        unified.trim_end_matches('\\')
    } else {
        unified.as_str()
    };
    trimmed.to_ascii_lowercase()
}

#[cfg(windows)]
mod platform {
    use std::path::Path;
    use std::thread::{self, JoinHandle};
    use std::time::Duration;

    use windows_sys::Win32::Foundation::{
        CloseHandle, GetLastError, ERROR_ALREADY_EXISTS, HANDLE, WAIT_OBJECT_0,
    };
    use windows_sys::Win32::System::Threading::{
        CreateEventW, CreateMutexW, OpenEventW, SetEvent, WaitForMultipleObjects,
        EVENT_MODIFY_STATE, INFINITE,
    };
    use windows_sys::Win32::UI::WindowsAndMessaging::{AllowSetForegroundWindow, ASFW_ANY};

    use super::{instance_key_for_dir, AcquireOutcome};

    fn to_wide_nul(s: &str) -> Vec<u16> {
        s.encode_utf16().chain(std::iter::once(0)).collect()
    }

    pub struct SingleInstanceGuard {
        mutex_handle: isize,
        wake_event: isize,
        stop_event: isize,
        listener: Option<JoinHandle<()>>,
    }

    impl SingleInstanceGuard {
        pub fn acquire_or_notify(data_dir: &Path) -> AcquireOutcome {
            let key = instance_key_for_dir(data_dir);
            let mutex_name = to_wide_nul(&format!("Local\\DeskmateDesktop_Mutex_{key}"));
            let wake_name = to_wide_nul(&format!("Local\\DeskmateDesktop_Wake_{key}"));

            unsafe {
                let mutex = CreateMutexW(std::ptr::null(), 0, mutex_name.as_ptr());
                let last_err = GetLastError();
                if mutex.is_null() {
                    // Defensive fallback: never prevent launching if the OS refuses mutex creation.
                    return AcquireOutcome::Primary(Self {
                        mutex_handle: 0,
                        wake_event: 0,
                        stop_event: 0,
                        listener: None,
                    });
                }

                if last_err == ERROR_ALREADY_EXISTS {
                    let _ = CloseHandle(mutex);
                    // Grant foreground permission to the existing primary instance before waking it.
                    let _ = AllowSetForegroundWindow(ASFW_ANY);
                    // Retry briefly in case the primary instance just acquired the mutex moments ago.
                    for attempt in 0..20 {
                        let ev = OpenEventW(EVENT_MODIFY_STATE, 0, wake_name.as_ptr());
                        if !ev.is_null() {
                            let _ = SetEvent(ev);
                            let _ = CloseHandle(ev);
                            break;
                        }
                        if attempt < 19 {
                            thread::sleep(Duration::from_millis(25));
                        }
                    }
                    return AcquireOutcome::SecondaryNotified;
                }

                // Primary instance: create auto-reset named wake event and unnamed manual-reset stop event.
                let wake = CreateEventW(std::ptr::null(), 0, 0, wake_name.as_ptr());
                let stop = CreateEventW(std::ptr::null(), 1, 0, std::ptr::null());
                AcquireOutcome::Primary(Self {
                    mutex_handle: mutex as isize,
                    wake_event: wake as isize,
                    stop_event: stop as isize,
                    listener: None,
                })
            }
        }

        /// Starts a zero-polling background waiter that invokes `on_wake` whenever a secondary
        /// instance requests the existing window to be shown and focused.
        pub fn start_wake_listener<F>(&mut self, on_wake: F)
        where
            F: Fn() + Send + 'static,
        {
            if self.listener.is_some() || self.wake_event == 0 || self.stop_event == 0 {
                return;
            }
            let wake_raw = self.wake_event;
            let stop_raw = self.stop_event;
            let handle = thread::Builder::new()
                .name("deskmate-single-instance".to_string())
                .spawn(move || {
                    let handles = [wake_raw as HANDLE, stop_raw as HANDLE];
                    loop {
                        let res = unsafe { WaitForMultipleObjects(2, handles.as_ptr(), 0, INFINITE) };
                        if res == WAIT_OBJECT_0 {
                            on_wake();
                        } else {
                            // stop_event signaled (WAIT_OBJECT_0 + 1) or wait error -> exit cleanly
                            break;
                        }
                    }
                })
                .ok();
            self.listener = handle;
        }

        pub fn shutdown(&mut self) {
            if self.stop_event != 0 {
                unsafe {
                    let _ = SetEvent(self.stop_event as HANDLE);
                }
            }
            if let Some(join) = self.listener.take() {
                let _ = join.join();
            }
            unsafe {
                if self.stop_event != 0 {
                    let _ = CloseHandle(self.stop_event as HANDLE);
                    self.stop_event = 0;
                }
                if self.wake_event != 0 {
                    let _ = CloseHandle(self.wake_event as HANDLE);
                    self.wake_event = 0;
                }
                if self.mutex_handle != 0 {
                    let _ = CloseHandle(self.mutex_handle as HANDLE);
                    self.mutex_handle = 0;
                }
            }
        }
    }

    impl Drop for SingleInstanceGuard {
        fn drop(&mut self) {
            self.shutdown();
        }
    }
}

#[cfg(not(windows))]
mod platform {
    use std::path::Path;

    use super::AcquireOutcome;

    pub struct SingleInstanceGuard;

    impl SingleInstanceGuard {
        pub fn acquire_or_notify(_data_dir: &Path) -> AcquireOutcome {
            AcquireOutcome::Primary(Self)
        }

        pub fn start_wake_listener<F>(&mut self, _on_wake: F)
        where
            F: Fn() + Send + 'static,
        {
        }

        pub fn shutdown(&mut self) {}
    }
}

pub use platform::SingleInstanceGuard;

pub fn acquire_or_notify(data_dir: &Path) -> AcquireOutcome {
    SingleInstanceGuard::acquire_or_notify(data_dir)
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::atomic::{AtomicUsize, Ordering};
    use std::sync::Arc;
    use std::time::{Duration, Instant};

    #[test]
    fn instance_key_normalizes_separators_case_and_trailing_slash() {
        let k1 = instance_key_for_dir(Path::new(r"C:\Users\Demo\AppData\Roaming\TwinStudyDesktop"));
        let k2 = instance_key_for_dir(Path::new(r"c:/users/demo/appdata/roaming/twinstudydesktop/"));
        let k3 = instance_key_for_dir(Path::new(r"\\?\C:\Users\Demo\AppData\Roaming\TwinStudyDesktop\"));
        assert_eq!(k1.len(), 16);
        assert_eq!(k1, k2);
        assert_eq!(k1, k3);

        let other = instance_key_for_dir(Path::new(r"C:\Users\Demo\AppData\Roaming\OtherProfile"));
        assert_ne!(k1, other);
    }

    #[cfg(windows)]
    #[test]
    fn primary_blocks_secondary_notifies_listener_and_releases_on_drop() {
        let dir = std::env::temp_dir().join(format!(
            "deskmate_single_instance_test_{}",
            uuid::Uuid::new_v4()
        ));
        std::fs::create_dir_all(&dir).expect("create temp test dir");

        let mut primary = match acquire_or_notify(&dir) {
            AcquireOutcome::Primary(guard) => guard,
            AcquireOutcome::SecondaryNotified => panic!("first acquisition must be Primary"),
        };

        let wake_count = Arc::new(AtomicUsize::new(0));
        let wake_clone = Arc::clone(&wake_count);
        primary.start_wake_listener(move || {
            wake_clone.fetch_add(1, Ordering::SeqCst);
        });

        // Two duplicate launches should both report SecondaryNotified and wake the primary listener.
        for expected in 1..=2 {
            assert!(matches!(
                acquire_or_notify(&dir),
                AcquireOutcome::SecondaryNotified
            ));
            let deadline = Instant::now() + Duration::from_secs(2);
            while wake_count.load(Ordering::SeqCst) < expected && Instant::now() < deadline {
                std::thread::sleep(Duration::from_millis(10));
            }
            assert_eq!(wake_count.load(Ordering::SeqCst), expected);
        }

        // A different data directory must remain isolated and acquire its own Primary guard.
        let other_dir = std::env::temp_dir().join(format!(
            "deskmate_single_instance_other_{}",
            uuid::Uuid::new_v4()
        ));
        std::fs::create_dir_all(&other_dir).expect("create other temp dir");
        {
            let other = acquire_or_notify(&other_dir);
            assert!(matches!(other, AcquireOutcome::Primary(_)));
        }

        // Dropping primary releases the mutex so a subsequent launch becomes Primary again.
        drop(primary);
        assert!(matches!(
            acquire_or_notify(&dir),
            AcquireOutcome::Primary(_)
        ));

        let _ = std::fs::remove_dir_all(&dir);
        let _ = std::fs::remove_dir_all(&other_dir);
    }
}
