package game.gui.audio;

/**
 * The score: three original, seamlessly looping cues in D minor, rendered at
 * start-up. Each battle phase has its own cue and the music escalates with it.
 */
public final class Music
{
	public enum Track
	{
		/** Title screen and the early phase: a horn over a slow pad. */
		CALM,
		/** Driving low-string ostinato with timpani. */
		INTENSE,
		/** Relentless drums, brass stabs and a dark chord shift. */
		GRUMBLING
	}

	private static final double PEAK = 0.34;
	private static final double TAIL = 3.0;

	private Music()
	{
	}

	static float[] render(Track track)
	{
		switch (track)
		{
		case INTENSE:
			return intense();
		case GRUMBLING:
			return grumbling();
		default:
			return calm();
		}
	}

	// Chords as MIDI note triads around the third octave.
	private static final int[] DM = { 50, 53, 57 };
	private static final int[] BB = { 46, 50, 53 };
	private static final int[] F = { 48, 53, 57 };
	private static final int[] C = { 48, 52, 55 };
	private static final int[] GM = { 46, 50, 55 };
	private static final int[] A = { 45, 49, 52 };
	private static final int[] EB = { 51, 55, 58 };

	private static float[] calm()
	{
		double bpm = 84;
		double beat = 60 / bpm;
		double bar = beat * 4;
		int[][] chords = { DM, BB, F, C, DM, BB, GM, A };
		int[] bass = { 38, 46, 41, 36, 38, 46, 43, 45 };
		// {bar, beat, length in beats, midi}
		double[][] melody = { { 0, 0, 2, 62 }, { 0, 2, 1, 65 }, { 0, 3, 1, 64 }, { 1, 0, 3, 62 }, { 1, 3, 1, 60 },
				{ 2, 0, 1.5, 60 }, { 2, 1.5, 0.5, 65 }, { 2, 2, 2, 69 }, { 3, 0, 3, 67 }, { 3, 3, 1, 64 },
				{ 4, 0, 2, 65 }, { 4, 2, 1, 64 }, { 4, 3, 1, 62 }, { 5, 0, 2, 62 }, { 5, 2, 2, 65 },
				{ 6, 0, 1.5, 67 }, { 6, 1.5, 0.5, 65 }, { 6, 2, 2, 62 }, { 7, 0, 2, 61 }, { 7, 2, 1, 64 },
				{ 7, 3, 1, 57 } };

		Synth s = new Synth(101);
		double length = bar * chords.length;
		float[] b = Synth.buffer(length + TAIL);

		for (int i = 0; i < chords.length; i++)
		{
			double t = i * bar;
			for (int note : chords[i])
			{
				s.saw(b, t, bar, Synth.midi(note), 0.16, bar * 0.35, bar * 0.45, 650, 0.004);
			}
			s.saw(b, t, bar, Synth.midi(bass[i]), 0.22, 0.2, bar * 0.4, 260, 0);
			s.drum(b, t, 62, 0.35);
			if (i % 2 == 1)
			{
				s.drum(b, t + beat * 2.5, 70, 0.18);
			}
		}
		for (double[] n : melody)
		{
			double t = n[0] * bar + n[1] * beat;
			s.saw(b, t, n[2] * beat * 0.95, Synth.midi(n[3]), 0.2, 0.09, 0.35, 1300, 0.01);
		}
		return loop(b, length, 0.42, 1.25);
	}

	private static float[] intense()
	{
		double bpm = 112;
		double beat = 60 / bpm;
		double bar = beat * 4;
		int[][] chords = { DM, BB, GM, A, DM, BB, C, A };
		int[] roots = { 38, 46, 43, 45, 38, 46, 48, 45 };
		double[][] melody = { { 0, 0, 1, 74 }, { 0, 1, 0.5, 72 }, { 0, 1.5, 2.5, 69 }, { 1, 0, 2, 70 },
				{ 1, 2, 1, 69 }, { 1, 3, 1, 67 }, { 2, 0, 1, 67 }, { 2, 1, 1, 70 }, { 2, 2, 2, 74 },
				{ 3, 0, 3, 73 }, { 3, 3, 1, 69 }, { 4, 0, 1, 74 }, { 4, 1, 1, 77 }, { 4, 2, 1, 76 },
				{ 4, 3, 1, 74 }, { 5, 0, 3, 74 }, { 5, 3, 1, 77 }, { 6, 0, 2, 76 }, { 6, 2, 2, 72 },
				{ 7, 0, 2, 73 }, { 7, 2, 2, 76 } };

		Synth s = new Synth(202);
		double length = bar * chords.length;
		float[] b = Synth.buffer(length + TAIL);

		for (int i = 0; i < chords.length; i++)
		{
			double t = i * bar;
			for (int note : chords[i])
			{
				s.saw(b, t, bar, Synth.midi(note), 0.11, bar * 0.2, bar * 0.3, 750, 0.004);
			}
			// Low-string ostinato in eighths: root, root, fifth, root ...
			int[] pattern = { 0, 0, 7, 0, 0, 0, 7, 12 };
			for (int k = 0; k < 8; k++)
			{
				double accent = (k % 4 == 0) ? 1.0 : 0.7;
				s.saw(b, t + k * beat / 2, beat * 0.32, Synth.midi(roots[i] + pattern[k]), 0.2 * accent, 0.008,
						0.07, 1150, 0);
			}
			s.drum(b, t, 60, 0.55);
			s.drum(b, t + beat * 1.5, 60, 0.3);
			s.drum(b, t + beat * 2, 66, 0.45);
			s.noise(b, t + beat, 0.15, 3000, 900, 0.18, 0.001, 0.05, true);
			s.noise(b, t + beat * 3, 0.15, 3000, 900, 0.18, 0.001, 0.05, true);
		}
		for (double[] n : melody)
		{
			double t = n[0] * bar + n[1] * beat;
			s.saw(b, t, n[2] * beat * 0.92, Synth.midi(n[3] - 12), 0.18, 0.05, 0.25, 1500, 0.009);
		}
		return loop(b, length, 0.32, 1.1);
	}

	private static float[] grumbling()
	{
		double bpm = 132;
		double beat = 60 / bpm;
		double bar = beat * 4;
		int[][] chords = { DM, DM, EB, EB, DM, DM, BB, A };
		int[] roots = { 38, 38, 39, 39, 38, 38, 46, 45 };

		Synth s = new Synth(303);
		double length = bar * chords.length;
		float[] b = Synth.buffer(length + TAIL);

		for (int i = 0; i < chords.length; i++)
		{
			double t = i * bar;
			// High choir-like pad.
			for (int note : chords[i])
			{
				s.saw(b, t, bar, Synth.midi(note + 12), 0.08, bar * 0.25, bar * 0.3, 1200, 0.012);
			}
			// Brass stabs on 1 and the "and" of 3.
			for (double at : new double[] { 0, 2.5 })
			{
				for (int note : chords[i])
				{
					s.saw(b, t + at * beat, beat * 0.35, Synth.midi(note), 0.16, 0.01, 0.18, 1600, 0);
				}
			}
			// Pounding octave ostinato.
			for (int k = 0; k < 8; k++)
			{
				int note = roots[i] + (k % 2 == 0 ? 0 : 12);
				s.saw(b, t + k * beat / 2, beat * 0.28, Synth.midi(note), 0.2, 0.006, 0.05, 1000, 0);
			}
			for (int k = 0; k < 4; k++)
			{
				s.drum(b, t + k * beat, k % 2 == 0 ? 55 : 64, k == 0 ? 0.75 : 0.5);
				s.noise(b, t + k * beat + beat / 2, 0.1, 4000, 1200, 0.14, 0.001, 0.03, true);
			}
			if (i % 4 == 0)
			{
				s.noise(b, t, 1.6, 9000, 3000, 0.2, 0.002, 0.5, true);
			}
		}
		return loop(b, length, 0.3, 1.1);
	}

	/** Adds reverb, folds the tail onto the start for a seamless loop, then masters. */
	private static float[] loop(float[] b, double length, double reverbMix, double reverbSize)
	{
		Synth.reverb(b, reverbMix, reverbSize);
		int n = Synth.at(length);
		float[] out = new float[n];
		System.arraycopy(b, 0, out, 0, n);
		for (int i = n; i < b.length; i++)
		{
			out[i - n] += b[i];
		}
		Synth.master(out, PEAK);
		return out;
	}
}
