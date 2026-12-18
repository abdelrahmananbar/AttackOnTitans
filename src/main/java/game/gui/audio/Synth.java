package game.gui.audio;

import java.util.Random;

/**
 * A tiny offline synthesizer. Every sound in the game is rendered from these
 * building blocks at start-up, so the repository ships no audio files.
 * Buffers are mono float PCM at {@link #RATE} Hz.
 */
final class Synth
{
	static final int RATE = 44100;

	private final Random random;

	Synth(long seed)
	{
		this.random = new Random(seed);
	}

	static float[] buffer(double seconds)
	{
		return new float[(int) Math.ceil(seconds * RATE)];
	}

	static int at(double seconds)
	{
		return (int) Math.round(seconds * RATE);
	}

	static double midi(double note)
	{
		return 440.0 * Math.pow(2, (note - 69) / 12.0);
	}

	/** Exponential decay envelope with a short linear attack. */
	static double env(double t, double attack, double decay)
	{
		if (t < 0)
		{
			return 0;
		}
		if (t < attack)
		{
			return t / attack;
		}
		return Math.exp(-(t - attack) / decay);
	}

	/** Attack, hold at full level, then release. */
	static double ahr(double t, double attack, double hold, double release)
	{
		if (t < 0)
		{
			return 0;
		}
		if (t < attack)
		{
			return t / attack;
		}
		if (t < attack + hold)
		{
			return 1;
		}
		double r = (t - attack - hold) / release;
		return r >= 1 ? 0 : (1 - r) * (1 - r);
	}

	/** Sine whose pitch glides exponentially from f0 to f1. */
	void sine(float[] out, double start, double dur, double f0, double f1, double amp, double attack, double decay)
	{
		int s = at(start);
		int n = at(dur);
		double phase = 0;
		for (int i = 0; i < n && s + i < out.length; i++)
		{
			double t = i / (double) RATE;
			double f = f0 * Math.pow(f1 / f0, t / dur);
			phase += 2 * Math.PI * f / RATE;
			out[s + i] += (float) (Math.sin(phase) * amp * env(t, attack, decay));
		}
	}

	/**
	 * Noise through a resonant-free one-pole low-pass whose cutoff glides from
	 * c0 to c1 Hz. With {@code highpass} the low band is removed instead.
	 */
	void noise(float[] out, double start, double dur, double c0, double c1, double amp, double attack, double decay,
			boolean highpass)
	{
		int s = at(start);
		int n = at(dur);
		double lp = 0;
		for (int i = 0; i < n && s + i < out.length; i++)
		{
			double t = i / (double) RATE;
			double cutoff = c0 * Math.pow(c1 / c0, t / dur);
			double a = 1 - Math.exp(-2 * Math.PI * cutoff / RATE);
			double x = random.nextDouble() * 2 - 1;
			lp += a * (x - lp);
			double y = highpass ? x - lp : lp * 1.8;
			out[s + i] += (float) (y * amp * env(t, attack, decay));
		}
	}

	/** Sparse random clicks, like gravel or splintering stone. */
	void crackle(float[] out, double start, double dur, double density, double amp)
	{
		int s = at(start);
		int n = at(dur);
		for (int i = 0; i < n && s + i < out.length; i++)
		{
			if (random.nextDouble() < density / RATE)
			{
				double t = i / (double) n;
				double a = amp * (1 - t) * (0.4 + random.nextDouble() * 0.6);
				int len = 40 + random.nextInt(200);
				for (int k = 0; k < len && s + i + k < out.length; k++)
				{
					out[s + i + k] += (float) ((random.nextDouble() * 2 - 1) * a * (1 - k / (double) len));
				}
			}
		}
	}

	/**
	 * A band-limited-ish sawtooth (two detuned voices) through a two-pole
	 * low-pass, shaped by an attack-hold-release envelope. Used for brass,
	 * strings and drones.
	 */
	void saw(float[] out, double start, double dur, double freq, double amp, double attack, double release,
			double cutoff, double vibrato)
	{
		int s = at(start);
		double total = dur + release;
		int n = at(total);
		double p1 = random.nextDouble();
		double p2 = random.nextDouble();
		double lp1 = 0;
		double lp2 = 0;
		double a = 1 - Math.exp(-2 * Math.PI * cutoff / RATE);
		for (int i = 0; i < n && s + i < out.length; i++)
		{
			double t = i / (double) RATE;
			double vib = 1 + vibrato * Math.sin(2 * Math.PI * 5.2 * t) * Math.min(1, t / 0.4);
			p1 += freq * vib * 1.003 / RATE;
			p2 += freq * vib * 0.997 / RATE;
			p1 -= Math.floor(p1);
			p2 -= Math.floor(p2);
			double x = (p1 * 2 - 1) + (p2 * 2 - 1);
			lp1 += a * (x - lp1);
			lp2 += a * (lp1 - lp2);
			out[s + i] += (float) (lp2 * 0.5 * amp * ahr(t, attack, Math.max(0, dur - attack), release));
		}
	}

	/** Square wave with a fast decay, for harsh UI feedback. */
	static void square(float[] out, double start, double dur, double freq, double amp)
	{
		int s = at(start);
		int n = at(dur);
		for (int i = 0; i < n && s + i < out.length; i++)
		{
			double t = i / (double) RATE;
			double v = Math.sin(2 * Math.PI * freq * t) >= 0 ? 1 : -1;
			out[s + i] += (float) (v * amp * ahr(t, 0.005, dur * 0.6, dur * 0.4));
		}
	}

	/** A timpani-style drum: pitched thump plus a skin slap. */
	void drum(float[] out, double start, double pitch, double amp)
	{
		sine(out, start, 0.9, pitch, pitch * 0.62, amp, 0.002, 0.28);
		sine(out, start, 0.6, pitch * 1.5, pitch, amp * 0.25, 0.002, 0.12);
		noise(out, start, 0.12, 2400, 500, amp * 0.35, 0.001, 0.03, false);
	}

	/** Schroeder reverb: four combs into two all-passes, mixed in place. */
	static void reverb(float[] buf, double mix, double size)
	{
		int[] combs = { 1557, 1617, 1491, 1422 };
		int[] passes = { 225, 556 };
		float[] wet = new float[buf.length];
		for (int c : combs)
		{
			int d = (int) (c * size);
			float[] line = new float[d];
			int idx = 0;
			for (int i = 0; i < buf.length; i++)
			{
				float y = line[idx];
				line[idx] = buf[i] + y * 0.80f;
				idx = (idx + 1) % d;
				wet[i] += y * 0.25f;
			}
		}
		for (int p : passes)
		{
			int d = (int) (p * size);
			float[] line = new float[d];
			int idx = 0;
			for (int i = 0; i < wet.length; i++)
			{
				float b = line[idx];
				float y = -wet[i] + b;
				line[idx] = wet[i] + b * 0.5f;
				idx = (idx + 1) % d;
				wet[i] = y;
			}
		}
		for (int i = 0; i < buf.length; i++)
		{
			buf[i] = (float) (buf[i] * (1 - mix * 0.5) + wet[i] * mix);
		}
	}

	/** Gentle tanh saturation, then scale so the loudest sample hits {@code peak}. */
	static void master(float[] buf, double peak)
	{
		float max = 1e-6f;
		for (int i = 0; i < buf.length; i++)
		{
			buf[i] = (float) Math.tanh(buf[i] * 1.2);
			max = Math.max(max, Math.abs(buf[i]));
		}
		float g = (float) (peak / max);
		for (int i = 0; i < buf.length; i++)
		{
			buf[i] *= g;
		}
	}

	/** Short linear fades at both ends so clips never start or stop with a click. */
	static void fadeEdges(float[] buf, double seconds)
	{
		int n = Math.min(buf.length / 2, at(seconds));
		for (int i = 0; i < n; i++)
		{
			float g = i / (float) n;
			buf[i] *= g;
			buf[buf.length - 1 - i] *= g;
		}
	}

	static byte[] toPcm16(float[] buf)
	{
		byte[] out = new byte[buf.length * 2];
		for (int i = 0; i < buf.length; i++)
		{
			int v = Math.round(Math.max(-1f, Math.min(1f, buf[i])) * 32767);
			out[2 * i] = (byte) v;
			out[2 * i + 1] = (byte) (v >> 8);
		}
		return out;
	}
}
