use std::f32::consts::TAU;
use std::sync::OnceLock;

const SAMPLE_RATE: u32 = 44_100;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ChimeKind {
    FocusComplete,
    BreakComplete,
}

static FOCUS_CHIME_WAV: OnceLock<Vec<u8>> = OnceLock::new();
static BREAK_CHIME_WAV: OnceLock<Vec<u8>> = OnceLock::new();

/// Generates a soft, click-free 16-bit mono PCM WAV buffer in memory.
pub fn build_chime_wav(kind: ChimeKind) -> Vec<u8> {
    let notes: &[(f32, f32, f32)] = match kind {
        // Warm ascending two-note bell: C5 -> G5
        ChimeKind::FocusComplete => &[(0.0, 523.25, 0.45), (0.14, 783.99, 0.55)],
        // Gentle resolved chime: E5 -> C6
        ChimeKind::BreakComplete => &[(0.0, 659.25, 0.42), (0.16, 1046.50, 0.52)],
    };

    let total_duration = 0.85_f32;
    let num_samples = (SAMPLE_RATE as f32 * total_duration) as usize;
    let data_bytes = (num_samples * 2) as u32;
    let riff_size = 36_u32 + data_bytes;

    let mut wav = Vec::with_capacity(44 + data_bytes as usize);
    wav.extend_from_slice(b"RIFF");
    wav.extend_from_slice(&riff_size.to_le_bytes());
    wav.extend_from_slice(b"WAVE");
    wav.extend_from_slice(b"fmt ");
    wav.extend_from_slice(&16_u32.to_le_bytes()); // Subchunk1Size (PCM)
    wav.extend_from_slice(&1_u16.to_le_bytes()); // AudioFormat = PCM
    wav.extend_from_slice(&1_u16.to_le_bytes()); // NumChannels = 1 (mono)
    wav.extend_from_slice(&SAMPLE_RATE.to_le_bytes());
    wav.extend_from_slice(&(SAMPLE_RATE * 2).to_le_bytes()); // ByteRate
    wav.extend_from_slice(&2_u16.to_le_bytes()); // BlockAlign
    wav.extend_from_slice(&16_u16.to_le_bytes()); // BitsPerSample
    wav.extend_from_slice(b"data");
    wav.extend_from_slice(&data_bytes.to_le_bytes());

    let sr = SAMPLE_RATE as f32;
    for i in 0..num_samples {
        let t = i as f32 / sr;
        let mut mix = 0.0_f32;

        for &(start_t, freq, note_dur) in notes {
            let local_t = t - start_t;
            if local_t >= 0.0 && local_t <= note_dur {
                let attack = (local_t / 0.012).min(1.0);
                let decay = (-local_t * 6.5).exp();
                let tail_fade = ((note_dur - local_t) / 0.03).clamp(0.0, 1.0);
                let env = attack * decay * tail_fade;
                let fundamental = (TAU * freq * local_t).sin();
                let harmonic = 0.22 * (TAU * (freq * 2.0) * local_t).sin();
                mix += (fundamental + harmonic) * env * 0.28;
            }
        }

        // Global end fade to guarantee zero pop at buffer end
        let end_fade = ((total_duration - t) / 0.02).clamp(0.0, 1.0);
        let sample_f = (mix * end_fade).clamp(-0.95, 0.95);
        let sample_i16 = (sample_f * i16::MAX as f32).round() as i16;
        wav.extend_from_slice(&sample_i16.to_le_bytes());
    }

    wav
}

pub fn chime_wav_bytes(kind: ChimeKind) -> &'static [u8] {
    match kind {
        ChimeKind::FocusComplete => FOCUS_CHIME_WAV.get_or_init(|| build_chime_wav(kind)),
        ChimeKind::BreakComplete => BREAK_CHIME_WAV.get_or_init(|| build_chime_wav(kind)),
    }
}

/// Plays a soft in-memory chime asynchronously if `enabled` is true.
pub fn play_chime(enabled: bool, kind: ChimeKind) {
    if !enabled {
        return;
    }
    let wav = chime_wav_bytes(kind);
    play_wav_memory_async(wav);
}

#[cfg(windows)]
fn play_wav_memory_async(wav: &'static [u8]) {
    use windows_sys::Win32::Media::Audio::{PlaySoundW, SND_ASYNC, SND_MEMORY, SND_NODEFAULT};
    if wav.len() < 44 {
        return;
    }
    // SAFETY: `wav` is &'static [u8] (never freed or moved while SND_ASYNC plays)
    // and contains a valid RIFF/WAVE header + PCM payload.
    unsafe {
        let _ = PlaySoundW(
            wav.as_ptr().cast::<u16>(),
            std::ptr::null_mut(),
            SND_MEMORY | SND_ASYNC | SND_NODEFAULT,
        );
    }
}

#[cfg(not(windows))]
fn play_wav_memory_async(_wav: &'static [u8]) {}

#[cfg(test)]
mod tests {
    use super::*;

    fn assert_valid_wav(wav: &[u8]) {
        assert!(wav.len() > 44);
        assert_eq!(&wav[0..4], b"RIFF");
        let riff_size = u32::from_le_bytes(wav[4..8].try_into().unwrap()) as usize;
        assert_eq!(riff_size + 8, wav.len());
        assert_eq!(&wav[8..12], b"WAVE");
        assert_eq!(&wav[12..16], b"fmt ");
        let fmt_size = u32::from_le_bytes(wav[16..20].try_into().unwrap());
        assert_eq!(fmt_size, 16);
        let audio_fmt = u16::from_le_bytes(wav[20..22].try_into().unwrap());
        let channels = u16::from_le_bytes(wav[22..24].try_into().unwrap());
        let sample_rate = u32::from_le_bytes(wav[24..28].try_into().unwrap());
        let bits = u16::from_le_bytes(wav[34..36].try_into().unwrap());
        assert_eq!(audio_fmt, 1);
        assert_eq!(channels, 1);
        assert_eq!(sample_rate, SAMPLE_RATE);
        assert_eq!(bits, 16);
        assert_eq!(&wav[36..40], b"data");
        let data_size = u32::from_le_bytes(wav[40..44].try_into().unwrap()) as usize;
        assert_eq!(data_size + 44, wav.len());
        assert_eq!(data_size % 2, 0);

        let mut max_abs = 0_i32;
        for chunk in wav[44..].chunks_exact(2) {
            let s = i16::from_le_bytes([chunk[0], chunk[1]]);
            max_abs = max_abs.max(i32::from(s).abs());
        }
        assert!(max_abs > 1000, "chime PCM should not be silent");

        // Last sample should be smoothly faded to near zero
        let last = i16::from_le_bytes([wav[wav.len() - 2], wav[wav.len() - 1]]);
        assert!(last.abs() <= 16, "tail sample should fade out cleanly: {last}");
    }

    #[test]
    fn generates_valid_riff_wave_buffers_for_both_chimes() {
        assert_valid_wav(&build_chime_wav(ChimeKind::FocusComplete));
        assert_valid_wav(&build_chime_wav(ChimeKind::BreakComplete));
        assert!(chime_wav_bytes(ChimeKind::FocusComplete).len() > 44);
        assert!(chime_wav_bytes(ChimeKind::BreakComplete).len() > 44);
    }

    #[test]
    fn play_chime_disabled_is_safe_noop() {
        play_chime(false, ChimeKind::FocusComplete);
    }
}
