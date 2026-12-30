//! Float32 port of `EqualizerProcessor.process` (10 trapezoidal state-variable
//! sections, gliding gains, pre-amp and balance). Same maths as the Kotlin
//! version so the two paths stay interchangeable.

use std::f64::consts::PI;

pub const SLOTS: usize = 10;

const GLIDE_FRAMES: usize = 64;
const GLIDE_RATE: f32 = 0.08;
const SETTLED_DB: f32 = 0.01;
const SETTLED_BALANCE: f32 = 0.0005;
const MIN_Q: f32 = 0.05;
const MIN_HZ: f32 = 10.0;
const MAX_FREQUENCY_FRACTION: f32 = 0.45;
const DENORMAL_FLOOR: f32 = 1e-12;

#[derive(Clone, Copy, PartialEq)]
enum Kind {
    Bell,
    LowShelf,
    HighShelf,
}

impl Kind {
    /// Matches the ordinal of Kotlin's `FilterKind`: BELL, LOW_SHELF, HIGH_SHELF.
    fn from_ordinal(v: i32) -> Kind {
        match v {
            1 => Kind::LowShelf,
            2 => Kind::HighShelf,
            _ => Kind::Bell,
        }
    }
}

pub struct Equalizer {
    sample_rate: i32,
    channels: usize,
    kinds: [Kind; SLOTS],
    freqs: [f32; SLOTS],
    gain_db: [f32; SLOTS],
    q: [f32; SLOTS],
    preamp_db: f32,
    balance: f32,
    a1: [f32; SLOTS],
    a2: [f32; SLOTS],
    a3: [f32; SLOTS],
    mix_input: [f32; SLOTS],
    mix_band: [f32; SLOTS],
    mix_low: [f32; SLOTS],
    active_slots: [usize; SLOTS],
    running: [bool; SLOTS],
    state: Vec<f32>,
    channel_gain: Vec<f32>,
    /// Reused JNI copy buffer, so the audio path does not allocate per call.
    pub scratch: Vec<f32>,
}

fn linear_glide(current: f32, target: f32) -> f32 {
    current + (target - current) * GLIDE_RATE
}

fn geometric_glide(current: f32, target: f32) -> f32 {
    let from = current.max(MIN_Q).ln();
    let to = target.max(MIN_Q).ln();
    (from + (to - from) * GLIDE_RATE).exp()
}

impl Equalizer {
    pub fn new() -> Self {
        Equalizer {
            sample_rate: 0,
            channels: 0,
            kinds: [Kind::Bell; SLOTS],
            freqs: [1000.0; SLOTS],
            gain_db: [0.0; SLOTS],
            q: [0.707; SLOTS],
            preamp_db: 0.0,
            balance: 0.0,
            a1: [0.0; SLOTS],
            a2: [0.0; SLOTS],
            a3: [0.0; SLOTS],
            mix_input: [0.0; SLOTS],
            mix_band: [0.0; SLOTS],
            mix_low: [0.0; SLOTS],
            active_slots: [0; SLOTS],
            running: [false; SLOTS],
            state: Vec::new(),
            channel_gain: Vec::new(),
            scratch: Vec::new(),
        }
    }

    pub fn channels(&self) -> usize {
        self.channels
    }

    #[allow(clippy::too_many_arguments)]
    pub fn configure(
        &mut self,
        sample_rate: i32,
        channels: usize,
        kinds: &[i32; SLOTS],
        freqs: &[f32; SLOTS],
        gains: &[f32; SLOTS],
        qs: &[f32; SLOTS],
        preamp_db: f32,
        balance: f32,
    ) {
        self.sample_rate = sample_rate;
        self.channels = channels;
        for i in 0..SLOTS {
            self.kinds[i] = Kind::from_ordinal(kinds[i]);
            self.freqs[i] = freqs[i];
        }
        let required = channels * SLOTS * 2;
        if self.state.len() != required {
            self.state = vec![0.0; required];
        }
        if self.channel_gain.len() != channels {
            self.channel_gain = vec![1.0; channels];
        }
        self.running = [false; SLOTS];
        self.snap_to_target(gains, qs, preamp_db, balance);
    }

    pub fn flush(&mut self, gains: &[f32; SLOTS], qs: &[f32; SLOTS], preamp_db: f32, balance: f32) {
        for v in self.state.iter_mut() {
            *v = 0.0;
        }
        self.running = [false; SLOTS];
        self.snap_to_target(gains, qs, preamp_db, balance);
    }

    fn snap_to_target(&mut self, gains: &[f32; SLOTS], qs: &[f32; SLOTS], preamp_db: f32, balance: f32) {
        self.gain_db = *gains;
        self.q = *qs;
        self.preamp_db = preamp_db;
        self.balance = balance;
    }

    /// Processes `frames` interleaved frames in place. Returns whether the
    /// block was shaped (false = flat and settled, samples untouched).
    pub fn process(
        &mut self,
        samples: &mut [f32],
        frames: usize,
        gains: &[f32; SLOTS],
        qs: &[f32; SLOTS],
        preamp_db: f32,
        balance: f32,
    ) -> bool {
        let channels = self.channels;
        if frames == 0 || channels < 1 || self.sample_rate <= 0 || samples.len() < frames * channels {
            return false;
        }
        if Self::is_flat(gains, preamp_db, balance) && self.is_settled(gains, preamp_db, balance) {
            return false;
        }

        let mut remaining = frames;
        let mut frame_offset = 0;
        while remaining > 0 {
            let sub_block = remaining.min(GLIDE_FRAMES);
            self.glide_towards(gains, qs, preamp_db, balance);
            let active = self.prepare_sections();
            self.prepare_channel_gains();

            for f in 0..sub_block {
                let base = (frame_offset + f) * channels;
                for channel in 0..channels {
                    let mut sample = samples[base + channel];
                    for index in 0..active {
                        let slot = self.active_slots[index];
                        sample = self.section(slot, channel, sample);
                    }
                    samples[base + channel] = sample * self.channel_gain[channel];
                }
            }
            self.flush_denormals(active);
            frame_offset += sub_block;
            remaining -= sub_block;
        }
        true
    }

    fn is_flat(gains: &[f32; SLOTS], preamp_db: f32, balance: f32) -> bool {
        balance.abs() < SETTLED_BALANCE
            && preamp_db.abs() < SETTLED_DB
            && gains.iter().all(|g| g.abs() < SETTLED_DB)
    }

    fn is_settled(&self, gains: &[f32; SLOTS], preamp_db: f32, balance: f32) -> bool {
        if (self.balance - balance).abs() >= SETTLED_BALANCE {
            return false;
        }
        if (self.preamp_db - preamp_db).abs() >= SETTLED_DB {
            return false;
        }
        for slot in 0..SLOTS {
            if (self.gain_db[slot] - gains[slot]).abs() >= SETTLED_DB {
                return false;
            }
        }
        true
    }

    fn glide_towards(&mut self, gains: &[f32; SLOTS], qs: &[f32; SLOTS], preamp_db: f32, balance: f32) {
        for slot in 0..SLOTS {
            self.gain_db[slot] = linear_glide(self.gain_db[slot], gains[slot]);
            self.q[slot] = geometric_glide(self.q[slot], qs[slot]);
        }
        self.preamp_db = linear_glide(self.preamp_db, preamp_db);
        self.balance = linear_glide(self.balance, balance);
    }

    fn prepare_sections(&mut self) -> usize {
        let mut active = 0;
        for slot in 0..SLOTS {
            if self.gain_db[slot].abs() >= SETTLED_DB {
                self.update_coefficients(slot);
                self.active_slots[active] = slot;
                active += 1;
                self.running[slot] = true;
            } else if self.running[slot] {
                self.clear_state(slot);
                self.running[slot] = false;
            }
        }
        active
    }

    fn update_coefficients(&mut self, slot: usize) {
        if self.sample_rate <= 0 {
            return;
        }
        let a = 10f32.powf(self.gain_db[slot] / 40.0);
        let q = self.q[slot].max(MIN_Q);
        let upper = self.sample_rate as f32 * MAX_FREQUENCY_FRACTION;
        let hz = self.freqs[slot].max(MIN_HZ).min(upper);
        let base = (PI * (hz as f64) / (self.sample_rate as f64)).tan() as f32;

        let (g, k) = match self.kinds[slot] {
            Kind::Bell => {
                let k = 1.0 / (q * a);
                self.mix_input[slot] = 1.0;
                self.mix_band[slot] = k * (a * a - 1.0);
                self.mix_low[slot] = 0.0;
                (base, k)
            }
            Kind::LowShelf => {
                let k = 1.0 / q;
                self.mix_input[slot] = 1.0;
                self.mix_band[slot] = k * (a - 1.0);
                self.mix_low[slot] = a * a - 1.0;
                (base / a.sqrt(), k)
            }
            Kind::HighShelf => {
                let k = 1.0 / q;
                self.mix_input[slot] = a * a;
                self.mix_band[slot] = k * (1.0 - a) * a;
                self.mix_low[slot] = 1.0 - a * a;
                (base * a.sqrt(), k)
            }
        };
        let d = 1.0 / (1.0 + g * (g + k));
        self.a1[slot] = d;
        self.a2[slot] = g * d;
        self.a3[slot] = g * (g * d);
    }

    fn prepare_channel_gains(&mut self) {
        let preamp = 10f32.powf(self.preamp_db / 20.0);
        if self.channels == 2 {
            self.channel_gain[0] = preamp * 1f32.min(1.0 - self.balance);
            self.channel_gain[1] = preamp * 1f32.min(1.0 + self.balance);
        } else {
            for g in self.channel_gain.iter_mut() {
                *g = preamp;
            }
        }
    }

    #[inline(always)]
    fn section(&mut self, slot: usize, channel: usize, input: f32) -> f32 {
        let i = (channel * SLOTS + slot) * 2;
        let ic1 = self.state[i];
        let ic2 = self.state[i + 1];
        let v3 = input - ic2;
        let v1 = self.a1[slot] * ic1 + self.a2[slot] * v3;
        let v2 = ic2 + self.a2[slot] * ic1 + self.a3[slot] * v3;
        self.state[i] = 2.0 * v1 - ic1;
        self.state[i + 1] = 2.0 * v2 - ic2;
        self.mix_input[slot] * input + self.mix_band[slot] * v1 + self.mix_low[slot] * v2
    }

    fn clear_state(&mut self, slot: usize) {
        for channel in 0..self.channels {
            let i = (channel * SLOTS + slot) * 2;
            self.state[i] = 0.0;
            self.state[i + 1] = 0.0;
        }
    }

    fn flush_denormals(&mut self, active: usize) {
        for index in 0..active {
            let slot = self.active_slots[index];
            for channel in 0..self.channels {
                let i = (channel * SLOTS + slot) * 2;
                if self.state[i].abs() < DENORMAL_FLOOR {
                    self.state[i] = 0.0;
                }
                if self.state[i + 1].abs() < DENORMAL_FLOOR {
                    self.state[i + 1] = 0.0;
                }
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const KINDS: [i32; SLOTS] = [1, 0, 0, 0, 0, 0, 2, 1, 0, 2];
    const FREQS: [f32; SLOTS] = [
        60.0, 150.0, 400.0, 1000.0, 2500.0, 6000.0, 14000.0, 250.0, 1000.0, 4000.0,
    ];

    fn rms(x: &[f32]) -> f32 {
        (x.iter().map(|v| v * v).sum::<f32>() / x.len() as f32).sqrt()
    }

    #[test]
    fn flat_curve_leaves_samples_untouched() {
        let mut eq = Equalizer::new();
        let gains = [0.0; SLOTS];
        let qs = [0.707; SLOTS];
        eq.configure(48000, 2, &KINDS, &FREQS, &gains, &qs, 0.0, 0.0);
        let mut buf: Vec<f32> = (0..512).map(|i| (i as f32 * 0.01).sin()).collect();
        let original = buf.clone();
        let shaping = eq.process(&mut buf, 256, &gains, &qs, 0.0, 0.0);
        assert!(!shaping);
        assert_eq!(buf, original);
    }

    #[test]
    fn boosted_bell_raises_level_by_about_six_db() {
        let mut eq = Equalizer::new();
        let flat = [0.0; SLOTS];
        let mut qs = [0.707; SLOTS];
        qs[3] = 1.0;
        let mut gains = [0.0; SLOTS];
        gains[3] = 6.0;
        eq.configure(48000, 2, &KINDS, &FREQS, &flat, &qs, 0.0, 0.0);

        let frames = 1024;
        let mut phase = 0usize;
        let mut ratio = 0.0;
        for _ in 0..120 {
            let mut buf = vec![0.0f32; frames * 2];
            for f in 0..frames {
                let s = 0.1 * (2.0 * std::f32::consts::PI * 1000.0 * (phase + f) as f32 / 48000.0).sin();
                buf[f * 2] = s;
                buf[f * 2 + 1] = s;
            }
            phase += frames;
            let input_rms = rms(&buf);
            eq.process(&mut buf, frames, &gains, &qs, 0.0, 0.0);
            ratio = rms(&buf) / input_rms;
        }
        assert!(ratio > 1.7 && ratio < 2.3, "ratio was {ratio}");
    }
}